# ChatNova build status

Last updated: 2026-12-26

## Latest build (build 32, 2026-12-26)

Added in this build: phone sign-in wording (Get OTP, Enter the OTP, Verify OTP, Resend OTP), a first-launch app tour (re-openable from Settings), and a Scanner and Puzzle screen (QR and barcode scanner with CameraX and ML Kit, and a logo slide puzzle with a unit test suite). All app text is English.

What was checked on GitHub's machines for build 32 (commit a300bf2 on main; the app code is the same as build 30 at commit 4f248e9, only the emulator test script changed):
- The debug APK and the release AAB built. The unit tests passed, including the new puzzle tests (solvable and unsolvable boards, win detection, slide rules, shuffles).
- Emulator smoke test passed on API levels 26, 29, 33, 34 and 35 in the build 32 run. On API 34 (commit 4f248e9) the test had failed, but the app did not crash. The emulator's home screen launcher froze and its "Pixel Launcher isn't responding" dialog covered the screen for the whole 2-minute wait, so the welcome screen was never seen. The smoke test now taps Wait on that kind of system dialog. A dialog for ChatNova itself still fails the test. The next CI run checks this fix.

What was NOT checked: no real phone, no live SMS sign-in (the OTP test sends a real SMS, so it runs only on request), no camera scan on a real device, no visit to the tour or puzzle on a real device, and the Firebase rules and indexes are not deployed for these features.

Build history for this session: 83ad124 failed to compile (camera imports and an unknown symbol in the puzzle code); 037aec0 failed because the Guava classes were missing from the build; 4f248e9 failed one puzzle test (the test started from an already solved board) and was fixed in that commit's test file. The compile errors were in new code only. 4f248e9 then passed the unit tests and the APK build, and its emulator test failed on API 34 for the launcher dialog reason above.

The website download links point to build 32.

## OTP sign-in (phone)

- The sign-in screen says: "Tap Get OTP and we will send a 6-digit OTP to this number by SMS." The button is Get OTP (shows Getting OTP... while it works). After it is sent the screen says "Enter the OTP" with Verify OTP. Entering six digits also verifies. Resend OTP is shown after a 30-second countdown ("Resend in Ns").
- Errors are shown in plain English (for example, wrong or expired code, too many tries, not enough internet). Errors clear when the member edits the number or code.
- Firebase Phone Auth logic is the same as before this build (send, resend with the resend token, verify). Only the wording changed.
- Owner steps (in Firebase project settings and Authentication, see "Firebase setup" below): add the SHA-1 and SHA-256 fingerprints of the signing key for `com.chatnova.app`, enable Phone under sign-in methods, and either add test phone numbers or enable billing (Blaze) for real SMS. Download the new `google-services.json` and update the `GOOGLE_SERVICES_JSON` secret.
- Not verified: whether an SMS arrives. Do not claim SMS works until a real phone test is done.

## First-launch tour

- Six pages in a swipeable pager: Welcome, Home and posts, Chats/groups/channels, Fun Zone and Reels, Scanner and Puzzle, Your settings. Skip is always visible. Next moves on; Get Started is on the last page.
- Shown once after sign-in, when the saved flag `onboarding_seen` in the app's preferences is not set. Finishing or skipping sets the flag.
- Settings has "Show the app tour again".
- Not verified on a real phone.

## Scanner and Puzzle

- Entry: the scanner icon in the Home header, and "Scanner and Puzzle" in Settings under Tools.
- Scan tab: asks for camera permission only when the member taps "Allow camera". The camera is on only while the screen is open. Scanned text appears in a card with Copy and Clear. If permission is refused, the screen says how to turn it on in phone settings.
- Puzzle tab: the ChatNova logo cut into 3 x 3 or 4 x 4 tiles. New boards are always solvable (made by legal slides from the solved board). Move counter, timer (m:ss), New shuffle, and a "You solved it!" card with Play again when solved.
- Puzzle logic is in `game/PuzzleLogic.kt`, with unit tests in `app/src/test/.../game/PuzzleLogicTest.kt`.
- Not verified on a real phone: camera start, barcode reading, and the puzzle on a small screen.

## CI changes

- `android-build.yml` now runs the unit tests before it builds the APK and AAB.
- The release notes say only what was checked: the app compiles and the unit tests pass. They do not claim an emulator or real phone check.

## Compile status

Stage 1 (login and profile, chat, Fun Zone, home feed) compiles on GitHub's build machines (branch `stage-1`, commit c305d65, then merged into main). The debug APK and release AAB build. The unit tests pass. The emulator smoke test passes: the app installs, opens on the welcome screen, the phone-number screen accepts typed digits, and the app does not crash. No real phone has been tested yet, no live phone sign-in has been run (that test sends a real SMS, so it is run only on request), and the Firebase rules, indexes and storage rules are not deployed to the project yet.

Earlier text on this page said the code had never been compiled. That is no longer true, but the features below are still not tested on a real phone against a live Firebase project.

Colours (2026-12-17): deep rich red primary and soft yellow accent in `ui/theme` for light and dark mode, neutral surfaces, shared red-to-warm-yellow gradient (`ChatNovaGradient`) on the logo, launcher icon colours in the drawable XML changed to match; text contrast checked by calculation to WCAG AA; not compiled, so check the theme, logo and icon on a first build.

Language (2026-12-20): all app text is now plain English (screens, buttons, errors, empty states, toasts, notifications, Cloud Function push texts, assistant replies). Built as build 26 (commit 08859a4): the debug APK built and the unit tests passed on GitHub. The website points to build 26.

Checks done: every file was read, and calls between files (view models, repositories, screens, rules) were checked by reading. The Cloud Functions files (`index.js`, `assistant/index.js`, `assistant/provider.js`, `assistant/safety.js`) passed a syntax check, and the JSON and rules files were parsed or read through. Expect a first Android Studio build to show small API or import errors. Fix those before testing features.

Unit tests (run on GitHub, passing): FunZoneLogicTest (scoring, streaks, leaderboard ranking, badges), HashtagsTest, QuestionBankTest, plus the earlier tests listed here. The earlier tests named in this paragraph were written before the first build; they are now part of the passing run: ChatIdTest, PhoneValidationTest, SearchHistoryTest, UsernameValidationTest, PhoneLookupTest, FriendRulesTest, MediaLimitsTest, GroupPathsTest, GroupRulesTest, StoryRulesTest, ChatRulesTest (edit window, scheduling checks, reaction toggle, smart reply parsing, chat export, wallpapers). There is no unit test for the assistant yet.

Cloud Functions added in phase 1 (`functions/index.js`, `functions/assistant/index.js`) passed `node --check` only. The indexes JSON was checked by reading. Nothing was deployed or run.

## Brief priorities

| # | Area | Status |
|---|------|--------|
| 1 | Real-time one-to-one text chat | Built (not compiled, not run). Live listeners, send, unread counts, read receipts (sent and read only), chats list. Chat is allowed only between friends. Attach menu: photo, document, location, friend contact. ChatNova 2.0 phase 1 adds reactions, edit, delete for me and for everyone, forward (text), reply, scheduled messages, typing line, wallpapers, chat backup, voice-to-text, translation, smart reply, caption and writing help. See "ChatNova 2.0 phase 1" below. |
| 2 | Friends, friend requests, block, report, suggestions, phone search | Built (not compiled, not run). See limits below. |
| 3 | Media in chat (photos, video, voice, files) | Built (not compiled, not run). Storage rules check type and size and allow only the sender to upload and only chat members to read. Image and video thumbnails are made on the device. Voice is AAC audio (m4a). |
| 4 | Stories | Built (not compiled, not run). 24-hour expiry, photo, video and text stories, visibility (everyone or friends only), views, delete by owner, admin takedown. |
| 5 | Groups | Built (not compiled, not run). Create with name and picture, add and remove members, admins (promote and demote), rename, change picture, leave, delete group, group messages with text and media. |
| 6 | Notifications (FCM) | Built in code, not deployed. Cloud Functions send push for chat messages, friend requests, accepted requests, new stories, group invites and group messages. Nothing is sent until the functions are deployed (see deploy steps). |
| 7 | Admin panel | Built (not compiled, not run). Admin role only, enforced in the database rules. Users list, reports (dismiss or resolve), suspend and restore, story review and takedown, app health from live counts. |
| 8 | Settings and search completeness | Partly built. Search by username and by phone (opt-in). Settings: profile edit, phone search on/off, last seen on/off, blocked users, theme, sign-out. Not built: search of groups and chats, clear chat history, delete account, notification settings, storage and data, help. |
| 9 | Contacts | Built (not compiled, not run). Friends list, message from it, add by username or phone. Adding always sends a real friend request. |
| 10 | Channels | Built (not compiled, not run). Create, join by ID, owner posts, subscribers read and react. No public list, no channel picture. |
| 11 | Last seen and online | Built (not compiled, not run). Last seen time on the chat header, "online" within 2 minutes, privacy switch. Limits listed below. |
| 12 | AI assistant (questions in any language, photo edits) | Built (not compiled, not run, provider not called). Needs the owner's AI key as a Firebase secret. Limits listed below. |

Earlier phases (sign-in with phone, profile setup, username claim, profile photo, theme) are in the code but also not compiled or run.

## ChatNova 2.0 phase 1 (messaging)

Status: written, not compiled, not run, not deployed. The Kotlin screens were checked by reading only. Expect small compile errors on the first build.

What is in the code:

- **Reactions**: Like, Love, Haha, Wow, Sad. One reaction per member per message. Tapping the same one again removes it. Stored as a map keyed by member id. Rules allow each member to change only their own entry.
- **Edit**: only your own plain text message, within 15 minutes of sending. Shows "(edited)". The rules check the sender, the 15-minute window (server time), the field list and that the message is not deleted.
- **Delete for me**: hides the message on your own screen only (stored as a list of hidden member ids). The other person still sees it.
- **Delete for everyone**: sender only. The text is cleared and the message shows "Ye message delete ho gaya". If it was the newest message, the chat list preview shows "Message deleted".
- **Forward**: plain text messages only, to another chat of yours. Forwarded messages show "Forwarded". The forward list shows the last message of each chat, because the chat summary has no name for the other person.
- **Reply**: a short quoted line above the message. The reply holds the id, sender and a short preview of the original.
- **Scheduled messages**: stored under `chats/{chatId}/scheduled`. The server function `deliverScheduledMessages` runs every minute, writes due messages into the chat and deletes the scheduled record. Limits: at least 1 minute ahead and at most 30 days ahead; text up to 4000 characters. **Needs the Blaze plan and the function deployed.** Until then, scheduled messages are not delivered. Delivery can be up to about a minute late.
- **Typing indicator**: "Likh rahe hain..." is shown when the other person has typed in the last 6 seconds. The app writes its own typing time at most once every 3 seconds, and clears it on send or when the box is empty.
- **Read receipts**: two states only: sent (one tick) and read (two ticks). There is no "delivered" state, and that is not claimed.
- **Wallpapers**: per chat, seven built-in colours or gradients. Saved in `chat_settings/{uid}_{chatId}`. Only built-in keys are accepted by the rules. No photo wallpapers.
- **Chat backup**: export to plain text or JSON through the phone's share sheet. It uses the messages loaded on the screen (the latest 300). Deleted messages are shown as deleted and their text is left out. **This is not a cloud backup.** Nothing is stored online by this feature.
- **Voice-to-text**: the phone's own speech recognizer, with the on-device recognizer when the phone supports it. The words go into the input box and are **not sent**. If the phone's speech language is not installed for offline use, it may need a network connection.
- **Translation**: long-press a message, then choose English or Hindi. Uses the AI adapter (`chatHelp`). Without the AI key the app says the AI is not set up. Nothing is saved.
- **Smart reply**: up to three short reply suggestions above the input for a message from the other person. Tapping one only fills the input box. Nothing is sent by itself. Uses `chatHelp` and is not saved.
- **Caption idea and writing help**: buttons under the input when there is text. They use `askAssistant` with a mode. The result is shown first; it goes into the input box only when the member taps the button. Nothing is saved to the assistant history.

Rules and indexes added: see `firestore.rules` (messages, chats, scheduled, chat_settings) and `firestore.indexes.json` (collection group `scheduled`, by sender and send time). Deploy with the rules and indexes step.

Limits that must be stated to members:

- **No end-to-end encryption.** The server can read messages, scheduled text and AI requests. Do not describe the chat as encrypted.
- **No cloud backup.** Backup is a file you save yourself, from the messages on screen.
- **Read receipts are two-state** (sent and read). There is no delivered state.
- **Scheduled messages need the Blaze plan and the function deployed**, and can be about a minute late.
- **Translation** offers English and Hindi only. Quality depends on the AI provider.
- **Smart reply, translation, caption and writing help** need the `AI_API_KEY` secret. Without it they show "AI is not set up" and do not make up an answer.
- **Edit and delete windows** use the server's clock for the 15 minutes, checked by the rules, and the phone's clock for showing the Edit button.
- **Forward** is plain text only. Photos, files, locations and contacts cannot be forwarded yet.
- Not built in phase 1: copy, pin, mute, clear history, chat search, cloud backup, end-to-end encryption, photo wallpapers, and a phone-side "delivered" tick.

## Media in chat (priority 3)

- Limits: images 10 MB, video 50 MB, voice 10 MB (up to 5 minutes), documents 20 MB (PDF, Word, Excel, PowerPoint, plain text). The same limits are in the storage rules and in the app.
- Files are stored under the chat, by sender and message. Only the sender can upload, and only chat members can read.
- Chat media follows the same friends-only rule as text messages.

## Attachments in chat (priority 1 extension)

- Photo or video, and documents (PDF, Word, Excel, PowerPoint, plain text), use the same Storage upload and limits as the rest of the media section.
- Location: the app asks for location permission first. Only when the member taps Send does it send the current position. The message holds the coordinates and a map link that opens in the browser. Nothing is sent in the background. If the position cannot be read, the app says so.
- Contact: the member picks one of their friends. The message holds that friend's name and username (no phone number). The app only offers friends. The database rules check the shape of the message, not the friendship, so the app is the one enforcing "friends only" here.
- Location and contact messages are stored as ordinary chat messages, so the same friends-only rule and the 300-message limit apply.

## Contacts (priority 9)

- Contacts screen (from the Chats header): friends list, Message button, and "Add contact".
- Add contact by username (at least 2 characters) or by phone (only users who turned on phone search can be found; the number is never shown). Both reuse the friends search.
- Adding sends a friend request. Nothing is added silently. The button tells the member when a request is already sent, when the other person has sent one (accept it on the Friends screen), or when the person is blocked.

## Channels (priority 10)

- Channel document `channels/{id}`: name (1 to 60 characters), description (up to 300), owner, subscriber count, created time.
- Subscription record `channel_subscriptions/{uid}_{channelId}`. The owner is subscribed when the channel is created. The owner cannot leave.
- Posts are `channels/{id}/posts`. Only the owner can post. Owner and subscribers can read posts. Other people cannot open the post list.
- Subscribers can react to a post with Like, Love or Laugh. One reaction per person per post; tapping the same one again removes it.
- Join works only with the channel ID. There is no public list of channels.
- Creating a channel is two steps: the channel is created first, then the owner's subscription is written in a transaction. A batch cannot do this because the rules check the channel exists before the batch.
- Known weakness: the subscriber count is a plain number. The rules let any signed-in user change it by plus or minus one, so the count can be inflated or lowered by someone who is not a subscriber. Posting and reading are still protected. Fixing this needs a server function that updates the count from the subscription records.
- Not built: channel picture (the brief marked it optional), public discovery, channel search, comments, forwarding.

## Last seen and online (priority 11)

- The app writes the member's last-seen time when the app comes to the front and when it goes to the background.
- Writes are limited to one per 2 minutes on the device. A write inside that window is skipped, so the stored time can be up to 2 minutes old.
- The chat header shows "online" when the other person's last-seen time is within the last 2 minutes. Otherwise it shows "last seen at <time>". Nothing is shown when there is no stored time.
- Privacy: the Settings switch "Last seen dikhayein" turns the feature off. Turning it off removes the stored time in the same write. While it is off, the database rules refuse new last-seen writes, so the time is not stored and nobody sees it.
- Limits: if someone stays in the app, the time shown is when they opened it, not their last touch. "Online" can be wrong for up to 2 minutes after a person leaves the app. The time is not shown by day, only by clock time, so an older time can look like today.

## Stories (priority 4)

- Story documents are in `stories`. Each friend gets a copy in their own feed, and views are recorded per viewer.
- Expiry is checked when stories are read (expires after 24 hours). The hourly cleanup function removes expired stories, their feed copies, views and media.
- Story photos and videos are stored under the owner's uid. Only the owner can upload or delete them.
- Admin takedown sets the story as removed. The takedown function then removes the copies in friends' feeds and the media. Until the functions are deployed, those copies are not removed automatically.

## Groups (priority 5)

- Group document first, then the member records, written together in one batch. The creator is the first admin.
- Each member has a membership record so their group list can be read.
- Group pictures can be changed by admins only.
- Group messages are stored under the group. Only members can read or send.

## Notifications (priority 6)

- Device tokens are saved to the signed-in user's private document. The app asks for permission on Android 13 and newer.
- Functions (folder `functions`):
  - New chat message: sent to the other person, unless either person has blocked the other. The text is shortened to 120 characters. Media messages show as Photo, Video, Voice message or File.
  - Friend request: sent to the person it was sent to.
  - Accepted request: sent to the person who sent the request. The friendship record stores who accepted.
  - New story: sent to the owner's friends.
  - Group invite: sent when someone is added to a group. The creator adding themselves is skipped.
  - Group message: sent to every other member.
  - Story takedown: removes the friends' copies and the media.
  - Hourly cleanup: removes expired stories.
- A send is reported only when FCM accepts it. Tokens FCM says are dead are removed. Logs hold counts and ids only, never message text.
- Nothing is faked. If the functions are not deployed, no push is sent.

## Admin panel (priority 7)

- Who is an admin: a user with the admin custom claim set to true, or a document `admins/{uid}`. The app never grants admin. The owner sets it up with Firebase tools (see deploy steps).
- The menu item shows only for admins. The database rules are the real check: admins can read reports, all stories and account status, and can change only the fields listed in the rules.
- Health numbers are live counts from the database (total users, new users in the last 24 hours, open reports, suspended accounts, active stories). They are not placeholders.
- Admins cannot suspend themselves from the panel.

## Friends (priority 2)

- Friend requests are stored as `friend_requests/{from}_{to}`. Accepting creates `friends/{chatId}` and removes the request in one batch. The rules check the sender's pending request.
- Friendship is the only way a chat can be opened. The rules block chat and message writes unless `friends/{chatId}` exists and neither person has blocked the other. The app also disables the input when the two are not friends.
- Block removes the friendship and any pending requests between the two people, in one transaction. Unblock is separate.
- Report: a reason from a fixed list, optional details up to 500 characters. Reports are readable only by admins.
- Suggested people: the newest accounts only, excluding yourself, friends, pending requests and blocked people. Older accounts without a creation time do not appear. Mutual-friend suggestions need a server step and are not done.
- Phone search: off by default. When turned on, a hash of the phone number is stored. The search returns only the public profile, never the number. Limit: phone numbers are a small space, so a hash can be guessed. This is not strong privacy and must not be described as such.
- Friends list shows the most recent 200 friends.

## AI assistant (priority 12)

- Entry: the AI icon in the Home header opens the assistant screen. The five-tab bottom bar is unchanged.
- Questions: `askAssistant({text, history})` (Cloud Function, sign-in required). The server keeps the question and the answer in `assistant_chats/{uid}/messages`. The app sends the last 20 text messages as history. The system prompt says: ChatNova's helper, an AI, not a human; reply in the user's language; say when unsure; no invented facts or links; refuse the listed harms; never ask for passwords or codes.
- Photo edit: `editPhoto({storagePath, instruction, consent})` (sign-in required). The app compresses the photo on the device (longest side 2048 px, JPEG quality 90), uploads it to `assistant_media/{uid}/{jobId}/source.jpg`, and calls the function. The server checks the path belongs to the caller, the file is a JPEG up to 10 MB, and `consent` is `true`. The result is saved as `edited.png` in the same folder and added to the chat as an image message.
- Limits: 50 questions and 5 photo edits per user per day (UTC day), counted in `assistant_usage/{uid}_{date}`, server only. A failed provider call gives the count back. Photos up to 10 MB.
- Refusals: a basic word list for sexual content involving minors, non-consensual or fake photo edits (undressing, deepfake, face swap), and fraud or account theft. The refusal text is written to the chat as the answer.
- Key: the Firebase secret `AI_API_KEY`, set with `firebase functions:secrets:set AI_API_KEY`. It is never written in code or in project files. With no key, the functions return "not configured" and the app says the AI is not set up. No fake answer is ever made.
- Provider: one adapter file, `functions/assistant/provider.js`, in the OpenAI-style API shape. Environment settings `AI_BASE_URL`, `AI_CHAT_MODEL` and `AI_IMAGE_MODEL` have defaults. Provider errors are not passed to the member; only short messages are returned.
- Rules: `assistant_chats` - owner reads; the app may create only its own text question (role user, kind text, 1 to 2000 characters, server time); no edits or deletes. `assistant_media` - owner reads; owner creates only `source.jpg` as JPEG up to 10 MB; no edits or deletes. `assistant_usage` has no client rule.
- Not built: unit test for the assistant, a way to delete chat history, a provider test, and any content review beyond the word list.
- Not verified: the provider has not been called, the functions have not run in the emulator, and the Android screen has not been compiled or run.

## Chat (priority 1)

- Chat id is the two user ids sorted and joined with an underscore, so both people get the same chat.
- Messages live under the chat as a subcollection: `chats/{chatId}/messages`. The brief named a top-level `messages` collection; this was changed so security rules can check membership from the chat id. This is a deliberate deviation.
- Sending a message is one transaction that writes the message and updates the chat summary and the peer's unread count.
- Read receipts: two states only. One tick when sent, two ticks when the other person has read. There is no "delivered" state.
- Message limit: the latest 300 messages per chat; the chats list shows the latest 100 chats.
- Typing indicator, reply, forward (text only), reactions, edit, delete for me, delete for everyone, scheduled messages, wallpapers, chat backup (file only), voice-to-text, translation, smart reply, caption and writing help: built in phase 1, not compiled. See "ChatNova 2.0 phase 1" above.
- Copy, pin, mute, clear history and chat search are not built. Online and last seen: see the section above.

## Firebase setup the owner must do

- Create the Firebase project and add an Android app with package `com.chatnova.app`.
- Put the downloaded `google-services.json` in `app/`. It is not included and nothing was invented for it. It is ignored by git.
- Enable Phone sign-in under Authentication.
- Create Cloud Firestore and Cloud Storage.
- Cloud Functions (push notifications, story cleanup, scheduled messages) need the Blaze plan.
- Admin: give the owner account the admin role. Use the Firebase admin tools to set the custom claim `admin` to true, or create the document `admins/{uid}` in the Firestore console. Nothing in the app does this.
- AI assistant: an AI provider account and key from the provider's own site. Store the key with `firebase functions:secrets:set AI_API_KEY` (typed or pasted at the prompt, never into a file). Nothing in this project contains a key.

## Deploy steps (on the PC, after the app builds)

1. Install the Firebase CLI and run `firebase login`.
2. In the `app-android` folder run `firebase use <your-project-id>`.
3. Deploy the rules and indexes first: `firebase deploy --only firestore:rules,firestore:indexes,storage`.
4. Wait until Firestore shows the composite indexes as ready. Queries fail until they are built.
5. Set the AI key secret (once): `firebase functions:secrets:set AI_API_KEY`. Optional non-secret settings: `AI_BASE_URL`, `AI_CHAT_MODEL`, `AI_IMAGE_MODEL`.
6. Deploy the functions: `cd functions`, then `npm install`, then `cd ..`, then `firebase deploy --only functions`. This needs the Blaze plan. Notifications and story cleanup start only after this step. The assistant functions use the default region and need the secret from step 5.

Firestore rules were changed for friendships (the accepting user is recorded). This is part of step 3. The assistant rules for `assistant_chats` and `assistant_media` are also part of step 3.

Phase 1 additions, all part of the same steps:
- Step 3 also deploys the new message rules (edit, delete for everyone, reactions, reply and forward fields, typing), the `chats/{chatId}/scheduled` rules and the `chat_settings` rules (wallpapers), and the new index for scheduled messages (collection group `scheduled`).
- Step 6 also deploys `deliverScheduledMessages` (runs every minute; Blaze needed) and `chatHelp` (translation and smart reply).
- Step 5 (`AI_API_KEY`) is needed for translation, smart reply, caption idea and writing help. Without it these show "AI is not set up" and nothing is made up.
- Until steps 3 and 6 are done, the new features may fail or do nothing. Scheduled messages are not delivered until step 6.

## Known gaps and limits

- Nothing compiled, nothing run on a device, and the rules and functions have not been tested with the Firebase emulator.
- Notifications work only after the functions are deployed.
- Story visibility "everyone" notifies the owner's friends only, not every user.
- Story copies are tied to the friend list at posting time. If a friendship ends, a copy may remain in that person's feed until the story expires; reads hide expired stories.
- Group invites are direct adds. There is no invite request that the other person must accept first.
- Admin takedown reaches friends' copies only through the takedown function. Without it, copies remain until expiry.
- Phone search hash is guessable (see above).
- No rate limiting or spam protection beyond size limits.
- No account deletion yet.
- No mutual-friend suggestions.
- Phase 1 limits: no end-to-end encryption (the server can read messages, scheduled text and AI requests); no cloud backup; read receipts are two-state; forward is text only; forward list shows the last message of each chat (no peer name); translation offers English and Hindi only; scheduled messages can be about a minute late; voice-to-text may need the speech language downloaded for offline use; edit and delete windows use the server clock for the 15 minutes.
- Channel subscriber count can be changed by anyone signed in (see Channels).
- Channel picture, public channel search, comments: not built.
- Rules for new paths (attachments, channels, last seen) are not tested in the Firebase emulator.
- Indexes added: channel subscriptions by member and date. Queries fail until the indexes are built after deploy.
- AI assistant: no answers or edits until the owner sets `AI_API_KEY`. The provider has never been called here, so answer quality and edit results are unknown.
- AI assistant refusals are a basic word list, not a full safety filter. The system prompt is the second layer, and the model can still produce unwanted content.
- AI assistant daily limits count by UTC day, not the member's local day.
- AI assistant photo edits do not check that the person in the photo agreed. The member's consent tick is the only check, and the refusal list catches only some requests.
- AI assistant has no unit test, and no way for the member to delete chat history.
- No end-to-end encryption. Do not describe the app as encrypted, and the AI chat is not encrypted either.
