/**
 * ChatNova Cloud Functions.
 *
 * What this file does:
 *  - Sends push notifications through Firebase Cloud Messaging (FCM) for:
 *      new chat messages, friend requests, accepted friend requests,
 *      new stories (sent to the owner's friends), group invites (being added to a group),
 *      and new group messages.
 *  - Removes story copies and story media when an admin takes a story down.
 *  - Runs an hourly cleanup that deletes expired stories, their feed copies, views and media.
 *
 * Rules of this file:
 *  - A notification is sent only through admin.messaging().sendEachForMulticast().
 *    If nothing is sent (no tokens, or FCM refuses), nothing is reported as sent.
 *  - Device tokens come from users_private/{uid}.fcmTokens (saved by the app).
 *  - Tokens FCM says are dead are removed from that list.
 *  - No message text is logged. Logs hold counts and ids only.
 *
 * Deploy: see the deploy section in README.md (needs the Firebase Blaze plan).
 */

const admin = require("firebase-admin");
const { setGlobalOptions } = require("firebase-functions/v2");
const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");

setGlobalOptions({ maxInstances: 10 });
admin.initializeApp();

const db = admin.firestore();
const FieldValue = admin.firestore.FieldValue;

// Channel id must match Notifications.CHANNEL_ID in the Android app.
const ANDROID_CHANNEL_ID = "messages";

// Upper limits so one event cannot fan out forever.
const MAX_STORY_RECIPIENTS = 400;
const MAX_GROUP_RECIPIENTS = 256;
const CLEANUP_BATCH = 200;

// FCM error codes that mean the token will never work again.
const DEAD_TOKEN_CODES = new Set([
  "messaging/invalid-registration-token",
  "messaging/registration-token-not-registered",
]);

// ---------- helpers ----------

async function nameOf(uid) {
  const snap = await db.collection("users").doc(uid).get();
  const name = snap.get("fullName");
  return typeof name === "string" && name.trim() ? name.trim() : "ChatNova";
}

async function isBlockedEither(a, b) {
  const [ab, ba] = await Promise.all([
    db.collection("blocked_users").doc(`${a}_${b}`).get(),
    db.collection("blocked_users").doc(`${b}_${a}`).get(),
  ]);
  return ab.exists || ba.exists;
}

function previewOf(message) {
  switch (message.kind) {
    case "image":
      return "Photo";
    case "video":
      return "Video";
    case "voice":
      return "Voice message";
    case "file":
      return "File";
    default: {
      const text = typeof message.text === "string" ? message.text.trim() : "";
      if (!text) return "New message";
      return text.length > 120 ? `${text.slice(0, 117)}...` : text;
    }
  }
}

/**
 * Sends one notification to every device of every listed user.
 * Returns the number of devices FCM accepted. Dead tokens are removed.
 */
async function notifyUsers(uids, { title, body, data }) {
  const unique = [...new Set(uids.filter((u) => typeof u === "string" && u.length > 0))];
  if (unique.length === 0) return 0;

  const privateSnaps = await Promise.all(
    unique.map((uid) => db.collection("users_private").doc(uid).get().then((s) => ({ uid, snap: s }))),
  );

  // token -> owner uid, so a dead token can be removed from the right user.
  const owners = new Map();
  for (const { uid, snap } of privateSnaps) {
    const tokens = snap.get("fcmTokens");
    if (!Array.isArray(tokens)) continue;
    for (const token of tokens) {
      if (typeof token === "string" && token.length > 0 && !owners.has(token)) {
        owners.set(token, uid);
      }
    }
  }

  const allTokens = [...owners.keys()];
  if (allTokens.length === 0) return 0;

  let accepted = 0;
  for (let i = 0; i < allTokens.length; i += 500) {
    const chunk = allTokens.slice(i, i + 500);
    const response = await admin.messaging().sendEachForMulticast({
      tokens: chunk,
      notification: { title, body },
      data: Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v)])),
      android: {
        priority: "high",
        notification: { channelId: ANDROID_CHANNEL_ID },
      },
    });

    const removals = [];
    response.responses.forEach((r, idx) => {
      if (r.success) {
        accepted += 1;
      } else if (r.error && DEAD_TOKEN_CODES.has(r.error.code)) {
        removals.push({ token: chunk[idx], uid: owners.get(chunk[idx]) });
      }
    });

    await Promise.all(
      removals.map((r) =>
        db.collection("users_private").doc(r.uid).update({
          fcmTokens: FieldValue.arrayRemove(r.token),
        }).catch((e) => console.error("token cleanup failed", e.code || "error")),
      ),
    );
  }
  console.log(`notification ${data.type}: accepted ${accepted} of ${allTokens.length} devices`);
  return accepted;
}

async function deleteStoryMedia(storagePath) {
  if (typeof storagePath !== "string" || !storagePath.startsWith("story_media/")) return;
  try {
    await admin.storage().bucket().file(storagePath).delete({ ignoreNotFound: true });
  } catch (e) {
    console.error("story media delete failed", e.code || "error");
  }
}

/** Deletes the feed copies that friends of the owner received for this story. */
async function deleteStoryFeedCopies(storyId, ownerUid) {
  const friends = await db.collection("friends")
    .where("members", "array-contains", ownerUid)
    .limit(MAX_STORY_RECIPIENTS)
    .get();
  const viewers = friends.docs
    .map((d) => (d.get("members") || []).find((m) => m !== ownerUid))
    .filter(Boolean);

  for (let i = 0; i < viewers.length; i += 400) {
    const batch = db.batch();
    viewers.slice(i, i + 400).forEach((viewer) => {
      batch.delete(db.collection("story_feed").doc(viewer).collection("items").doc(storyId));
    });
    await batch.commit();
  }
  return viewers.length;
}

async function deleteStoryViews(storyId) {
  const views = await db.collection("story_views").where("storyId", "==", storyId).limit(500).get();
  if (views.empty) return;
  const batch = db.batch();
  views.docs.forEach((d) => batch.delete(d.ref));
  await batch.commit();
}

// ---------- notifications ----------

// A new chat message goes to the other person in the chat.
exports.notifyChatMessage = onDocumentCreated("chats/{chatId}/messages/{messageId}", async (event) => {
  const message = event.data && event.data.data();
  if (!message || !message.senderUid) return;
  const sender = message.senderUid;

  const chat = await db.collection("chats").doc(event.params.chatId).get();
  const participants = chat.get("participants") || [];
  const recipients = [];
  for (const uid of participants) {
    if (uid === sender) continue;
    if (await isBlockedEither(sender, uid)) continue;
    recipients.push(uid);
  }
  if (recipients.length === 0) return;

  await notifyUsers(recipients, {
    title: await nameOf(sender),
    body: previewOf(message),
    data: { type: "message", peerUid: sender, chatId: event.params.chatId },
  });
});

// A friend request goes to the person it was sent to.
exports.notifyFriendRequest = onDocumentCreated("friend_requests/{requestId}", async (event) => {
  const request = event.data && event.data.data();
  if (!request || !request.from || !request.to) return;
  if (await isBlockedEither(request.from, request.to)) return;

  await notifyUsers([request.to], {
    title: "Friend request",
    body: `${await nameOf(request.from)} ne aapko friend request bheji hai.`,
    data: { type: "friend_request", peerUid: request.from },
  });
});

// The sender of a friend request hears when it is accepted.
// The friendship document records who accepted (acceptedBy).
exports.notifyFriendAccepted = onDocumentCreated("friends/{pairId}", async (event) => {
  const friendship = event.data && event.data.data();
  if (!friendship || !friendship.acceptedBy) return;
  const accepter = friendship.acceptedBy;
  const requester = (friendship.members || []).find((m) => m !== accepter);
  if (!requester) return;

  await notifyUsers([requester], {
    title: "Friend request accepted",
    body: `${await nameOf(accepter)} ne aapki friend request accept kar li hai.`,
    data: { type: "friend_accepted", peerUid: accepter },
  });
});

// A new story goes to the owner's friends. Blocked people are not friends any more,
// because blocking removes the friendship.
exports.notifyNewStory = onDocumentCreated("stories/{storyId}", async (event) => {
  const story = event.data && event.data.data();
  if (!story || !story.ownerUid || story.removed === true) return;
  const owner = story.ownerUid;

  const friends = await db.collection("friends")
    .where("members", "array-contains", owner)
    .limit(MAX_STORY_RECIPIENTS)
    .get();
  const recipients = friends.docs
    .map((d) => (d.get("members") || []).find((m) => m !== owner))
    .filter(Boolean);
  if (recipients.length === 0) return;

  await notifyUsers(recipients, {
    title: await nameOf(owner),
    body: "Naya story dekhein.",
    data: { type: "story", peerUid: owner, storyId: event.params.storyId },
  });
});

// Being added to a group is the group invite. The creator is added by themselves, so it is skipped.
exports.notifyGroupInvite = onDocumentCreated("groups/{groupId}/members/{uid}", async (event) => {
  const member = event.data && event.data.data();
  const uid = event.params.uid;
  if (!member || !member.addedBy || member.addedBy === uid) return;

  const group = await db.collection("groups").doc(event.params.groupId).get();
  const groupName = group.get("name") || "group";

  await notifyUsers([uid], {
    title: "Group invite",
    body: `${await nameOf(member.addedBy)} ne aapko "${groupName}" group mein add kiya hai.`,
    data: { type: "group_invite", groupId: event.params.groupId },
  });
});

// A new group message goes to every other member of the group.
exports.notifyGroupMessage = onDocumentCreated("groups/{groupId}/messages/{messageId}", async (event) => {
  const message = event.data && event.data.data();
  if (!message || !message.senderUid) return;
  const sender = message.senderUid;
  const groupId = event.params.groupId;

  const [group, members] = await Promise.all([
    db.collection("groups").doc(groupId).get(),
    db.collection("groups").doc(groupId).collection("members").limit(MAX_GROUP_RECIPIENTS).get(),
  ]);
  const recipients = members.docs.map((d) => d.id).filter((uid) => uid !== sender);
  if (recipients.length === 0) return;

  const groupName = group.get("name") || "group";
  await notifyUsers(recipients, {
    title: groupName,
    body: `${await nameOf(sender)}: ${previewOf(message)}`,
    data: { type: "group_message", groupId },
  });
});

// ---------- story takedown and cleanup ----------

// When an admin sets removed = true, the copies friends can see are deleted and the media is removed.
exports.onStoryRemoved = onDocumentUpdated("stories/{storyId}", async (event) => {
  const before = event.data && event.data.before.data();
  const after = event.data && event.data.after.data();
  if (!before || !after) return;
  if (after.removed !== true || before.removed === true) return;

  const removedCopies = await deleteStoryFeedCopies(event.params.storyId, after.ownerUid);
  await deleteStoryMedia(after.storagePath);
  console.log(`story ${event.params.storyId} removed: cleared ${removedCopies} feed copies`);
});

// Hourly: deletes stories past their expiry, with their feed copies, views and media.
exports.cleanupExpiredStories = onSchedule({ schedule: "every 60 minutes" }, async () => {
  const now = admin.firestore.Timestamp.now();
  const expired = await db.collection("stories")
    .where("expiresAt", "<=", now)
    .limit(CLEANUP_BATCH)
    .get();

  let done = 0;
  for (const doc of expired.docs) {
    const story = doc.data();
    try {
      if (story.ownerUid) await deleteStoryFeedCopies(doc.id, story.ownerUid);
      await deleteStoryViews(doc.id);
      await deleteStoryMedia(story.storagePath);
      await doc.ref.delete();
      done += 1;
    } catch (e) {
      console.error("story cleanup failed for one story", e.code || "error");
    }
  }
  console.log(`story cleanup: removed ${done} of ${expired.size} expired stories`);
});

// ---------- scheduled chat messages ----------

// Every minute: sends the chat messages whose time has come. The app stores them in
// chats/{chatId}/scheduled/{id} with senderUid, text and sendAt.
// A scheduled message is sent only if the two people are still friends and neither has blocked the other.
// Otherwise it is deleted without being sent. Needs the Blaze plan (see README.md).
exports.deliverScheduledMessages = onSchedule({ schedule: "every 1 minutes" }, async () => {
  const now = admin.firestore.Timestamp.now();
  const due = await db.collectionGroup("scheduled")
    .where("sendAt", "<=", now)
    .limit(100)
    .get();

  let sent = 0;
  let dropped = 0;
  for (const doc of due.docs) {
    try {
      const chatRef = doc.ref.parent.parent;
      if (!chatRef || doc.ref.parent.parent.parent.id !== "chats") {
        await doc.ref.delete();
        dropped += 1;
        continue;
      }
      const chatId = chatRef.id;
      const [a, b] = chatId.split("_");
      const data = doc.data();
      const sender = data.senderUid;
      const peer = sender === a ? b : a;
      const text = typeof data.text === "string" ? data.text.trim() : "";

      const friendship = await db.collection("friends").doc(chatId).get();
      const allowed =
        friendship.exists &&
        text.length >= 1 &&
        text.length <= 4000 &&
        (sender === a || sender === b) &&
        !(await isBlockedEither(a, b));
      if (!allowed) {
        await doc.ref.delete();
        dropped += 1;
        continue;
      }

      const messageRef = chatRef.collection("messages").doc();
      await db.runTransaction(async (tx) => {
        const chatSnap = await tx.get(chatRef);
        const unread = (chatSnap.get("unread") || {});
        const peerCount = (Number(unread[peer]) || 0) + 1;
        const myCount = Number(unread[sender]) || 0;
        tx.set(messageRef, {
          text,
          senderUid: sender,
          createdAt: FieldValue.serverTimestamp(),
        });
        tx.set(
          chatRef,
          {
            participants: [a, b],
            lastMessage: previewOf({ text }),
            lastSenderUid: sender,
            lastMessageAt: FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
            unread: { [peer]: peerCount, [sender]: myCount },
          },
          { merge: true },
        );
        tx.delete(doc.ref);
      });
      sent += 1;
    } catch (e) {
      console.error("scheduled message failed for one item", e.code || "error");
    }
  }
  console.log(`scheduled messages: sent ${sent}, dropped ${dropped}, due ${due.size}`);
});

// AI assistant callables (askAssistant, editPhoto, chatHelp). Code is in assistant/.
const assistant = require("./assistant");
exports.askAssistant = assistant.askAssistant;
exports.editPhoto = assistant.editPhoto;
exports.chatHelp = assistant.chatHelp;
