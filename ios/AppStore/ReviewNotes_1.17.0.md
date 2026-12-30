DailyVox 1.17.0 (build 52) — notes for review

WHAT CHANGED IN THIS BUILD

1. TWO DEEP LINKS (NEW URL SCHEME "dailyvox")

The app registers the URL scheme dailyvox (CFBundleURLTypes). There was no scheme before. Two paths do something; every other dailyvox:// link just opens the app.

- dailyvox://seal opens the Speak tab with the typed composer and the Seal sheet already up (1 month, 6 months, 1 year, or pick a date). It opens the typed composer, not the recorder, so a link never turns the microphone on.
- dailyvox://record opens the Speak tab. The microphone does not start; it waits for the user to tap.

How to test:
- Simulator: xcrun simctl openurl booted dailyvox://seal (and dailyvox://record).
- Device: type the link into Safari's address bar, or tap it in a note in Notes.
- Try it with the app closed and with it in the background. Both work.
- With the app lock on (Settings > Enable Face ID), nothing shows until Face ID or Touch ID succeeds; then the composer opens.
- On a fresh install the link waits until onboarding is finished.
- While a recording is running, the link is ignored and the recording continues.
- dailyvox://anything-else opens the app normally.

2. WHEN THE APP ASKS FOR A RATING

The app uses StoreKit's AppStore.requestReview(in:) only. There is no custom "Do you like the app?" question before it, no reward, and nothing in the app depends on whether the user rates. iOS decides whether the sheet appears and limits it to three times in 365 days.

The app calls it at most once per app version, and only after one of three moments: the 3rd saved entry, the 15th saved entry, or the first sealed entry (after the user closes the "Sealed" confirmation). It never calls it during the first session after install, while recording, or within 10 minutes of a failed recording, transcription or save. The previous asks after sharing a card are removed.

In a development or TestFlight build the sheet shows but cannot submit a rating; that is Apple's behaviour, not a defect. To see it: install, save 3 entries, send the app to the background, reopen it and save one more entry.

NOTHING ELSE CHANGED

No new permissions, entitlements, data types or Core Data/CloudKit changes in this build. Everything from 1.16.0 is unchanged: mood check-in and Your year, Settings > Privacy check, time capsules (a sealed entry is hidden, not encrypted, until its date), colour themes, six languages.

SPEECH IS TRANSCRIBED ON THE DEVICE, ALWAYS

requiresOnDeviceRecognition everywhere. Without an on-device model the recording is kept without a transcript and the user can type instead. Intended.

ICLOUD SYNC

Off by default for new installs. When on, data syncs through the user's own private iCloud database; DailyVox has no server. No analytics, no advertising identifiers, no third-party SDKs, no accounts. PrivacyInfo.xcprivacy declares no tracking and no collected data.

HEALTH (UNCHANGED)

HealthKit data is read only with permission, reviewed by the user before it is kept, and never leaves the device.

IN-APP EVENT

The In-App Event "Seal your 2027 resolution" was submitted on its own and uses no deep link. dailyvox://seal is available for future events.

TEST ACCOUNT

None required. No accounts, no server. Launch and record, or tap "I can't talk right now" to type.
