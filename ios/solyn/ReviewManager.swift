import StoreKit
import SwiftUI
import os.log

private let logger = Logger(subsystem: "com.dailyvox.app", category: "ReviewManager")

/// When to ask for an App Store rating, kept free of UserDefaults and StoreKit
/// so the rules can be tested on their own.
///
/// Three moments earn an ask: the 3rd saved entry, the 15th, and the first
/// sealed time capsule. A moment reached at a bad time is not lost, it waits
/// for the next good one: a 3rd entry made in the first session is asked about
/// at the next save in a later session.
///
/// No pre-prompt of our own ("Enjoying DailyVox?"): Apple's guideline is the
/// system sheet or nothing, and the system already caps it at three a year.
struct ReviewPromptPolicy {
    enum Moment: String, CaseIterable {
        case thirdEntry = "entries3"
        case fifteenthEntry = "entries15"
        case firstSeal = "seal1"
    }

    struct State {
        var entryCount: Int
        var sealedCount: Int
        /// Moments already asked about, by raw value.
        var asked: Set<String>
        /// True until the app has gone to the background once since install,
        /// unless the person already had entries when this launch began.
        var isFirstSession: Bool
        var lastPromptVersion: String?
        var currentVersion: String
        var lastFailure: Date?
        var isRecording: Bool
        /// Set by screenshot runs so the sheet never lands in a store frame.
        var optedOut: Bool
    }

    /// A failed transcription or save sours the next few minutes.
    static let failureCooldown: TimeInterval = 10 * 60

    /// Moments reached and not yet asked about.
    static func dueMoments(_ s: State) -> [Moment] {
        var reached: [Moment] = []
        if s.entryCount >= 3 { reached.append(.thirdEntry) }
        if s.entryCount >= 15 { reached.append(.fifteenthEntry) }
        if s.sealedCount >= 1 { reached.append(.firstSeal) }
        return reached.filter { !s.asked.contains($0.rawValue) }
    }

    static func shouldAsk(_ s: State, now: Date = Date()) -> Bool {
        guard !s.optedOut, !s.isRecording, !s.isFirstSession else { return false }
        // At most once per app version.
        guard s.lastPromptVersion != s.currentVersion else { return false }
        if let failed = s.lastFailure, now.timeIntervalSince(failed) < failureCooldown {
            return false
        }
        return !dueMoments(s).isEmpty
    }
}

@MainActor
final class ReviewManager {
    static let shared = ReviewManager()

    /// Read by BodyTwinManager as the app's saved-entry count; keep the name.
    private let entryCountKey = "reviewManager_entryCount"
    private let hasReviewedKey = "reviewManager_hasReviewed"
    private let sealedCountKey = "reviewManager_sealedCount"
    private let askedMomentsKey = "reviewManager_askedMoments"
    private let lastPromptVersionKey = "reviewManager_lastPromptVersion"
    private let sessionsCompletedKey = "reviewManager_sessionsCompleted"

    private let defaults = UserDefaults.standard
    private var lastFailure: Date?
    private var isRecording = false
    private var pending = false
    /// Whether this launch began with entries already saved. The singleton is
    /// touched from the app's first scene activation, before any save, so an
    /// existing user who just updated is not treated as brand new.
    private let hadEntriesAtLaunch: Bool
    private var observer: NSObjectProtocol?

    private init() {
        hadEntriesAtLaunch = UserDefaults.standard.integer(forKey: entryCountKey) > 0
        observer = NotificationCenter.default.addObserver(
            forName: .dailyVoxRecordingChanged, object: nil, queue: .main
        ) { note in
            let recording = (note.object as? Bool) == true
            MainActor.assumeIsolated { ReviewManager.shared.isRecording = recording }
        }
    }

    /// Call this every time a new entry is saved.
    func recordEntry() {
        let count = defaults.integer(forKey: entryCountKey) + 1
        defaults.set(count, forKey: entryCountKey)
        logger.info("Entry count for review: \(count)")
        askIfDue()
    }

    /// A time capsule was sealed. Counted only: the ask waits for the
    /// "Sealed" note to be dismissed (`askIfDue`), so it never lands on top of it.
    func recordSeal() {
        defaults.set(defaults.integer(forKey: sealedCountKey) + 1, forKey: sealedCountKey)
    }

    /// A failed transcription, save or recording. Holds off the next ask.
    func noteFailure() {
        lastFailure = Date()
    }

    /// Touches the singleton at launch, so `hadEntriesAtLaunch` is read
    /// before this launch's first save counts.
    func appBecameActive() {}

    /// The app went to the background: the first session is over.
    func sessionEnded() {
        defaults.set(defaults.integer(forKey: sessionsCompletedKey) + 1, forKey: sessionsCompletedKey)
    }

    /// Call at a positive moment. Asks only if a milestone is due and nothing
    /// rules it out, and checks again after the pause before asking.
    func askIfDue() {
        guard !pending, ReviewPromptPolicy.shouldAsk(state) else { return }
        pending = true
        Task {
            try? await Task.sleep(for: .seconds(2))
            pending = false
            // Something may have changed in the pause: a recording started,
            // a transcription failed.
            guard ReviewPromptPolicy.shouldAsk(state) else { return }
            requestReview()
        }
    }

    private var currentVersion: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0"
    }

    private var state: ReviewPromptPolicy.State {
        ReviewPromptPolicy.State(
            entryCount: defaults.integer(forKey: entryCountKey),
            sealedCount: defaults.integer(forKey: sealedCountKey),
            asked: Set(defaults.stringArray(forKey: askedMomentsKey) ?? []),
            isFirstSession: defaults.integer(forKey: sessionsCompletedKey) == 0 && !hadEntriesAtLaunch,
            lastPromptVersion: defaults.string(forKey: lastPromptVersionKey),
            currentVersion: currentVersion,
            lastFailure: lastFailure,
            isRecording: isRecording,
            optedOut: defaults.bool(forKey: hasReviewedKey)
        )
    }

    private func requestReview() {
        guard let scene = currentWindowScene else { return }
        let s = state
        // Every moment reached so far is spent by this one ask, so a user who
        // passes 3 and 15 between versions is not asked twice for one stretch.
        let asked = s.asked.union(ReviewPromptPolicy.dueMoments(s).map(\.rawValue))
        defaults.set(Array(asked).sorted(), forKey: askedMomentsKey)
        defaults.set(s.currentVersion, forKey: lastPromptVersionKey)
        logger.info("Requesting app review")
        AppStore.requestReview(in: scene)
    }

    private var currentWindowScene: UIWindowScene? {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }
    }

    func markAsReviewed() {
        defaults.set(true, forKey: hasReviewedKey)
    }
}
