# Changelog

All notable changes to DailyVox are documented here.

## [Android 2.1] — voice checks the phone first

versionCode 13. Cut from main with #198 merged. For the Galaxy and Redmi phones
in the Play reviews: on many of them the phone maker names no on-device speech
service, so no download can make voice work, yet the app still offered one.
Typing stays the default for new installs, as in 2.0.

### Changed
- **Speak checks before it shows a microphone.** It looks at the phone's
  on-device speech recogniser, the app that provides it, and the language pack.
  If voice can work, the mic shows as before. If it can't, the fix that applies
  goes in its place (turn the speech service on, update or install it, download
  the pack), or typing stands alone with a plain reason when nothing on the
  phone can fix it.
- **Specific error messages.** A speech service that stops partway, a busy
  service, a session that closed early and a microphone that stopped sending
  sound each get their own message. Error 11 now reads as the service stopping,
  not as a network problem.
- A short fault gets one quiet retry, and a failed start no longer leaves the
  microphone held.
- The mic in Journal search is hidden on a phone with no recogniser.
- New strings in German, Spanish, French, Italian and Portuguese (Brazil),
  unreviewed drafts.

No new permissions. The manifest's `<queries>` names two Google packages
(Speech Recognition & Synthesis, Android System Intelligence) so a disabled one
can be told apart from a missing one.

## [Android 2.0] — typing first; voice never blocks an entry

versionCode 12. A major version because it changes what Android opens with.
Every Play review (1.75 stars from 4 reviews, Android 1.1 to 1.4) was voice
failing on a Redmi or a Galaxy: the microphone not detected, a recording that
stops after five seconds or closes, nothing transcribed. One asked for "an
option to ditch voice recordings". 2.0 makes typing the safe default and stops
offering a voice path that has already failed on that phone.

### Changed
- **New installs start with typing.** Settings › Start with typing is on by
  default for a new install; Speak and the first-entry onboarding step open on
  the typing box, with "Speak instead" one tap away. Anyone whose voice has
  produced words before (checked once on the first 2.0 launch, from spoken
  entries with a transcript) keeps the microphone first.
- **A voice failure lasts until voice works.** It used to last until midnight,
  so the next day offered the same broken microphone again. Now typing leads
  until a voice session produces words.
- **More failures count.** An error card during a session the person started,
  and a session the app never finished (the app closed or was killed while
  recording), are both recorded as voice failing on this phone. A discarded
  session and a pocket tap are not.
- Onboarding lists the microphone as optional, not required.
- The failure note says voice didn't catch words "on this phone" and how to
  try again, in all six languages.

## [1.16.0] (iOS) — mood check-in and Your year, Privacy check, time capsules

Build 51. Unreleased; build in December, submit in January. Cut from the 1.15.0
branch (themes included). New strings in German, Spanish, French, Italian and
Portuguese (Brazil) are machine drafts, marked for review. **CloudKit: the record
type `CD_MoodCheckIn` and the field `CD_opensOn` must be deployed to Production
before release.**

### Added
- **Mood check-in on the Speak screen.** One tap records today's mood, without
  recording or typing; at most one per local day, and another tap replaces it
  (tapping the chosen mood takes it back). A check-in is its own record, never an
  empty entry, and it does not count toward the streak.
- **Your year.** One cell per day of the year, swipe for earlier years, coloured
  by the mood the person chose: the day's check-in, otherwise the mood on that
  day's latest entry (or their self-label). Never a suggested mood. Mood colours
  are fixed; everything around them follows the theme. Tap a day for its
  check-in and entries.
- **Settings > Privacy check.** Facts read from the iPhone when the page opens:
  on-device speech (and whether the model for your language is installed), iCloud
  Sync off or on with the last finished sync, where entries live, Health data
  never in iCloud, the privacy manifest read from the app bundle, the current
  microphone, speech and notification permissions, and a plain statement that
  iOS has no internet permission to show. Links to export and delete everything.
- **Seal it (time capsules).** From the typed composer or the recording dial, an
  entry can be sealed for 1 month, 6 months, 1 year or a picked day. Until then it
  is a locked card in the Journal ("Sealed until …": no words, mood, audio or
  preview) and nothing reads it: search, Ask, the Twin, mood trends and insights,
  the weekly recap, "A week ago", "On this day", the question of the day, share
  cards, Siri, widgets, Play today and Your year all skip it (`SealedFilter`).
  On the day it opens it comes back on the Speak screen, with a local
  notification at 09:00 if notifications are already allowed (re-armed at every
  launch). "Open early" is behind a confirmation. It is hidden, not encrypted.
- **Backups carry both.** `opensOn` on each entry and a top-level `moodCheckIns`
  array, ISO 8601 dates as before; both optional, so older backups decode
  unchanged and older builds ignore them. Import also reads DailyVox for Android's
  file (epoch-millisecond dates, no ids), so check-ins restore across platforms.

### Changed
- Core Data: new entity `MoodCheckIn` and optional `DiaryEntry.opensOn`
  (lightweight migration, CloudKit-compatible). An older build syncing the same
  data shows a sealed entry unsealed.
- Readable exports (text, Markdown, CSV, PDF) print a sealed entry as
  "Sealed until …" instead of its words; the JSON and encrypted backups keep it
  in full. The research export leaves it out until it opens.
- Delete everything now also deletes check-ins.

### Fixed
- **iCloud wording.** The iCloud Sync footer said the data was something "only
  you can access", and the Privacy footer said "encrypted with your Apple ID".
  Without Advanced Data Protection neither is true; both now say "Encrypted by
  Apple; end-to-end only with Advanced Data Protection."

## [Android 1.5] — mood calendar, privacy check, time capsule, text first

versionCode 11. Four things, all on the phone, no permission added. Database
version 7. The five translations of the new strings are machine drafts.

### Added
- **How's today?** A one-tap mood check-in on Today, with no recording and no
  typing. One per day; tapping another mood replaces it, tapping the chosen one
  clears it. Stored in its own table (`mood_checkins`), not as an empty entry,
  and it does not count towards the speaking streak.
- **Your year.** A calendar with one square per day, swipe for earlier years,
  coloured with the fixed mood colours (never the theme's). A day shows its
  check-in, otherwise the mood the user picked on an entry that day, latest
  first; never a suggested mood. Tapping a day shows its check-in and entries.
- **Settings › Privacy check.** Live facts read from the phone when the page
  opens: the permissions the installed app requested and holds (PackageManager),
  that the internet permission is absent, that Android cloud backup is off
  (`allowBackup`, read from the installed app), that speech recognition is
  on-device and whether the offline pack for the speaking language is installed,
  where entries live, and links to export everything and to Android's app info
  to delete everything. The "0 calls" on Speak is a fixed line, so the page shows
  "No internet permission" with the permission list as the proof, not a counter.
- **Time capsule.** "Seal it" when saving a typed entry, or from the reflection
  after a spoken one: 1 month, 6 months, 1 year, or a picked date. A sealed entry
  is a locked card in the Journal with no text, mood, audio or preview, and every
  other surface leaves it out until it opens: search, Ask, the Twin and the
  engine, Insights' mood curve and dot strip, the weekly recap, a week ago, on
  this day, share cards, the widget's count, Your year, the reminder's quote, the
  reflection and the research export (`Sealed.readable`, one predicate). It
  stays in the streak and in backups. On the date it is on Today for a week, with
  a "A message from you" notification at about 9am if notifications are allowed
  (inexact AlarmManager alarm like the reminder, re-armed on every app start; no
  exact-alarm or boot permission). "Open early" is allowed after a confirmation.
  Sealing hides an entry; it does not encrypt it.
- **Text first.** Speak leads with the typing box, and the microphone becomes a
  "Speak instead" button with one line saying why and a fix, when the microphone
  was refused, when the phone has no on-device recogniser, when the offline pack
  for the speaking language is missing, or when voice produced no words earlier
  that day. Re-checked on every return to the app. Settings › Start with typing
  does the same by choice. The Galaxy S24 deaf-mode fallback in
  `SpeechCapture.kt` is unchanged; text first only reads its outcome.

### Changed
- **Backups.** Entries now carry their `id`, an optional `opensOn`, and the
  user's own mood as `mood` (with `suggestedMood` only when it differs, and
  `selfLabelEmotion` for a canon label), the keys iOS uses; a new optional
  top-level `moodCheckIns` array holds check-ins. Import keeps a file's ids and
  skips an entry whose id, or whose moment and words, are already here, so
  importing the same file twice adds nothing. An iOS `mood` equal to its
  `suggestedMood` stays a suggestion, as on iOS. Android still writes dates as epoch milliseconds. Import
  now also reads ISO-8601 dates, so a backup made on an iPhone restores on
  Android (before this, every iPhone entry was skipped for want of a numeric
  date). Older backups import unchanged. A build older than 1.5 ignores the new
  keys, and shows a sealed entry unsealed.
- Ask now reads the whole journal, not the Journal tab's current search results.

## [1.15.0] (iOS) — colour themes, and Christmas for the season

Build 50. Unreleased; target submission around 2026-12-12. Default is still the
default, so nobody's app changes on upgrade. The theme strings in German,
Spanish, French, Italian and Portuguese (Brazil) are machine drafts.

### Added
- **Settings > Appearance.** One page with a live preview, the light/dark mode
  (Auto, which follows the iPhone, Light, Dark and Sunset) and the themes as cards.
  Choosing one re-colours the app at once, behind the sheet.
- **Six colour themes:** Default, Sticker, High contrast, Mist, Paper notebook and
  Winter. Flat colour only. Mood colours, share cards and PDF exports keep the
  original look.
- **Christmas, a seasonal theme**, offered in the picker from December 1 to
  January 6 by local date. Chosen after the season, it stays until another theme
  is picked, then leaves the picker until next December.

### Changed
- Twelve more themes are designed and in the code (Lotus, Sandalwood, Hush,
  Spring, Summer, Monsoon, Autumn, Diwali, Holi, Pongal / Sankranti, Ramadan,
  Eid) but not offered. One list (`ThemeID.released`) decides what ships; a
  stored theme outside it reads as Default.

### Fixed
- **The record button's glyph reads at 3:1 or better in every theme.** By night
  the mic on gold is now the theme's dark: navy on Default (white was 2.2:1),
  black on High contrast's yellow (white was 1.4:1).
- **Today's cards are never cut in half.** The cards above the question end at
  a card's edge; on a small phone the weekly recap shows its short form and
  today's entry two lines, and the rest is a scroll away.
- **The question agrees with the greeting.** Before 17:00 the two questions
  about tonight and tomorrow give way to neutral ones.

### Changed (design)
- **Flat colour everywhere on Today, the record dial, Twin and Insights.** The
  record button's blur glow, the status-bar fade, the background blooms, the
  primary button's gradient and glow, and the gradient bars and rings are flat
  fills. Mood colours keep their hues.

## [Android 1.4] — themes

versionCode 10. Colour themes, curated: Settings now has one Appearance row that
opens a screen with a live preview, the Day / Night / Sunset mode, and seven
themes. Twelve more palettes are designed and in the code, and unreachable until
a later release. Nothing changes for anyone who does not open Appearance.

### Added
- **Settings › Appearance.** Default, Sticker, High contrast, Mist, Paper
  notebook and Winter, plus Christmas. Each theme is a palette (page, actor,
  reward, recording disc, and its own night for the sky and the dial) with
  small flat decorations on Today's header, the dial, the entry, the sky and the
  streak. Mood colours never change with the theme.
- **Christmas is seasonal.** It is in the picker from 1 December to 6 January,
  by the phone's date. Chosen in season, it stays applied afterwards and stays
  listed while it is in use; once another theme is picked it leaves the picker
  until next December.
- One list, `ThemeRelease.released`, decides what the picker shows and what a
  stored preference can resolve to; a stored key for an unreleased theme opens
  on Default.
- Appearance, the theme names and every label and description on it are in all
  six languages (the five translations are machine drafts).

### Fixed
- **Insights no longer implies mood where it cannot read it.** "Brighter stars
  were better days" shows only when an entry in the last 30 nights was read for
  mood; otherwise the note says only that each star is a night you spoke. The
  30-night strip now reads valence through the language gate, like the mood
  curve, so a non-English entry's star is grey rather than a guessed mood.
- **Insights' status bar icons were invisible in daylight** when it was opened
  from the Twin tab: the icons followed the tab (night sky) rather than the
  page on screen. The system bar icons now follow the luminance of whatever is
  behind them, on every theme.

## [Android 1.3] — languages, and share your sky

versionCode 9. The app is now available in German, Spanish, French, Italian and
Brazilian Portuguese as well as English, and you choose the language you speak
separately from the app's language. Hindi is held back until its on-device
speech check passes on real phones: there is no `values-hi` and no Hindi in the
locale config. The five translations are machine drafts, shipped before a native
review. 1.2.1 never shipped, so its fixes (below) reach Google Play with this
release; phones upgrade from 1.2. Nothing changes for entries spoken in English.

### Added
- **DailyVox in German, Spanish, French, Italian and Brazilian Portuguese.** Every
  user-facing string is in resources, with a translator comment on each key and
  every plural class. The generated locale config lists exactly these six
  languages, so the per-app language setting offers them.
- **Settings › Language you speak.** Pick the language DailyVox listens in, from
  the languages the phone can transcribe on-device. Choosing one that is not
  installed asks the phone's speech service to download it; DailyVox still holds
  no internet permission.
- **Each entry records its language.** Spoken entries keep the tag the recogniser
  was asked for; typed and imported text is classified on the phone, and left
  unknown when unsure. Database version 6; JSON export and import carry it.
- **Share your sky as a Story.** A 9:16 card of your constellation for Instagram
  Stories and WhatsApp Status, showing how many nights and none of your words,
  names or moods. Offered once each at nights 7, 21 and 42.

### Changed
- **Features speak only in languages they understand.** Suggested mood,
  reflections, tone and drift, Insights, mood trends and the Twin's style and
  personality reads are English only; on other entries they stay quiet. Names
  are read in English, Spanish, French, Italian and Portuguese, not German (it
  capitalises every noun), and a German entry saved before 1.3 shows no people.
- **Search and Ask read each entry in its own language**, so "mamá" stays one
  word and a Devanagari query finds its entry.
- **Dates and numbers follow your region**, read-aloud follows the entry's
  language, and chevrons follow the layout direction.

### Fixed
- **Ask your Twin answers in the language you asked in.** The words around quoted
  entries, the dates and the "nothing close enough" line come in German, Spanish,
  French, Italian and Portuguese; quotes stay as said. Outside English the
  "nothing close enough" answer no longer offers English-only template chips.
- **Ask finds your entries when you ask in another language.** Retrieval now
  knows the question's language, so its own small words ("wann", "habe", "ich")
  are not search terms. Before, an ordinary German question like "Wann habe ich
  schlecht geschlafen?" got "nothing close enough" even with an entry saying it.
  A short question is taken to be in the language you speak unless it is clearly
  another one, and Spanish question words count as small words with or without
  the accent ("cuándo").
- **No English suggested questions outside English.** The ten template questions
  and their answers are English, so the row shows only for English speakers. An
  answer quoting two entries says "the entries below", not "the entry below".
- **Recording no longer stops after a few seconds when the phone's speech
  recogniser cannot hear.** The app records the audio file and the recogniser
  listens at the same time, and Android gives the microphone to only one of
  them. On a Galaxy S24 the recogniser got silence, gave up after about five
  seconds with "Nothing was heard", and ended the entry, though the audio file
  was fine. Now, when the recogniser gives up before you stop and the recording
  shows you were speaking, recording carries on; when you stop, the saved audio
  is transcribed. A recogniser that hears is unaffected, and a silent room
  still ends with "Nothing was heard".
- **Entry buttons fit every language.** Edit and Ask shrink before they clip and
  wrap only after that; shorter Ask labels in Spanish, Italian and Portuguese.
- **Onboarding no longer implies mood reading outside English.** The airplane-mode
  card in the five new languages says the transcript and your star stay on the
  phone, without "the mood".
- The Insights streak row keeps its labels apart on a near-full line.

### Upgrade
- From 1.2 (schema 4), one launch runs `MIGRATION_4_5` then `MIGRATION_5_6`.
  `LanguageMigrationTest` opens a 1.2 database through Room and checks every value
  survives. No destructive fallback.

## [1.14.0] (iOS) — languages, and share your sky

Build 49. The app is now available in German, Spanish, French, Italian and
Portuguese (Brazil) as well as English, and you choose the language you speak
separately from the app's language. Hindi is not in this release: its
interface translation waits until Hindi transcription is confirmed on a real
iPhone. Nothing changes for entries spoken in English. The five translations
are machine drafts, shipped before a native review. 1.13.1 was never submitted
on its own; its fixes reach the App Store with this release.

### Added
- **DailyVox in German, Spanish, French, Italian and Portuguese (Brazil).** It
  follows the language set for it in iOS Settings.
- **Share your sky as a Story.** A 9:16 card of your real constellation, sized
  for Instagram Stories and WhatsApp Status: a count and an address, no words,
  names or moods. Today offers it once each at nights 7, 21 and 42; Settings >
  Sharing turns the offer off.
- **Settings > Language you speak.** You pick the language DailyVox listens in,
  separately from the app's language. The list shows only the languages this
  iPhone can transcribe on-device, either now or after a one-time download from
  Apple. Automatic, the default, behaves exactly like 1.13.1. Voice search uses
  the same choice.
- **Languages the newer iOS 26 transcriber does not cover use Apple's
  on-device dictation model** instead of falling back to the older recogniser.
- **Each entry records the language it is in.** Spoken entries record the
  recogniser that heard them. Typed entries, and entries from before 1.14, get a
  language read from their text once.

### Changed
- **Dates, numbers and quotation marks follow your region.** "Montag,
  26. Oktober" in German, "0,4" where a comma is the decimal mark, and „quotes“
  or «quotes» where those are the local convention. American English looks
  exactly as before. Other English regions now see the day before the month
  ("Monday 26 October"). CSV columns and file names stay in a fixed format.
- **Chevrons point forward**, so they will mirror correctly in right-to-left
  languages.
- **Hindi and other non-Latin text uses the system font for that script, at
  the right weight.** Latin text still uses Nunito, Inter and DM Mono.

### Fixed
- **Ask your Twin answers in the language you asked in.** The words around
  quoted entries, the dates and the "nothing close enough" line come in German,
  Spanish, French, Italian and Portuguese; the quotes stay as they were said.
  This holds in the app, in the retrieval answers on iPhones without Apple
  Intelligence, and from Siri and Shortcuts. Before, every answer was framed in
  English. English is unchanged.
- **Search says "by meaning" only when it searched by meaning.** Meaning search
  is English only in 1.14; every other language is a word search, but the
  screen still said "Search by meaning" and showed a "% match" on every result.
  The title, prompt and empty state now follow what actually ran, "% match"
  appears only on meaning hits, and the journal's "Search by meaning instead"
  button appears only for queries that would run by meaning.
- **Ask your Twin shows no English where it answers in another language.** The
  ten suggested questions, whose answers are English, no longer appear for
  someone who speaks another language, and citation chips show "% match" only
  for English questions. An answer quoting two entries says "the entries
  below", not "the entry below" (English too). The note listing the languages
  Ask understands now includes Portuguese.

## [Android 1.2.1] — never shipped; folded into Android 1.3

Built as versionCode 7 but never uploaded: these fixes ship to Google Play in
Android 1.3. It was a patch meant to go before the languages release. In a
language a feature cannot read, the feature now stays quiet; English is unchanged.

### Fixed
- The recogniser is never asked to hear one language with another's pack. With
  no pack for the phone's language, recording stops with "language unavailable"
  and offers that pack's download, instead of transcribing in English.
- Valence is absent, not 0, when the lexicon reads nothing (another language, or
  no scored word). Tone, drift, Insights, the mood line and Year One's "Warmest
  month" leave those entries out. Database version 5; existing entries keep their
  values, and stored zeros that were never read are cleared once.
- No suggested mood for non-English entries (the lexicon is English).
- Search with no readable words returns nothing, not the whole journal.
- No "isn't capitalising names" note for a journal in a script without capitals.
- Name matching treats combining marks as part of a word.
- Share cards wrap at the language's line breaks (Chinese, Japanese, Thai).
- The grounded daily question only appears when every entry in the last month is
  English, since its sensitive-topic guard reads English only.

### Added
- Debug builds only: a Settings card that lists the on-device speech languages the
  phone reports (installed, pending, supported), for the language device probe.

## [1.13.1] (iOS) — fixes for people who don't speak English to DailyVox

Build 47. A patch for everyone whose phone is set to a language other than
English, or who speaks to DailyVox in one. It ships before the languages
release (iOS 1.14 / Android 1.3) and adds no new language. Where a feature only
understands English, it now stays quiet on other languages instead of
guessing. Nothing changes for entries spoken in English.

### Fixed
- **No more English transcripts of non-English speech.** If your phone is set to
  Spanish, Hindi or any language other than English and its speech model is not
  installed, DailyVox used to fall back to the English model and write down a
  confident, wrong English version of what you said. It now transcribes only in
  your own language. When there is no on-device model for it, the entry is
  saved as audio and the app tells you how to install the model, as it already
  did for English.
- **No suggested mood on entries that aren't in English.** The mood suggestion
  reads English feeling words, so on other languages it could pick a mood from
  noise. Those entries now get no suggestion; any mood you pick yourself works
  as before.
- **No wrong reflection after saving a non-English entry.** An entry about a
  loss, said in Spanish, could be told it sounded calm. Entries that aren't in
  English now get no reflection rather than a wrong one.
- **The daily question no longer asks about names from non-English entries.**
  The check that keeps it from asking about someone after a hard entry only
  reads English, so it could not protect those entries. They are now left out.
- **Names in Hindi, Tamil and other scripts with vowel signs** are no longer
  matched inside longer names (राम inside रामू).
- **Early signals in Chinese, Japanese and Thai.** "Words that recur" no longer
  shows half-sentences as words in scripts written without spaces, and entry
  length is counted in words there, not in space-separated chunks.

## [1.13.0] (iOS) — 2026-10-17 · [Android 1.2] — October 2026

Live on the App Store since 17 October 2026 (build 46). Android 1.2
(versionCode 6) carries the same features and is live on Google Play.

A release about the first week: the app now gives something back every time you
speak, instead of only after weeks of entries.

### Added
- **Something back after every entry.** Once an entry is saved, a short
  reflection appears under it. When the entry names a person or place, one line
  carries it into tomorrow. Nothing is guessed: if the entry names no one, the
  line is left out.
- **A suggested mood.** Each entry gets a mood suggested from what you said,
  marked as a suggestion and changeable with one tap. It never replaces a mood you
  chose, and it holds back on short, mixed or negated entries rather than guess.
  Mood trends in Insights fill in from day one.
- **Your past, brought back.** "A week ago you said…" quotes that entry word for
  word; "On this day" brings back the same date in earlier months and years; a
  weekly recap counts your entries and days from the entries themselves.
  Reminders can quote a line from your past only if you turn that on (off by
  default, because reminders show on the lock screen).
- **A question that changes each day**, from a set of 26–28, with "Different
  question" one tap away. Now and then it asks about someone you mentioned
  recently, by name and never by pronoun, and never after a hard entry about them.
  Research-pilot days still lead with the neutral "log your day" prompt.
- **Early signals from the third entry**: when you usually speak, how long your
  entries run, words that recur, and the moods you chose. Each is a count, labelled
  early, and it hands over to the full patterns at eight entries.
- **A streak that welcomes you back.** One missed day a week no longer breaks a
  run, and coming back after a gap says "Welcome back" instead of showing zero.

### Fixed
- iOS: turning reminders off left up to a week of already-scheduled reminders in
  place. Delivered reminders are now cleared too.
- iOS and Android: reminders went silent after a week away (iOS) or repeated
  forever (Android). Both now send one gentle note on day 10, then stop.
- Android: the "already spoke today" check used UTC days, so a morning entry in
  the Americas did not stop that evening's reminder; reminder times drifted an hour
  at daylight-saving changes; turning reminders off left a delivered one on screen.
- Android: share cards counted nights by UTC day, and Insights labelled the
  current streak as "longest".
- The streak on widgets, the Lock Screen, Live Activities and share cards now
  follows one rule everywhere.

## [1.12.0] (iOS) and [Android 1.1] — 2026-10-06

### Added
- **Type an entry any time.** "I can't talk right now" now sits under the record
  button on the main screen, not only in onboarding. It opens a composer and saves
  the entry the same way a spoken one is saved: mood, people, streak, widgets and
  the Twin all update. Asked for by a user who journals at work and at home, around
  people, where speaking out loud is not an option.
- Typed entries show no player or duration anywhere.
- iOS: the onboarding composer is now one shared view, so both paths behave the
  same. A UI test covers type → save → shown on Today.

## [Android 1.0] — 2026-10-02

The Android app is **released on [Google Play](https://play.google.com/store/apps/details?id=com.dailyvox.app)**
for Android 13 or newer. Android has its own version line; this is its first
release, not a counterpart to any iOS version number.

### Added
- Native Kotlin / Jetpack Compose app: record, transcribe on-device, detect
  names, score mood, file, search by typing or by voice, Twin constellation, Ask,
  Insights, entry detail with audio playback, PDF / JSON / Markdown / CSV export,
  encrypted backup, self-labels, read-aloud, daily reminder, home-screen widget,
  Quick Settings tile, app shortcuts, app lock, and prosody.
- Onboarding in the same four steps as iOS. The microphone is asked for on its
  own step, and "I can't talk right now" lets the first entry be typed.
- Typed entries show as typed, with no empty audio player.
- If the phone has no offline speech pack, the app offers to download it. The
  phone's speech service fetches the pack; DailyVox still holds no internet
  permission.
- The app lock re-locks after 30 seconds out of sight.
- No health permissions in 1.0. No screen used them, so none are requested.
- Full VADER lexicon bundled as an asset (7,517 entries, 30 KB deflated), so the
  scorer is the one the measured r = +0.663 was earned on rather than a subset.
- Prosody extraction: autocorrelation pitch, RMS energy, pause structure, and
  speaking rate measured per second of *voiced* audio rather than wall clock.
- Cross-platform encrypted backup, verified in both directions against Apple's
  CryptoKit.

### Fixed, before anyone was affected
- **Android Auto Backup was enabled by default**, which would have copied the
  journal database and every audio recording to the user's Google Drive. The
  system performs that copy, so it required no INTERNET permission from the app:
  every privacy claim would have remained technically true while the diary sat
  on a server. Now explicitly disabled, with local device-transfer kept.
- **The encrypted backup could only be restored to the install that wrote it.**
  It keyed from the Android Keystore, whose entries die when app data is cleared
  or the app is uninstalled — so reinstall, factory reset and new phone, every
  real reason to hold a backup, produced an unreadable file, silently.
- **A schema change crashed every existing install on launch.** Prosody columns
  were added without bumping the Room version. `fallbackToDestructiveMigration`
  was removed rather than used: on a journal it means "if the schema confuses us,
  delete their diary."
- **The recogniser failed in silence.** `onError` discarded the error code, so a
  missing offline language pack was indistinguishable from successfully
  recording silence, and the record button appeared permanently broken with no
  explanation. The error is now shown, with an offer to have the phone's speech
  service download the pack (the app itself holds no network permission).
- **Nothing a user says is lost.** A recogniser that never started, leaving
  Speak while an entry was being filed, and an untranscribed first recording in
  onboarding could each lose a recording; each now keeps it. A database upgrade
  that could crash-loop an early install now checks before adding columns.
- Brand fonts were rendering at their thinnest weight; titles now draw at the
  weight intended.

### Known limitations
- The names in the Twin depend on the phone's speech recogniser capitalising
  them.
- English only. No on-device LLM chat, no photo attachments and no health data
  in 1.0.

## [1.11.0] — 2026-08-24

### Fixed, and this one matters most
- **Voice recordings were being sent to Apple's speech servers.** The
  transcriber read "prefer on-device recognition when offline", which meant that
  on a connected iPhone — nearly every user, nearly always — the recording was
  uploaded for better punctuation. Every claim the product makes rested on that
  not happening: "nothing you say leaves this phone", the 0-calls ledger, the
  0 BYTES OUT on the Dynamic Island, the shareable privacy receipt. On-device
  recognition is now unconditional; where it is unavailable, transcription fails
  and says why rather than reaching for the network. Voice search had the same
  fault and the same fix.
- **Settings claimed "Network calls made: 0 · EVER" while the app linked
  CloudKit and offered a sync toggle.** A claim nothing can falsify is not a
  claim. The Data Shield panel now reports what is actually true — including
  when iCloud sync is on — and the shareable receipt prints the sync setting
  instead of a zero it could not vouch for.
- The lock screen reported "Authentication failed" to anyone who dismissed the
  Face ID prompt, and kept reporting it for the rest of the session. Cancelling
  is not failing.
- Tab bar targets were 31pt against a 44pt floor, and the bar sat inside the
  home-indicator strip — so tabs often needed pressing twice. With a keyboard
  up, taps fell through the bar entirely.
- Entry actions sat underneath the floating tab bar and could not be pressed.
- **The Journal's starred filter could not be reached.** Its button lived in a
  navigation bar the screen hides, so it rendered nothing — you could star an
  entry, count starred entries in Insights and export only starred entries, but
  never look at them. It now sits in the filter row, where a filter belongs.
- **The Record tab and Insights disagreed about the streak.** Three copies of
  one rule existed and the most prominent was wrong: it counted back from the
  latest entry without checking the run reached the present, so a journal last
  written in March still read "5-day streak". One definition now, with tests.
- **An entry's timestamp changed when you edited it.** The line read from the
  modification stamp, so fixing a typo at 11:47pm rewrote a morning entry to
  "11:47 PM". It reads the time the entry was spoken.
- **An edit could be lost.** Text and mood were written only when the screen
  went away; backgrounding the app and having iOS reclaim it discarded them.
  Done saves, and so does leaving the foreground.
- Selecting text in an entry opened the editor instead — two gestures on one
  press, with the destructive one winning.
- The Journal greeted a brand-new user with "No entries found" and a magnifying
  glass: a search failure for a search they had not run.
- The Twin's first-run screen ran under the floating tab bar, told users to go
  to a "Record tab" that is called Speak, and pointed a hand leftward at it.
- Pull-to-refresh in the Journal buzzed, waited, and did nothing.
- Pressing Return while searching threw you off the screen into a second search.
- The reminder rows always showed Evening ticked, whatever time was scheduled.
- Touch targets under the 44pt floor: the route to Settings, mood and date
  filters, filter chips, the Twin's section picker, storage refresh.
- Body context was joined to an entry by the day the user *reviewed* the reading
  rather than the day it was taken. Review is batched, so working through a week
  of pending snapshots in one sitting stamped them all with the same date — and
  an entry would then show a night's sleep belonging to a different night.
- Recording is no longer lost to a phone call: an interruption pauses and keeps
  what was captured, rather than ending the entry silently.

### Added
- **Live transcription.** The recording dial and the Dynamic Island now show
  what is being heard as it is heard, with a gold star when a name is caught.
  On-device only; if it cannot run, the recording is unaffected.
- **Dynamic Island**, in full: the 42-second ring, the caught name, the live
  phrase, a mood bar, and Finish / Discard from the Lock Screen.
- **A Control Centre control** — the iOS answer to Android's Quick Settings
  tile. Assignable to the Action Button.
- **The three faces ship with the app** — Nunito, Inter, DM Mono — replacing the
  system font everywhere, and text now scales with Dynamic Type.
- **The constellation encodes the journal.** Distance from the centre is how
  long ago; angle is the hour it was spoken; size is how long you spoke; colour
  is mood. Named people sit close and bright when they are recent and frequent,
  and drift out as they fade. Before this, position came from a hash and size
  from a list index — it had the grammar of a chart and said nothing.
- **A "Tonight" share card**, different every night by construction. Everything
  else was occasional; there was nothing to post on an ordinary Tuesday.
- **A "Body" share card** — nights slept, and how mood read after a long night
  against a short one. It is the only shareable that can carry a health fact, so
  it is held to a stricter rule than names: it is absent unless body signals were
  kept, its own switch starts off every time the sheet opens, and with the switch
  off the card renders a withheld state rather than the same picture unguarded.
  Heart-rate variability and resting heart rate never reach a card at all.
- Full-screen recording dial with Discard, Stop & keep, and a real Pause.
- "What your Twin filed" on an entry, with gold-underlined names, plus Edit and
  Ask about this.
- A visible semantic search field in the Journal, in the product's own words.
- Ask your Twin as a Siri intent, answered on the device with its citation count.
- Reduced-motion support, and a real sunset that follows the sun.
- **A privacy manifest** (`PrivacyInfo.xcprivacy`), which the binary had never
  carried. It declares no tracking, no tracking domains, no collected data types
  and one required-reason API — UserDefaults, reason CA92.1. An audit found no
  other required-reason API in use, so without the manifest the only thing
  missing was the declaration, not the compliance.

### Changed
- App Store screenshots rebuilt to the store canvas (S1–S7): seven frames, each
  with its own ground, a handwritten gloss and a sticker, and a real screenshot
  inside the phone rather than a drawing of one. Plus `make_screenshots.sh`, so
  the next set is one command rather than an afternoon of tapping — which is why
  the last one went four releases stale. Where a frame had to depart from the
  canvas the reason is recorded in `metadata.json`; the notable one is that the
  canvas still shows the "Network calls made: 0 · EVER" row this release removed.
- **The mic sits at the bottom of the Speak tab.** It was a centred object about
  45% up the screen — outside the arc a thumb reaches on the phone holding it.
  The question stays married to the button, so the pair moved down together.
- Insights lost its "AI Insights" card. "AI" is the category this product
  defines itself against, and the card said what "Your Twin noticed" says
  further down the same scroll. Entry detail had already dropped its copy.
- Reaching a milestone no longer throws a full-screen gold trophy over Insights
  before you have read a word of it. It is a line on the streak card.
- The Twin screen printed the same entry count four times. The badge keeps it.
- Settings, presented as a sheet, gained a Done button, and its two privacy
  sections stopped contradicting each other about iCloud.
- The Journal's search field said "Describe it — search what you meant" while
  running a substring match. It says "Search your entries"; search-by-meaning is
  offered from the empty result, which is when it is actually worth having.
- Sharing reaches three surfaces — an entry, the Journal and the sky — rather
  than one glyph in one corner. Insights is a named action, not an icon.
- The Record screen is the question and the microphone, centred, with today's
  star beneath. The inert "Add a star" card — which drew a microphone that did
  nothing, above the real one — is gone.
- Fewer surfaces throughout: the second filter row, the permanent privacy card,
  the duplicate metadata card, per-row chevrons and the "AI Insights" panel have
  all been removed. "AI Insights" and "What your Twin filed" were two names for
  the same thing.

### Known
- Recording still stops if the app is backgrounded. This is deliberate: a
  microphone foreground service would add permissions to a ledger the product
  invites people to audit.
- 91 of 422 user-visible strings have no German, Spanish, French or Italian
  translation and fall back to English — 20 of them new in this release. Not
  machine-translated on purpose: several are deliberately typographic English,
  and the rest carry a voice a literal translation would flatten.
- The amended privacy policy is committed but not deployed. The old wording said
  health data is "never shared with anyone", which the Body card makes untrue in
  the one way that matters — you can now put your own sleep on a card. App Review
  reads the hosted page, so it has to go live before submission.

## [1.10.0] — 2026-08-11

### Added
- **The interface now ships in Spanish, French, German and Italian** alongside English, via a single `Localizable.xcstrings` String Catalog (358 strings, complete in all four). It follows your iPhone's language automatically; there is nothing to switch on.

### Why only four
- Search by meaning relies on `NLEmbedding.sentenceEmbedding`, which Apple provides for English, Spanish, French, German and Italian only. Shipping the interface in a language where that feature silently returned nothing would have been a worse experience than waiting. Tamil and Kannada, which earlier roadmaps listed first, are supported by neither Speech API and are not deferred — they are out until Apple's coverage changes.
- Recording already worked in every language the iPhone can transcribe, and still does. This release changed the interface language, not what you can speak.

### Changed
- **App Store screenshots rebuilt across all four device sizes.** The previous set was captured on 3 July and was three releases behind, showing none of v1.6 semantic search, v1.7 Ask Your Twin or v1.9 read-aloud.

## [1.9.0] — 2026-07-31

### Added
- **Your Twin can read its replies aloud.** Tap "Read aloud" under any answer. Choose the voice in Settings → Twin Voice — regional voices are listed first, so pick whichever sounds closest to you, and press "Hear a sample" to compare. Synthesis happens on this iPhone; nothing is uploaded. Off by default, and it never asks for a permission.
- **DailyVox now offers the daily reminder when you finish setting up.** It used to default to off and sit several taps deep in Settings, which meant most people never found the one thing that brings them back tomorrow.

### Changed
- **Text scales with your system text size.** 138 places in the app used a fixed font size and ignored Accessibility → Display & Text Size entirely. Thirty-five of them were smaller than Apple's own 11pt minimum and are now larger, so this is a legibility fix for everyone, not only for people using larger text.
- The daily reminder now reads "Forty-two seconds — what happened today?" instead of a generic nudge.

### Fixed
- **The constellation on your Twin screen is readable.** The labels — the names and topics drawn from your entries — rendered at 9pt and 30% opacity, measuring 2.5:1 against the dark card. They were effectively invisible. Now 8.75:1.
- The Twin's section picker no longer comes to rest with a word cut in half, and it tells VoiceOver which section is selected instead of reading as six identical buttons.
- The Twin Resolution ring now announces its score to VoiceOver. It was pure geometry, so the number — the entire point of the card — was silent.

### Build
- `MARKETING_VERSION` 1.8.0 → 1.9.0; `CURRENT_PROJECT_VERSION` 23 → 24.
- Website: pinned-device hero (the app demonstrates itself), homepage FAQPage schema, footer version markers.
- SEO: E-E-A-T pass across all nine striking-distance pages — disclosures, methodology, a "where DailyVox falls short" section, and Person (not Organization) author schema.

## [1.8.0] — 2026-07-23

### Fixed
- **Ask Your Twin actually answers now.** v1.7's retrieval scored realistic questions against your entries at cosine 0.02–0.25 — below the 0.37 abstention threshold — so the chat abstained on almost every real diary question despite working in demos. Retrieval is now hybrid (per-sentence max cosine + content-word overlap) with a re-measured abstention threshold (τ=0.29, 98.2% balanced accuracy on a realistic eval leg authored from this exact failure). Unrelated questions still abstain honestly; journaled topics now surface with dated, cited entries.
- Streak milestones now celebrate once, at the highest crossed threshold — a long streak no longer replays "7-Day Streak!" on every Insights visit.
- Entry Topics and the Twin's "Main themes" no longer surface temporal filler ("Today", "Morning", "While") as if it were a subject.
- Ask Your Twin and Settings now render in the app's warm ivory palette — they were falling back to the system default gray.
- "Recording saved but not yet transcribed" (offline / no speech detected) no longer alerts as "Recording Error."
- Minor grammar fix in the Twin's growth summary.

### Added
- **Research pilot: recording-time self-labels.** Pilot participants (Settings → Research) get a one-tap "how did that feel?" picker right after each recording — 7-class emotion + intensity, on-device only, leaving the phone solely via the existing user-initiated research export. Feeds the affect-research program's per-person adaptation experiment (K-curve harness, engine-side).
- **Neutral prompt nudge.** Pilot participants occasionally see a plain "Just log your day" starting thought instead of the usual emotionally-loaded prompts, so pilot data isn't neutral-starved — neutral is the scarce hard class in real diary data.

### Build
- `MARKETING_VERSION` 1.7.0 → 1.8.0; `CURRENT_PROJECT_VERSION` 22 → 23.
- App icon: four mac-idiom @2x slots were carrying oversized source images (each exactly 2x the declared size); regenerated at the correct pixel dimensions.
- Engine (DailyVoxTwin): `SemanticMemoryIndex` moved to per-sentence hybrid indexing (store payload v2); `RetrievalSuite` gained a realistic-failure eval leg; new `KCurveSuite` scaffolds the per-person adaptation experiment (Experiment B) against the research-export format.

## [1.7.0] — 2026-07-20

### Added
- **Ask Your Twin becomes a real conversation** — on iPhones with Apple Intelligence (iOS 26+), the Twin answers free-text questions using Apple's on-device foundation model, grounded in your own entries and live Twin state. Ask anything, in your own words.
- **Every answer shows its sources** — "From your journal" citation chips under each answer open the exact entries the Twin drew from. No citation, no claim: the answer structure forces every factual sentence to cite an entry or a measured Twin signal, and a deterministic audit checks every answer before it renders. An answer that fails the audit never appears — the classic chat answers instead.
- **Honest by construction** — the Twin cannot cite an entry it didn't retrieve or a signal it hasn't measured (structurally impossible, not just checked); numbers only appear copied verbatim from your data; a hard week is reflected plainly, never spun. Verified by an adversarial evaluation battery (grounding, tone, false-premise resistance, prompt-injection resistance) that the release had to pass twice consecutively — the recorded runs live in the engine repository.
- **Suggested follow-ups** — the Twin offers up to three next questions after each answer.
- **Free-text questions on every iPhone** — on devices without Apple Intelligence, asking in your own words searches your journal by meaning and answers with your closest entries quoted verbatim, dated, and cited — or says plainly that you haven't written about it. No model, no guessing; the same honest surface also catches any conversational answer the audit rejects.
- **An invitation to the research pilot** — journalers with a few weeks of entries see a single, dismissible card in the Twin tab inviting them to the consented validation study. It appears once, links to the research page, and participation is an explicit, email-based, consent-first process — the app itself still collects nothing.

### Changed
- The classic question-chip chat remains the experience on iOS below 26, on devices without Apple Intelligence, when the model is still preparing, when Twin Brain is switched off in Settings — and for any single answer the audit rejects. Same template answers as before, now served from the evaluation-locked engine copy.
- Settings gains a **Twin Brain** section (only on capable devices): on by default — it adds no new permission or data flow — with a switch back to the classic chat.

### Privacy
- The entire conversation pipeline runs on-device with Apple's system model. Zero network calls; nothing leaves the iPhone; the "Data Not Collected" App Store label is preserved.

### Build
- `MARKETING_VERSION` 1.6.0 → 1.7.0; `CURRENT_PROJECT_VERSION` 20 → 22 (21 = first TestFlight cut; 22 adds the every-device free-text path, the pilot invitation card, and the fallback/diagnostics fixes).
- Engine (DailyVoxTwin): structured `GroundedTwinAnswer` contract + 14-rule deterministic `AnswerAudit`, Foundation-Models pipeline with per-turn constrained citation schema, three read-only evidence tools, and the new TwinEval `--suite brain` gate (passed 2×: raw honesty 95.3%, fallback 4.7%, zero injection leaks).

## [1.6.0] — 2026-07-19

### Added
- **Semantic memory** — your Twin can find an entry by meaning, not just keywords. On-device sentence embeddings (Apple NLEmbedding, no shipped model bytes) index every entry for similarity search. Search works best with a full phrase.
- **A first learned trait** — the Twin's openness estimate now comes from a small on-device model trained on real, consented human writing, not keyword ratios. It shrinks toward a neutral prior until your diary is deep enough to speak, and it never claims more confidence than it earned in evaluation.
- **Predictions now say how sure they are** — every Twin prediction carries an honest confidence (tentative / moderate / strong), derived from how much history backs it and how strong the pattern is. No prediction pretends to be an oracle.
- **Your Day (Ambient), off by default** — DailyVox can read the kind of photos you took and the music you reached for, on-device, and turn each into a one-line note ("mostly trail photos", "reached for calm music"). Every note waits in a review-and-discard queue; nothing reaches your Twin until you keep it. Only derived labels are ever produced — your photos and audio never leave this iPhone. (v1.5.5 Ambient Signals.)
- **Spoken Words** — teach DailyVox names and uncommon words it keeps mis-hearing (a child's name, say). It listens for them on every recording, so a correction sticks instead of coming back wrong. Stays on this iPhone.
- **Sharper transcription on iOS 26** — entries transcribe with Apple's new SpeechAnalyzer where available (markedly lower word-error rate on sustained speech), with the current recognizer as the fallback on earlier iOS. Still fully on-device.

### Changed
- **iCloud sync is now off by default for new installs**, matching the "your entries live on this iPhone" promise. Existing installs that were already syncing keep syncing — nobody's data silently stops.

### Fixed
- Twin Resolution questions no longer truncate to a single line — the full question shows.
- Whole-entry sentiment now reads every paragraph, not just the first.

### Privacy
- Ambient signals (photos, music) are analyzed entirely on-device and produce only derived labels; new Photos and Media Library permissions are opt-in and off by default. The "Data Not Collected" App Store label is preserved.

### Build
- `MARKETING_VERSION` 1.5.0 → 1.6.0; `CURRENT_PROJECT_VERSION` 19 → 20.
- Engine (DailyVoxTwin): semantic memory index, embedding trait heads (bundled openness head), per-prediction confidence, prosody/voice-biomarker foundation, and new TwinEval suites (entities NER, retrieval, prosody) — all with measured, honest ceilings.

## [1.5.0] — 2026-07-04

### Added
- **Body Twin — the Twin gains a body.** With your permission, DailyVox reads five signals on this iPhone (sleep, morning HRV, resting heart rate, steps, mindful minutes) and freezes a small snapshot alongside each entry, tagged with your activity context (at rest / in motion) so a walk is never mistaken for a feeling
- **Review before your Twin learns**: every captured signal waits in a review queue — *Keep* folds it into your Twin, *Let go* deletes it. Nothing reaches the Twin without your eyes on it. This gate is the foundation every future passive signal will flow through
- **Body card** on the Twin tab: maturity (warming up → learning → ready), moments kept, and signals waiting
- **Body whisper** on the Today screen: one calm line of context before you speak ("Slept 5h 20m. Take a breath.")
- **Body & Mood insights**: honest correlations (sleep vs mood, steps vs mood) that appear only when there's enough data — patterns, never prescriptions
- **Settings → Health**: master toggle, per-signal toggles, and "Wipe all health snapshots"
- **Twin Resolution**: answer a few quick questions and see how well your Twin already knows you — "your Twin knows you N%," measured, not claimed
- **Native Liquid Glass tab bar** on iOS 26 (warm classic bar preserved on earlier iOS)

### Privacy
- Health signals stay on this iPhone: never uploaded, never in iCloud/CloudKit, excluded from device backups. They leave the device only inside your encrypted export, locked with your key
- Per-signal opt-outs filter *before* the HealthKit read — disabled signals are never queried
- The widget extension has zero health access

### Fixed
- **Widgets finally count**: the widget extension shipped without the Core Data model, so every counter (entries, streak, stars, today's entry) rendered zero forever regardless of data — the model is now bundled with the widget and all surfaces populate
- The Twin's stress-triggers answer no longer calls a data gap "actually a good sign" — an empty trigger map means the Twin needs more entries, and now it says exactly that
- The Twin tab can rest: the constellation now animates without keeping the run loop busy, honors Reduce Motion, and pauses cleanly during UI tests (screenshot runs dropped from ~17 minutes to seconds)
- Dark-theme legibility on the new Today cards

### Research
- **Join the pilot**: a new invitation in Settings links to getdailyvox.com/research — a small consented study measuring how well the Twin's estimates agree with how you see yourself. Display-only: the app still collects and transmits nothing
- Privacy policy gains an explicit Health data section

### Build
- `MARKETING_VERSION` 1.4.1 → 1.5.0
- `CURRENT_PROJECT_VERSION` 18 → 19
- HealthKit entitlement + Health/Motion usage descriptions added to the app target only
- `NSHealthUpdateUsageDescription` added (upload validation requires it whenever `requestAuthorization(toShare:read:)` is referenced, even read-only with an empty share set); the string states plainly that DailyVox never writes to Apple Health

## [1.4.1] — 2026-07-04

### Added
- **Voice-first onboarding — "Speak your first star"**: the final onboarding step invites you to record your first entry by voice; your own words become your first real star in the constellation (typing and skipping remain available)
- Optional **Name step** in onboarding so the Twin can greet you personally

### Changed
- Onboarding redesigned in the warm ivory-light style; message-step titles no longer truncate
- Rating prompt: first ask moved from entry 5 to entry 3, plus a second natural moment after your first share
- App Store listing: anchored keyword field (`mood tracker`, `digital twin`), refreshed copy, and fresh screenshots at current device resolutions

### Fixed
- Widget entry counters showing stale counts
- Star Birth Live Activity firing repeatedly after a single entry

### Build
- `MARKETING_VERSION` 1.4.0 → 1.4.1
- `CURRENT_PROJECT_VERSION` 17 → 18

## [1.4.0] — 2026-06-19

### Changed
- **Warm Look**: calm sage-and-gold palette across every screen; the Digital Twin promoted to the center of the app
- Refined recording screen and onboarding; compact audio player on entries; welcome replayable from Settings
- Polish and fixes throughout — still free, still 100% on-device

### Build
- `MARKETING_VERSION` 1.3.5 → 1.4.0
- `CURRENT_PROJECT_VERSION` 15 → 17 (build 16 was rejected in App Review for leftover HealthKit/Motion Info.plist keys with no corresponding code; both keys removed in build 17)

## [1.3.5] — 2026-05-27

### Added
- **New app icon variants**: iOS 18 dark-mode icon (golden mic on warm charcoal) and tinted (monochrome) silhouette to complement the sage-green default
- **Dynamic Island — Recording timer**: live elapsed time and waveform render in the compact pill, expanded view, and Lock Screen banner while you record. Counts up past the 42-second soft target so you can speak as long as you need
- **Dynamic Island — Star birth**: a brief celebratory Live Activity ("A new star appeared in your sky") fires the moment an entry saves, then auto-dismisses
- **Dynamic Island — Streak tracker (opt-in)**: pin your current `★ Day N` streak to the Dynamic Island and Lock Screen. Enable from Settings → Live Activities; ends automatically if the streak breaks or you toggle off
- **Constellation Lock Screen widget**: Canvas-rendered mini constellation, one star per recent entry, coloured by mood. Available as accessoryRectangular, accessoryCircular, and accessoryInline
- New `LiveActivityManager` centralises all ActivityKit lifecycle (start / throttled updates at 2 Hz / end / auth checks)
- New shared `LiveActivityAttributes.swift` defining `RecordingActivityAttributes`, `StarBirthActivityAttributes`, `StreakActivityAttributes`

### Changed
- Recording copy softened from "Speak for 42 seconds" to "42 seconds — or longer" / "as long as you need" in TodayView, DigitalTwinView, and ConstellationView. The recording timer never had a hard cap; this aligns the framing with reality
- `Info.plist` now declares `NSSupportsLiveActivities` and `NSSupportsLiveActivitiesFrequentUpdates`

### Build
- `MARKETING_VERSION` 1.3.0 → 1.3.5
- `CURRENT_PROJECT_VERSION` 14 → 15
- Widget Extension target (`DailyVoxWidgets`) added — the existing `SolynWidget/` code finally compiles into a shipping binary

## [1.3.0] — 2026-05-24

### Added
- **Constellation Metaphor**: Every journal entry becomes a star in your inner sky. The Digital Twin tab now features a real-time Canvas-based constellation visualization with mood-colored stars, connection lines, nebulae, and a central core star
- **Celestial Onboarding**: 5-page premium onboarding with star-birth animation, planet system (Mind/Heart/Voice/Graph orbiting planets), aurora insights visualization, shield constellation for privacy, and "Name your planets" intention mapping (Mercury, Venus, Mars, Jupiter, Saturn)
- **Focused Zero-State**: First-time users see a single focused screen — "What's on your mind?" with a pulsing mic button — instead of cluttered cards
- **Digital Twin Introduction**: First-time Twin tab shows a guided 4-step timeline (You speak → Stars appear → Twin learns → Always private) with an empty sky preview
- **Star Field Particles**: 60+ ambient star particles behind all onboarding pages
- **ConstellationView.swift**: New Canvas-based 60fps constellation renderer with deterministic star positioning, mood colors, and maturity scaling

### Changed
- **Ivory Theme as Default**: Warm ivory background (#FAF8F5), sage green accent (#5B7C6B), terracotta secondary (#C4956A), warm gold highlights (#D4A547)
- **SF Rounded Typography**: All headlines use `.design(.rounded)` for warmth
- **20pt Continuous Corners**: Every card uses `RoundedRectangle(cornerRadius: 20, style: .continuous)`
- **Warm Shadows**: Cards have warm shadows (`0.04 opacity, 12pt radius`)
- **Recording UI**: Warm coral timer, sage-to-gold waveform bars, ambient glow on mic button, "Speaking... tap when you're done"
- **Processing State**: "A new star is forming..." replaces generic spinner
- **First Entry Celebration**: "Your first star — your constellation has begun"
- **Tab Bar**: Record (mic.circle.fill), Journal (book.closed.fill), Insights (sparkle.magnifyingglass), Twin (star.circle.fill), Settings (gearshape.fill)
- **Themes Simplified**: 4 themes (System, Ivory, Light, Dark) replacing 8 — committed to the DailyVox identity
- **All Emojis Removed**: Every UI emoji replaced with premium SF Symbols
- **WarmBackground Gradient**: Subtle radial warm gradient on all daily-use screens (like cream-colored paper)
- **Constellation Language Throughout**: "Your inner sky", "your first star", "add a star to today's sky", "your constellation grows"

### Website
- **Full Celestial Redesign**: Dark hero with constellation Canvas, warm ivory body, sage/gold/terracotta palette, Nunito + DM Mono fonts
- **Digital Twin Vision Section**: "Your Digital Twin is the most accurate mirror of yourself that has ever existed"
- **35+ New/Rewritten Blog Posts**: Pillar pages for voice journal, AI journal, private journal, free journal queries
- **GEO Optimization**: Answer-first paragraphs, FAQPage schema, extraction-ready SVO sentences
- **Newsletter Signup**: Buttondown integration on landing page and pillar posts
- **RSS Feed**: 20-post feed for crawler discovery
- **Press Page**: Facts, story, data points for journalists
- **/facts Page**: Standalone quotable data points for LLM citation

## [1.2.1] — 2026-05-21

### Added
- **Emotional Onboarding**: New 5th onboarding page — "What brings you here?" with selectable intention cards (Track thoughts, Understand emotions, Build a habit, Remember my life, Create my Digital Twin)
- **Life Area Auto-Tagging**: Entries automatically tagged with life areas (Work, Health, Relationships, Growth, Family, Creativity) shown as colored pills in Timeline
- **Intent-Based Reminders**: Morning / Midday / Evening presets with purpose-driven descriptions ("Start your day with clarity", "Reset and reflect", "Unwind and look back") plus Custom time option
- **First Entry Celebration**: Special moment after your very first journal entry — "Your Digital Twin just learned something new about you"
- **Monthly Summaries**: Timeline section headers now show entry count and total word count per month

### Improved
- **Warmer Processing State**: Replaced generic spinner with phased messages ("Listening to your words..." → "Understanding your thoughts..." → "Your Twin is learning...") and pulsing animation
- **"Just 42 seconds" Nudge**: Welcome card and empty state now frame journaling as a 42-second commitment — because 42 is the answer to life, the universe, and everything

## [1.2.0] — 2026-05-21

### Added
- **Ask Your Twin**: Chat with your Digital Twin — ask about mood patterns, personality, journaling habits
- **Shareable Personality Cards**: Beautiful cards optimized for Instagram Stories (1080x1920) and Twitter/X (1200x675)
- **Smarter Review Prompts**: Milestone-based App Store rating requests (at 5, 15, 40 entries) with 90-day cooldown

## [1.1.0] — 2026-03-26

### Added
- **Twin Predictions**: Mood forecasting, trigger anticipation, temporal pattern detection
- **Shareable Personality Card**: Visual snapshot of your Digital Twin profile
- **Weekly Insight Cards**: Shareable summaries of your weekly emotional journey
- **Improved NLP**: Better keyword extraction with refined text processing

## [1.0.0] — 2026-03-23

### Added
- Voice journaling with fully on-device transcription (Apple Speech framework)
- Digital Twin: on-device personality model (communication style, emotional signature, knowledge graph)
- Mood tracking with automatic sentiment analysis (NLTagger)
- Smart insights and pattern detection
- Biometric security (Face ID / Touch ID)
- Photo attachments (up to 5 per entry)
- 8 themes (System, Light, Sage, Lavender, Rose, Ocean, Warm, Dark)
- Encrypted exports (PDF, JSON, Markdown, CSV, AES-256-GCM backup)
- Optional iCloud sync
- Home Screen & Lock Screen widgets
- Siri Shortcuts via AppIntents
- Journaling goals with weekly targets and milestone celebrations
- Full iPad support with adaptive layouts
