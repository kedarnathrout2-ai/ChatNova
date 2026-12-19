# ChatNova: build the APK online (no computer setup needed)

This guide builds the app on GitHub's computers, so you do not need Android Studio. You need a free GitHub account and your Firebase config file.

## What you get

- **APK**: a file you can install on an Android phone to try the app.
- **AAB**: the file for the Google Play Store. It is **not signed** by this build. Google Play needs it signed with your own upload key before you can publish it (see the last section).

## Steps

### 1. Make a free GitHub account

Go to github.com and sign up. The free plan is enough.

### 2. Create a private repository

1. Click the **+** at the top right, then **New repository**.
2. Name it, for example `chatnova`.
3. Choose **Private**. Keep it private, because it holds your project.
4. Do not add a README or other files. Click **Create repository**.

### 3. Upload the project

1. On the new repository page, click **uploading an existing file**.
2. Open the `app-android` folder on your computer and drag **everything inside it** into the upload box. Include the hidden `.github` folder. If the upload box does not show it, zip the folder first and check the zip has `.github` inside.
3. Scroll down and click **Commit changes**.

Do not upload the Firebase file itself in this step. It goes into the secret in step 4, not into the repository.

### 4. Add your Firebase file as a secret

The build needs your Firebase config file, `google-services.json`. It is kept as a secret so it is not visible to others.

1. Open your Firebase console, go to your project, and download `google-services.json` for the Android app `com.chatnova.app`.
2. Turn the file into one line of text (base64). Use a site or tool you trust that works offline if you can. On Windows PowerShell you can run:
   `[Convert]::ToBase64String([IO.File]::ReadAllBytes("google-services.json"))`
   On a Mac or Linux terminal:
   `base64 -w 0 google-services.json`
3. In your GitHub repository, go to **Settings**, then **Secrets and variables**, then **Actions**.
4. Click **New repository secret**. Name it exactly `GOOGLE_SERVICES_JSON`. Paste the one line of text from step 2. Click **Add secret**.

Never paste the file or the secret into a chat, a message or a public place.

### 5. Run the build

1. Click the **Actions** tab in your repository.
2. Click **Android build** on the left.
3. Click **Run workflow**, then the green **Run workflow** button.
4. Wait about 10 to 20 minutes. A green tick means the build worked. A red cross means it failed. Click the run to see which step failed and send that message to whoever is helping you.

### 6. Download the APK

1. Open the repository's **Releases** page (on the right side of the repository front page, or the link under Code, then Releases). A new release called **ChatNova build #number** appears after each successful build.
2. Under **Assets**, download **ChatNova-debug-build-number.apk** for the phone app. Download **ChatNova-release-unsigned-build-number.aab** for the Play Store file.
3. The same files are also under **Artifacts** at the bottom of the finished run, as zip files.

### 7. Install the APK on your phone

1. Copy the `.apk` to your phone (by cable, cloud drive or email to yourself).
2. Open it on the phone. Android will ask you to allow installs from this source (often called "unknown sources" or "install unknown apps"). Allow it for the app you opened the file with.
3. Tap **Install**, then open ChatNova.

The app needs internet. Phone sign-in needs a real SIM card for the SMS code, or a test number set up in your Firebase console.

## About the Play Store file (AAB)

The AAB from this build is unsigned. To publish on Google Play you need to:

1. Create a Google Play Console account (a one-time fee applies).
2. Create an upload key, store it safely, and keep its password safe. Losing it makes updates very hard.
3. Sign the AAB with that key (Android Studio can do this from the Build menu, or the key can be added to the build later).
4. Upload the signed AAB in the Play Console.

Do not put the upload key or its password in the repository or in a chat.

## If something goes wrong

- **"GOOGLE_SERVICES_JSON secret is not set"**: step 4 was skipped or the name is different. The name must be exactly `GOOGLE_SERVICES_JSON`.
- **"does not decode to a valid JSON file"**: the text was cut or changed when copied. Make the base64 again and paste the whole line.
- **Build fails in another step**: the project has not been compiled yet, so small code errors are possible on the first run. Send the red step's message to the person who helps you with the code.
