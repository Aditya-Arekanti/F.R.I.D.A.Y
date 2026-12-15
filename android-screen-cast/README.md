# FRIDAY Android companion

This Android 10+ companion provides live screen casting/control and a local
Telecom calling provider. Calls use Android Telecom's normal Phone app UI;
the companion is used for one-time setup and background audio services.

When the Accessibility Service is enabled, FRIDAY can inspect the foreground app and perform bounded UI actions. A command such as `search for Python OOP project ideas in my current Chrome tab` uses Chrome's existing address bar and submits the query in that tab; Chrome must already be foreground. Automatic address-bar submission requires Android 11 (API 30) or newer. The control socket is reserved on loopback port 21347, separate from Piper TTS on 21341.

## Local FRIDAY calling

The calling path is entirely on this Android device. It does not use a SIM
for the FRIDAY conversation, a carrier number, a public VoIP service, or a
remote call provider. FRIDAY registers only a local Telecom call provider
using CAPABILITY_CALL_PROVIDER. It is NOT a SIM call manager and never
intercepts or proxies ordinary carrier SIM calls.

### One-time setup

1. Install and open this companion app.
2. Tap **Enable FRIDAY Phone calls** and grant microphone permission.
3. Tap **Open calling-account settings** and enable **J.A.R.V.I.S.**
4. Keep your normal SIM selected as the default outgoing account.
   Never select J.A.R.V.I.S./FRIDAY as the SIM call manager.
   Enable only the local FRIDAY call account if Android lists it.
5. Tap **Create FRIDAY Phone contact** and allow contacts access. This creates
   or updates a contact named **FRIDAY**, with reserved virtual number
   **+1 202-555-0147**.
6. Keep the FRIDAY Termux process running. The companion's foreground bridge
   service must remain enabled for incoming call alerts.

Microphone permission is needed for local call audio. Contacts
permissions are needed only to create or update the FRIDAY contact.
Accessibility permission is separate and is not required for calling.

### Calling FRIDAY from the Phone app

- Open the normal Phone app, search for **FRIDAY**, and tap Call.
- Use the local FRIDAY call account only for the FRIDAY contact/conversation.
- The local provider validates the destination and refuses numbers other
  than the reserved FRIDAY number.
- Ordinary carrier calls must continue to use the phone's normal SIM account.
- FRIDAY does not intercept, route, or proxy incoming or outgoing SIM calls.
- The companion's **Open Phone app with FRIDAY number** shortcut opens the
  stock dialer with the local number prefilled; it does not place the call.

The companion deliberately does not register the
CAPABILITY_CONNECTION_MANAGER capability. Its PhoneAccount is a local call
provider only; it is not part of the carrier SIM call path.

### FRIDAY calling you

Any FRIDAY subsystem can request an incoming call through the shared
jarvis.call_owner(...) API. Incoming calls are delivered to Telecom with
TelecomManager.addNewIncomingCall, so the existing Phone app handles ringing,
answer/reject, and the in-call screen. Scheduled wake-up calls use Android
AlarmManager.

### Two-way audio pipeline

- Android captures mono 16 kHz PCM16 from AudioRecord using
  VOICE_COMMUNICATION and enables acoustic echo cancellation when available.
- The Android audio service connects to Termux over loopback TCP port 21344.
- The Termux bridge segments speech, transcribes it using the same Needle
  binary/model used by voice.listener, and passes recognized text to
  jarvis.handle_prompt(..., source="voice_call").
- FRIDAY synthesizes the response to WAV using its configured local voice
  backend and streams PCM16 back to Android AudioTrack.
- Telecom owns call state and audio routing; the companion does not replace
  the default Phone app.

The owner-call control bridge remains on 127.0.0.1:21345; the audio stream is on
127.0.0.1:21344. Android screen Accessibility control uses 127.0.0.1:21347
(separate from Piper TTS on 21341). The audio handshake uses a per-install token stored in
Android private preferences and retrieved over the loopback control bridge.

To prevent acoustic feedback on devices whose hardware echo canceller is
insufficient, the microphone continues draining during FRIDAY playback but
sends silence until playback ends. This is intentionally half-duplex: speak
after FRIDAY finishes its current turn.

### Termux API

The existing local HTTP bridge exposes:

- GET /owner/status
- POST /owner/call with reason, message, priority, source, event_id
- POST /owner/wakeup with at_epoch, message, event_id
- POST /owner/wakeup/cancel with event_id

Python callers can use jarvis.call_owner(...) from any subsystem. The
overnight research completion callback is already connected as an example.

### Operational limits

- The Termux FRIDAY process must be running to transcribe speech and generate
  spoken replies. If it is stopped, Telecom can still show the calling account,
  but no assistant audio endpoint is available.
- The Android companion must have microphone permission and its calling bridge
  foreground service must be running.
- Android may clear scheduled alarms on reboot; wake-up alarms must be
  re-scheduled after reboot.
- OEM battery management can stop background services; exempt the companion
  and Termux from battery optimization if the device interrupts them.
- This is a local device call provider, not a cellular phone number.
