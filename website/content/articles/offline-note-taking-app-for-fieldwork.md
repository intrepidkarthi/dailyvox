---
slug: offline-note-taking-app-for-fieldwork
date: 2026-12-11
title: "Offline note taking apps for fieldwork with no signal"
meta_description: "Which note apps keep working with zero bars: Obsidian, Joplin, Apple Notes, Keep, and ODK or KoboCollect for forms. Test in airplane mode before you go."
target_queries: ["what note taking apps work offline for fieldwork in areas with bad signal?", "offline-first note app for travel"]
voice: karthik
cluster: privacy
---

# Offline note taking apps for fieldwork with no signal

For free-form notes with no signal, use an app that keeps the whole notebook on the phone, and Obsidian or Joplin are the cleanest fits. Apple Notes and Google Keep also work offline on a phone, with sync catching up later. For structured data like surveys, plots or counts, use a form tool built for the field, such as ODK Collect or KoboCollect. And if you would rather talk than type, DailyVox transcribes speech on the phone with no network at all. Whichever you pick, test it in airplane mode before you leave.

## What offline-first means

An offline-first app treats the copy on your device as the real one. The server, if there is one, is a place to send copies later. That is different from an app that works offline "sometimes", where the phone holds a cache of whatever you opened recently and anything else is a spinner.

There are two flavours. Some apps sync later. You write offline, and edits go up when you are back in range. Others never sync at all, and the device is the only home your notes have. The second kind is simpler and more private. It also means a lost phone is a lost notebook unless you made a backup.

The test I use is plain. On day nine with no signal, can I read every note and write new ones? If that depends on the cache, it is not offline-first.

## The options

Obsidian stores notes as Markdown files in a vault, which is a folder on your device. Sync is optional, through Obsidian Sync or services like iCloud, Dropbox or Git. Any text editor can open them years from now, which I like for research notes.

Joplin calls itself "offline first" in its own documentation, meaning all your data is on your phone or computer. It is open source, and it can sync through Nextcloud, Dropbox, OneDrive or Joplin Cloud, with end-to-end encryption you have to switch on yourself.

Standard Notes is end-to-end encrypted and open source. Its store listing says you can reach downloaded notes without a connection. Open it on good wifi before the trip.

Apple Notes has an "On My iPhone" account you can turn on in Settings, and notes kept there stay only on that phone. Useful if field notes should never touch iCloud.

Google Keep's help page says offline access works in the Keep mobile apps but not on a computer. Edits made offline appear once you are back online. Fine for lists. I would not trust it as the only copy of a season's observations.

For structured data, use a form tool instead of a notes app. ODK Collect is an Android app built to work well offline, and you can send filled forms later. KoboCollect, from KoboToolbox, does the same job. Once forms are downloaded, you do not need a connection to collect, and you upload in bulk when you find one. If you are counting species on transects or running household surveys, use these. A notes app leaves you a mess to clean up later.

## Practical tips before you go

Turn on airplane mode at home and do a full dry run. Open the app, read old notes, write a new one, attach whatever you plan to attach, close it, reopen it. Most offline failures show up in ten minutes on your sofa, where they are cheap.

Battery matters more than the app. A bright screen in the sun drains a phone faster than any note app. Carry a power bank.

Back up on a schedule, and pick a method that needs no network. Export to a file, then copy it to a second device or a laptop over a cable. An app that never syncs is only as safe as your last backup.

## Where DailyVox fits

DailyVox covers one slice of this, which is spoken notes. You talk, and it transcribes on the phone. On iPhone it uses Apple's on-device frameworks. On Android (Google Play, Android 13 or newer) it uses the phone's own speech recogniser and requests no internet permission, so it cannot use the network even if one shows up. There are no accounts and no servers, and it is free and open source.

That helps at the end of a long day when your hands are cold. Talk through what you saw for two minutes and the day is written down.

It is a journal, though, and it has limits.

- It is not a field-data or form tool. No structured fields, no exports to a survey platform. Use ODK or KoboCollect for that.
- No location tagging. Note where you were in what you say.
- No photo attachments on Android. iPhone has them.
- Android has no sync. iPhone has optional iCloud sync between Apple devices, and nothing syncs between iPhone and Android. Moving a journal between phones takes an encrypted backup file.
- There is no web, Mac or Windows app.

## FAQ

### Do note apps work in airplane mode?

Apps that store everything on the device, like Obsidian and Joplin, behave the same with or without signal. Apps that sync from a server may show only what they cached. Test the exact app in airplane mode before you depend on it.

### What is the best offline app for field surveys?

For structured data, a form tool beats a notes app. ODK Collect and KoboCollect both let you fill forms with no connection and submit them later. Both are Android apps, so check that your devices fit.

### How do I back up notes with no internet?

Export to a file and copy it to a second phone, a laptop, or a memory card if your device takes one. Do it every few days, not at the end of the trip. In DailyVox, the encrypted backup file is that copy.
