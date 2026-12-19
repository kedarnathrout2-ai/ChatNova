# ChatNova Android app

Kotlin, Jetpack Compose, Material 3, Firebase (Phone Auth, Firestore, Storage, Cloud Messaging, Cloud Functions).
Package: `com.chatnova.app`. Min Android 7.0 (API 24), target API 35.

## Status (read this first)

- **The app is not yet compiled or tested.** Nobody has built it or run it on a phone or against a Firebase project yet. The first build may show errors.
- **The Firebase file is not in this repository.** The owner adds `google-services.json` as a secret named `GOOGLE_SERVICES_JSON` (see `BUILD-APK-GUIDE.md`, step 4). Without that secret the build stops with a clear message.
- **No APK exists yet.** The APK and the unsigned AAB are published on the Releases page only after a real build succeeds.
- **Written, not compiled.** No JDK, Gradle or Android SDK was available where this was built, so the project has never been built or run. Checks were done by reading the code.
- **Unit tests written, not run.** Tests cover phone number building, username rules, search history, chat id rules, friend state changes, phone lookup hashing, media limits, group paths and rules, story rules, and the phase 1 chat rules (edit window, scheduling limits, reactions, smart reply parsing, chat export text and JSON, wallpapers).
- **Feature set in code:** real-time one-to-one chat with media (photos, video, voice, documents), location and friend-contact messages, friends, contacts, channels, last seen and online, stories, groups, notifications (Cloud Functions), admin panel, search and settings, AI assistant (questions in any language and photo edits, needs an AI key from the owner).
- **AI assistant not run.** Its code is written and read through, not compiled, and it has no unit test. The AI provider has not been called, so answer and photo-edit quality are unknown until the key is set and it is tried.
- **Not compiled here.** The newest additions (location, contacts, channels, last seen) and ChatNova 2.0 phase 1 (messaging) were also only read through, not built. Expect small compile errors on the first build.
- **ChatNova 2.0 phase 1 (messaging) is written, not compiled, not run, not deployed.** Reactions, edit (15 minutes), delete for me and for everyone, forward (text only), reply, scheduled messages (needs Blaze and the deployed function), typing indicator, two-state read receipts, wallpapers, chat backup (file through the share sheet, not cloud), voice-to-text into the input box, translation, smart reply chips, caption and writing help. Details and limits are in the phase 1 section of `ChatNova-status.md`.
- **Build online without Android Studio:** `BUILD-APK-GUIDE.md` explains, step by step, how to upload the project to a free GitHub repository, add the Firebase file as a secret, run the Android build workflow in `.github/workflows/android-build.yml`, and download the APK. The AAB from that build is unsigned.
- **Not tested on a device or against a Firebase project.** Real phone OTP, push notifications, rules, indexes and functions have not been exercised.
- The app will not let anyone past the sign-in screen without a successful phone sign-in. If the Firebase config file is missing, the app shows a setup screen that lists what is needed instead of a fake login.

See `ChatNova-status.md` in this folder for the full list of what is built and what is missing.

## What is done

### Sign-in and profile
- Phone sign-in: country code, number, 6-digit code, resend with a 30 second wait. Verification is the real Firebase phone flow, not a simulated code.
- Profile setup after first sign-in: full name, username (unique, claimed in a transaction), bio (max 150), profile photo (resized to 512 px JPEG before upload).
- Profile: your own photo, name, username, bio and phone (only you see your phone). Edit profile.
- Settings: phone search on or off, blocked users, theme (phone setting, Light, Dark), profile edit and real sign-out.
- Notification permission is asked on Android 13 and newer. The device push token is saved for the signed-in user.

### Chat (real-time, one-to-one)
- Chat id is the two user ids sorted and joined with `_`, so both people always get the same chat.
- Messages are a subcollection: `chats/{chatId}/messages`. The brief named a top-level `messages` collection; this was changed so the rules can check membership from the chat id. It is a deliberate deviation.
- Chat and message writes are allowed only between friends, and not when either person has blocked the other.
- Sending writes the message and updates the chat summary and the other person's unread count in one transaction.
- Live updates use Firestore snapshot listeners. Messages show a pending state until the server confirms.
- Read receipts: two states only. One tick when sent, two ticks when read. There is no "delivered" state.
- Attach menu: photo or video, document, location (asks permission; sends only when you tap Send, as a map link with coordinates), and a friend's contact (friends only; name and username, no phone number).
- Chats list: newest first, last message, time, unread badge (99+ cap). The latest 300 messages per chat and latest 100 chats are loaded.

### ChatNova 2.0 phase 1 (messaging, written, not compiled)
- **Reactions:** Like, Love, Haha, Wow, Sad. One per member per message; tap the same one again to remove it.
- **Edit:** your own plain text message, within 15 minutes of sending. Shows "(edited)". The rules check the window on the server.
- **Delete for me** hides a message on your screen only. **Delete for everyone** (sender only) clears the text and shows that the message was deleted.
- **Forward:** plain text only, to another of your chats. Forwarded messages are marked.
- **Reply:** a short quote of the message above the new one.
- **Scheduled messages:** pick a time from 1 minute to 30 days ahead. A server function (`deliverScheduledMessages`, every minute) sends them. Needs the Blaze plan and the deployed function. Can be about a minute late.
- **Typing indicator:** "Likh rahe hain..." while the other person types.
- **Wallpapers:** seven built-in colours or gradients, per chat. No photo wallpapers.
- **Chat backup:** save the messages on screen as plain text or JSON through the share sheet. This is not a cloud backup.
- **Voice-to-text:** the phone's speech recognizer puts words into the input box. Nothing is sent by itself.
- **Translation** (English or Hindi), **smart reply** (three short chips that fill the input only), **caption idea** and **writing help** use the AI assistant. They need the `AI_API_KEY` secret. Without it they say "AI is not set up". Nothing is saved to the assistant history.
- **Not end-to-end encrypted.** The server can read messages. Phase 1 does not claim encryption.
- Rules and indexes for these features are in `firestore.rules` and `firestore.indexes.json` (see the deploy steps).

### Media in chat
- Photos, video, voice messages (AAC, up to 5 minutes) and documents (PDF, Word, Excel, PowerPoint, plain text).
- Limits: images 10 MB, video 50 MB, voice 10 MB, documents 20 MB. The same limits are in `storage.rules` and in the app.
- Image and video thumbnails are made on the device (longest side up to 320 px, JPEG).
- Files are stored as `chat_media/<chatId>/<senderUid>/<messageId>/...`. Only the sender uploads, and only chat members read.

### Friends
- Send, cancel, accept and reject requests. Remove a friend. Block and unblock. Report with a reason and optional details (up to 500 characters).
- Friends tab: recent friends, all friends, incoming and outgoing requests, search by username or phone, suggested people (newest accounts only), blocked list.
- Phone search is opt-in. The number is stored only as a hash, and a search returns only the public profile. The hash can be guessed, so this is not strong privacy.

### Contacts
- Contacts screen (icon on the Chats header): your friends, a Message button for each, and "Add contact".
- Add by username or by phone (phone search must be on for that person). Adding always sends a real friend request.

### Channels
- Channels screen (icon on the Chats header): create a channel with a name (up to 60) and description (up to 300), or join one by its ID.
- Only the owner posts. Subscribers read posts and react with Like, Love or Laugh.
- There is no public list of channels and no channel picture yet.
- Subscriber count is not tamper-proof yet (see the status file).

### Last seen and online
- The app saves your last-seen time when it opens and when it goes to the background, at most once every 2 minutes.
- The chat header shows "online" if the other person was seen in the last 2 minutes, otherwise "last seen at <time>".
- Settings > Privacy > "Last seen dikhayein" turns this off. Off hides the time from others and deletes the stored time.

### Stories
- Photo, video and text stories. Each story lasts 24 hours. Visibility: everyone (any signed-in user) or friends only.
- Each friend gets a copy in their own feed. Views are recorded per viewer. The owner can delete a story.
- Media is stored as `story_media/<ownerUid>/<storyId>/...`. Only the owner uploads or deletes it.

### Groups
- Create a group with a name and an optional picture. Add and remove members, promote and demote admins, rename, change the picture, leave, and delete the group.
- Group messages (text and media) are readable and writable by members only.
- Group pictures are stored as `group_pictures/<groupId>/picture.jpg`. Admins write them.

### Notifications (Cloud Functions in the `functions` folder)
- New chat message, friend request, accepted friend request, new story (to the owner's friends), group invite (when added to a group), and new group message.
- Story takedown by an admin removes the friends' copies and the media. An hourly job removes expired stories.
- Blocked people do not get chat or request notifications. Nothing is reported as sent unless FCM accepts it. Dead device tokens are removed.

### Admin panel
- Visible only to admins. Admin is a custom claim `admin == true` or a document `admins/{uid}`. The app never grants admin.
- Users list (with suspend and restore). Reports (dismiss or resolve, look at the reported stories, take a story down). App health from live counts: total users, new users in the last 24 hours, open reports, suspended accounts and active stories.
- The database rules are the real check. The app hides the panel from everyone else, but the rules decide what an admin can read and write.

### AI assistant
- Open it with the AI icon in the Home header. It is a chat screen with its own history; the bottom bar is unchanged.
- **Questions:** type a question in any language. The answer comes from the `askAssistant` Cloud Function. The app shows a short notice that answers can be wrong and that the helper is an AI, not a person. Check important facts elsewhere.
- **Photo edit:** tap "Photo edit", pick a photo from the gallery, type the change, tick the consent box ("this is my photo, or I have permission to edit it") and send. The photo is compressed on the device (longest side up to 2048 px, JPEG), uploaded to your own folder, and sent to the `editPhoto` Cloud Function. The edited image appears in the chat.
- **Limits:** 50 questions and 5 photo edits per user per day, counted in UTC and enforced on the server. A failed provider call gives the count back. Photos up to 10 MB.
- **Refusals:** sexual content involving minors, editing or faking someone else's photo, and fraud or account theft are refused. The refusal check is a basic word list and the system prompt says the same rules; it is not a complete filter.
- **Sign-in needed:** both functions refuse people who are not signed in and people whose account is suspended.
- **Key:** the AI key is the Firebase secret `AI_API_KEY`. It is never written in code or in any file in this project. If the secret is missing, the app shows "AI is not set up yet" instead of a made-up answer.
- Chat history is stored at `assistant_chats/{uid}/messages`. The owner reads it and the app adds only the owner's own questions. The server writes answers and edited photos. Edited photos are stored at `assistant_media/{uid}/{jobId}/`.
- The provider is called through one file, `functions/assistant/provider.js`. It uses the OpenAI-style API shape. The base URL and the two model names can be changed with environment variables (see deploy steps).
- No unit test is written for the assistant yet.

### Not built yet
- Mutual-friend suggestions (needs a server step)
- Channel picture, public channel search, comments
- Copy, pin, mute, clear history, chat search
- Forwarding photos, files, locations and contacts (phase 1 forwards text only)
- Cloud backup of chats (phase 1 backup is a file you save yourself)
- "Delivered" tick (read receipts are two-state)
- Photo wallpapers
- Search of groups and existing chats
- Account deletion, rate limiting and spam protection
- Notification settings per chat and reply from a notification
- End-to-end encryption: **not implemented, and not claimed**

## Required from the owner (not in this project)

These are not created or guessed by the build. You must provide them:

1. A Firebase project (Firebase console), with the Android app registered as package `com.chatnova.app`.
2. The file **`app/google-services.json`**, downloaded from that Firebase Android app. Put it in the `app/` folder. Without it, the app shows the setup screen and does not start sign-in.
3. In the Firebase console:
   - Authentication > Sign-in method > enable **Phone**.
   - Firestore Database > create the database.
   - Storage > create the bucket.
   - Cloud Messaging is on by default; nothing to add.
   - Blaze plan on the project, needed for Cloud Functions.
4. Your Firebase project id, for the command line deploy (`firebase use <project-id>`).
5. An admin account: set the custom claim `admin` to true with the Firebase admin tools, or create the document `admins/{uid}` in the Firestore console. The app does not do this.
6. An AI provider key for the assistant (from the provider's own website, with an account you pay for). Store it as a Firebase secret, as described in the deploy steps below. Never paste it into a file, a chat or a message.

Phone sign-in needs a real SIM and SMS in the real flow. For testing without SMS, Firebase lets you add test phone numbers in Authentication settings. That is a console setting, not code.

## How to build and run

1. Install Android Studio (a recent stable version) with the Android SDK for API 35.
2. Copy `google-services.json` into `app/` (see above).
3. Open the `app-android` folder in Android Studio. Let Gradle sync.
   - If Android Studio asks about the Gradle wrapper, accept it. If the wrapper is missing, run `gradle wrapper --gradle-version 8.9` in this folder (needs a local Gradle install).
   - The Gradle sync fails with a message about the Google services file if step 2 was skipped.
4. Build APK (Build menu, Build APK, or run the `app` configuration on a device or emulator with Google Play services).

Unit tests (after the first build succeeds):

```
./gradlew testDebugUnitTest
```

## Deploying the Firebase rules, indexes, storage and functions

With the Firebase CLI installed and logged in (`firebase login`), from the `app-android` folder:

1. Select the project:

   ```
   firebase use <your-project-id>
   ```

2. Deploy rules, indexes and storage rules:

   ```
   firebase deploy --only firestore:rules,firestore:indexes,storage
   ```

3. Wait until the composite indexes show as ready in the Firestore console. Queries that need them fail until then.

4. Set the AI key as a secret (once per project; needs the Blaze plan). The command asks for the key on the screen; paste it there. It is stored by Firebase, not in this folder:

   ```
   firebase functions:secrets:set AI_API_KEY
   ```

   Optional settings, not secret. Set them as environment variables for the functions (for example in a `functions/.env` file for non-secret values only; never put the key in that file). Defaults are in brackets:
   - `AI_BASE_URL` (`https://api.openai.com/v1`): the provider's API address.
   - `AI_CHAT_MODEL` (`gpt-4o-mini`): model for answers.
   - `AI_IMAGE_MODEL` (`gpt-image-1`): model for photo edits.

5. Install the function dependencies and deploy the functions (needs the Blaze plan). Do this after step 4, so the secret exists:

   ```
   cd functions
   npm install
   cd ..
   firebase deploy --only functions
   ```

   Notifications and the story cleanup run only after this step. The function code is in `functions/index.js` and `functions/assistant/`, and was checked by reading and a syntax check only.
   - If the key is not set, the assistant functions answer "AI is not configured" and nothing else changes.
   - The assistant functions use the default region (us-central1). The app uses the same region.

`firestore.indexes.json` defines these composite indexes: chats (participants contains, last message time descending), friends (members contains, created time descending), friend requests by recipient and by sender (created time descending), stories by owner (expiry ascending), stories by removed flag (expiry ascending), stories by visibility (expiry ascending), group memberships (user, joined time descending), reports (status, created time descending), channel subscriptions by member (joined time descending), and scheduled messages (collection group `scheduled`, by sender and send time ascending) for the phase 1 scheduled messages. Username search and blocked-user lookups need no composite index. If Firestore asks for another index, follow the link it prints in the console.

The friendship rule changed (the accepting user is recorded in the friendship document). The rules also changed for last seen, channels and channel posts, and location and contact messages. Step 2 deploys them.

ChatNova 2.0 phase 1 changed the message rules (edit, delete for everyone, reactions, reply and forward fields, typing), and added the rules for `chats/{chatId}/scheduled` (scheduled messages) and `chat_settings` (wallpapers). Step 2 deploys them, and the index step above needs to finish before scheduled messages can be queried. Scheduled messages also need:

- The Blaze plan (already needed for functions), and step 5 deployed. The scheduled function `deliverScheduledMessages` runs every minute. Until it is deployed, scheduled messages are not delivered.
- The `chatHelp` function (translation and smart reply) is deployed with the other assistant functions in step 5. It needs the `AI_API_KEY` secret from step 4. The caption and writing help modes use `askAssistant` and need the same key.

New rules for the assistant: `assistant_chats/{uid}/messages` in `firestore.rules` (owner reads, the app adds only its own question, no edits or deletes) and `assistant_media/{uid}/{jobId}/{fileName}` in `storage.rules` (owner reads, owner uploads one JPEG `source.jpg` up to 10 MB, no edit or delete). `assistant_usage` (daily counts) has no rule for anyone, so only the server can use it. Step 2 deploys these rules.

## Project layout (short)

- `app/src/main/java/com/chatnova/app/data/` Firebase access (auth, users, usernames, photos, chats and messages, media, friends and rules, groups and rules, stories and rules, admin)
- `app/src/main/java/com/chatnova/app/ui/chat/` phase 1 files: `ChatViewModel.kt` (chat state and actions), `ChatRules.kt` (pure rules: edit window, scheduling, reactions, smart reply parsing, export, wallpapers), `DictationController.kt` (voice-to-text on the phone)
- `.github/workflows/android-build.yml` online APK build; `BUILD-APK-GUIDE.md` plain-language steps for it
- `app/src/main/java/com/chatnova/app/ui/` screens: `auth`, `root` (sign-in gate), `profile`, `search`, `main` (tabs, navigation), `chat` (chat screen, chats list, media, location and contact bubbles), `contacts`, `channels`, `friends`, `groups`, `stories`, `admin`, `settings`, `setup`
- `app/src/main/java/com/chatnova/app/messaging/` push messaging service and notification channel
- `app/src/main/java/com/chatnova/app/util/` validation, phone lookup hashing, search history, image resize, media limits and local file helpers, time formatting, device location, presence ("online" and last seen text)
- `app/src/main/java/com/chatnova/app/data/` also has `ChannelRepository.kt` (channels, subscriptions, posts, reactions) and `LastSeen.kt` (throttled last-seen writer)
- `app/src/main/java/com/chatnova/app/data/AssistantRepository.kt` AI assistant data (chat history, questions, photo upload and edit requests)
- `app/src/main/java/com/chatnova/app/ui/assistant/` AI assistant screen and its view model
- `app/src/test/java/com/chatnova/app/` unit tests
- `functions/` Cloud Functions for notifications, story cleanup and the assistant (`index.js`, `package.json`)
- `functions/assistant/` assistant callables (`index.js`), the only AI provider adapter (`provider.js`), and the basic safety checks (`safety.js`)
- `firestore.rules`, `firestore.indexes.json`, `storage.rules`, `firebase.json` Firebase security and config

## Known gaps and notes

- Brief lists tabs as "Chats, Updates, Communities, Profile" in one section and "Home, Chats, Updates, Friends, Profile" in another. This build uses the second list. Communities is not included yet.
- Story visibility "everyone" notifies the owner's friends only.
- Story copies follow the friend list at posting time. Reads hide expired stories, but a copy for someone who is no longer a friend may remain until expiry unless the cleanup removes it.
- Group invites are direct adds; there is no invite request step.
- Admin takedown removes friends' copies only once the functions are deployed.
- Launcher icon: adaptive icons only (Android 8 and newer). Android 7.x (API 24 and 25) will show a default icon.
- The Gradle wrapper jar is not in the folder; Android Studio or `gradle wrapper` creates it.
- Library versions are pinned to versions that exist in Google and Maven repositories, but they have not been built yet. Newer releases exist; a version upgrade pass is needed before release (Firebase BOM, Compose BOM, Android Gradle Plugin, Kotlin, google-services plugin).
- The Google services plugin is applied unconditionally, so `app/google-services.json` must exist before the first Gradle sync.
- Location uses Google Play services (added as a dependency). Location permission is asked only when the member taps Location in the attach menu.
- AI assistant: nothing works until the owner sets the `AI_API_KEY` secret. The provider has not been called, so answer quality and photo-edit results are unknown. Daily limits are per UTC day. The refusal check is a basic word list, not a full safety filter. Photo edits depend on the provider's image model and may not keep the photo exactly as it was. The member must tick the consent box for each edit, and the server rejects a request without it.
- Last seen is written only on open and on background, so a person who stays in the app shows the time they opened it. Writes are skipped inside the 2-minute window.
