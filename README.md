<p align="center"><img src="icon.png" width="160" alt="Scramblock icon"></p>

# Scramblock

An Android app blocker that is hard to break in the middle of a session.

Version 1.0 · Android 8 and newer · free · no ads · no internet permission

**Download:** open [Scramblock.apk](Scramblock.apk) and tap the download icon (or **View raw** on a phone).

The source code is on this page too, so you can read it and check what the app does. See [Source code](#source-code).

## What it does

- **Focus sessions:** pick the apps and websites to block, or lock the whole phone except the apps you allow, then set a time.
- **Schedules:** sessions that start by themselves on the days and times you choose.
- **Forbidden lists:** apps (Blocks > **Ban apps**), websites (**Block sites**) and Settings pages (**Block settings**) that stay closed all the time, even if you reinstall the app. Removing one takes the password puzzle below twice, and for an app you also type 6 nonsense words exactly. There's also 1 emergency removal per 30 days for each list.
- **Insights:** line charts of your screen time, focused minutes and urges blocked for the last 7 days, and your most used apps. An app's time stays even after you uninstall it.

**Only what you name is blocked:**

- A Play Store link or app id blocks that one app. A typed name blocks only an app with exactly that name, so banning Facebook leaves Messenger and Facebook Lite alone.
- A website covers itself and its www, m and mobile versions, but no other subdomains. A typed word blocks only the site of that name, like facebook for facebook.com.
- Blocking an app doesn't block its website. Add the site too if you want that.

To end a session early you go through:

1. A warning that asks if you really want to break your commitment.
2. 45 seconds of guided breathing.
3. A puzzle: put the shuffled letters of your own password into a hidden order.
4. Ten moving boxes, where only one accepts your password. It stays the same box until you find it, so trying them one by one always works.

For real emergencies there is a shorter unlock with your password only, twice in 7 days.

## Install

1. Download **Scramblock.apk** and open it.
2. If Android asks, allow installs from your browser or file app, then tap **Install**.
3. If Google Play Protect warns you or blocks the install, read the next section.
4. Open Scramblock, set a password and follow the setup.
5. **Android 13 and newer:** if Android refuses to turn on Accessibility for Scramblock, go to Settings > Apps > Scramblock, open the menu in the top corner and tap **Allow restricted settings**. Then turn Accessibility on.
6. **Xiaomi, OPPO, vivo, realme, Huawei and similar:** also turn on **Autostart** for Scramblock, or the phone may stop it in the background.

## Why Google Play Protect may block it

Play Protect is Android's built-in scanner for harmful apps. It can automatically block an app that has both of these:

- It was downloaded from a browser, a chat or a file manager instead of the Play Store.
- It asks for a sensitive permission such as Accessibility, which scam apps often abuse.

Scramblock has both. It isn't on the Play Store, and it can't close blocked apps and websites without Accessibility. Google explains the rule in its [guidance for developers](https://developers.google.com/android/play-protect/warning-dev-guidance).

**If you only see a warning,** tap **More details**, then **Install anyway**. You don't need to turn anything off.

**If the install is blocked completely,** the way past it is to turn scanning off for the few minutes the install takes:

1. Open the **Play Store**, tap your profile picture, then **Play Protect**, then the **Settings** icon.
2. Turn off **Scan apps with Play Protect**.
3. Install Scramblock.
4. Go back and **turn scanning on again straight away**.

Google recommends keeping Play Protect on, because it protects you from harmful apps. Turn it off only if you trust this app and downloaded it from this page, and don't install anything else while it's off. If you're not comfortable with that, don't install Scramblock.

To check that your file is the original, its SHA-256 is:

```
d291204edc94e4b544c860b8ee0985054536479629ba8a7fe9f4b5b9d87ff59d
```

## Why it needs each permission

| Permission | Why Scramblock needs it | Required? |
|---|---|---|
| **Accessibility** | Sees which app, website or Settings page is on screen, so it can close the ones you blocked. This permission can read what is on the screen, so only give it to apps you trust. Scramblock doesn't store or send what it sees. | Yes |
| **Device admin** | While it's on, Android won't uninstall Scramblock. You can switch it off from **You tab > Prepare to uninstall** once no session or forbidden item is active. It doesn't ask for any other admin power, such as wiping the phone or changing the screen lock. | Yes |
| **Unrestricted battery** | Stops Android from putting Scramblock to sleep during a session. | Recommended |
| **Notifications** | Shows the time left, and warns you if protection is switched off. | Recommended |
| **Usage access** | Reads Android's own usage records for Insights. Scramblock keeps a daily total per app on the phone, read when Insights opens, once a day without waking the phone, and when an uninstall prompt appears. | Optional |
| **Display over other apps** | Scramblock doesn't ask for it. If you allow it yourself in Settings, together with Usage access, a backup guard can cover blocked apps while Accessibility is off. | Optional |

Android also gives it a few permissions without asking: seeing the list of installed apps (so you can pick what to block), starting after a restart (so a session continues), running in the background, closing blocked apps, asking to uninstall a forbidden app, and vibration.

## Your data

Scramblock doesn't have Android's internet permission, so it can't send your data anywhere. Your password, lists and history stay on your phone, including your screen time per app and day if you allow Usage access. **Insights > Clear usage data** deletes that screen time after you type your password; your streak and focus stats stay. There is no account.

## Typing steps

The hard uninstall and removing a forbidden app ask you to type nonsense text exactly. Every character is on a normal phone keyboard. Suggestions, autocorrect and automatic capitals are switched off, pasting is blocked, and a curly apostrophe counts the same as a straight one.

## Before your first session

- Start with a short session, so you learn how it works before you rely on it.
- Keep your password short and simple, and don't use one you use anywhere else. Ending a session or removing a forbidden item means working out the hidden order of your password's scrambled characters, and a longer or more varied password has many more possible orders, which makes that puzzle much harder.
- Remember your password. **You tab > Change password** works outside a session and takes 45 seconds of breathing, then your current password in the one real box of the ten moving boxes. **You tab > Forgot password** works any time, even during a session: a quick reset once every 30 days, or a long reset with a 30-minute wait. A new password never ends a running session.
- To uninstall, end your session and clear your forbidden lists, then tap **You tab > Prepare to uninstall**, which switches device admin off. After that, uninstall it like any other app.
- **Hard uninstall** (You tab) works any time, even during a session and without your password: a 10-minute wait, 1 minute of guided breathing, then two paragraphs of nonsense words typed exactly, 15 words and then 30, with capitals, apostrophes, ! and ? mixed in. One wrong character or space starts that paragraph over, and the app says what went wrong. Finished steps are kept if you leave and come back, until you tap **Cancel the uninstall**. It ends your session (counted as broken), clears your forbidden lists, switches device admin off and opens Android's uninstall prompt. If you back out of that prompt, Scramblock stays installed with nothing locked.

## Known limits

- Tested on one Motorola phone so far. On some phones (vivo and iQOO, for example) the system may switch Accessibility off by itself, and then blocking stops working properly.
- Safe mode can't be blocked, and Scramblock doesn't run in it. A factory reset from the recovery menu can't be blocked either.
- **You tab > Rules > Block developer options** and **Block reset pages** are off by default. While they're off, USB debugging (ADB) and a factory reset from Settings can get past a session.
- It doesn't update by itself. New versions will be posted on this page, and they install over the old one.

## Source code

The code that Scramblock 1.0 (`Scramblock.apk` above) was built from is in this repository, so anyone can read it and check that the app is safe to use. It is **not** open source: all rights are reserved, and no license is given to copy, change, reuse or publish it.

Good places to start checking:

- [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml): every permission the app asks for. There is no internet permission.
- [`app/src/main/res/xml/accessibility_service_config.xml`](app/src/main/res/xml/accessibility_service_config.xml) and [`guard/GuardAccessibilityService.kt`](app/src/main/java/com/scramblock/app/guard/GuardAccessibilityService.kt): what the Accessibility service listens to. [`guard/Policy.kt`](app/src/main/java/com/scramblock/app/guard/Policy.kt) decides what gets closed.
- [`res/xml/device_admin.xml`](app/src/main/res/xml/device_admin.xml) and [`admin/`](app/src/main/java/com/scramblock/app/admin): the device admin powers it uses.
- [`data/Vault.kt`](app/src/main/java/com/scramblock/app/data/Vault.kt): how your password is kept. A salted hash checks what you type, and a copy encrypted with a key held in Android's Keystore lets the unlock puzzle scramble your real characters.
- [`data/UsageInsights.kt`](app/src/main/java/com/scramblock/app/data/UsageInsights.kt) and [`data/UsageHistory.kt`](app/src/main/java/com/scramblock/app/data/UsageHistory.kt): what screen time it reads and stores on the phone.

Reading the code doesn't by itself prove that `Scramblock.apk` was built from it. The APK is signed with a private key, so a build of your own won't have the same SHA-256. When this code was built again from scratch on GitHub's build servers, every file inside the APK apart from the signature matched the published `Scramblock.apk`.

To build it yourself: install Android Studio or JDK 17 with the Android SDK, then run `./gradlew assembleRelease` (Windows: `gradlew.bat assembleRelease`).

Found a problem? Open an **Issue** on this page with your phone model and Android version.
