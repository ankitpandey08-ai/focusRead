# FocusRead 1.0.3

FocusRead is an Android reading aid. It draws a small lens above the active app and moves the words of a selected passage through a fixed center point. The previous word is grey and the next word mint. Both use half the center size. For example, a 40 sp center uses 20 sp side words. Very long groups scale down together to fit.

## Install and use

The signed test APK targets Android API 36 and has a minimum API of 26 (Android 8.0). Install it only on a device where you trust the package and are permitted to install it. Android and device policies can restrict sideloaded apps and their accessibility settings.

1. Open FocusRead and try the preview. Choose a comfortable speed and text size.
2. Tap **Set up accessibility**. Read the disclosure. If you accept, open **Accessibility** and turn on **FocusRead**. On Samsung this service may appear under **Installed apps** or **Installed services**. Return to FocusRead.
3. Tap **Start reader**. Open your browser, reading app or chat. A small **Select** button floats near the bottom right. No passage is being read yet.
4. Tap **Select**, then drag a rectangle over the text area. Drag a corner to resize. Keep the question entry box and toolbars outside. Choose **Full area** for the entire usable viewport. **New only** treats the initial visible text as a baseline. Use it before a reply starts if you want to skip the existing conversation. Otherwise leave it off.
5. Tap **Use area**. New text advances automatically, one word at a time. A pending next word is shown as an ellipsis. The lens waits when it catches up. A new reply can start without tapping Play again.
6. Tap the moving words to pause and reveal controls. Step backward or forward, resume, replay a finished passage, adjust speed and size, or use the corner-frame button to select again. Tap **X** or long-press the words to stop. You can also stop from FocusRead or turn off its service in Accessibility.

**Chat reading.** The reader works from visible text and geometry without app-specific accounts or APIs. The option **Skip right-aligned chat bubbles** treats a right-aligned message as a question and starts over when that message changes. Turn it off for articles or unusual layouts if text is skipped. The app cannot always distinguish a prompt from a reply. In an app that exposes a question and answer as one block, keep the question outside the area.

**Switching apps.** For privacy, switching to a different app normally returns the reader to the Select button. Enable **Keep the area when switching apps** before starting if you want automatic reading in the same region across apps. This may also read other text that appears there. Rotation requires a new selection. Locking the phone stops the session.

**Image text.** On Android 14 and newer, the optional **Image text** checkbox uses an on-device English OCR engine on the selected part of the active app window. Use it for text in images or when the app only exposes a coarse text block. Recognition can lag, misread characters or repeat words as the image changes. Regular text mode is faster and can read other languages that separate words with spaces.

## Privacy and limitations

Accessibility is powerful and may expose sensitive content. The app does not request internet access or send text to a server. It does not inject gestures, press buttons, collect clipboard contents or save reading history. It keeps a bounded in-memory reading buffer during a session. Only preferences and the bundled English OCR model persist. The service reads content only after the reader has been started and an area confirmed. Android can supply whole nodes or a whole app-window image before the app limits processing to the selected area. The reader skips identified password and input fields. Some display labels use an editable text buffer to append words. The reader accepts those labels only when they have no input type, focus, click action or hint. Do not use this on private screens.

Only visible content is available. No automatic scrolling is performed. Large scroll jumps, virtualized layouts, aggressive reflow, fast changes, missing character geometry or an app replacing its entire text can cause missed or repeated words. If character coordinates are unavailable, a partial selection may include a whole text block. Some secure, restricted or custom-rendered windows cannot be read. The reader cannot guarantee compatibility with every app.

## Android Studio

Open the folder containing settings.gradle. Use JDK 17 or 21 and SDK Platform 36. Allow Gradle to download its build tooling on first sync, then select the app module and Run. On macOS or Linux, run `./gradlew :app:assembleDebug`. The output is in app/build/outputs/apk/debug. A local build uses your own debug key. To install it alongside the provided test APK, change the application ID. Otherwise uninstall the supplied build first, which removes settings. The signing key is excluded from this project. For a public release use your own release key and review accessibility disclosures and store requirements.

The native code is Java. WordStream handles token matching and scroll overlap. ReaderService coordinates sessions, overlays and the reading clock. ScreenText extracts Android accessibility nodes. ImageText handles the optional screenshot path. Selector, Home and Design implement the controls. The OCR library and English model are included. See app/src/main/assets/NOTICES.txt for third-party licenses.

## Verification

Run `bash checks/run.sh` from this directory with a JDK. The standalone tests cover three-word order, streaming updates, partial words, advancing after a pause between updates, blank areas, repeat snapshots, scroll overlap, replacement replies, baseline-only mode and the bounded buffer.

The optional **Reading sample** module is a separate Android app that displays scripted responses and sends no data. Its code is excluded from FocusRead. To test with a connected development device, install both modules with `./gradlew :app:installDebug :checks:window:installDebug`. In Android Studio, the sample module is called `window`.

1. Start FocusRead, open Reading sample and tap **Select**. Choose **Full area**, keep **New only** and **Image text** off, then tap **Use area**.
2. The first passage starts with “Sunlight bends” and ends with “a rainbow.” Wait for it to finish.
3. Tap **Send next question** once. After a short delay the sample displays the answer in three parts, starting with “Air scatters” and ending with “red light.” Check that playback follows the new words without repeating the opening.
4. Tap **Send next question** again. The answer should start with “Sunlight travels” and end with “the horizon.” The right-aligned question and “Thinking…” should stay out of the lens.
5. Repeat with a box drawn around the reply. Test **New only** to check that the existing paragraph is skipped.

For the full-area test, `adb shell dumpsys activity service dev.focusread.app/.ReaderService` shows numeric counters, without the actual text. The expected total step counts after the three passages are 11, 19 and 27. Pause, replay, reselecting the area or changing apps can affect these counters.
