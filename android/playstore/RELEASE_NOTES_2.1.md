# Google Play — DailyVox 2.1 (versionCode 13)

Voice capability check (#198). Speak decides whether voice can work on this
phone before it shows a microphone, and shows the fix that applies when it
can't. Typing stays the default for new installs, as in 2.0. Android only.

Plain and honest on purpose: this does not make voice work on a phone whose
maker ships no on-device recogniser. It stops offering a fix that can't help,
and says so.

English only for now. Translated notes (de, es, fr, it, pt-BR) are not written
yet; Play falls back to en-US for those languages unless they are added.

Counts measured by script (Python `len`). Paste only what is inside the fence.

| Play language | Count |
|---|---|
| en-US | 469 / 500 |

## Release notes — en-US (English (United States)), max 500 characters

```
Voice now checks your phone first. New installs still start with typing.
• Before showing the mic, Speak checks the phone's on-device speech service and language pack. If voice can't work, it says why and shows the fix that applies: turn the service on, update it, or get the pack
• Phones with no on-device recogniser no longer get a download that can't help. Typing works fully
• Clearer messages when the speech service stops, and the mic is released after a failure
```

*(469 of 500 characters.)*

## Before rollout

- Device checklist in #198 on the Galaxy A55, A56, S21 FE, Redmi 13C and Redmi
  Note 13 (debug build, Settings › Debug › Probe recogniser first).
- No new permissions. `<queries>` gains two Google package names (package
  visibility, not a permission), so the Data safety form is unchanged.
