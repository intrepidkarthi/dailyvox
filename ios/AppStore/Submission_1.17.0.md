# App Store Connect — DailyVox 1.17.0 (build 52)

The rating ask and two deep links (`dailyvox://seal`, `dailyvox://record`).
Branch `release/ios-1.17.0`, cut from main with #199 merged. Store side: the
category move and the new EN/DE listing from the 29 Dec ASO pack. Fields not
listed are unchanged. metadata.json holds the same text.

Counts by script (Python `len`). Paste only what is inside a fence.

## 1. Version and build

| Field | Value |
|---|---|
| Version | **1.17.0** (new version) |
| Build | **52** (not uploaded yet) |
| Minimum iOS | unchanged |
| New permissions, entitlements, data types | none (a URL scheme, `dailyvox`, is new in Info.plist) |
| CloudKit | no schema change |

## 2. App Information (not per version, but goes live with this version's review)

| Field | Value |
|---|---|
| Primary category | **Productivity** (was Health & Fitness) |
| Secondary category | **Lifestyle** (was Productivity) |

## 3. en-US

Name unchanged: `DailyVox: Voice Journal Diary`

**Subtitle**
```
Private Time Capsule & Mood
```

*(27 characters.)*

**Keywords** (January term `resolution`; first version after January: `audio,tracker,lock,speech,text,transcribe,future,self,letter,reflection,offline,prompt,daily,log`)
```
audio,tracker,lock,speech,text,transcribe,future,self,letter,reflection,offline,prompt,resolution
```

*(97 characters.)*

**Promotional Text** (evergreen; until about 8 Jan the live version keeps the New Year line)
```
Talk for a minute and your iPhone writes the entry. Transcribed on the phone, no account. Seal an entry until a date you pick and it stays hidden until then.
```

*(157 characters.)*

**What's New**
```
A small update.

- DailyVox asks for a rating less often, and at better moments: after your 3rd and 15th entries and your first sealed entry. Never while you're recording, and never right after something didn't work.
- Two new links for Shortcuts or anywhere you can open a link: dailyvox://seal opens a typed entry with the Seal options ready, and dailyvox://record opens Speak. The microphone never starts on its own.
```

*(419 characters.)*

**Description** (new opening, Christmas theme line removed, closing line added)
```
DailyVox is a free voice journal for iPhone and iPad. Talk for a minute and the phone writes the entry down.
Transcription runs on the device, so there is no account and no server. The App Store privacy label reads "Data Not Collected".
New: seal an entry until a date you pick. It stays hidden in your journal until then.

YOUR VOICE, YOUR DIARY
Record your thoughts naturally. DailyVox transcribes on-device with Apple's speech recognition: no servers, no uploads. Your voice never leaves your phone.

SPEAK IN YOUR LANGUAGE
The app comes in, and listens to, English, German, Spanish, French, Italian and Brazilian Portuguese, transcribed on your phone. Mood reading and Twin insights are richest in English and are being extended. Pick the language you speak in Settings. It can differ from the app's language, and some languages need a one-time download from Apple. Where DailyVox can't read a language well yet, it stays quiet instead of guessing.

IT TALKS BACK
Speak and get something back. In English: a short reflection on what you said, and a suggested mood you can change with one tap. In every language: a new question each day, your own words brought back a week later ("A week ago you said…"), this day in earlier years, and a weekly recap. From your third entry, early signals show when you usually speak and which words keep coming back.

CAN'T TALK RIGHT NOW?
Tap "I can't talk right now" and type instead. It counts exactly like a spoken entry.

YOUR DIGITAL TWIN
As you journal, DailyVox maps the patterns in your life:
- Personal World Map: people, places and topics you mention, and how they connect
- Mood Trends: how your mood shifts across mornings, evenings, weekdays and weekends
- Writing Patterns: when you journal, how much, and how consistently
- Top Themes: the subjects that come up most

ASK YOUR TWIN
Ask anything in your own words, in English, Spanish, French, German or Italian. On iPhones with Apple Intelligence, your Twin answers with Apple's on-device model, grounded in your entries and citing the exact entries it drew from. On every other iPhone, your question searches the journal and answers with your closest entries, quoted and dated. If you haven't talked about it, DailyVox says so instead of guessing. The whole conversation happens on this iPhone.

MEMORY & YOUR DAY
- Search by meaning (English for now): find an entry by what you meant, not the exact words.
- Your Day, off by default: the kind of photos you took and music you played become one-line notes you keep or let go. Photos and audio never leave this iPhone.

YOUR BODY, YOUR CONTEXT
With your permission, the Body Twin keeps a small snapshot of sleep, heart and activity from Apple Health beside each entry. Every signal waits for your review before your Twin sees it. Health data is never uploaded, never in iCloud, and can be wiped anytime in Settings > Health.

SHARE YOUR SKY, NEVER YOUR WORDS
At nights 7, 21 and 42 you can share a Story picture of your constellation. It shows how many nights you've kept, never your words, names or moods.

RICH JOURNALING
- Audio playback with scrubbing and speed control (0.5x-2x)
- Search and filter your entire history; streaks and goals
- Mood tagging, starred entries, weekly summaries
- Export to PDF, JSON, Markdown, CSV, or plain text
- Home and Lock Screen widgets, and your words live in the Dynamic Island while you speak

MAKE IT YOURS
Six color themes in Settings > Appearance. Light, Dark, Auto, or Sunset, which follows the real sunset where you are.

SECURITY & PRIVACY
- Face ID / Touch ID app lock
- Password-protected encrypted backups (AES-256-GCM)
- Optional iCloud sync, off by default. Encrypted by Apple, and end-to-end only with Advanced Data Protection
- No accounts, no tracking, no analytics, no ads
- No third-party servers, ever

BUILT FOR CONSISTENCY
Daily reminders, weekly goals, and a streak where one rest day a week doesn't break the run.

Free. No account. Say tonight's entry.
```

*(3969 characters.)*

## 4. de-DE

Name unchanged: `DailyVox: Sprachtagebuch`

**Untertitel**
```
Audio-Tagebuch & Zeitkapsel
```

*(27 characters.)*

**Keywords** (Januar: `vorsätze`; danach `reflexion`) — 100 bytes
```
privat,stimmung,stimmungstagebuch,journal,sprachnotizen,sprachmemo,diktieren,vorsätze,brief,zukunft
```

*(99 characters.)*

**Werbetext** (ab ca. 8. Januar)
```
Sprich eine Minute, dein iPhone schreibt den Eintrag. Transkribiert auf dem Gerät, ohne Konto. Versiegle einen Eintrag bis zu einem Datum deiner Wahl.
```

*(150 characters.)*

**Neuerungen**
```
Ein kleines Update.

- DailyVox fragt seltener nach einer Bewertung, und nur in passenden Momenten: nach deinem 3. und 15. Eintrag und nach deinem ersten versiegelten Eintrag. Nie während einer Aufnahme und nie direkt, nachdem etwas nicht geklappt hat.
- Zwei neue Links für Kurzbefehle oder überall, wo sich ein Link öffnen lässt: dailyvox://seal öffnet einen getippten Eintrag mit den Optionen zum Versiegeln, dailyvox://record öffnet „Sprechen“. Das Mikrofon startet nie von selbst.
```

*(485 characters.)*

**Beschreibung**
```
DailyVox ist ein kostenloses Sprachtagebuch für iPhone und iPad. Du sprichst eine Minute, dein iPhone schreibt den Eintrag. Die Transkription läuft auf dem Gerät, deshalb gibt es kein Konto und keinen Server.

NEU: VERSIEGELN
Versiegle einen Eintrag für einen Monat, sechs Monate, ein Jahr oder bis zu einem Datum deiner Wahl. Bis dahin bleibt er in deinem Journal verborgen. Er ist versteckt, nicht verschlüsselt: Du kannst ihn nach einer Bestätigung auch vorher öffnen.

SPRECHEN ODER TIPPEN
Jeder Eintrag lässt sich sprechen oder tippen. Beides zählt gleich.
DailyVox hört auf Deutsch zu. Manche Sprachen brauchen einmalig einen Download von Apple.

EINE STIMMUNG PRO TAG
Ein Tipp genügt für den täglichen Stimmungs-Check-in. Daraus entsteht „Dein Jahr“, ein Kalender mit einem Feld pro Tag.

FRAG DEINEN TWIN
Stell deinem Tagebuch eine Frage. „Frag deinen Twin“ antwortet aus deinen eigenen Einträgen, auf diesem iPhone. Der Digital Twin erkennt Muster in deinen Stimmungen, ebenfalls nur auf dem Gerät.
Einige Twin-Funktionen, darunter die vorgeschlagene Stimmung und der Stimmungsverlauf, gibt es vorerst nur auf Englisch.

PRIVAT, UND DU KANNST ES PRÜFEN
- Das Datenschutzetikett im App Store lautet „Keine Daten erfasst“
- Kein Konto, keine Server
- Die Seite „Datenschutz-Check“ zeigt, direkt vom iPhone gelesen, wo deine Stimme und deine Einträge liegen
- App-Sperre mit Face ID oder Touch ID
- iCloud-Synchronisierung zwischen deinen Apple-Geräten, optional
- Eine verschlüsselte Backup-Datei bringt dein Tagebuch auf ein anderes Telefon

DRANBLEIBEN
Erinnerungen ans Tagebuchschreiben und Wochenziele, wenn du sie willst.

Was es nicht gibt: keine Web-, Mac- oder Windows-App, und keine Synchronisierung zwischen iPhone und Android.

Kostenlos. Ohne Konto. Sag heute Abend deinen ersten Eintrag.
```

*(1807 characters.)*

## 5. es-ES, fr-FR, it, pt-BR

Only What's New changes. Unreviewed machine drafts, in metadata.json under each
language's `whats_new`. If App Store Connect copies 1.16.0's What's New into
the new version, replace it: that text describes 1.16.

## 6. Screenshots

Unchanged in this version. The new 10-frame English set is not fully exported
(frames 02, 05, 07, 09, 10 missing). Screenshots can be replaced on this version
before submitting, or on the live version later without a new build.

## 7. Review notes

Paste `ReviewNotes_1.17.0.md`.

## 8. In-App Event

"Seal your 2027 resolution" was submitted without a deep link and is in review.
Leave it as is. `dailyvox://seal` only exists once 1.17.0 is live, so it can be
used for a later event, not this one.
