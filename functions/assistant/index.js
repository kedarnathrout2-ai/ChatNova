"use strict";

/**
 * ChatNova AI assistant callables.
 *
 *  - askAssistant({ text, history }): answers a question. Both the question and the
 *    answer are kept in assistant_chats/{uid}/messages. The server writes the answer.
 *  - editPhoto({ storagePath, instruction, consent }): edits a photo the member uploaded
 *    to assistant_media/{uid}/{jobId}/source.jpg. The edited image is saved next to it
 *    as edited.png and a message is added to the chat.
 *
 * Both need sign-in. Daily limits are counted in assistant_usage/{uid}_{UTC date}.
 * The API key is the Firebase secret AI_API_KEY. It is never written in code.
 */

const admin = require("firebase-admin");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const provider = require("./provider");
const safety = require("./safety");

const AI_API_KEY = defineSecret("AI_API_KEY");

const ASK_DAILY_LIMIT = 50;
const EDIT_DAILY_LIMIT = 5;
const TEXT_MAX = 2000;
const INSTRUCTION_MAX = 500;
const HISTORY_MAX = 20;
const MAX_SOURCE_BYTES = 10 * 1024 * 1024;

const SYSTEM_PROMPT = [
  "You are ChatNova's helper, an AI assistant inside the ChatNova app.",
  "You are not a human. If someone asks whether you are a person, say clearly that you are an AI assistant.",
  "Reply in the same language the user writes in (English, Hindi, Hinglish or any other language).",
  "Keep answers short and clear. Say when you are not sure. Do not invent facts, links or account details.",
  "Never help with sexual content involving minors, with editing or faking someone else's photo without consent,",
  "or with fraud, scams, phishing, stealing accounts or stealing money. Never ask for passwords or OTP codes.",
].join(" ");

function requireUid(request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Sign in first.");
  }
  return request.auth.uid;
}

function cleanText(value, max) {
  if (typeof value !== "string") return "";
  const t = value.trim();
  if (!t || t.length > max) return "";
  return t;
}

function cleanHistory(value) {
  if (!Array.isArray(value)) return [];
  const out = [];
  for (const item of value.slice(-HISTORY_MAX)) {
    if (!item || typeof item !== "object") continue;
    const role = item.role === "assistant" ? "assistant" : item.role === "user" ? "user" : "";
    const text = cleanText(item.text, TEXT_MAX);
    if (role && text) out.push({ role, content: text });
  }
  return out;
}

/** Returns the job id from a source path that belongs to this user, or throws. */
function parseSourcePath(uid, storagePath) {
  const m = /^assistant_media\/([^/]+)\/([A-Za-z0-9-]{8,64})\/source\.jpg$/.exec(String(storagePath || ""));
  if (!m || m[1] !== uid) {
    throw new HttpsError("permission-denied", "That photo path is not allowed.");
  }
  return m[2];
}

async function requireNotSuspended(uid) {
  const snap = await admin.firestore().collection("account_status").doc(uid).get();
  if (snap.exists && snap.get("suspended") === true) {
    throw new HttpsError("permission-denied", "This account is suspended.");
  }
}

function dayKey() {
  return new Date().toISOString().slice(0, 10);
}

/** Counts one use of a daily limit inside a transaction. Throws when the limit is reached. */
async function reserve(uid, field, limit) {
  const db = admin.firestore();
  const ref = db.collection("assistant_usage").doc(uid + "_" + dayKey());
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const used = snap.exists && typeof snap.get(field) === "number" ? snap.get(field) : 0;
    if (used >= limit) {
      throw new HttpsError("resource-exhausted", "Daily limit reached for " + field + ".");
    }
    tx.set(
      ref,
      {
        [field]: used + 1,
        uid,
        day: dayKey(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  });
  return ref;
}

/** Gives back one use when the provider call failed, so a failed try does not use up the limit. */
async function refund(ref, field) {
  await ref
    .set({ [field]: admin.firestore.FieldValue.increment(-1) }, { merge: true })
    .catch(() => {});
}

function messagesRef(uid) {
  return admin.firestore().collection("assistant_chats").doc(uid).collection("messages");
}

async function writeAssistant(uid, fields) {
  await messagesRef(uid).add({
    role: "assistant",
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    ...fields,
  });
}

/** Turns a provider failure into an error the app can show. Raw provider text is never used. */
function providerFailure(e) {
  if (e instanceof HttpsError) return e;
  console.error("assistant provider call failed", (e && e.code) || "error");
  if (e && e.code === "busy") {
    return new HttpsError("resource-exhausted", "AI is busy. Try again in a minute.");
  }
  return new HttpsError("unavailable", "AI could not answer right now. Try again.");
}

const callOptions = {
  secrets: [AI_API_KEY],
  memory: "256MiB",
  maxInstances: 10,
  timeoutSeconds: 120,
};

// Writing helpers used by askAssistant when mode is "caption" or "write".
// These answers are shown once and are NOT saved to the assistant chat history.
const MODE_PROMPTS = {
  caption:
    "Write three short caption options (under 15 words each), one per line. Work only from the description the user gives. " +
    "You cannot see any photo, so never describe a photo as if you could see it.",
  write:
    "Rewrite the user's message so it is clearer and more polite. Keep the same language. " +
    "Return only the rewritten message, with no comments before or after it.",
};

exports.askAssistant = onCall(callOptions, async (request) => {
  const uid = requireUid(request);
  await requireNotSuspended(uid);
  provider.requireKey(AI_API_KEY);

  const data = request.data || {};
  const text = cleanText(data.text, TEXT_MAX);
  if (!text) {
    throw new HttpsError("invalid-argument", "Write a question first (up to 2000 characters).");
  }
  // mode: "chat" (default, saved to history), "caption" or "write" (not saved).
  const mode = data.mode === "caption" || data.mode === "write" ? data.mode : "chat";
  const history = mode === "chat" ? cleanHistory(data.history) : [];

  const refusal = safety.checkText(text);
  if (refusal) {
    if (mode === "chat") await writeAssistant(uid, { kind: "text", text: refusal });
    return { reply: refusal, refused: true };
  }

  const ref = await reserve(uid, "asks", ASK_DAILY_LIMIT);
  let reply;
  try {
    reply = await provider.chatReply(AI_API_KEY, [
      { role: "system", content: mode === "chat" ? SYSTEM_PROMPT : MODE_PROMPTS[mode] },
      ...history,
      { role: "user", content: text },
    ]);
  } catch (e) {
    await refund(ref, "asks");
    throw providerFailure(e);
  }

  if (mode === "chat") await writeAssistant(uid, { kind: "text", text: reply });
  return { reply };
});

// Translation and smart replies for chat messages. Nothing is saved; the reply goes back to the app only.
const HELP_DAILY_LIMIT = 60;

exports.chatHelp = onCall(callOptions, async (request) => {
  const uid = requireUid(request);
  await requireNotSuspended(uid);
  provider.requireKey(AI_API_KEY);

  const data = request.data || {};
  const mode = data.mode === "translate" || data.mode === "smartReply" ? data.mode : "";
  if (!mode) {
    throw new HttpsError("invalid-argument", "Pick translate or smartReply.");
  }
  const text = cleanText(data.text, TEXT_MAX);
  if (!text) {
    throw new HttpsError("invalid-argument", "Send some text first (up to 2000 characters).");
  }

  const refusal = safety.checkText(text);
  if (refusal) return { text: refusal, refused: true };

  let system;
  if (mode === "translate") {
    const target = cleanText(data.targetLanguage, 40) || "English";
    system =
      "Translate the user's text into " + target + ". Return only the translation, with no comments. " +
      "Keep names, numbers and links as they are.";
  } else {
    system =
      "Suggest exactly 3 short replies (under 8 words each) that the user could send back to this message. " +
      "Put one reply per line. No numbers, no bullets, no quotes. Use the same language as the message.";
  }

  const ref = await reserve(uid, "helps", HELP_DAILY_LIMIT);
  let out;
  try {
    out = await provider.chatReply(AI_API_KEY, [
      { role: "system", content: system },
      { role: "user", content: text },
    ]);
  } catch (e) {
    await refund(ref, "helps");
    throw providerFailure(e);
  }
  return { text: out };
});

exports.editPhoto = onCall(
  { ...callOptions, memory: "512MiB", timeoutSeconds: 300, maxInstances: 5 },
  async (request) => {
    const uid = requireUid(request);
    await requireNotSuspended(uid);
    provider.requireKey(AI_API_KEY);

    const data = request.data || {};
    if (data.consent !== true) {
      throw new HttpsError(
        "failed-precondition",
        "Confirm that this is your photo, or that you have permission to edit it."
      );
    }
    const jobId = parseSourcePath(uid, data.storagePath);
    const instruction = cleanText(data.instruction, INSTRUCTION_MAX);
    if (!instruction) {
      throw new HttpsError("invalid-argument", "Write what to change (up to 500 characters).");
    }

    const refusal = safety.checkEditInstruction(instruction);
    if (refusal) {
      await writeAssistant(uid, { kind: "text", text: refusal });
      return { refused: true, reply: refusal };
    }

    const bucket = admin.storage().bucket();
    const source = bucket.file(data.storagePath);
    const [exists] = await source.exists();
    if (!exists) {
      throw new HttpsError("not-found", "The photo was not found. Upload it again.");
    }
    const [meta] = await source.getMetadata();
    if (Number(meta.size) > MAX_SOURCE_BYTES || meta.contentType !== "image/jpeg") {
      throw new HttpsError("invalid-argument", "The photo must be a JPEG up to 10 MB.");
    }
    const [bytes] = await source.download();

    const ref = await reserve(uid, "edits", EDIT_DAILY_LIMIT);
    let edited;
    try {
      edited = await provider.editImage(AI_API_KEY, bytes, instruction);
    } catch (e) {
      await refund(ref, "edits");
      throw providerFailure(e);
    }

    const editedPath = "assistant_media/" + uid + "/" + jobId + "/edited.png";
    await bucket.file(editedPath).save(edited, {
      contentType: "image/png",
      resumable: false,
      metadata: { cacheControl: "private, max-age=0" },
    });
    await writeAssistant(uid, { kind: "image", storagePath: editedPath, text: "" });
    return { editedPath };
  }
);
