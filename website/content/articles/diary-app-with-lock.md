---
slug: diary-app-with-lock
date: 2027-01-01
title: "Diary app with a lock: which ones lock, and which actually encrypt"
meta_description: "A lock stops someone holding your unlocked phone. Encryption protects the file itself. How Apple Journal, Day One, DailyVox and iPhone's own app lock compare."
target_queries: ["diary app with lock", "diary with password", "free diary app with lock", "journal app with lock", "diary app with password"]
voice: karthik
cluster: privacy
---

# Diary app with a lock: which ones lock, and which actually encrypt

Most diary apps with a lock put a Face ID, fingerprint or passcode screen in front of your entries. That stops a person who picks up your unlocked phone. It does nothing about where the entries are stored or who else can read them there. Encryption is the part that protects the file. So check two things before you trust a diary app. How does it lock, and where do the words live once you close it? Apple Journal, Day One and DailyVox all lock. They differ on the second question.

## A lock and encryption are two different jobs

A diary lock is a door in the app's screen. Encryption is what makes the stored file unreadable without a key. You want both, and they fail in different ways.

The lock protects against the obvious case. A partner, a flatmate or a kid opens the app while your phone is unlocked on the table. Encryption protects against the less obvious ones. Someone copies the phone's storage, or reads entries on a company's server after a sync.

One detail most lock screens share is a fallback. If Face ID fails, the app usually accepts the phone's own passcode. Anyone who knows your phone passcode can open your diary. If that person exists in your life, a diary lock is not enough on its own.

## Which diary apps have a lock?

Apple Journal, Day One and DailyVox all have a built-in lock, and on iPhone you can lock any downloaded app yourself. The table shows what each one locks with and where the entries go.

| App | Lock | Where entries are stored |
|---|---|---|
| iPhone app lock (any app) | Face ID, Touch ID or passcode | Wherever that app keeps them |
| Apple Journal | Face ID, Touch ID or passcode | On the iPhone; iCloud sync is end-to-end encrypted |
| Day One | 4-digit passcode, plus fingerprint on Android | Day One's sync servers, end-to-end encrypted for new journals |
| DailyVox | Face ID, Touch ID or passcode on iPhone; fingerprint, face or device PIN on Android | On the phone; no account and no server |

### iPhone's own app lock

iPhone can lock any app you downloaded. Touch and hold its icon on the Home Screen and tap Require Face ID. Apple's guide says information inside a locked app stays out of notification previews, search and Siri suggestions. That is a real gain for a diary. The app locks again after you quit it, and the setting is per device, so it does not follow you to an iPad through iCloud.

### Apple Journal

Apple Journal has a Lock Journal option inside the app and under Settings > Apps > Journal. It uses Face ID, Touch ID or your passcode. Apple lists Journal data as end-to-end encrypted in iCloud, even without Advanced Data Protection. One catch from Apple's own help page: Journal entries are not in iCloud backups. They are in a local backup only if that backup is encrypted.

### Day One

Day One's passcode locks the whole app. Its help guide says you cannot lock a single journal or a single entry. On Android you can choose how soon the passcode is asked for again. For sync, Day One turns on end-to-end encryption by default for new journals, with a key that Day One says it never has. The trade is plain in their FAQ. Lose the key and a synced encrypted journal cannot be decrypted.

## How DailyVox locks and stores a diary

DailyVox is a free voice journal for iPhone and Android, and its lock uses the phone's own biometrics. On iPhone that is Face ID or Touch ID, with the passcode as a fallback. On Android it is fingerprint, face or the device PIN. You can speak an entry or type it.

The lock is the smaller half of its privacy. DailyVox has no account and no server, so there is no copy of your diary anywhere else to protect. On iPhone the App Store privacy label reads "Data Not Collected" and iCloud sync is optional. The Android app asks for no internet permission at all.

The app's code shows how the lock behaves, and that is where lock screens usually cut corners.

- On iPhone the lock comes back every time the app goes to the background.
- On Android it comes back after 30 seconds away, so the share sheet during a backup does not throw you out mid-save.
- On iPhone the journal sits in an encrypted store on the device. It uses Apple's "until first unlock" protection class. The file is unreadable after a restart until you unlock the phone once. After that, the app lock is what stands in the way.

That last point is the honest limit. It is also why the widget can show your streak on the Lock Screen, and Apple documents it as the default class for app data.

Other limits worth knowing:

- Sealed entries, the time capsule feature, are hidden until their date, not encrypted.
- Nothing syncs between iPhone and Android. An encrypted backup file moves a journal between phones.
- There is no web, Mac or Windows app, so the diary only opens on the phone.

## Which one should you pick

Pick the app by who you are hiding the diary from. In my view the lock matters less than where the copies go.

1. If it is a person who borrows your phone, any of the four works. Turn the lock on.
2. If that person knows your phone passcode, every lock here falls back to it. Change the passcode.
3. If you worry about a company or a server breach, keep entries on the phone, as DailyVox does, or use end-to-end encrypted sync, as Apple Journal and Day One do.

## FAQ

### Is a diary app with a password the same as an encrypted diary?

No. A password or Face ID screen controls who opens the app. Encryption controls whether the stored entries can be read without a key. Check the app's help pages for both.

### Can I lock a single entry instead of the whole diary?

Day One says no, its passcode locks the whole app. Apple Journal's lock also covers the whole journal. DailyVox locks the whole app. Its sealed entries hide one entry until a date, but that is not a lock.

### Is there a free diary app with a lock?

Yes. DailyVox is free and has a Face ID, Touch ID, fingerprint or PIN lock on both iPhone and Android. Apple Journal comes with the iPhone and has Lock Journal. On iPhone you can also lock any diary app from the Home Screen.
