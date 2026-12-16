import SwiftUI
import CoreData
import WidgetKit
import DailyVoxTwinEngine
#if os(iOS)
import UIKit
#endif

struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dvTheme) private var theme
    @Environment(\.managedObjectContext) private var viewContext
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @ObservedObject private var reminderManager = ReminderManager.shared
    @ObservedObject private var twinVoice = TwinVoiceService.shared
    @ObservedObject private var lockManager = AppLockManager.shared
    @ObservedObject private var themeManager = ThemeManager.shared
    @ObservedObject private var goalManager = GoalManager.shared
    @ObservedObject private var bodyTwinManager = BodyTwinManager.shared
    @ObservedObject private var twin = DigitalTwinEngine.shared
    @ObservedObject private var healthKit = HealthKitService.shared
    @ObservedObject private var pendingSnapshots = PendingSnapshotQueue.shared

    @FetchRequest(
        sortDescriptors: [NSSortDescriptor(keyPath: \DiaryEntry.date, ascending: true)],
        animation: .default)
    private var entries: FetchedResults<DiaryEntry>

    @State private var showPermissionDeniedAlert = false
    @State private var showShareReceipt = false
    @State private var speakingLanguageLabel = SettingsView.currentSpeakingLanguageLabel()
    /// Which preset row shows as selected.
    ///
    /// This was plain `@State` seeded to "evening" and never read from the
    /// manager — so a reminder actually scheduled for 7:00 AM still drew the
    /// tick beside Evening, on every launch. It is DERIVED from the scheduled
    /// time now, with the @State kept only to hold "custom", which is the one
    /// state no time can imply.
    @State private var customPresetChosen = false

    // Export states
    @State private var showExportSheet = false
    @State private var selectedYear: Int?
    @State private var selectedMonth: Int?
    @State private var selectedExportPeriod: ExportPeriod = .yearly
    @State private var selectedPaperSize: PDFPaperSize = .a4
    @State private var starredOnly: Bool = false
    @State private var isExporting = false
    @State private var exportURL: URL?
    @State private var exportError: String?

    // Author info for PDF export
    @AppStorage("authorName") private var authorName: String = ""
    @AppStorage("authorDescription") private var authorDescription: String = ""
    @AppStorage("iCloudSyncEnabled") private var iCloudSyncEnabled: Bool = true
    @AppStorage("pilotLabelingEnabled") private var pilotLabelingEnabled: Bool = false
    /// `SkyShareOffer.enabledKey`. On by default.
    @AppStorage("offerMilestoneShares") private var offerMilestoneShares: Bool = true
    // Read once per Settings visit; generated on first read and fixed after.
    @State private var participantCode: String = ResearchParticipant.code()
    @State private var participantCodeCopied = false

    enum ExportPeriod: String, CaseIterable, Identifiable {
        case monthly = "Monthly"
        case quarterly = "Quarterly"
        case yearly = "Yearly"

        var id: String { rawValue }

        /// What the picker says. The raw value is only an identity.
        var title: String {
            switch self {
            case .monthly: return String(localized: "Monthly", comment: "Settings > Backup & Export, PDF: export period choice. One word, about 10 characters.")
            case .quarterly: return String(localized: "Quarterly", comment: "Settings > Backup & Export, PDF: export period choice. One word, about 10 characters.")
            case .yearly: return String(localized: "Yearly", comment: "Settings > Backup & Export, PDF: export period choice. One word, about 10 characters.")
            }
        }
    }

    // Storage states
    @State private var audioStorageBytes: Int64 = 0
    @State private var photoStorageBytes: Int64 = 0
    @State private var databaseStorageBytes: Int64 = 0
    @State private var isCalculatingStorage = false
    @State private var showDeleteAudioConfirm = false
    @State private var showDeletePhotosConfirm = false
    @State private var showDeleteAllConfirm = false

    // Health states
    @State private var showWipeHealthConfirm = false
    @State private var isRequestingHealthAccess = false

    // Custom vocabulary
    @ObservedObject private var vocabulary = CustomVocabulary.shared
    @State private var newVocabularyTerm = ""

    // Ambient signals (v1.5.5)
    @ObservedObject private var ambient = AmbientSignalManager.shared
    @ObservedObject private var ambientQueue = PendingAmbientSignalQueue.shared
    @State private var showAmbientReview = false

    // Twin Brain (v1.7 Foundation Models)
    @ObservedObject private var twinBrain = TwinBrainManager.shared

    var body: some View {
        Form {
            Group {
            // Spec §2.8 puts the Data Shield ledger first: the strongest claim
            // this app makes, itemised, and every line checkable in Android or
            // iOS Settings rather than taken on trust.
            dataShieldSection
            // Daily-use preferences next; PDF export lives with its sibling
            // backup/export tools near the bottom instead of greeting the
            // user with a "Your name" field as the first thing in Settings.
            appearanceSection
            journalingGoalSection
            speakingLanguageSection
            vocabularySection
            liveActivitiesSection
            securitySection
            dailyReminderSection
            sharingSection
            storageSection
            iCloudSection
            healthSection
            ambientSection
            twinBrainSection
            twinVoiceSection
            privacySection
            researchSection
            exportSection
            backupSection
            aboutSection
            #if DEBUG
            developerSection
            #endif
        }
            .grilleRowBackground()
        }
        .scrollContentBackground(.hidden)
        .background(themeManager.backgroundColor.ignoresSafeArea())
        .onAppear { calculateStorage() }
        .navigationTitle("Settings")
        // Settings is presented as a SHEET from the Speak tab, and had no Done
        // button — so once you had scrolled past the fifteenth section there
        // was nothing on screen that said how to leave. Swipe-to-dismiss is a
        // gesture, not an affordance.
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button("Done") { dismiss() }
            }
        }
        .alert("Notifications Disabled", isPresented: $showPermissionDeniedAlert) {
            #if os(iOS)
            Button("Open Settings") {
                if let url = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(url)
                }
            }
            #endif
            Button("OK", role: .cancel) { }
        } message: {
            Text("Please enable notifications for DailyVox in Settings to receive daily reminders.")
        }
        .alert("Export error", isPresented: Binding(
            get: { exportError != nil },
            set: { if !$0 { exportError = nil } }
        )) {
            Button("OK", role: .cancel) { }
        } message: {
            Text(exportError ?? "")
        }
        .sheet(item: Binding(
            get: { exportURL.map { IdentifiableURL(url: $0) } },
            set: { if $0 == nil { exportURL = nil } }
        )) { item in
            #if os(iOS)
            ShareSheet(activityItems: [item.url])
            #else
            Text("PDF export is available on iOS.")
            #endif
        }
    }

    // MARK: - Sections

    @ViewBuilder
    private var exportSection: some View {
        Section(header: Text("Export"), footer: Text("Your name and description will appear on the cover page of exported PDFs.")) {
            TextField("Your name", text: $authorName)
            TextField("Description (optional)", text: $authorDescription)

            if years.isEmpty {
                Text("No entries to export yet.")
                    .foregroundColor(.secondary)
            } else {
                Picker("Period", selection: $selectedExportPeriod) {
                    ForEach(ExportPeriod.allCases) { period in
                        Text(period.title).tag(period)
                    }
                }

                let yearBinding = Binding<Int>(
                    get: { selectedYear ?? years.last ?? Calendar.current.component(.year, from: Date()) },
                    set: { selectedYear = $0 }
                )

                Picker("Year", selection: yearBinding) {
                    ForEach(years, id: \.self) { year in
                        Text(String(year)).tag(year)
                    }
                }

                if selectedExportPeriod == .monthly {
                    let monthBinding = Binding<Int>(
                        get: { selectedMonth ?? currentMonth },
                        set: { selectedMonth = $0 }
                    )

                    Picker("Month", selection: monthBinding) {
                        ForEach(1...12, id: \.self) { month in
                            Text(monthName(month)).tag(month)
                        }
                    }
                } else if selectedExportPeriod == .quarterly {
                    let quarterBinding = Binding<Int>(
                        get: { selectedMonth ?? currentQuarter },
                        set: { selectedMonth = $0 }
                    )

                    Picker("Quarter", selection: quarterBinding) {
                        Text("Q1 (Jan - Mar)").tag(1)
                        Text("Q2 (Apr - Jun)").tag(2)
                        Text("Q3 (Jul - Sep)").tag(3)
                        Text("Q4 (Oct - Dec)").tag(4)
                    }
                }

                Picker("Paper size", selection: $selectedPaperSize) {
                    ForEach(PDFPaperSize.allCases) { size in
                        Text(size.rawValue).tag(size)
                    }
                }

                Toggle("Only starred entries", isOn: $starredOnly)

                Button {
                    generatePDF()
                } label: {
                    HStack {
                        Text("Export as PDF")
                        Spacer()
                        if isExporting {
                            ProgressView()
                        } else {
                            Image(systemName: "square.and.arrow.up")
                        }
                    }
                }
                .disabled(isExporting)
            }
        }
    }

    /// The Data Shield ledger.
    ///
    /// It used to print "0 \u{00B7} EVER" and "no networking code of any kind" as
    /// constants, on a screen that also carries an iCloud Sync toggle. Two of
    /// those three things could not be true at once. A ledger that cannot be
    /// falsified is not a ledger, it is a slogan \u{2014} so every row here now reads
    /// the state it is describing.
    @ViewBuilder
    private var dataShieldSection: some View {
        Section {
            // 1.16: the page of live facts behind this ledger.
            NavigationLink(value: SettingsRoute.privacyCheck) {
                HStack(spacing: DS.Space.sm) {
                    Image(systemName: "checklist")
                        .font(.dv(.body))
                        .foregroundColor(theme.linkColor)
                        .frame(width: 28)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Privacy check")
                            .foregroundColor(theme.textColor)
                        Text("Facts read from this iPhone, now")
                            .font(.dsCaption)
                            .foregroundColor(theme.secondaryTextColor)
                    }
                }
                .frame(minHeight: 44)
            }
            .accessibilityIdentifier("privacyCheckRow")
            LabeledContent("Your words, off this phone") {
                Text(iCloudSyncEnabled && PersistenceController.isCloudAvailable
                     ? "YOUR ICLOUD ONLY" : "NEVER")
                    .font(.dv(size: 12, weight: .semibold, design: .monospaced))
                    .foregroundColor(iCloudSyncEnabled && PersistenceController.isCloudAvailable
                                     ? themeManager.goldText : DS.Palette.sage)
            }
            LabeledContent("Transcription") {
                Text("ON DEVICE")
                    .font(.dv(size: 12, weight: .semibold, design: .monospaced))
                    .foregroundColor(theme.linkColor)
            }
            LabeledContent("DailyVox servers") {
                Text("NONE EXIST")
                    .font(.dv(size: 12, weight: .semibold, design: .monospaced))
                    .foregroundColor(theme.linkColor)
            }
            LabeledContent("Encryption at rest") {
                Text("AES-256")
                    .font(.dv(size: 12, weight: .semibold, design: .monospaced))
                    .foregroundColor(themeManager.secondaryTextColor)
            }
            Button {
                showShareReceipt = true
            } label: {
                Label("Share this as a receipt", systemImage: "square.and.arrow.up")
                    .font(.dv(size: 14, weight: .semibold, design: .rounded))
                    .foregroundColor(themeManager.goldText)
            }
        } header: {
            Text("Data Shield")
        } footer: {
            Text(dataShieldFooter)
        }
        .sheet(isPresented: $showShareReceipt) {
            ShareSheetView()
        }
    }

    /// Says the same thing either way \u{2014} DailyVox has nowhere to send anything
    /// \u{2014} but stops short of claiming nothing moves when the user has asked
    /// iCloud to move it.
    private var selectedReminderPreset: String {
        if customPresetChosen { return "custom" }
        let c = Calendar.current.dateComponents([.hour, .minute], from: reminderManager.reminderTime)
        switch (c.hour ?? -1, c.minute ?? -1) {
        case (7, 0):   return "morning"
        case (12, 30): return "midday"
        case (20, 0):  return "evening"
        default:       return "custom"
        }
    }

    /// The same fact as `dataShieldFooter`, said shorter — this section sits
    /// far below it and is read on its own.
    private var privacyFooter: String {
        iCloudSyncEnabled && PersistenceController.isCloudAvailable
            ? String(localized: "iCloud Sync is on, so your entries are copied to your own iCloud account. Encrypted by Apple; end-to-end only with Advanced Data Protection.", comment: "Settings > Privacy & Security: section footer while iCloud Sync is on. 'iCloud Sync' is the name of the setting above; 'Advanced Data Protection' is Apple's feature name in the target language. Keep the claim exact: without Advanced Data Protection, Apple holds the keys.")
            : String(localized: "Your thoughts are yours alone. iCloud Sync is off, so nothing leaves this device.", comment: "Settings > Privacy & Security: section footer while iCloud Sync is off. 'iCloud Sync' is the name of the setting above.")
    }

    private var dataShieldFooter: String {
        let base = String(localized: "Speech is transcribed by this iPhone; no recording and no transcript is ever sent to DailyVox, because there is no DailyVox server to send it to. Permissions used: microphone, speech, notifications.", comment: "Settings > Data Shield: section footer, first part. A second sentence about iCloud follows after a space. Every privacy claim must stay exact.")
        guard iCloudSyncEnabled && PersistenceController.isCloudAvailable else {
            return base + " " + String(localized: "Nothing leaves this device.", comment: "Settings > Data Shield: section footer, the sentence after the transcription promise while iCloud Sync is off.")
        }
        return base + " " + String(localized: "iCloud Sync is ON, so your entries are copied to your own iCloud account \u{2014} Apple's, not ours. Turn it off below and this device stops talking to anything.", comment: "Settings > Data Shield: section footer, the sentence after the transcription promise while iCloud Sync is on. 'iCloud Sync' is the setting's name; ON is emphasised in upper case.")
    }

    /// One row. The choices live on their own page, so Settings stays a list
    /// of settings rather than a gallery.
    private var appearanceSection: some View {
        Section {
            NavigationLink(value: SettingsRoute.appearance) {
                HStack(spacing: DS.Space.sm) {
                    Image(systemName: "paintpalette")
                        .font(.dv(.body))
                        .foregroundColor(theme.linkColor)
                        .frame(width: 28)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Appearance")
                            .foregroundColor(theme.textColor)
                        Text(verbatim: "\(themeManager.themeID.displayName) · \(themeManager.selectedTheme.label)")
                            .font(.dsCaption)
                            .foregroundColor(theme.secondaryTextColor)
                    }
                    Spacer()
                    ThemeDots(palette: themeManager.themeID.palette)
                }
                .frame(minHeight: 44)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("Appearance")
            .accessibilityValue(String(localized: "\(themeManager.themeID.displayName) theme, \(themeManager.selectedTheme.label) mode", comment: "Settings: VoiceOver value of the Appearance row. First placeholder: the colour theme's name ('Winter'). Second: the light/dark mode's name ('Auto', 'Light', 'Dark' or 'Sunset')."))
            .accessibilityAddTraits(.isButton)
        }
    }

    @ViewBuilder
    private var journalingGoalSection: some View {
        Section {
            Toggle("Enable weekly goal", isOn: $goalManager.isEnabled)

            if goalManager.isEnabled {
                Stepper("Target: \(goalManager.weeklyTarget) entries/week", value: $goalManager.weeklyTarget, in: 1...7)

                Toggle("Notify when goal reached", isOn: $goalManager.notifyOnGoal)
            }
        } header: {
            Text("Journaling Goal")
        } footer: {
            Text("Set a weekly journaling target to build a consistent habit.")
        }
    }

    /// B-6: the language DailyVox listens in, separate from the app's language.
    private var speakingLanguageSection: some View {
        Section {
            NavigationLink {
                SpeakingLanguageView()
                    .onDisappear { speakingLanguageLabel = Self.currentSpeakingLanguageLabel() }
            } label: {
                HStack {
                    Text("Language you speak",
                         comment: "Settings row: opens the picker for the language DailyVox listens in.")
                    Spacer()
                    Text(speakingLanguageLabel)
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                }
            }
        } footer: {
            Text(SpeakingLanguage.explainerCopy)
        }
    }

    /// "Automatic" or the chosen language's name.
    static func currentSpeakingLanguageLabel() -> String {
        guard let chosen = SpeakingLanguage.chosenIdentifier else {
            return String(localized: "Automatic",
                          comment: "Language you speak: follow the iPhone's own language.")
        }
        return SpeakingLanguage.displayName(of: Locale(identifier: chosen))
    }

    private var vocabularySection: some View {
        Section {
            HStack {
                TextField("Add a name or word", text: $newVocabularyTerm)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.words)
                    .onSubmit(addVocabularyTerm)
                Button(action: addVocabularyTerm) {
                    Image(systemName: "plus.circle.fill")
                }
                .disabled(newVocabularyTerm.trimmingCharacters(in: .whitespaces).isEmpty)
            }
            ForEach(vocabulary.terms, id: \.self) { term in
                Text(term)
            }
            .onDelete { vocabulary.remove(at: $0) }
        } header: {
            Text("Spoken Words")
        } footer: {
            Text("Names and uncommon words that transcription keeps getting wrong — like a child's name. DailyVox will listen for these on every recording, so a correction sticks instead of coming back wrong. Stays on this iPhone.")
        }
    }

    private func addVocabularyTerm() {
        let term = newVocabularyTerm
        newVocabularyTerm = ""
        vocabulary.add(term)
    }

    private var ambientSection: some View {
        Section {
            Toggle("Photo context", isOn: Binding(
                get: { ambient.photoSignalsEnabled },
                set: { newValue in
                    if newValue {
                        Task { _ = await ambient.enablePhotoSignals() }
                    } else {
                        ambient.photoSignalsEnabled = false
                    }
                }
            ))
            Toggle("Music mood", isOn: Binding(
                get: { ambient.musicSignalsEnabled },
                set: { newValue in
                    if newValue {
                        Task { _ = await ambient.enableMusicSignals() }
                    } else {
                        ambient.musicSignalsEnabled = false
                    }
                }
            ))
            if ambientQueue.count > 0 {
                Button {
                    showAmbientReview = true
                } label: {
                    HStack {
                        Text("Review waiting signals")
                        Spacer()
                        Text("\(ambientQueue.count)")
                            .foregroundColor(.secondary)
                    }
                }
            }
        } header: {
            Text("Your Day (Ambient)")
        } footer: {
            Text("On-device only. DailyVox reads the kind of photos you took and the music you reached for, turns them into a one-line note, and holds it for you to keep or let go — nothing reaches your Twin until you say so. Only derived labels are ever produced; your photos and audio never leave this iPhone. Off by default.")
        }
        .sheet(isPresented: $showAmbientReview) {
            AmbientReviewView()
        }
    }

    // MARK: - Twin Brain (v1.7 Foundation Models)

    /// Absent entirely on iOS < 26 and on hardware that can't run Apple
    /// Intelligence — no dead toggle to explain (healthSection pattern).
    /// Default ON where available: this gates no new permission or data flow;
    /// Read replies aloud using an installed system voice. Personal Voice is deliberately not
    /// used: it carries the user's real accent but costs a ~30-minute enrollment the app cannot
    /// do for them, so this ships with voices already on the device and asks nothing.
    @ViewBuilder
    private var twinVoiceSection: some View {
        Section {
            Toggle("Read replies aloud", isOn: $twinVoice.isEnabled)

            if twinVoice.isEnabled {
                Picker("Voice", selection: $twinVoice.voiceIdentifier) {
                    Text("Match my region").tag("")
                    ForEach(twinVoice.availableVoices, id: \.identifier) { v in
                        Text(twinVoice.label(for: v)).tag(v.identifier)
                    }
                }

                Button {
                    twinVoice.isSpeaking ? twinVoice.stop() : twinVoice.preview()
                } label: {
                    Label(twinVoice.isSpeaking ? "Stop" : "Hear a sample",
                          systemImage: twinVoice.isSpeaking ? "stop.circle" : "play.circle")
                        .font(.dv(.caption))
                }
            }
        } header: {
            Text("Twin Voice")
        } footer: {
            Text("Your Twin can read its replies out loud using a voice already on this iPhone. Pick a regional voice if it sounds closer to you — synthesis happens on this device and nothing is uploaded. Off by default.")
        }
    }

    /// the toggle is a kill-switch back to the classic template chat.
    @ViewBuilder
    private var twinBrainSection: some View {
        if twinBrain.isSupportedHere {
            Section {
                Toggle("Conversational answers", isOn: $twinBrain.enabled)

                switch twinBrain.status {
                case .modelNotReady:
                    Label("Apple Intelligence is still preparing the on-device model — DailyVox switches automatically when it's ready.",
                          systemImage: "hourglass")
                        .font(.dv(.caption))
                        .foregroundColor(.secondary)
                case .appleIntelligenceOff:
                    #if os(iOS)
                    Button {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    } label: {
                        Label("Turn on Apple Intelligence in Settings", systemImage: "gear")
                            .font(.dv(.caption))
                    }
                    #endif
                default:
                    EmptyView()
                }
            } header: {
                Text("Twin Brain")
            } footer: {
                Text("Ask Your Twin answers in your own words, grounded in your entries and citing the ones it drew from. Runs entirely on this iPhone with Apple's on-device model — zero network calls, nothing leaves the device. Turning it off keeps free-text questions working through journal search, without the conversational model.")
            }
        }
    }

    @ViewBuilder
    private var liveActivitiesSection: some View {
        Section {
            Toggle("Show streak in Dynamic Island", isOn: Binding(
                get: { UserDefaults.standard.bool(forKey: kStreakLiveActivityEnabledKey) },
                set: { newValue in
                    UserDefaults.standard.set(newValue, forKey: kStreakLiveActivityEnabledKey)
                    Task { @MainActor in
                        if newValue {
                            let streak = currentStreak(in: viewContext)
                            let total = totalEntryCount(in: viewContext)
                            let hasToday = streak > 0 && hasEntryToday(in: viewContext)
                            LiveActivityManager.shared.refreshStreakActivity(
                                streak: streak,
                                hasEntryToday: hasToday,
                                totalEntries: total
                            )
                        } else {
                            LiveActivityManager.shared.endStreakActivity()
                        }
                    }
                }
            ))
        } header: {
            Text("Live Activities")
        } footer: {
            Text("Pin your current journaling streak to the Dynamic Island and Lock Screen. The recording timer and new-star celebration appear automatically when you record.")
        }
    }

    @ViewBuilder
    private var securitySection: some View {
        Section(header: Text("Security")) {
            Toggle("Enable Face ID", isOn: $lockManager.isEnabled)

            if lockManager.isEnabled {
                Text("DailyVox will require \(lockManager.biometryTypeName) or your device passcode to open.")
                    .font(.dv(.caption))
                    .foregroundColor(.secondary)
            }

            if !lockManager.biometricsAvailable {
                Text("Your device will use your passcode to unlock DailyVox.")
                    .font(.dv(.caption))
                    .foregroundColor(.secondary)
            }
        }
    }

    @ViewBuilder
    private var dailyReminderSection: some View {
        Section {
            Toggle("Remind me to record", isOn: Binding(
                get: { reminderManager.isEnabled },
                set: { newValue in
                    if newValue {
                        reminderManager.requestPermissionIfNeeded { granted in
                            if granted {
                                reminderManager.isEnabled = true
                            } else {
                                showPermissionDeniedAlert = true
                            }
                        }
                    } else {
                        reminderManager.isEnabled = false
                    }
                }
            ))

            if reminderManager.isEnabled {
                ReminderPresetRow(
                    icon: "sunrise",
                    title: String(localized: "reminder.preset.morning", defaultValue: "Morning", comment: "Settings > Daily Reminder: preset name, 7:00. One word, about 10 characters."),
                    time: LocaleFormat.clockTime(hour: 7, minute: 0),
                    intent: String(localized: "Start your day with clarity", comment: "Settings > Daily Reminder: line under the Morning preset. About 30 characters."),
                    isSelected: selectedReminderPreset == "morning"
                ) {
                    customPresetChosen = false
                    applyReminderPreset(hour: 7, minute: 0)
                }

                ReminderPresetRow(
                    icon: "sun.max",
                    title: String(localized: "Midday", comment: "Settings > Daily Reminder: preset name, 12:30. One word, about 10 characters."),
                    time: LocaleFormat.clockTime(hour: 12, minute: 30),
                    intent: String(localized: "Reset and reflect", comment: "Settings > Daily Reminder: line under the Midday preset. About 30 characters."),
                    isSelected: selectedReminderPreset == "midday"
                ) {
                    customPresetChosen = false
                    applyReminderPreset(hour: 12, minute: 30)
                }

                ReminderPresetRow(
                    icon: "moon.stars",
                    title: String(localized: "reminder.preset.evening", defaultValue: "Evening", comment: "Settings > Daily Reminder: preset name, 20:00. One word, about 10 characters."),
                    time: LocaleFormat.clockTime(hour: 20, minute: 0),
                    intent: String(localized: "Unwind and look back", comment: "Settings > Daily Reminder: line under the Evening preset. About 30 characters."),
                    isSelected: selectedReminderPreset == "evening"
                ) {
                    customPresetChosen = false
                    applyReminderPreset(hour: 20, minute: 0)
                }

                ReminderPresetRow(
                    icon: "slider.horizontal.3",
                    title: String(localized: "Custom", comment: "Settings > Daily Reminder: preset that lets the user pick a time. One word, about 10 characters."),
                    time: nil,
                    intent: String(localized: "Pick your own time", comment: "Settings > Daily Reminder: line under the Custom preset. About 30 characters."),
                    isSelected: selectedReminderPreset == "custom"
                ) {
                    customPresetChosen = true
                }

                if selectedReminderPreset == "custom" {
                    DatePicker(
                        "Reminder time",
                        selection: Binding(
                            get: { reminderManager.reminderTime },
                            set: { reminderManager.reminderTime = $0 }
                        ),
                        displayedComponents: .hourAndMinute
                    )
                }

                // Off by default: a notification is shown on the lock screen,
                // and a journal says nothing there unless asked to. The
                // explanation is part of the toggle so it is read with it.
                Toggle(isOn: $reminderManager.includesPastLine) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Include a line from your past in reminders")
                        Text("Quotes a few words you said a week ago. Reminders show on your lock screen, so anyone who sees your phone can read them.")
                            .font(.dv(.caption))
                            .foregroundColor(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
        } header: {
            Text("Daily Reminder")
        } footer: {
            Text("DailyVox sends one gentle notification each day at your chosen time.")
        }
    }

    private var sharingSection: some View {
        Section {
            Toggle(isOn: $offerMilestoneShares) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Offer to share milestones", comment: "Settings toggle: whether Today offers, once each at nights 7, 21 and 42, to share a picture of the sky.")
                    Text("At nights 7, 21 and 42, once each, Today offers a picture of your sky.", comment: "Settings: explanation under the Offer to share milestones toggle. Keep the numbers 7, 21 and 42.")
                        .font(.dv(.caption))
                        .foregroundColor(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        } header: {
            Text("Sharing", comment: "Settings section header.")
        } footer: {
            Text("The picture never includes your words, names or moods. It is made on this iPhone and only goes where you send it from the share sheet.", comment: "Settings footer for the Sharing section.")
        }
    }

    private func applyReminderPreset(hour: Int, minute: Int) {
        var components = Calendar.current.dateComponents([.year, .month, .day], from: reminderManager.reminderTime)
        components.hour = hour
        components.minute = minute
        components.second = 0
        if let date = Calendar.current.date(from: components) {
            reminderManager.reminderTime = date
        }
    }

    @ViewBuilder
    private var iCloudSection: some View {
        Section {
            Toggle(isOn: $iCloudSyncEnabled) {
                HStack(spacing: 12) {
                    ZStack {
                        Circle()
                            .fill(iCloudSyncEnabled && PersistenceController.isCloudAvailable ? DS.Palette.sage.opacity(0.15) : DS.Palette.inkMute.opacity(0.15))
                            .frame(width: 36, height: 36)
                        Image(systemName: iCloudSyncEnabled && PersistenceController.isCloudAvailable ? "icloud.fill" : "icloud.slash")
                            .font(.dv(.body))
                            .foregroundColor(iCloudSyncEnabled && PersistenceController.isCloudAvailable ? DS.Palette.sage : DS.Palette.inkMute)
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text("iCloud Sync")
                            .font(.dv(.subheadline, weight: .semibold))
                        Text(syncStatusText)
                            .font(.dv(.caption))
                            .foregroundColor(.secondary)
                    }
                }
            }
            .onChange(of: iCloudSyncEnabled) { _, newValue in
                PersistenceController.shared.setCloudSyncEnabled(newValue)
            }

            if iCloudSyncEnabled && PersistenceController.isCloudAvailable {
                VStack(alignment: .leading, spacing: 8) {
                    HStack(spacing: 8) {
                        Image(systemName: "checkmark.circle.fill")
                            .foregroundColor(DS.Palette.forest)
                            .font(.dv(.caption))
                        Text("Entries sync automatically via your personal iCloud")
                            .font(.dv(.caption))
                            .foregroundColor(.secondary)
                    }
                    HStack(spacing: 8) {
                        Image(systemName: "lock.fill")
                            .foregroundColor(DS.Palette.forest)
                            .font(.dv(.caption))
                        Text("Encrypted by Apple; end-to-end only with Advanced Data Protection")
                            .font(.dv(.caption))
                            .foregroundColor(.secondary)
                    }
                }
                .padding(.vertical, 4)
            }
        } header: {
            Text("iCloud Sync")
        } footer: {
            // 1.16: this said "Only you can access it." Without Advanced Data
            // Protection Apple holds the keys, so that was not true; it now
            // says what the 1.13 sync details already said.
            Text(iCloudSyncEnabled
                 ? (PersistenceController.isCloudAvailable
                    ? String(localized: "Your entries sync through your personal iCloud account. Encrypted by Apple; end-to-end only with Advanced Data Protection.",
                             comment: "Settings > iCloud Sync: section footer when sync is on and iCloud is available. 'Advanced Data Protection' is Apple's feature name in the target language. Keep the claim exact: without it, Apple holds the keys.")
                    : String(localized: "Sign in to iCloud in iOS Settings to enable sync.",
                             comment: "Settings > iCloud Sync: section footer when the user is not signed in to iCloud."))
                 : String(localized: "Sync is off. Your entries are stored only on this device.",
                          comment: "Settings > iCloud Sync: section footer when sync is off."))
        }
    }

    private var syncStatusText: String {
        if !iCloudSyncEnabled {
            return String(localized: "Off — entries stay on this device only", comment: "Settings > iCloud Sync: status line under the toggle when sync is off. About 40 characters.")
        }
        if PersistenceController.isCloudAvailable {
            return String(localized: "Syncing across your devices", comment: "Settings > iCloud Sync: status line under the toggle when sync is on. About 40 characters.")
        }
        return String(localized: "iCloud not available — sign in to enable", comment: "Settings > iCloud Sync: status line when the user is not signed in to iCloud on this iPhone. About 40 characters.")
    }

    @ViewBuilder
    private var healthSection: some View {
        // Absent entirely on devices without HealthKit — no dead toggle to explain.
        if healthKit.isAvailable {
            Section {
                Toggle(isOn: Binding(
                    // Optimistic while the async enable flow runs: isActive
                    // only flips after the Health sheet completes, so without
                    // this the knob the user just flipped ON snaps back to
                    // OFF for the whole permission ask. It reverts naturally
                    // if requestAuthorization throws (flag resets, get falls
                    // back to isActive == false).
                    get: { isRequestingHealthAccess || twin.bodyTwin.isActive },
                    set: { newValue in
                        if newValue {
                            enableBodyTwin()
                        } else {
                            bodyTwinManager.isEnabled = false
                        }
                    }
                )) {
                    HStack(spacing: 12) {
                        ZStack {
                            Circle()
                                .fill(twin.bodyTwin.isActive ? DS.Palette.terracotta.opacity(0.15) : DS.Palette.inkMute.opacity(0.15))
                                .frame(width: 36, height: 36)
                            Image(systemName: "figure.mind.and.body")
                                .font(.dv(.body))
                                .foregroundColor(twin.bodyTwin.isActive ? DS.Palette.terracotta : DS.Palette.inkMute)
                        }
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Body Twin")
                                .font(.dv(.subheadline, weight: .semibold))
                            Text(bodyTwinStatusText)
                                .font(.dv(.caption))
                                .foregroundColor(.secondary)
                        }
                    }
                }
                .disabled(isRequestingHealthAccess)

                if twin.bodyTwin.isActive {
                    HealthSignalToggle(
                        label: String(localized: "Sleep", comment: "Settings > Health: name of a signal Body Twin can read. One word, about 16 characters."),
                        detail: String(localized: "Hours of rest the night before", comment: "Settings > Health: line under 'Sleep'. About 36 characters."),
                        icon: "moon.zzz.fill",
                        color: DS.Palette.sage,
                        isOn: $bodyTwinManager.sleepEnabled
                    )
                    HealthSignalToggle(
                        label: String(localized: "Heart", comment: "Settings > Health: name of a signal Body Twin can read. One word, about 16 characters."),
                        detail: String(localized: "Morning HRV and resting heart rate", comment: "Settings > Health: line under 'Heart'. HRV is heart rate variability; use the abbreviation Apple Health uses in the target language. About 36 characters."),
                        icon: "heart.fill",
                        color: DS.Palette.terracotta,
                        isOn: heartSignalBinding
                    )
                    HealthSignalToggle(
                        label: String(localized: "Steps", comment: "Settings > Health: name of a signal Body Twin can read. One word, about 16 characters."),
                        detail: String(localized: "Steps taken through the day", comment: "Settings > Health: line under 'Steps'. About 36 characters."),
                        icon: "figure.walk",
                        color: DS.Palette.gold,
                        isOn: $bodyTwinManager.stepsEnabled
                    )
                    HealthSignalToggle(
                        label: String(localized: "Mindful Minutes", comment: "Settings > Health: name of a signal Body Twin can read; Apple Health's own name for it in the target language. About 16 characters."),
                        detail: String(localized: "Quiet minutes you set aside", comment: "Settings > Health: line under 'Mindful Minutes'. About 36 characters."),
                        icon: "leaf.fill",
                        color: DS.Palette.forest,
                        isOn: $bodyTwinManager.mindfulEnabled
                    )
                }

                if pendingSnapshots.count > 0 {
                    HStack(spacing: 12) {
                        ZStack {
                            Circle()
                                .fill(DS.Palette.gold.opacity(0.15))
                                .frame(width: 36, height: 36)
                            Image(systemName: "sparkles")
                                .font(.dv(.body))
                                .foregroundColor(DS.Palette.gold)
                        }
                        VStack(alignment: .leading, spacing: 2) {
                            Text(pendingSnapshots.count == 1
                                 ? "1 signal waiting for review"
                                 : "\(pendingSnapshots.count) signals waiting for review")
                                .font(.dv(.subheadline, weight: .semibold))
                            // The Twin tab opens the queue even while Body
                            // Twin is off (BodyTwinCard) — the caption tracks
                            // that so it never points at a door that won't open.
                            Text(twin.bodyTwin.isActive
                                 ? "Your Twin tab holds them — nothing is learned until you tap Keep."
                                 : "Body Twin is off, but the Twin tab still holds them — Keep or Let go anytime.")
                                .font(.dv(.caption))
                                .foregroundColor(.secondary)
                        }
                    }
                    .padding(.vertical, 4)
                }

                Button(role: .destructive) {
                    showWipeHealthConfirm = true
                } label: {
                    Label("Wipe All Health Snapshots", systemImage: "trash")
                }
            } header: {
                Text("Health", comment: "Settings > section header for Apple Health signals. Use Apple's name for Health in the target language. About 12 characters.")
            } footer: {
                // Honest promise: DECISIONS #1's single sanctioned exit path
                // (user-initiated encrypted export, user-held key) is named,
                // so "stays on this iPhone" never over-claims.
                Text("Health signals stay on this iPhone — never synced, and your Twin only learns the ones you approve. The one way they ever leave is inside an encrypted backup you export yourself, locked with your password.")
            }
            .confirmationDialog("Wipe all health snapshots and everything your Twin learned from them? This cannot be undone.",
                                isPresented: $showWipeHealthConfirm, titleVisibility: .visible) {
                Button("Wipe Health Snapshots", role: .destructive) { wipeAllHealthSnapshots() }
                Button("Cancel", role: .cancel) {}
            }
        }
    }

    private var bodyTwinStatusText: String {
        if isRequestingHealthAccess {
            return String(localized: "Asking Health for permission…", comment: "Settings > Health: status line under Body Twin while the iOS Health permission sheet is up. About 40 characters.")
        }
        return twin.bodyTwin.isActive
            ? String(localized: "Learning what your body felt", comment: "Settings > Health: status line under Body Twin when it is on. About 40 characters.")
            : String(localized: "Off — your Twin learns from your words alone", comment: "Settings > Health: status line under Body Twin when it is off. About 40 characters.")
    }

    /// One switch for both heart signals — HRV and resting rate travel together.
    private var heartSignalBinding: Binding<Bool> {
        Binding(
            get: { bodyTwinManager.hrvEnabled && bodyTwinManager.restingHREnabled },
            set: { newValue in
                bodyTwinManager.hrvEnabled = newValue
                bodyTwinManager.restingHREnabled = newValue
            }
        )
    }

    /// Master-toggle ON path. First time through, this shows Apple's Health
    /// permission sheet; the sheet completing is all read-only HealthKit lets
    /// us know (per-signal grants are invisible by design), so completion
    /// counts as "asked" and the Twin turns on.
    private func enableBodyTwin() {
        guard !isRequestingHealthAccess else { return }
        isRequestingHealthAccess = true
        Task { @MainActor in
            defer { isRequestingHealthAccess = false }
            if !healthKit.isAuthorized {
                do {
                    try await healthKit.requestAuthorization()
                } catch {
                    return // sheet failed to appear — leave the toggle off
                }
            }
            bodyTwinManager.recordAuthorizationRequested()
            bodyTwinManager.isEnabled = true
            // Prime the Motion & Fitness prompt HERE, inside the moment the
            // user chose to connect — the first CMMotionActivity query is
            // what triggers it, and without this pass it would otherwise pop
            // un-contextualized in the middle of their next entry save.
            await ActivityContextDetector.shared.update()
        }
    }

    private func wipeAllHealthSnapshots() {
        bodyTwinManager.wipeAllHealthData()
        HapticManager.shared.entryDeleted()
    }

    @ViewBuilder
    private var privacySection: some View {
        Section {
            HStack(spacing: 12) {
                ZStack {
                    Circle()
                        .fill(DS.Palette.forest.opacity(0.15))
                        .frame(width: 44, height: 44)
                    Image(systemName: "lock.shield.fill")
                        .font(.dv(.title3))
                        .foregroundColor(DS.Palette.forest)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text("Privacy First")
                        .font(.dv(.subheadline, weight: .semibold))
                    Text("Your data is encrypted and private")
                        .font(.dv(.caption))
                        .foregroundColor(.secondary)
                }
            }
            .padding(.vertical, 4)

            VStack(alignment: .leading, spacing: 12) {
                PrivacyInfoRow(
                    icon: "waveform",
                    title: String(localized: "On-Device Transcription", comment: "Settings > Privacy & Security: row title. About 26 characters."),
                    description: String(localized: "Voice converted to text using Apple's speech recognition", comment: "Settings > Privacy & Security: line under 'On-Device Transcription'. About 60 characters.")
                )
                PrivacyInfoRow(
                    icon: "server.rack",
                    title: String(localized: "No Third-Party Servers", comment: "Settings > Privacy & Security: row title. About 26 characters."),
                    description: String(localized: "We never send your data to our servers", comment: "Settings > Privacy & Security: line under 'No Third-Party Servers'. About 60 characters.")
                )
                PrivacyInfoRow(
                    icon: "person.fill.xmark",
                    title: String(localized: "No Account Required", comment: "Settings > Privacy & Security: row title. About 26 characters."),
                    description: String(localized: "No sign-up, no tracking, no analytics", comment: "Settings > Privacy & Security: line under 'No Account Required'. About 60 characters.")
                )
            }
            .padding(.vertical, 8)
        } header: {
            Text("Privacy & Security")
        } footer: {
            // This used to state, unconditionally, "Data syncs only through
            // your personal iCloud" — on a screen whose Data Shield section
            // says "Nothing leaves this device" when sync is off. One of the
            // two was always wrong. Both now read the same setting.
            Text(privacyFooter)
        }
    }

    // A display-only invitation: the app collects nothing, so research
    // recruitment inverts — the invitation stands here, and joining is a
    // choice the user makes in their browser, never a call the app makes.
    private var researchSection: some View {
        Section {
            Link(destination: URL(string: "https://getdailyvox.com/research")!) {
                HStack(spacing: 12) {
                    ZStack {
                        Circle()
                            .fill(DS.Palette.gold.opacity(0.15))
                            .frame(width: 44, height: 44)
                        Image(systemName: "testtube.2")
                            .font(.dv(.title3))
                            .foregroundColor(DS.Palette.gold)
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Join the research pilot")
                            .font(.dv(.subheadline, weight: .semibold))
                            .foregroundColor(.primary)
                        Text("Help measure how well the Twin knows you")
                            .font(.dv(.caption))
                            .foregroundColor(.secondary)
                    }
                    Spacer()
                    Image(systemName: "arrow.up.right")
                        .font(.dv(.caption, weight: .semibold))
                        .foregroundColor(.secondary)
                }
                .padding(.vertical, 4)
            }

            Toggle(isOn: $pilotLabelingEnabled) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Label my entries after recording")
                        .font(.dv(.subheadline, weight: .semibold))
                    Text("For pilot participants — a one-tap feeling check after each recording")
                        .font(.dv(.caption))
                        .foregroundColor(.secondary)
                }
            }
            .tint(DS.Palette.gold)

            if pilotLabelingEnabled {
                // The study code goes on the consent form and rides every
                // export, so it is shown where the export is — and copyable,
                // because hand-copying six characters is where typos come from.
                HStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Participant code")
                            .font(.dv(.subheadline, weight: .semibold))
                        Text(participantCode)
                            .font(.dv(.body, design: .monospaced))
                            .foregroundColor(.secondary)
                            .textSelection(.enabled)
                    }
                    Spacer()
                    Button {
                        #if canImport(UIKit)
                        UIPasteboard.general.string = participantCode
                        #endif
                        participantCodeCopied = true
                    } label: {
                        Label(participantCodeCopied ? "Copied" : "Copy",
                              systemImage: participantCodeCopied ? "checkmark" : "doc.on.doc")
                            .font(.dv(.caption, weight: .semibold))
                    }
                    .buttonStyle(.bordered)
                    .tint(DS.Palette.gold)
                }
                .accessibilityElement(children: .combine)

                Button {
                    exportResearchData()
                } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "square.and.arrow.up")
                            .font(.dv(.subheadline))
                            .foregroundColor(DS.Palette.gold)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Export research data")
                                .font(.dv(.subheadline, weight: .semibold))
                                .foregroundColor(.primary)
                            Text("Your labeled entries as JSON — you choose where it goes")
                                .font(.dv(.caption))
                                .foregroundColor(.secondary)
                        }
                    }
                }
            }
        } footer: {
            Text("Opens getdailyvox.com. Taking part is voluntary and consented; nothing about your journal is collected or transmitted by the app. Self-labels stay on this phone until you export and share them yourself, under the pilot consent covering research and model-training use.")
        }
    }

    private func exportResearchData() {
        do {
            exportURL = try BackupService.shared.exportResearchJSON(entries: Array(entries))
        } catch {
            exportError = String(localized: "Research export failed: \(error.localizedDescription)",
                                 comment: "Settings > Research pilot: alert message under 'Export error'. The placeholder is iOS's own error description, already in the user's language.")
        }
    }

    @ViewBuilder
    private var backupSection: some View {
        Section {
            NavigationLink {
                BackupExportView(entries: Array(entries))
            } label: {
                HStack(spacing: 12) {
                    ZStack {
                        Circle()
                            .fill(DS.Palette.terracotta.opacity(0.15))
                            .frame(width: 36, height: 36)
                        Image(systemName: "square.and.arrow.up")
                            .font(.dv(.subheadline))
                            .foregroundColor(DS.Palette.terracotta)
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Export Data")
                            .font(.dv(.subheadline, weight: .semibold))
                        Text("JSON, Text, Markdown, CSV")
                            .font(.dv(.caption))
                            .foregroundColor(.secondary)
                    }
                }
            }

            NavigationLink {
                ImportBackupView()
            } label: {
                HStack(spacing: 12) {
                    ZStack {
                        Circle()
                            .fill(DS.Palette.sage.opacity(0.15))
                            .frame(width: 36, height: 36)
                        Image(systemName: "square.and.arrow.down")
                            .font(.dv(.subheadline))
                            .foregroundColor(theme.linkColor)
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Import Backup")
                            .font(.dv(.subheadline, weight: .semibold))
                        Text("Restore from JSON backup")
                            .font(.dv(.caption))
                            .foregroundColor(.secondary)
                    }
                }
            }
        } header: {
            Text("Backup & Export")
        } footer: {
            Text("Export your diary for safekeeping or import a previous backup.")
        }
    }

    @ViewBuilder
    private var storageSection: some View {
        Section {
            if isCalculatingStorage {
                HStack {
                    Text("Calculating...")
                    Spacer()
                    ProgressView()
                }
            } else {
                StorageRow(label: String(localized: "Audio Recordings", comment: "Settings > Storage: row naming what uses space on the iPhone, with its size on the right. About 20 characters."), bytes: audioStorageBytes, icon: "waveform", color: DS.Palette.sage)
                // Shown only when there is something to report. Photo
                // attachment is withheld (FeatureFlags.photoAttachments), but
                // anyone who attached photos before still needs to see what
                // they are using — hiding a storage figure is not the same as
                // hiding a button.
                if photoStorageBytes > 0 || FeatureFlags.photoAttachments {
                    StorageRow(label: String(localized: "Photos", comment: "Settings > Storage: row naming what uses space on the iPhone, with its size on the right. About 20 characters. Photos attached to entries."), bytes: photoStorageBytes, icon: "photo", color: DS.Palette.terracotta)
                }
                StorageRow(label: String(localized: "Database", comment: "Settings > Storage: row naming what uses space on the iPhone, with its size on the right. About 20 characters. The entries themselves (text and metadata)."), bytes: databaseStorageBytes, icon: "cylinder", color: DS.Palette.gold)

                HStack {
                    Text("Total")
                        .fontWeight(.semibold)
                    Spacer()
                    Text(formatBytes(audioStorageBytes + photoStorageBytes + databaseStorageBytes))
                        .fontWeight(.semibold)
                        .foregroundColor(.primary)
                }

                Button(role: .destructive) {
                    showDeleteAudioConfirm = true
                } label: {
                    Label("Clear Audio Recordings", systemImage: "waveform.slash")
                }
                .disabled(audioStorageBytes == 0)

                Button(role: .destructive) {
                    showDeletePhotosConfirm = true
                } label: {
                    Label("Clear Photos", systemImage: "photo.on.rectangle.angled")
                }
                .disabled(photoStorageBytes == 0)

                Button(role: .destructive) {
                    showDeleteAllConfirm = true
                } label: {
                    Label("Delete All Entries & Media", systemImage: "trash")
                }
            }
        } header: {
            HStack {
                Text("Storage")
                Spacer()
                Button {
                    calculateStorage()
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.dv(.caption))
                        // A bare caption glyph is roughly a 16pt target.
                        .frame(width: 44, height: 44, alignment: .trailing)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Recalculate storage")
            }
        } footer: {
            Text("Audio and photos are stored on-device only. iCloud syncs text entries only.")
        }
        .confirmationDialog("Delete all audio recordings? Your text entries are kept.",
                            isPresented: $showDeleteAudioConfirm, titleVisibility: .visible) {
            Button("Delete Audio", role: .destructive) { deleteAllAudio() }
            Button("Cancel", role: .cancel) {}
        }
        .confirmationDialog("Delete all photos? Your text entries are kept.",
                            isPresented: $showDeletePhotosConfirm, titleVisibility: .visible) {
            Button("Delete Photos", role: .destructive) { deleteAllPhotos() }
            Button("Cancel", role: .cancel) {}
        }
        .confirmationDialog("Delete ALL entries and media? This cannot be undone.",
                            isPresented: $showDeleteAllConfirm, titleVisibility: .visible) {
            Button("Delete Everything", role: .destructive) { deleteAllData() }
            Button("Cancel", role: .cancel) {}
        }
    }

    // MARK: - Storage Deletion

    private func deleteAllAudio() {
        Self.clearDirectory(name: "Recordings")  // i18n-ignore: folder name on disk
        HapticManager.shared.entryDeleted()
        calculateStorage()
    }

    private func deleteAllPhotos() {
        Self.clearDirectory(name: "Photos")  // i18n-ignore: folder name on disk
        HapticManager.shared.entryDeleted()
        calculateStorage()
    }

    /// Deletes every entry (propagating to iCloud) plus all on-device media.
    private func deleteAllData() {
        Self.deleteEverything(in: viewContext)
        calculateStorage()
    }

    /// Every entry and every mood check-in (propagating to iCloud), the
    /// derived indexes, pending reminders and all on-device media. Shared by
    /// Storage and the Privacy check page.
    static func deleteEverything(in viewContext: NSManagedObjectContext) {
        // 1.16: check-ins are journal data too.
        for checkIn in MoodCheckIns.everything(in: viewContext) { viewContext.delete(checkIn) }
        let fetch: NSFetchRequest<DiaryEntry> = DiaryEntry.fetchRequest()
        if let all = try? viewContext.fetch(fetch) {
            let deletedIds = all.compactMap { $0.id }
            for entry in all { viewContext.delete(entry) }
            try? viewContext.save()
            // "Delete all data" has to mean the derived indexes too, or search
            // and the entity graph keep answering from entries that are gone.
            for id in deletedIds {
                SemanticSearchManager.shared.removeEntry(id: id)
                DigitalTwinEngine.shared.forgetEntry(id.uuidString)
            }
            // Nor the reminders: one armed to quote an entry would otherwise
            // still put its words on the lock screen.
            ReminderManager.shared.refresh(in: viewContext)
        }
        try? viewContext.save()
        ReminderManager.shared.rearmCapsules(in: viewContext)
        Self.clearDirectory(name: "Recordings")  // i18n-ignore: folder name on disk
        Self.clearDirectory(name: "Photos")  // i18n-ignore: folder name on disk
        HapticManager.shared.entryDeleted()
        WidgetCenter.shared.reloadAllTimelines()
    }

    private static func clearDirectory(name: String) {
        let fm = FileManager.default
        guard let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else { return }
        let dir = base.appendingPathComponent(name)
        guard let files = try? fm.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil) else { return }
        for file in files { try? fm.removeItem(at: file) }
    }

    private func calculateStorage() {
        isCalculatingStorage = true
        DispatchQueue.global(qos: .userInitiated).async {
            let audioBytes = Self.directorySize(name: "Recordings")  // i18n-ignore: folder name on disk
            let photoBytes = Self.directorySize(name: "Photos")  // i18n-ignore: folder name on disk
            let dbBytes = Self.databaseSize()

            DispatchQueue.main.async {
                audioStorageBytes = audioBytes
                photoStorageBytes = photoBytes
                databaseStorageBytes = dbBytes
                isCalculatingStorage = false
            }
        }
    }

    private static func directorySize(name: String) -> Int64 {
        let fm = FileManager.default
        guard let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else { return 0 }
        let dir = base.appendingPathComponent(name)
        guard let files = try? fm.contentsOfDirectory(at: dir, includingPropertiesForKeys: [.fileSizeKey]) else { return 0 }
        return files.reduce(Int64(0)) { total, url in
            let size = (try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
            return total + Int64(size)
        }
    }

    private static func databaseSize() -> Int64 {
        let fm = FileManager.default
        let possiblePaths: [URL] = [
            fm.containerURL(forSecurityApplicationGroupIdentifier: PersistenceController.appGroupIdentifier)?
                .appendingPathComponent("solyn.sqlite"),
            NSPersistentCloudKitContainer.defaultDirectoryURL()
                .appendingPathComponent("solyn.sqlite")
        ].compactMap { $0 }

        for path in possiblePaths {
            // sqlite has companion -wal and -shm files
            let extensions = ["", "-wal", "-shm"]
            let total = extensions.reduce(Int64(0)) { sum, ext in
                let file = URL(fileURLWithPath: path.path + ext)
                let size = (try? file.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
                return sum + Int64(size)
            }
            if total > 0 { return total }
        }
        return 0
    }

    private func formatBytes(_ bytes: Int64) -> String {
        let formatter = ByteCountFormatter()
        formatter.countStyle = .file
        return formatter.string(fromByteCount: bytes)
    }

    @ViewBuilder
    private var aboutSection: some View {
        Section(header: Text("About")) {
            HStack {
                Text("Version")
                Spacer()
                Text(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0")
                    .foregroundColor(.secondary)
            }

            HStack {
                // "Entries stored", not "Total Entries". This counts rows in
                // Core Data; the Twin tab's badge counts what the Twin has
                // folded in, and the two genuinely differ. Naming this one for
                // what it measures stops it reading as a contradiction of the
                // other.
                Text("Entries stored")
                Spacer()
                Text("\(totalEntriesCount)")
                    .foregroundColor(.secondary)
            }

            Button {
                HapticManager.shared.buttonTap()
                UserDefaults.standard.set(false, forKey: "hasCompletedOnboarding")
            } label: {
                HStack {
                    Image(systemName: "sparkles")
                    Text("Replay welcome")
                }
            }
        }
    }

    #if DEBUG
    /// Development instruments. Compiled out of Release entirely — this section
    /// and everything it reaches cannot ship.
    private var developerSection: some View {
        Section {
            NavigationLink {
                MemoryProbeView()
            } label: {
                HStack(spacing: 12) {
                    Image(systemName: "memorychip")
                        .font(.dv(.subheadline))
                        .foregroundColor(DS.Palette.gold)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Memory probe")
                            .font(.dv(.subheadline, weight: .semibold))
                        Text("Measure what a workload costs this process")
                            .font(.dv(.caption))
                            .foregroundColor(.secondary)
                    }
                }
            }
            NavigationLink {
                SpeechLocaleProbeView()
            } label: {
                HStack(spacing: 12) {
                    Image(systemName: "waveform.badge.magnifyingglass")
                        .font(.dv(.subheadline))
                        .foregroundColor(DS.Palette.gold)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Speech locale probe")
                            .font(.dv(.subheadline, weight: .semibold))
                        Text("Which languages this phone transcribes on-device")
                            .font(.dv(.caption))
                            .foregroundColor(.secondary)
                    }
                }
            }
        } header: {
            Text("Developer")
        } footer: {
            Text("Debug builds only. Gates the v1.10 on-device voice work: a candidate model ships on a measured peak footprint, never a projected one.")
        }
    }
    #endif

    private var totalEntriesCount: Int {
        let fetchRequest = DiaryEntry.fetchRequest() as NSFetchRequest<NSFetchRequestResult>
        return (try? viewContext.count(for: fetchRequest)) ?? entries.count
    }

    private var years: [Int] {
        let calendar = Calendar.current
        let allYears = entries.compactMap { entry -> Int? in
            guard let date = entry.date else { return nil }
            return calendar.component(.year, from: date)
        }
        return Array(Set(allYears)).sorted()
    }

    private var currentMonth: Int {
        Calendar.current.component(.month, from: Date())
    }

    private var currentQuarter: Int {
        (Calendar.current.component(.month, from: Date()) - 1) / 3 + 1
    }

    private func monthName(_ month: Int) -> String {
        let formatter = LocaleFormat.formatter(template: LocaleFormat.month)
        var components = DateComponents()
        components.month = month
        if let date = Calendar.current.date(from: components) {
            return formatter.string(from: date)
        }
        return ""
    }

    private func generatePDF() {
        #if os(iOS)
        let year = selectedYear ?? years.last!
        isExporting = true

        // Determine date range based on export period
        let dateRange: PDFExportService.DateRange
        let periodTitle: String

        switch selectedExportPeriod {
        case .monthly:
            let month = selectedMonth ?? currentMonth
            dateRange = .month(year: year, month: month)
            // The locale's own month-and-year ("October 2026", "Oktober 2026").
            let start = Calendar.current.date(from: DateComponents(year: year, month: month, day: 1))
            periodTitle = start.map { LocaleFormat.date($0, template: LocaleFormat.monthYear) }
                ?? "\(monthName(month)) \(year)"
        case .quarterly:
            let quarter = selectedMonth ?? currentQuarter
            dateRange = .quarter(year: year, quarter: quarter)
            // The locale's own quarter-and-year ("Q4 2026").
            let start = Calendar.current.date(from: DateComponents(year: year, month: (quarter - 1) * 3 + 1, day: 1))
            periodTitle = start.map { LocaleFormat.date($0, template: LocaleFormat.quarterYear) }
                ?? "Q\(quarter) \(year)"
        case .yearly:
            dateRange = .year(year)
            periodTitle = String(year)
        }

        Task {
            do {
                let baseEntries: [DiaryEntry]
                if starredOnly {
                    baseEntries = entries.filter { $0.isStarred }
                } else {
                    baseEntries = Array(entries)
                }

                let url = try PDFExportService.generatePDF(
                    for: baseEntries,
                    dateRange: dateRange,
                    periodTitle: periodTitle,
                    paperSize: selectedPaperSize,
                    authorName: authorName.isEmpty ? nil : authorName,
                    authorDescription: authorDescription.isEmpty ? nil : authorDescription
                )
                await MainActor.run {
                    exportURL = url
                    isExporting = false
                }
            } catch {
                await MainActor.run {
                    exportError = error.localizedDescription
                    isExporting = false
                }
            }
        }
        #else
        exportError = String(localized: "PDF export is available on iOS.", comment: "Settings > Backup & Export: alert message on a platform without PDF export (never on iPhone).")
        #endif
    }
}

struct IdentifiableURL: Identifiable {
    let id = UUID()
    let url: URL
}

#if os(iOS)
import UIKit

struct ShareSheet: UIViewControllerRepresentable {
    let activityItems: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: activityItems, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}
#endif

// MARK: - Theme Button

struct ThemeButton: View {
    /// The theme this button OFFERS, not the one in force — the swatch has to
    /// show you what you would be picking.
    let theme: AppTheme
    let isSelected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: 6) {
                ZStack {
                    Circle()
                        .fill(theme.accentColor.opacity(0.2))
                        .frame(width: 48, height: 48)
                    
                    Circle()
                        .fill(theme.accentColor)
                        .frame(width: 32, height: 32)
                    
                    Image(systemName: theme.icon)
                        .font(.dv(.subheadline, weight: .medium))
                        .foregroundColor(theme.onAccent)
                }
                .overlay {
                    if isSelected {
                        Circle()
                            .stroke(theme.accentColor, lineWidth: 2)
                            .frame(width: 52, height: 52)
                    }
                }
                
                Text(theme.displayName)
                    .font(.dv(.caption2))
                    .foregroundColor(isSelected ? theme.accentColor : .secondary)
            }
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Storage Row

struct StorageRow: View {
    let label: String
    let bytes: Int64
    let icon: String
    let color: Color

    var body: some View {
        HStack(spacing: 12) {
            ZStack {
                Circle()
                    .fill(color.opacity(0.15))
                    .frame(width: 32, height: 32)
                Image(systemName: icon)
                    .font(.dv(.caption))
                    .foregroundColor(color)
            }
            Text(label)
            Spacer()
            Text(formattedSize)
                .foregroundColor(.secondary)
        }
    }

    private var formattedSize: String {
        let formatter = ByteCountFormatter()
        formatter.countStyle = .file
        return formatter.string(fromByteCount: bytes)
    }
}

// MARK: - Reminder Preset Row

struct ReminderPresetRow: View {
    @Environment(\.dvTheme) private var theme
    let icon: String
    let title: String
    let time: String?
    let intent: String
    let isSelected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: DS.Space.sm) {
                ZStack {
                    Circle()
                        .fill(isSelected ? DS.Palette.sage.opacity(0.16) : DS.Palette.inkMute.opacity(0.10))
                        .frame(width: 38, height: 38)
                    Image(systemName: icon)
                        .font(.dv(.subheadline, weight: .semibold))
                        .foregroundColor(isSelected ? DS.Palette.sage : DS.Palette.inkMute)
                }

                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(title)
                            .font(.dsHeadline)
                            .foregroundColor(theme.textColor)
                        if let time = time {
                            Text(time)
                                .font(.dsCaption)
                                .foregroundColor(DS.Palette.inkMute)
                        }
                    }
                    Text(intent)
                        .font(.dsCaption)
                        .foregroundColor(DS.Palette.inkMute)
                }

                Spacer()

                Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                    .font(.dv(.body))
                    .foregroundColor(isSelected ? DS.Palette.sage : DS.Palette.inkMute.opacity(0.4))
            }
            .padding(.vertical, DS.Space.xs)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .listRowBackground(isSelected ? DS.Palette.sage.opacity(0.08) : Color.clear)
    }
}

// MARK: - Health Signal Toggle

struct HealthSignalToggle: View {
    let label: String
    let detail: String
    let icon: String
    let color: Color
    @Binding var isOn: Bool

    var body: some View {
        Toggle(isOn: $isOn) {
            HStack(spacing: 12) {
                ZStack {
                    Circle()
                        .fill(color.opacity(0.15))
                        .frame(width: 32, height: 32)
                    Image(systemName: icon)
                        .font(.dv(.caption))
                        .foregroundColor(color)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(label)
                    Text(detail)
                        .font(.dv(.caption))
                        .foregroundColor(.secondary)
                }
            }
        }
    }
}

// MARK: - Privacy Info Row

struct PrivacyInfoRow: View {
    let icon: String
    let title: String
    let description: String

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: icon)
                .font(.dv(.subheadline))
                .foregroundColor(DS.Palette.forest)
                .frame(width: 20)

            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.dv(.subheadline, weight: .medium))
                Text(description)
                    .font(.dv(.caption))
                    .foregroundColor(.secondary)
            }
        }
    }
}
