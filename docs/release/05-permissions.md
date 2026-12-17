# Permission declaration list

| Permission | Type | When requested | User-facing reason | Play Console declaration |
|---|---|---|---|---|
| INTERNET, ACCESS_NETWORK_STATE | Normal | Install | Connect to VoiceConnect | None |
| RECORD_AUDIO | Runtime (dangerous) | First call only, from the call screen | "VoiceConnect uses the microphone only while you are on a call, and never records it." Denial shows how to enable it later | Data safety: Audio, ephemeral |
| MODIFY_AUDIO_SETTINGS | Normal | Install | Switch speaker and earpiece | None |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_MICROPHONE | Normal | Install | Keep an active call running with the screen off; ongoing notification shows who you're talking to | Foreground service declaration with video |
| POST_NOTIFICATIONS | Runtime (Android 13+) | Listeners: on their home screen. Callers: with the first call | Ring for incoming calls, show the ongoing call and account updates | None |
| USE_FULL_SCREEN_INTENT | Special (Android 14+: calling apps) | Install; if not granted, listener home links to the system setting | Incoming calls show over the lock screen like a phone call | Full-screen intent declaration: calling app |
| com.android.vending.BILLING | Normal | Install | Buy chip packs through Google Play | None |

## Not requested
- CAMERA: the selfie uses the system camera app via `ActivityResultContracts.TakePicture` and a FileProvider URI.
- READ_MEDIA_IMAGES / storage: profile and ID images come from the Android Photo Picker.
- READ_CONTACTS, ACCESS_FINE/COARSE_LOCATION, READ_SMS, RECEIVE_SMS, READ_PHONE_STATE, READ_CALL_LOG: not used. OTP is typed or filled from the keyboard's SMS suggestion.
- AD_ID: explicitly removed in the manifest.
- QUERY_ALL_PACKAGES, SYSTEM_ALERT_WINDOW, REQUEST_INSTALL_PACKAGES: not used.

Firebase Cloud Messaging (push for incoming calls) adds no dangerous permissions; it may add `WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED` (normal).

If a voice SDK is added, check its merged manifest (`app/build/intermediates/merged_manifest`) for extra permissions such as BLUETOOTH_CONNECT or READ_PHONE_STATE and either remove them with `tools:node="remove"` or declare them here.
