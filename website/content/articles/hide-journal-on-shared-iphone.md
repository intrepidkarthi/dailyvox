---
slug: hide-journal-on-shared-iphone
title: "How to hide a journal on a shared iPhone"
meta_description: "Lock or hide the app with Face ID, keep separate Apple Accounts, and watch iCloud sync. What each iPhone option protects, and what it does not."
target_queries: ["journal that can be hidden from people who use my same iphone", "is my diary app safe"]
voice: karthik
cluster: privacy
---

# How to hide a journal on a shared iPhone

Lock the app, then hide it. Since iOS 18 you can require Face ID, Touch ID or your passcode to open an app, and apps you downloaded can also go into a Hidden folder. That handles the person who picks up your phone. It does not handle a shared Apple Account, which can put synced data on someone else's device. Below is each option, what it protects, and where DailyVox fits. It is a journal with no account that keeps entries on the phone.

## Lock and hide the app

Touch and hold the app icon, tap Require Face ID (or Touch ID or Passcode), and confirm. To hide it as well, choose Hide and Require Face ID. Hidden apps move to a Hidden folder in the App Library, and opening that folder needs authentication too.

Apple says information inside a locked app won't appear in notification previews, search or Siri suggestions. I think that matters more than the lock itself. A preview on the lock screen is the easiest way for a diary entry to leak.

There are two limits. Apps that come installed with iOS can't be hidden, only ones you download. And the lock relies on your phone's own Face ID and passcode, so whoever knows that code can open it.

## Apple Journal's own lock

Apple Journal ships with iOS, so hiding is off the table, but it has a setting of its own. In Settings, open Journal and turn on Lock Journal. You can also choose how long it waits before asking again. It relies on the same device code, so the same caveat holds.

## Locked notes in Notes

If your diary is a handful of notes, Notes can protect individual ones with your device passcode or a separate Notes password. The title still shows in the list, so name the note something boring.

Some notes can't be locked, including shared notes and notes with tags, audio or video. If you use a separate Notes password and forget it, Apple says it cannot help you get those notes back.

## Time limits and single-app mode

Neither was designed for privacy. Both help in narrow cases.

Screen Time app limits block an app after a set amount of use, and a separate Screen Time passcode keeps the limit in place. That is a clumsy way to guard a diary. Anyone who knows the second code still gets in.

Guided Access keeps the iPhone in a single app until someone ends the session with a passcode or Face ID. It is the right tool when you hand your phone to a child for a cartoon. They can't wander anywhere else.

## Shared accounts and iCloud sync

This is the one people get wrong. If two people share one Apple Account, Apple warns that some services treat you as the same person and your data gets mixed. Messages meant for one of you can reach the other, and call history merges.

Sync follows the account. If an app syncs through iCloud and the account is shared, its data can appear on every device signed in to that account, including a family iPad you never open.

Apple's answer is Family Sharing with each person on their own Apple Account. You still share purchases and subscriptions, without sharing personal data.

## A local journal removes the cloud, but not the person holding your phone

DailyVox is a voice journal with no account and no servers. You talk, it transcribes on the phone, and the entry stays there. On iPhone it uses Apple's on-device frameworks, and the App Store privacy label reads "Data Not Collected". On Android (Google Play, Android 13 or newer) it requests no internet permission at all. It is free, and its app code is MIT licensed on GitHub.

That takes servers out of the picture. It does nothing about a sibling or partner holding your unlocked handset. DailyVox has its own app lock. On iPhone, turn it on in its settings and it asks for Face ID, Touch ID or your passcode to open. On Android it uses your fingerprint, face or device PIN. Because it is a downloaded app, you can also hide it with iOS.

The limits, plainly:

- iCloud sync on iPhone is optional. If your family shares one Apple Account, leave it off, or your journal can turn up on their devices.
- Android has no sync and no health data. Nothing syncs between iPhone and Android.
- There is no web, Mac or Windows app.

## FAQ

### Can I hide a journal from people who use my same iPhone?

Yes, as long as they don't know your passcode. Lock the app with Face ID, and if it is a downloaded app, hide it in the App Library's Hidden folder. If they do know your passcode, change it. No app setting fixes that part.

### Is my diary app safe?

Check two things. First, where the entries go. The App Store privacy label and Google Play's Data safety section claim to tell you, and developers write both. Second, who can open the app on your phone. A diary that never leaves the device still needs a lock, and one with a good lock still syncs wherever its account syncs.

### Does hiding an app stop its notifications from showing my entries?

Apple says content from a locked app doesn't appear in notification previews, search or Siri suggestions. Hiding an app also locks it, so hidden apps get the same treatment.
