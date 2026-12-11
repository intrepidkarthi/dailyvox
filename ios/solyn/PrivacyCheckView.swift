//
//  PrivacyCheckView.swift
//  solyn
//
//  1.16: Settings > Privacy check. A plain page of facts read from this
//  iPhone when it opens, each with one line saying what it means. Facts, not
//  adjectives: every row is something the app can look up, or something the
//  page says plainly it cannot (iOS has no internet permission to show).
//

import SwiftUI
import CoreData
import AVFoundation
import Speech
import UserNotifications

struct PrivacyCheckView: View {
    @Environment(\.managedObjectContext) private var viewContext
    @Environment(\.dvTheme) private var theme
    @ObservedObject private var themeManager = ThemeManager.shared
    @AppStorage("iCloudSyncEnabled") private var iCloudSyncEnabled: Bool = true

    @FetchRequest(sortDescriptors: [NSSortDescriptor(keyPath: \DiaryEntry.date, ascending: true)])
    private var entries: FetchedResults<DiaryEntry>

    @State private var facts = PrivacyFacts.empty
    @State private var confirmDelete = false

    var body: some View {
        Form {
            Group {
            Section {
                Text("Read from this iPhone just now. Nothing on this page is a promise you have to take on trust: each line says where it comes from.")
                    .font(.dv(.footnote))
                    .foregroundColor(theme.secondaryTextColor)
                    .fixedSize(horizontal: false, vertical: true)
            }

            Section {
                fact(String(localized: "Speech recognition", comment: "Privacy check: row title. About 24 characters."),
                     value: String(localized: "ON THIS IPHONE ONLY", comment: "Privacy check: value of the Speech recognition row. Upper case, monospaced, about 22 characters."),
                     tone: .good,
                     detail: String(localized: "Every recording is transcribed with Apple\u{2019}s on-device recognition, which DailyVox requires. It never falls back to a server.", comment: "Privacy check: explanation under Speech recognition."))
                fact(String(localized: "On-device model: \(facts.speechLanguage)", comment: "Privacy check: row title. The placeholder is the name of the language the user speaks, as in 'On-device model: English (India)'."),
                     value: facts.speechModelReady
                        ? String(localized: "INSTALLED", comment: "Privacy check: value, the on-device speech model for the language is on this iPhone. Upper case, monospaced, about 12 characters.")
                        : String(localized: "MISSING", comment: "Privacy check: value, there is no on-device speech model for the language on this iPhone. Upper case, monospaced, about 12 characters."),
                     tone: facts.speechModelReady ? .good : .warn,
                     detail: facts.speechModelReady
                        ? String(localized: "Your language can be transcribed without a network.", comment: "Privacy check: explanation when the on-device speech model is installed.")
                        : String(localized: "Recordings are still kept, without words, until iOS has a model for this language on this iPhone.", comment: "Privacy check: explanation when the on-device speech model is missing."))
            } header: {
                Text("Your voice")
            }

            Section {
                fact(String(localized: "iCloud Sync", comment: "Privacy check: row title; the name of the setting in Settings."),
                     value: iCloudValue,
                     tone: iCloudActive ? .note : .good,
                     detail: iCloudDetail)
                fact(String(localized: "Where entries live", comment: "Privacy check: row title. About 24 characters."),
                     value: iCloudActive
                        ? String(localized: "IPHONE + YOUR ICLOUD", comment: "Privacy check: value of 'Where entries live' while iCloud Sync is on. Upper case, monospaced, about 22 characters.")
                        : String(localized: "THIS IPHONE", comment: "Privacy check: value of 'Where entries live' while iCloud Sync is off. Upper case, monospaced, about 22 characters."),
                     tone: .note,
                     detail: String(localized: "In this app\u{2019}s own storage, protected by iOS file encryption. Recordings and photos never sync; with iCloud Sync on, the words, moods and check-ins do.", comment: "Privacy check: explanation under 'Where entries live'."))
                fact(String(localized: "Health data", comment: "Privacy check: row title. About 24 characters."),
                     value: String(localized: "NEVER IN ICLOUD", comment: "Privacy check: value of the Health data row. Upper case, monospaced, about 22 characters."),
                     tone: .good,
                     detail: String(localized: "Body Twin readings stay in a file iCloud and device backups skip, and are never uploaded. The encrypted backup you make yourself is the only way they leave.", comment: "Privacy check: explanation under Health data. Body Twin is the feature's name."))
            } header: {
                Text("Your entries")
            }

            Section {
                fact(String(localized: "Analytics, tracking, third-party SDKs", comment: "Privacy check: row title. About 40 characters."),
                     value: facts.manifestClean
                        ? String(localized: "NONE", comment: "Privacy check: value, there are none. Upper case, monospaced.")
                        : String(localized: "SEE MANIFEST", comment: "Privacy check: value when the app's privacy manifest could not be read as expected. Upper case, monospaced, about 14 characters."),
                     tone: facts.manifestClean ? .good : .warn,
                     detail: String(localized: "Read from the privacy manifest inside this app: tracking off, \(facts.collectedTypes) data types collected, \(facts.trackingDomains) tracking domains.", comment: "Privacy check: explanation under the analytics row. The placeholders are counts read from the app's privacy manifest (normally 0 and 0)."))
                fact(String(localized: "Internet permission", comment: "Privacy check: row title. About 24 characters."),
                     value: String(localized: "NOT AN IOS SETTING", comment: "Privacy check: value of the Internet permission row. Upper case, monospaced, about 20 characters."),
                     tone: .note,
                     detail: String(localized: "iOS has no internet permission for an app to hold or give up, so there is none to show you here. DailyVox has no server to send anything to; with iCloud Sync on, Apple\u{2019}s iCloud is the only place your entries go.", comment: "Privacy check: explanation under Internet permission. Say it plainly: iOS has no such permission."))
            } header: {
                Text("Off this phone")
            }

            Section {
                fact(String(localized: "Microphone", comment: "Privacy check: permission name, as in iOS Settings."),
                     value: facts.microphone.label, tone: .note, detail: nil)
                fact(String(localized: "Speech recognition", comment: "Privacy check: row title. About 24 characters."),
                     value: facts.speech.label, tone: .note, detail: nil)
                fact(String(localized: "Notifications", comment: "Privacy check: permission name, as in iOS Settings."),
                     value: facts.notifications.label, tone: .note, detail: nil)
            } header: {
                Text("Permissions you have given")
            } footer: {
                Text("Change any of these in the iPhone\u{2019}s Settings app, under DailyVox.")
            }

            Section {
                NavigationLink {
                    BackupExportView(entries: Array(entries))
                } label: {
                    Label("Export everything", systemImage: "square.and.arrow.up")
                        .foregroundColor(theme.textColor)
                }
                Button(role: .destructive) {
                    confirmDelete = true
                } label: {
                    Label("Delete everything", systemImage: "trash")
                }
                .accessibilityIdentifier("privacyDeleteEverything")
            } footer: {
                Text("Delete everything removes every entry, check-in, recording and photo from this iPhone, and from your iCloud if Sync is on.")
            }
        }
            .grilleRowBackground()
        }
        .scrollContentBackground(.hidden)
        .background(themeManager.backgroundColor.ignoresSafeArea())
        .navigationTitle(String(localized: "Privacy check", comment: "Settings: row and page title for the page of privacy facts read from the iPhone. About 16 characters."))
        .navigationBarTitleDisplayMode(.inline)
        .task { facts = await PrivacyFacts.read() }
        .confirmationDialog("Delete ALL entries and media? This cannot be undone.",
                            isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Delete Everything", role: .destructive) {
                SettingsView.deleteEverything(in: viewContext)
            }
            Button("Cancel", role: .cancel) {}
        }
    }

    private var iCloudActive: Bool { iCloudSyncEnabled && PersistenceController.isCloudAvailable }

    private var iCloudValue: String {
        if !iCloudSyncEnabled {
            return String(localized: "OFF", comment: "Privacy check: value, the setting is off. Upper case, monospaced.")
        }
        if !PersistenceController.isCloudAvailable {
            return String(localized: "ON, NOT SIGNED IN", comment: "Privacy check: value of iCloud Sync when the setting is on but the iPhone is not signed in to iCloud, so nothing syncs. Upper case, monospaced, about 20 characters.")
        }
        guard let last = PersistenceController.lastCloudSync else {
            return String(localized: "ON", comment: "Privacy check: value, the setting is on. Upper case, monospaced.")
        }
        let when = last.formatted(.relative(presentation: .named)).uppercased()
        return String(localized: "ON \u{00B7} SYNCED \(when)", comment: "Privacy check: value of iCloud Sync when it is on. The placeholder is when it last synced, relative and upper case, as in '5 MINUTES AGO'. Monospaced, about 30 characters.")
    }

    private var iCloudDetail: String {
        if !iCloudSyncEnabled {
            return String(localized: "Nothing leaves this iPhone.", comment: "Privacy check: explanation under iCloud Sync when it is off.")
        }
        if !PersistenceController.isCloudAvailable {
            return String(localized: "This iPhone is not signed in to iCloud, so nothing syncs.", comment: "Privacy check: explanation under iCloud Sync when it is on but iCloud is signed out.")
        }
        let encryption = String(localized: "Encrypted by Apple; end-to-end only with Advanced Data Protection",
                                comment: "Settings > iCloud Sync: a line in the sync details. 'Advanced Data Protection' is Apple's feature name in the target language. Keep the claim exact.")
        return PersistenceController.lastCloudSync == nil
            ? encryption + ". " + String(localized: "No sync has finished since this version was installed.", comment: "Privacy check: added after the encryption sentence under iCloud Sync when no sync has been recorded yet.")
            : encryption + "."
    }

    enum Tone { case good, note, warn }

    private func fact(_ title: String, value: String, tone: Tone, detail: String?) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Text(title)
                    .font(.dv(.subheadline, weight: .semibold))
                    .foregroundColor(theme.textColor)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 8)
                Text(value)
                    .font(.dv(size: 11.5, weight: .semibold, design: .monospaced))
                    .foregroundColor(color(tone))
                    .multilineTextAlignment(.trailing)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let detail {
                Text(detail)
                    .font(.dv(.caption))
                    .foregroundColor(theme.secondaryTextColor)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(.vertical, 3)
        .accessibilityElement(children: .combine)
    }

    private func color(_ tone: Tone) -> Color {
        switch tone {
        case .good: return theme.accentColor
        case .note: return themeManager.goldText
        case .warn: return DS.Palette.coral
        }
    }
}

// MARK: - The facts

/// Everything the page reads, gathered once when it opens.
struct PrivacyFacts: Equatable {
    enum Permission: Equatable {
        case allowed, denied, notAsked, limited

        var label: String {
            switch self {
            case .allowed: return String(localized: "ALLOWED", comment: "Privacy check: a permission's state. Upper case, monospaced, about 12 characters.")
            case .denied: return String(localized: "NOT ALLOWED", comment: "Privacy check: a permission's state. Upper case, monospaced, about 12 characters.")
            case .notAsked: return String(localized: "NOT ASKED YET", comment: "Privacy check: a permission's state; the app has never asked for it. Upper case, monospaced, about 14 characters.")
            case .limited: return String(localized: "LIMITED", comment: "Privacy check: a permission's state, allowed quietly or for now (provisional notifications). Upper case, monospaced, about 12 characters.")
            }
        }
    }

    var speechLanguage: String = ""
    var speechModelReady = false
    var microphone: Permission = .notAsked
    var speech: Permission = .notAsked
    var notifications: Permission = .notAsked
    var manifestClean = true
    var collectedTypes = 0
    var trackingDomains = 0

    static let empty = PrivacyFacts()

    static func read() async -> PrivacyFacts {
        var f = PrivacyFacts()
        let locale = SpeechTranscriber.speakerLocale
        // Language and region only: a regional-format override
        // ("en_US@rg=inzzzz") has no display name and printed raw.
        let plain = [locale.language.languageCode?.identifier, locale.region?.identifier]
            .compactMap { $0 }.joined(separator: "-")
        f.speechLanguage = SpeakingLanguage.displayName(of: Locale(identifier: plain.isEmpty ? locale.identifier : plain))
        f.speechModelReady = SpeechTranscriber.onDeviceRecognizer() != nil

        switch AVAudioApplication.shared.recordPermission {
        case .granted: f.microphone = .allowed
        case .denied: f.microphone = .denied
        default: f.microphone = .notAsked
        }
        switch SFSpeechRecognizer.authorizationStatus() {
        case .authorized: f.speech = .allowed
        case .denied, .restricted: f.speech = .denied
        default: f.speech = .notAsked
        }
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        switch settings.authorizationStatus {
        case .authorized: f.notifications = .allowed
        case .denied: f.notifications = .denied
        case .provisional, .ephemeral: f.notifications = .limited
        default: f.notifications = .notAsked
        }

        let manifest = Self.manifest()
        f.collectedTypes = manifest.collected
        f.trackingDomains = manifest.domains
        f.manifestClean = manifest.readable && !manifest.tracking && manifest.collected == 0 && manifest.domains == 0
        return f
    }

    /// The shipped PrivacyInfo.xcprivacy, read back out of the app bundle.
    static func manifest(bundle: Bundle = .main) -> (readable: Bool, tracking: Bool, collected: Int, domains: Int) {
        guard let url = bundle.url(forResource: "PrivacyInfo", withExtension: "xcprivacy"),
              let data = try? Data(contentsOf: url),
              let plist = try? PropertyListSerialization.propertyList(from: data, format: nil) as? [String: Any]
        else { return (false, false, 0, 0) }
        let tracking = plist["NSPrivacyTracking"] as? Bool ?? false
        let collected = (plist["NSPrivacyCollectedDataTypes"] as? [Any])?.count ?? 0
        let domains = (plist["NSPrivacyTrackingDomains"] as? [Any])?.count ?? 0
        return (true, tracking, collected, domains)
    }
}
