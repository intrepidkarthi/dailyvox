# App Store Connect — DailyVox 1.16.0 (build 51)

Mood check-in and "Your year", Settings > Privacy check, and time capsules
("Seal it"). Branch `release/ios-1.16.0`, cut from `release/ios-1.15.0` (themes
included, because 1.15 is in review and not on main yet). Target: build in
December, submit in January. Everything below is what changes in App Store
Connect. Fields not listed are unchanged.

> **The de, es, fr, it and pt-BR copy (store and in-app strings) are unreviewed
> machine drafts**, as in 1.14.0 and 1.15.0 (in-app strings are marked
> `needs_review`).

> **BLOCKER: deploy the CloudKit schema to Production before release.** This
> build adds the record type **`CD_MoodCheckIn`** and the field **`CD_opensOn`**
> on `CD_DiaryEntry`. Run a DEBUG build on a device signed into iCloud with
> Settings > iCloud Sync on (`initializeCloudKitSchema` runs at launch), then in
> the CloudKit Console (team `9W3J36YT29`, container `iCloud.com.dailyvox.app`)
> check both exist in Development and **Deploy Schema Changes** to Production.
> Without it, check-ins and seal dates silently never sync.

Counts were measured by script (Python `len`, Unicode characters), not by eye.
Paste only what is inside a fence.

---

## 1. Version and build

| Field | Value |
|---|---|
| Version | **1.16.0** (new version — create it in ASC) |
| Build | **51** |
| Minimum iOS | 17.0 (unchanged) |
| Export compliance | `ITSAppUsesNonExemptEncryption = false` is already in Info.plist |
| New listing languages | none (same six as 1.15.0) |
| Xcode | built and tested with Xcode 26.3. The release after 1.15 must be built with Xcode 27 before April 2027 |

---

## 2. What's New and Promotional Text, per language

### en-US — English (U.S.)

**What's New in This Version** (4,000 max)

```
A mood check-in, your year in colour, a privacy check, and time capsules.

NEW
- Check in your mood with one tap on the Speak screen, no recording needed. One per day; tap another to change it.
- Your year: every day of the year in the colour of the mood you chose. Tap a day to see its check-in and entries.
- Settings > Privacy check: facts read from your iPhone, such as where your entries live, whether iCloud Sync is on and when it last synced, and the permissions you have given.
- Seal it: keep an entry as a time capsule for 1 month, 6 months, 1 year or a day you pick. Until then it is a locked card in your Journal and nothing in the app reads it. On the day, it comes back on the Speak screen. You can open it early.

FIXED
- The iCloud Sync note no longer says only you can access your data. It now says what is true: encrypted by Apple, end-to-end only with Advanced Data Protection.
```

*(896 of 4,000 characters.)*

**Promotional Text** (170 max)

```
New: a one-tap mood check-in, your year in colour, a privacy check of facts from your iPhone, and time capsules for your future self. Speak, and it stays on your iPhone.
```

*(169 of 170 characters.)*

### de-DE — German

**What's New in This Version** (4,000 max)

```
Stimmungs-Check-in, dein Jahr in Farbe, ein Datenschutz-Check und Zeitkapseln.

NEU
- Halte deine Stimmung mit einem Tipp auf dem Sprechen-Bildschirm fest, ganz ohne Aufnahme. Einmal pro Tag; tippe eine andere an, um sie zu ändern.
- Dein Jahr: jeder Tag des Jahres in der Farbe der Stimmung, die du gewählt hast. Tippe auf einen Tag, um Check-in und Einträge zu sehen.
- Einstellungen > Datenschutz-Check: Fakten, die von deinem iPhone gelesen werden, etwa wo deine Einträge liegen, ob die iCloud-Synchronisierung an ist und wann zuletzt synchronisiert wurde, und welche Berechtigungen du erteilt hast.
- Versiegeln: Bewahre einen Eintrag als Zeitkapsel auf, für 1 Monat, 6 Monate, 1 Jahr oder bis zu einem Tag deiner Wahl. Bis dahin ist er eine verschlossene Karte in deinem Tagebuch, und nichts in der App liest ihn. An dem Tag erscheint er wieder auf dem Sprechen-Bildschirm. Du kannst ihn auch früher öffnen.

BEHOBEN
- Der Hinweis zur iCloud-Synchronisierung sagt nicht mehr, dass nur du auf deine Daten zugreifen kannst. Er sagt jetzt, was stimmt: von Apple verschlüsselt, Ende-zu-Ende nur mit erweitertem Datenschutz.
```

*(1,125 of 4,000 characters.)*

**Promotional Text** (170 max)

```
Neu: Stimmungs-Check-in mit einem Tipp, dein Jahr in Farbe, ein Datenschutz-Check mit Fakten von deinem iPhone und Zeitkapseln. Du sprichst, alles bleibt auf dem iPhone.
```

*(169 of 170 characters.)*

### es-ES — Spanish (Spain)

**What's New in This Version** (4,000 max)

```
Registro de ánimo, tu año en color, una revisión de privacidad y cápsulas del tiempo.

NOVEDADES
- Registra tu estado de ánimo con un toque en la pantalla Hablar, sin grabar nada. Uno al día; toca otro para cambiarlo.
- Tu año: cada día del año con el color del estado de ánimo que elegiste. Toca un día para ver su registro y sus apuntes.
- Ajustes > Revisión de privacidad: datos leídos de tu iPhone, como dónde viven tus apuntes, si la sincronización con iCloud está activada y cuándo se sincronizó por última vez, y los permisos que has dado.
- Sellar: guarda un apunte como cápsula del tiempo durante 1 mes, 6 meses, 1 año o hasta el día que elijas. Hasta entonces es una tarjeta cerrada en tu Diario y nada en la app lo lee. Ese día vuelve a la pantalla Hablar. Puedes abrirlo antes.

CORREGIDO
- La nota de la sincronización con iCloud ya no dice que solo tú puedes acceder a tus datos. Ahora dice lo que es cierto: cifrado por Apple, de extremo a extremo solo con la protección de datos avanzada.
```

*(1,004 of 4,000 characters.)*

**Promotional Text** (170 max)

```
Novedad: registro de ánimo con un toque, tu año en color, una revisión de privacidad con datos de tu iPhone y cápsulas del tiempo. Habla, y todo se queda en tu iPhone.
```

*(167 of 170 characters.)*

### fr-FR — French

**What's New in This Version** (4,000 max)

```
Humeur du jour, ton année en couleurs, une vérification de confidentialité et des capsules temporelles.

NOUVEAU
- Note ton humeur d'un geste sur l'écran Parler, sans rien enregistrer. Une par jour ; touche une autre humeur pour la changer.
- Ton année : chaque jour de l'année dans la couleur de l'humeur que tu as choisie. Touche un jour pour voir son humeur et ses entrées.
- Réglages > Vérification de confidentialité : des faits lus sur ton iPhone, comme l'endroit où sont tes entrées, si la synchronisation iCloud est activée et quand elle a eu lieu, et les autorisations que tu as accordées.
- Sceller : garde une entrée comme capsule temporelle pour 1 mois, 6 mois, 1 an ou jusqu'au jour de ton choix. D'ici là, c'est une carte verrouillée dans ton Journal et rien dans l'app ne la lit. Le jour venu, elle revient sur l'écran Parler. Tu peux l'ouvrir plus tôt.

CORRIGÉ
- La note de synchronisation iCloud ne dit plus que toi seul peux accéder à tes données. Elle dit ce qui est vrai : chiffré par Apple, de bout en bout uniquement avec la protection avancée des données.
```

*(1,079 of 4,000 characters.)*

**Promotional Text** (170 max)

```
Nouveau : l'humeur du jour en un geste, ton année en couleurs, une vérification de confidentialité et des capsules temporelles. Tout reste sur ton iPhone.
```

*(154 of 170 characters.)*

### it — Italian

**What's New in This Version** (4,000 max)

```
Umore in un tocco, il tuo anno a colori, una verifica privacy e capsule del tempo.

NOVITÀ
- Registra il tuo umore con un tocco nella schermata Parla, senza registrare nulla. Uno al giorno; tocca un altro umore per cambiarlo.
- Il tuo anno: ogni giorno dell'anno nel colore dell'umore che hai scelto. Tocca un giorno per vedere la registrazione e le voci.
- Impostazioni > Verifica privacy: fatti letti dal tuo iPhone, come dove stanno le tue voci, se la sincronizzazione iCloud è attiva e quando è avvenuta l'ultima volta, e i permessi che hai concesso.
- Sigilla: conserva una voce come capsula del tempo per 1 mese, 6 mesi, 1 anno o fino al giorno che scegli. Fino ad allora è una scheda chiusa nel tuo Diario e niente nell'app la legge. Quel giorno torna nella schermata Parla. Puoi aprirla prima.

CORRETTO
- La nota sulla sincronizzazione iCloud non dice più che solo tu puoi accedere ai tuoi dati. Ora dice ciò che è vero: crittografato da Apple, end-to-end solo con la protezione avanzata dei dati.
```

*(1,006 of 4,000 characters.)*

**Promotional Text** (170 max)

```
Novità: l'umore in un tocco, il tuo anno a colori, una verifica privacy con fatti letti dal tuo iPhone e capsule del tempo. Parli, e tutto resta sul tuo iPhone.
```

*(160 of 170 characters.)*

### pt-BR — Portuguese (Brazil)

**What's New in This Version** (4,000 max)

```
Registro de humor, seu ano em cores, uma verificação de privacidade e cápsulas do tempo.

NOVIDADES
- Registre seu humor com um toque na tela Falar, sem gravar nada. Um por dia; toque em outro para trocar.
- Seu ano: cada dia do ano na cor do humor que você escolheu. Toque em um dia para ver o registro e as entradas.
- Ajustes > Verificação de privacidade: fatos lidos do seu iPhone, como onde ficam suas entradas, se a sincronização do iCloud está ativada e quando sincronizou pela última vez, e as permissões que você deu.
- Lacrar: guarde uma entrada como cápsula do tempo por 1 mês, 6 meses, 1 ano ou até o dia que você escolher. Até lá, ela é um cartão trancado no seu Diário e nada no app a lê. No dia, ela volta na tela Falar. Você pode abrir antes.

CORRIGIDO
- A nota da sincronização do iCloud não diz mais que só você pode acessar seus dados. Agora diz o que é verdade: criptografado pela Apple, de ponta a ponta só com a Proteção Avançada de Dados.
```

*(962 of 4,000 characters.)*

**Promotional Text** (170 max)

```
Novidade: registro de humor com um toque, seu ano em cores, uma verificação de privacidade com fatos do seu iPhone e cápsulas do tempo. Você fala, e tudo fica no iPhone.
```

*(169 of 170 characters.)*

---

## 3. Screenshots

Unchanged for 1.16.0 in the store sets. Candidate frames for a later update
(check-in on Speak, Your year, Privacy check, a sealed card) were captured
during development; adding them needs no new build.

---

## 4. App Review Information → Notes

Replace the existing notes with the full contents of
`ios/AppStore/ReviewNotes_1.16.0.txt` (3,949 of 4,000 characters). It explains
the check-in and Your year, the Privacy check page, that a sealed entry is
hidden and not encrypted until its date, the iCloud wording fix, and names the
CloudKit additions (`CD_MoodCheckIn`, `CD_opensOn`).

**Demo account:** none required. No accounts exist.

---

## 5. Fields that do NOT change

| Field | Why it stays |
|---|---|
| Name, Subtitle, Keywords, Description (all six languages) | Unchanged (a "mood tracker" keyword pass can follow once the feature is live) |
| Category, Age Rating, Price | Unchanged |
| **App Privacy ("Data Not Collected")** | Still correct: check-ins and seal dates are stored on the device and, only if the user turns on iCloud Sync, in their own iCloud |

---

## 6. Pre-submit checklist

1. [ ] **CloudKit Production schema** has `CD_MoodCheckIn` (fields `CD_id`, `CD_day`, `CD_mood`, `CD_createdAt`, `CD_updatedAt`) and `CD_DiaryEntry.CD_opensOn`. Verify in the Console, not by assumption.
2. [ ] **Build 51** is the one attached (`CURRENT_PROJECT_VERSION` = 51 in all 8 places).
3. [ ] **Upgrade pass on a device**: install 1.15.0 (50) with entries, upgrade to 51, entries intact; check in a mood; seal a typed entry and a recording.
4. [ ] **Sync pass** (two devices, Sync on): a check-in and a sealed entry arrive on the other device; the sealed one shows as a locked card there too.
5. [ ] **Time capsule**: seal for a picked date of tomorrow; next morning a notification (if allowed) and the card on Speak; also "Open early" from the Journal.
6. [ ] **Privacy check** in Light and Dark, Default and one other theme; every fact reads true on that device (Sync off and on).
7. [ ] **One pass in each language**: the check-in card, Your year, the Seal sheet and the Privacy check page fit and read naturally.
8. [ ] **Review notes** replaced with `ReviewNotes_1.16.0.txt` (§4).
9. [ ] **Engine:** no engine change in this release.

---

## 7. Order of operations

1. Deploy the CloudKit schema to Production (above)
2. Merge the release PR into `main` after the device pass
3. Archive build 51; Organizer → Distribute App → App Store Connect
4. Create 1.16.0 in ASC; attach build 51
5. Paste What's New (and, if wanted, Promotional Text) in all six languages (§2)
6. Replace Review Notes (§4)
7. Submit
