# Kitchen Translator

An Android app for a Google Pixel that translates **Spanish ⇄ English conversation in real time, fully offline**, and **keeps listening for as long as someone is talking** (no 10-second cutoff).

## Install it on your Pixel (no computer needed)

1. On the Pixel, open this link in Chrome:
   **https://github.com/AL2538/kitchen-translator/releases/tag/latest-build**
2. Tap **KitchenTranslator.apk** to download it (about 45 MB).
3. When the download finishes, tap **Open**. If Android says installing from Chrome isn't allowed, tap **Settings**, turn on **Allow from this source**, then go back.
4. Tap **Install**. If Play Protect warns that it doesn't recognize the app, tap **More details → Install anyway** (it's warning because the app didn't come from the Play Store).
5. Open **Kitchen Translator**.

> **Updating later:** install the new APK the same way. If Android says the app "conflicts with an existing package", uninstall the old Kitchen Translator first, then install the new one, and repeat the Setup tab.

## One-time setup (do this on Wi-Fi)

The app opens on the **Setup** tab the first time. Go down the list:

1. **Microphone** → *Allow*.
2. **Translation pack** → *Download* (~30 MB, Spanish ⇄ English).
3. **Speech engine** → leave it on **Pixel built-in** (fastest and most accurate).
4. **Offline speech packs** → make sure Spanish and English both say *Installed ✓*. If not, tap *Download*, wait a minute and tap *Refresh*.
   If they still won't install: phone **Settings → System → Languages → Speech → On-device recognition** and add **Spanish (US)** and **English (US)**.
5. **Offline voices** → both should show ✓. If one says *missing*, tap *Voice settings* → gear next to *Speech Services by Google* → *Install voice data* → install **Spanish (United States)** and **English (United States)**.
6. **Test it:** turn on **Airplane mode** and try a conversation. If it works in Airplane mode, it will work in the kitchen.

## Using it

- **Talk tab:** tap **🇲🇽 Español** when the other person is about to speak, or **🇺🇸 English** when you are. The button turns red while it listens.
  - It keeps listening with **no time limit**. Each sentence is translated as soon as the speaker pauses, and you can watch the words and a live translation appear while they're still talking.
  - With 🔊 on, the phone reads each translation out loud. It stops listening while it talks, so it doesn't translate itself.
  - Tap any bubble to hear it again. Tap the red button to stop.
  - You can also type a sentence and tap **EN→ES** or **ES→EN**.
- **Phrases tab:** ready-made kitchen, food safety, special diets, residents, safety and scheduling phrases. Tap one and the phone says it in Spanish. There's a search box too.
- **Setup tab:** text size, switching speech engines, and re-checking the downloads.

If the Pixel engine ever misbehaves, switch to **Vosk (backup)** in Setup and download its two models (~40 MB each). It's less accurate but completely independent.

## How it works (technical)

| Part | What it uses | Offline? |
|---|---|---|
| Speech recognition | Android's on-device recognizer (`SpeechRecognizer.createOnDeviceSpeechRecognizer`), which on a Pixel 8 Pro is Google's on-device model running on the Tensor G3. Uses a *segmented session* (Android 13+) for long-form listening, and restarts automatically if the system ever ends a session, so there is never a cutoff. Backup: [Vosk](https://alphacephei.com/vosk/) small models. | Yes, after packs are installed |
| Translation | [Google ML Kit on-device translation](https://developers.google.com/ml-kit/language/translation) | Yes, after the ~30 MB pack |
| Speaking aloud | Android Text-to-Speech, preferring voices that don't need a network connection | Yes, with offline voices installed |

Every push to GitHub builds a new APK with GitHub Actions (`.github/workflows/build.yml`) and publishes it on the `latest-build` release.

### Building it yourself (optional)

Open the folder in Android Studio and press **Run** with the Pixel plugged in over USB (with *USB debugging* turned on in Developer options). Or run `./gradlew assembleRelease`.

### Signing key (optional)

Right now each GitHub build is signed with a throwaway key, which is why updates may need an uninstall first. To make updates install over the top, add two repository secrets under **Settings → Secrets and variables → Actions**: `KEYSTORE_B64` (a base64-encoded `.jks` file with key alias `kt`) and `KEYSTORE_PASSWORD`. The build picks them up automatically.

## Phrase sources

The phrase lists in `app/src/main/java/app/kitchentranslator/Phrases.kt` were compiled and adapted for a care-home kitchen from common restaurant and senior-care Spanish guides, including [WebstaurantStore – Restaurant Spanish](https://www.webstaurantstore.com/article/728/restaurant-spanish.html) and [Common Ground International – Essential Geriatric Spanish](https://commongroundinternational.com/medical-spanish/essential-geriatric-spanish-phrases-every-senior-care-professional-needs/). They use the respectful *usted* form.
