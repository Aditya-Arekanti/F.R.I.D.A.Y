# FRIDAY Android Companion

The Android companion provides a direct local voice session, screen casting,
and optional screen control.

## Direct voice session

The voice session does not use Android Telecom, the stock Phone app, a fake
telephone number, a SIM, or an external VoIP provider.

### Start a conversation

1. Start the FRIDAY process in Termux.
2. Confirm that Termux reports the audio bridge listening on
   `127.0.0.1:21344`.
3. Open FRIDAY Android Companion.
4. Tap **START FRIDAY VOICE SESSION**.
5. Grant microphone permission when Android asks.
6. Wait for the screen to show `CONNECTED`.
7. Speak normally. FRIDAY processes your speech through Termux and replies
   through the Android speaker.
8. Tap **END FRIDAY VOICE SESSION** when finished.

The Android companion connects to Termux over loopback TCP:

- `127.0.0.1:21344` — two-way audio.
- `127.0.0.1:21345` — local control and per-install audio token.
- `127.0.0.1:21347` — optional screen-control bridge.

The Termux process must remain running. If it is stopped, the Android app
cannot transcribe speech or generate replies.

The audio stream uses mono 16 kHz PCM16. Android captures microphone audio,
Termux transcribes it with the configured Needle model, FRIDAY handles the
recognized prompt, and the configured voice backend returns synthesized audio.

The audio token is retrieved through the local control bridge and must match
the token stored by the Android companion. Missing or mismatched tokens are
rejected.

## Screen control

Screen control is separate from voice-session microphone access.

Tap **ENABLE SCREEN CONTROL** only when you want FRIDAY to inspect or perform
bounded actions in the foreground Android app. Android Accessibility access
can inspect screen content and interact with app interfaces.

## Live screen cast

Tap **START LIVE CAST** and approve Android's screen-sharing prompt.
Android displays its screen-sharing indicator while casting. Tap
**STOP LIVE CAST** to end the session.

## Permissions

- Microphone: required only for voice conversations.
- Screen capture: requested only when starting a live cast.
- Accessibility: optional; required only for screen-control features.
- Phone and contacts permissions are not required to start a direct voice
  conversation.

Optional scheduled FRIDAY alerts may use Android's Telecom notification
mechanism, but that is separate from the direct voice-session experience.


## Build and verification

The companion debug APK is built by the GitHub Actions workflow `Build FRIDAY Android Device Companion` using JDK 17, Android SDK 35, and Gradle 8.9. A successful workflow uploads `app-debug.apk` as the `friday-device-companion-debug-apk` artifact. The APK must still be installed and exercised on a physical Android device to verify microphone routing, accessibility control, and screen casting.
