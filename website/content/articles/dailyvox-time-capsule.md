---
slug: dailyvox-time-capsule
title: "Seal tonight's journal entry until next year: DailyVox time capsules"
meta_description: "DailyVox can now seal a voice or typed entry for a month, a year or a date you pick. What sealing does, what it does not, and two more additions."
target_queries: ["journal app time capsule", "seal journal entry until date", "time capsule app", "voice time capsule"]
voice: karthik
cluster: voice
---

# Seal tonight's journal entry until next year: DailyVox time capsules

DailyVox can now seal an entry. You record or type it, choose a month, six months, a year or a date, and it turns into a wax-sealed letter in your journal that nothing reads until that morning. It is in iOS 1.16 and Android 1.5, free, with the same no-account, on-the-phone rules as the rest of the app.

Two more things shipped with it. A one-tap mood check-in fills a calendar called Your year, and a Privacy check page shows where your data lives. This post is mostly about the first.

## Why a journal needs a lock on time

A journal is built for looking back. Every feature in one pulls the past forward: search, "a week ago you said", this day last year, the weekly recap. That is useful, and it also means nothing you say stays unread. You record something and the app quotes it to you six days later.

Some entries need the opposite. A letter to yourself for next New Year. What you think will happen with the job offer. A message for the morning of your birthday. Those are worth more if you cannot see them until the day.

## What sealing does

From the typing box or after a recording, tap Seal it and pick 1 month, 6 months, 1 year or a date. The entry becomes a locked card: the opening date, and nothing else. No words, no mood, no audio, no preview.

Until it opens, every part of the app treats it as absent. Search does not find it. Ask and the Digital Twin do not read it. Mood trends, the weekly recap, "a week ago", "on this day", share pictures, widgets and Your year all skip it. In the code that is one filter every surface goes through, on both platforms, so a new feature cannot forget it.

On the morning it opens, the entry comes back on the first screen. If you already allow notifications, you get one that morning. Sealing never asks for notification permission.

## What sealing does not do

It hides the entry. It does not encrypt it until the date. The words are stored like any other entry, on the phone, and an Open early button sits behind a confirmation. That is deliberate. Some letters are needed sooner than planned, and a journal should not hold your own words hostage.

Two consequences follow. A readable export (PDF, text, Markdown, CSV) prints a sealed entry as "Sealed until" and the date, not its words. The JSON and encrypted backups keep it in full, so a restore does not lose it. And a phone still on an older version, syncing the same iCloud data, shows the entry unsealed. Update both devices.

## Your year, a mood calendar you fill in one tap

The first screen now has a row of moods. One tap saves today's mood without recording anything. Tap another to change it, or tap the same one to take it back.

Your year is the result: one square per day, coloured by the mood you chose. A day without a check-in uses the mood you picked on that day's latest entry. It never uses a mood the app suggested, so the calendar is your own record and not the app's reading of you. A check-in does not count towards your speaking streak, because it is not speaking.

## Privacy check reads its facts from the phone

DailyVox has always claimed it keeps everything on the phone. Settings › Privacy check now shows the evidence, read from the device when you open it rather than written into the page.

On Android it lists the permissions the installed app holds. Internet is not among them, and the page says so. On iPhone there is no internet permission to show, so it says that plainly instead, and reads the privacy manifest from the app bundle, whether on-device speech is installed for your language, whether iCloud Sync is on and when it last finished, and the current microphone and speech permissions. Both versions link to export and to delete everything.

## Get it

DailyVox is free on the [App Store](https://apps.apple.com/app/id6760454642) and [Google Play](https://play.google.com/store/apps/details?id=com.dailyvox.app). The app code is MIT licensed and on [GitHub](https://github.com/intrepidkarthi/dailyvox). If you want a first entry to seal, [here is what to put in a letter to your future self](/blog/letter-to-future-self).

## Questions

**Is a sealed DailyVox entry encrypted until it opens?**
No. Sealing hides the entry from every part of the app until the date, but the words are stored like any other entry on the phone. You can open it early after a confirmation.

**What happens to a sealed entry in a backup?**
The JSON and encrypted backups keep it in full, with its opening date, so a restore keeps it sealed. Readable exports such as PDF print only "Sealed until" and the date.

**Can I seal a typed entry, or only a recording?**
Both. Seal it appears in the typing box and after a recording.

**Does the mood check-in record my voice?**
No. It is one tap that saves today's mood with no recording and no typing, and it does not count towards the speaking streak.
