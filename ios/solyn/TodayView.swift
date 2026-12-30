//
//  TodayView.swift
//  solyn
//
//  Main recording interface for creating voice diary entries.
//  Handles audio recording, transcription, and entry creation.
//

import SwiftUI
import DailyVoxTwinEngine
import CoreData
import AVFoundation
import UIKit
import PhotosUI
import os.log
import WidgetKit

private let logger = Logger(subsystem: "com.dailyvox.app", category: "TodayView")

// MARK: - Recording State

/// Represents the current state of the recording process
enum RecordingState {
    case idle       // Ready to record
    case recording  // Currently recording audio
    case processing // Transcribing audio to text
}

/// Hands dailyvox://seal to the record screen once the lock screen is out of
/// the way: the composer is a sheet, and a sheet would cover the lock.
/// Its own modifier for the same type-checker reason as `RecordingSignals`.
private struct DeepLinkSeal: ViewModifier {
    let onSeal: () -> Void
    @ObservedObject private var router = DeepLinkRouter.shared
    @ObservedObject private var lock = AppLockManager.shared

    private var ready: Bool {
        router.pending == .seal && (!lock.isEnabled || lock.isUnlocked)
    }

    func body(content: Content) -> some View {
        content.onChange(of: ready, initial: true) { _, ready in
            guard ready else { return }
            router.consume()
            onSeal()
        }
    }
}

// MARK: - Today View

/// Main view for recording and viewing today's diary entry.
/// Provides voice recording with real-time audio level visualization.

/// Everything the record screen has to hear from outside itself.
///
/// Bundled into one modifier because four chained observers on top of an already
/// long chain tipped `body` past the type-checker's budget — the failure that
/// reports as "unable to type-check this expression in reasonable time" and
/// names a line that is not the problem.
///
/// The sources are the Dynamic Island's two buttons, the audio session's
/// interruptions, and the tab bar, which needs to get out of the way.
private struct RecordingSignals: ViewModifier {
    let isRecording: Bool
    let onFinish: () -> Void
    let onDiscard: () -> Void
    let onInterrupted: (Bool) -> Void

    func body(content: Content) -> some View {
        content
            // The floating tab bar hides while the dial is up. It already
            // listens for this; nothing was posting it from the iOS record path.
            .onChange(of: isRecording) { _, recording in
                NotificationCenter.default.post(name: .dailyVoxRecordingChanged,
                                                object: recording)
            }
            // §E state ③'s Finish and Discard. The intents run in this process
            // while the app is backgrounded, so they are the same two actions as
            // the dial's, reached without unlocking.
            .onReceive(NotificationCenter.default.publisher(for: .dailyVoxFinishRecording)) { _ in
                guard isRecording else { return }
                onFinish()
            }
            .onReceive(NotificationCenter.default.publisher(for: .dailyVoxDiscardRecording)) { _ in
                guard isRecording else { return }
                onDiscard()
            }
            // A call or an alarm paused us. Show it as paused rather than
            // leaving a dial that looks live over a microphone the system has
            // taken away.
            .onReceive(NotificationCenter.default.publisher(for: .dailyVoxRecordingInterrupted)) { note in
                onInterrupted((note.object as? Bool) ?? false)
            }
    }
}

struct TodayView: View {
    @Environment(\.managedObjectContext) private var viewContext
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @StateObject private var recorder = AudioRecorder()
    /// Screenshot mode only: the dial is the app's signature surface and there
    /// is no microphone in a simulator, so the store frame cannot be captured
    /// by recording. This shows the dial without arming the recorder.
    @State private var recordingState: RecordingState =
        ScreenshotScene.current == .recording ? .recording : .idle
    @ObservedObject private var theme = ThemeManager.shared
    @State private var errorMessage: String?
    @State private var errorTitle: String?
    @State private var selectedPhotos: [PhotosPickerItem] = []
    @State private var processingPhase: Int = 0
    @State private var processingTimer: Timer?
    @State private var pulseScale: CGFloat = 1.0
    @State private var showFirstEntryMoment: Bool = false
    @State private var firstTimePulse: Bool = false
    @State private var recordingRingPulse: Bool = false
    /// B2b. True between Pause and Resume — the recording is open but not
    /// listening, which is a third state the screen never had.
    @State private var isPaused = false
    /// "I can't talk right now" — the typed composer. The draft survives a
    /// Cancel on purpose: someone interrupted mid-sentence by a coworker should
    /// not lose what they had written.
    @State private var typing = ScreenshotScene.current == .typing || ScreenshotScene.current == .seal
    @State private var typedText = (ScreenshotScene.current == .typing || ScreenshotScene.current == .seal) ? ScreenshotScene.cannedTyped : ""

    // Research pilot: optional post-recording self-label picker (Settings → Research).
    @AppStorage("pilotLabelingEnabled") private var pilotLabelingEnabled = false
    @State private var labelTarget: DiaryEntry?

    /// What the entry gives back once it is saved — the reflection that used
    /// to sit behind a collapsed toggle on the detail screen.
    @State private var reflection: EntryReflection?
    /// A recording has been kept and its transcript is still on the way, so
    /// the reflection slot shows that it is coming rather than a stale one.
    @State private var awaitingReflection = false
    /// The entry whose mood is being changed from the Today screen, and the
    /// picker's working value.
    @State private var moodPickerEntry: DiaryEntry?
    @State private var pickedMood: Mood = .none
    /// The past brought back — a week ago, on this day, the weekly recap.
    /// Worked out in a task keyed on the entries, never inside `body`.
    @State private var resurface = ResurfaceSnapshot.empty
    /// "Now" for resurfacing, moved on when the app comes forward so a screen
    /// left open overnight does not keep showing yesterday's week-ago entry.
    @State private var resurfaceClock = Date()
    /// Today's questions, first one showing. Worked out in a task keyed on
    /// the day and the entries, like resurfacing, never inside `body`.
    @State private var questionLineup: [DailyQuestion] = []
    /// Measured heights of the Today cards, by slot (see `visibleCardHeights`).
    @State private var cardHeights: [Int: CGFloat] = [:]
    @State private var recapFullHeight: CGFloat = 0
    /// The entry card's height at four lines, recorded only while it shows
    /// four, so the two-line form never feeds back into the choice.
    @State private var entryFullHeight: CGFloat = 0
    @State private var cardWindowAvailable: CGFloat = 0
    private var entryCardCompact: Bool {
        entryFullHeight > 0 && cardWindowAvailable > 0 && entryFullHeight > cardWindowAvailable
    }
    /// How many times today's question has been changed, as "day:turn", so a
    /// relaunch keeps the one you moved to and midnight starts over.
    @AppStorage("dailyQuestionTurn") private var questionTurnStored = ""

    /// The once-only "share your sky?" card at nights 7, 21 and 42, rendered
    /// at the save that reached the night (see `SkyShareOffer`).
    @State private var skyOffer: SkyOfferPrompt?
    /// The Story card, written to a temp file, on its way to the share sheet.
    @State private var skyShare: SkyShareItems?

    /// 1.16 time capsule. The typed composer's choice (nil = not sealed).
    @State private var typedSealUntil: Date?
    /// A recording stopped from the dial's Seal button, waiting for the Seal
    /// sheet to say until when (or to be kept unsealed).
    @State private var pendingSeal: PendingSealedRecording?
    @State private var showSealSheet = false
    /// The composer was opened by dailyvox://seal, so it opens on the Seal sheet.
    @State private var sealFromLink = false
    /// A capsule was just sealed; the rating ask waits for its "Sealed" note
    /// to be dismissed rather than landing on top of it.
    @State private var reviewAfterNote = false
    /// 1.16 Your year calendar.
    @State private var showYourYear = ScreenshotScene.current == .yourYear

    @FetchRequest private var todayEntries: FetchedResults<DiaryEntry>
    @FetchRequest(
        sortDescriptors: [NSSortDescriptor(keyPath: \DiaryEntry.date, ascending: true)],
        animation: .default)
    private var allEntries: FetchedResults<DiaryEntry>

    private var isIPad: Bool { horizontalSizeClass == .regular }

    init() {
        let calendar = Calendar.current
        let startOfDay = calendar.startOfDay(for: ScreenshotScene.now)
        let endOfDay = calendar.date(byAdding: .day, value: 1, to: startOfDay) ?? startOfDay
        _todayEntries = FetchRequest<DiaryEntry>(
            sortDescriptors: [NSSortDescriptor(keyPath: \DiaryEntry.date, ascending: false)],
            // A capsule sealed today is not today's entry: it is a locked
            // card in the Journal, and the next thing said starts a new one.
            predicate: SealedFilter.readable(NSPredicate(format: "date >= %@ AND date < %@", startOfDay as NSDate, endOfDay as NSDate)),
            animation: .default
        )
    }

    private var latestEntry: DiaryEntry? {
        todayEntries.first
    }

    /// B2b: recording gets the whole screen. Handing off entirely rather than
    /// morphing the idle layout around it — the same decision the Android build
    /// made, and for the same reason.
    ///
    /// Extracted from `body` because inline it tipped the type-checker over
    /// ("unable to type-check this expression in reasonable time"), which is a
    /// failure that does not announce itself until some unrelated edit adds the
    /// last straw.
    private var recordingDial: some View {
        RecordingDialView(
            elapsed: Int(recorder.currentTime),
            level: CGFloat(recorder.level),
            paused: isPaused,
            live: recorder.live,
            onStop: {
                isPaused = false
                stopRecording()
            },
            onDiscard: {
                HapticManager.shared.recordingStopped()
                recorder.discardRecording()
                isPaused = false
                recordingState = .idle
            },
            onPause: {
                recorder.pauseRecording()
                isPaused = true
            },
            onResume: {
                recorder.resumeRecording()
                isPaused = false
            },
            onSeal: {
                isPaused = false
                stopRecordingForSeal()
            }
        )
        .transition(.opacity)
    }

    var body: some View {
        ZStack {
            WarmBackground()

            if recordingState == .recording {
                recordingDial
            } else if allEntries.isEmpty && recordingState == .idle && latestEntry == nil {
                // FIRST-TIME FOCUSED EXPERIENCE
                firstTimeView
            } else {
                // NORMAL VIEW (existing)
                normalView
            }
        }
        // No system navigation bar. Every destination draws its own header, so
        // the bar was reserving a full band of empty space above content that
        // already had a title — the gap Karthik flagged between the status bar
        // and "Good afternoon". Settings moves into the greeting row instead.
        .toolbar(.hidden, for: .navigationBar)
        // NOT while the dial is up. The scrim paints the APP's ground behind the
        // status bar, and the dial is navy under both themes — so in daylight it
        // laid a cream gradient across the top of a night screen. The dial
        // reaches the status bar itself and needs no help.
        .dailyVoxStatusBarScrim(enabled: recordingState != .recording)
        .modifier(RecordingSignals(
            isRecording: recordingState == .recording,
            onFinish: {
                isPaused = false
                stopRecording()
            },
            onDiscard: {
                HapticManager.shared.recordingStopped()
                recorder.discardRecording()
                isPaused = false
                recordingState = .idle
            },
            onInterrupted: { paused in isPaused = paused }
        ))
        .sheet(item: $moodPickerEntry) { entry in
            MoodPickerSheet(selectedMood: $pickedMood,
                            isSuggestion: entry.isMoodSuggested,
                            onSave: { chooseMood(pickedMood, for: entry) })
        }
        .sheet(item: $skyShare) { share in
            ActivityView(items: [share.url, share.text])
        }
        .sheet(isPresented: $typing, onDismiss: { sealFromLink = false }) {
            TypedEntryComposer(text: $typedText,
                               title: String(localized: "Today",
                                             comment: "Title of the typed-entry sheet opened from the Speak tab. One word, about 12 characters."),
                               prompt: todaysQuestion.text,
                               footnote: String(localized: "Typed, not recorded. Nothing is sent to DailyVox.",
                                                comment: "Typed-entry sheet from the Speak tab: footnote under the text field. About 55 characters."),
                               style: .themed,
                               onSave: saveTypedEntry,
                               onCancel: { typing = false },
                               sealUntil: $typedSealUntil,
                               opensSealChooser: sealFromLink)
        }
        .modifier(DeepLinkSeal(onSeal: openSealFromLink))
        // Dismissed any way but Seal — the button, a swipe — the recording
        // is kept unsealed, exactly as Stop would have kept it.
        .sheet(isPresented: $showSealSheet, onDismiss: keepPendingSealUnsealed) {
            SealSheet(dismissTitle: String(localized: "Keep it unsealed",
                                           comment: "Seal sheet opened from the recording dial: the way out, which keeps the recording as an ordinary entry. About 20 characters."),
                      onSeal: { date in
                          if let pending = pendingSeal { saveSealedRecording(pending, until: date) }
                          showSealSheet = false
                      },
                      onDismiss: { showSealSheet = false })
                .appThemedSheet()
        }
        .sheet(isPresented: $showYourYear) {
            YourYearView().appThemedSheet()
        }
        // "Saved" fallbacks (offline / failed transcription) aren't errors —
        // don't greet a successfully kept recording with "Recording Error".
        // Those sites set `errorTitle` to "Recording Saved" themselves: the
        // title used to be chosen by searching the message for "saved", which
        // only works while the message is in English. A typed entry has no
        // recording, so it brings its own title.
        .alert(errorTitle ?? String(localized: "Recording Error",
                                    comment: "Speak tab: alert title when a recording could not be made or transcribed. About 20 characters."),
               isPresented: Binding(
            get: { errorMessage != nil },
            set: {
                guard !$0 else { return }
                errorMessage = nil; errorTitle = nil
                if reviewAfterNote {
                    reviewAfterNote = false
                    ReviewManager.shared.askIfDue()
                }
            }
        )) {
            Button("OK", role: .cancel) { }
        } message: {
            Text(errorMessage ?? "")
        }
        .overlay {
            if showFirstEntryMoment {
                ZStack {
                    Color.black.opacity(0.4)
                        .ignoresSafeArea()
                        .onTapGesture {
                            withAnimation(.spring(response: 0.3)) {
                                showFirstEntryMoment = false
                            }
                        }

                    VStack(spacing: 16) {
                        Image(systemName: "sparkles")
                            .font(.dv(size: 56))
                            .foregroundColor(DS.Palette.gold)

                        Text("Your first star")
                            .font(.dv(.title2, design: .rounded, weight: .bold))

                        Text("Your constellation has begun. Every entry adds a new star to your inner sky.")
                            .font(.dv(.subheadline))
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.center)

                        Button {
                            withAnimation(.spring(response: 0.3)) {
                                showFirstEntryMoment = false
                            }
                        } label: {
                            Text("Continue")
                                .font(.dv(.body, weight: .semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(Color.accentColor)
                                .foregroundColor(ThemeManager.shared.onAccent)
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(24)
                    .frame(maxWidth: 300)
                    .background(Color(.systemBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                    // Flat: a hairline edge, no blurred drop shadow.
                    .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous)
                        .stroke(Color.primary.opacity(0.12), lineWidth: 1))
                    .transition(.scale.combined(with: .opacity))
                }
                .onAppear {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 4) {
                        withAnimation(.spring(response: 0.3)) {
                            showFirstEntryMoment = false
                        }
                    }
                }
            }
        }
        .animation(.spring(response: 0.4), value: showFirstEntryMoment)
        .overlay {
            if let target = labelTarget, !showFirstEntryMoment {
                ZStack {
                    Color.black.opacity(0.35)
                        .ignoresSafeArea()
                        .onTapGesture {
                            withAnimation(.spring(response: 0.3)) { labelTarget = nil }
                        }

                    SelfLabelPickerCard(entry: target) {
                        withAnimation(.spring(response: 0.3)) { labelTarget = nil }
                    }
                    .transition(.scale.combined(with: .opacity))
                }
            }
        }
        .animation(.spring(response: 0.4), value: labelTarget != nil)
        .onReceive(NotificationCenter.default.publisher(for: .startRecordingFromSiri)) { _ in
            // Auto-start recording when triggered from Siri shortcut
            if recordingState == .idle {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                    toggleRecording()
                }
            }
        }
    }

    // MARK: - First-Time Focused Experience

    private var firstTimeView: some View {
        VStack(spacing: 0) {
            // Settings had NO route on this screen. It is reached only from the
            // ellipsis in `headerSection`, which the first-run branch does not
            // draw — so the one population most likely to need it (someone who
            // just declined the microphone prompt and wants to know why nothing
            // happens) could not reach permissions, reminders or the Data
            // Shield until they had successfully recorded.
            HStack {
                Spacer()
                Button { SettingsPresenter.shared.open() } label: {
                    Image(systemName: "ellipsis")
                        .font(.dv(size: 16, weight: .semibold))
                        .foregroundColor(theme.secondaryTextColor)
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Settings")
            }
            .padding(.horizontal, 8)
            .padding(.top, 4)

            Spacer()

            VStack(spacing: 24) {
                ZStack {
                    Circle()
                        .fill(DS.Palette.gold.opacity(0.1))
                        .frame(width: 64, height: 64)
                    Circle()
                        .fill(DS.Palette.gold.opacity(0.2))
                        .frame(width: 40, height: 40)
                    Image(systemName: "sparkle")
                        .font(.dv(.title3, weight: .semibold))
                        .foregroundColor(DS.Palette.gold)
                }

                VStack(spacing: 12) {
                    Text("What\u{2019}s on your mind?")
                        .font(.dv(size: 26, weight: .bold, design: .rounded))
                        .foregroundColor(theme.textColor)

                    Text("Tap the mic and speak for 42 seconds \u{2014} or longer.\nYour first star will appear.")
                        .font(.dv(.subheadline, design: .rounded, weight: .regular))
                        .foregroundColor(theme.secondaryTextColor)
                        .multilineTextAlignment(.center)
                        .lineSpacing(4)
                }
            }
            .padding(.horizontal, 40)

            Spacer()

            // The mic sits LOW, in thumb reach, like the one on the normal view.
            VStack(spacing: 18) {
                Button {
                    toggleRecording()
                } label: {
                    ZStack {
                        Circle()
                            .stroke(DS.Palette.sage.opacity(0.2), lineWidth: 2)
                            .frame(width: 108, height: 108)
                            .scaleEffect(firstTimePulse ? 1.3 : 1.0)
                            .opacity(firstTimePulse ? 0 : 0.5)
                            .animation(.easeOut(duration: 2.0).repeatForever(autoreverses: false), value: firstTimePulse)

                        Circle()
                            .stroke(DS.Palette.sage.opacity(0.3), lineWidth: 4)
                            .frame(width: 96, height: 96)

                        Circle()
                            .fill(Color(hex: ThemeRuntime.palette.sage))
                            .frame(width: 80, height: 80)

                        Image(systemName: "mic.fill")
                            .font(.dv(size: 32))
                            .foregroundColor(Color(hex: ThemeRuntime.palette.glyph(on: ThemeRuntime.palette.sage)))
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Record an entry")
                .onAppear { firstTimePulse = true }

                // ONE claim, not two. This screen used to say "Your voice stays
                // on this device" and, directly beneath it, "No servers. No
                // accounts. 100% private." — the same promise twice, stacked,
                // which reads as protesting rather than stating. The mono
                // register matches the caption under the mic on the normal view.
                Text("TRANSCRIBED ON THIS PHONE")
                    .font(.dv(size: 10, weight: .semibold, design: .monospaced))
                    .tracking(1.4)
                    .foregroundColor(theme.secondaryTextColor)

                typeInsteadButton
                    .padding(.top, -10)
            }

            Color.clear.frame(height: DailyVoxTabBar.reservedHeight)
        }
    }

    // MARK: - Normal View

    /// Header and today's content scroll; the mic is DOCKED at the bottom.
    ///
    /// The spec's B2 frame draws the mic mid-screen with the Today card beneath
    /// it, and that is how this was built first. On a real phone it is the
    /// wrong call: the one control you press every day sat under your index
    /// finger instead of your thumb, and it moved down the screen as the
    /// journal grew. Karthik asked for it back at the bottom and he is right —
    /// reachability beats frame fidelity for the primary action.
    ///
    /// Docking it is what put it behind the floating tab bar the first time.
    /// The fix is the bar's own reserved height, so the two stack instead of
    /// competing for the same strip.
    private var normalView: some View {
        // Header at the top, the mic PINNED at the bottom, the day's star in the
        // scrollable middle.
        //
        // It used to be one scroll with the question-and-mic as a centred object
        // in the middle of it. That composition reads well on a canvas and badly
        // in a hand: the primary — and on most days only — action of the whole
        // app sat around 45% of the way up a 6.7" screen, which is outside the
        // arc a thumb reaches on the phone it is holding. Karthik flagged it.
        // The question stays married to the button, so the pair moves down
        // together and the greeting keeps the top.
        VStack(spacing: 0) {
            headerSection
                .padding(.horizontal)
                .padding(.top)
                // A theme's header band (Monsoon's slate, Diwali's indigo…)
                // sits under the greeting, below the status bar so the clock
                // stays readable; calm themes put their small mark here
                // instead, under the text rather than through it.
                .padding(.bottom, headerDecorated ? 14 : 0)
                .background(alignment: .top) {
                    TodayHeaderDecoration()
                }
                .padding(.bottom, headerBanded ? 8 : 0)

            // Today's card sits directly under the header, where a device
            // actually puts it. Centring it in the band — which is what this
            // did — opened a gap ABOVE the card that exists nowhere in the
            // running app, and made the first thing you wrote today look like
            // it was floating. The slack belongs below it, between what you
            // have said and the button for saying more.
            // The cards between the header and the docked question scroll, and
            // the window onto them ENDS AT A CARD'S EDGE. It used to be a
            // ScrollView filling the gap, which cut whatever card crossed its
            // bottom edge in half — on a Sunday the weekly recap, sliced under
            // the question so it looked overlapped. Now the window is as tall as
            // the cards that fit whole; the rest wait below, a scroll away, and
            // scrolling lands on card edges. The recap shows its short form
            // when only that fits.
            GeometryReader { proxy in
                let available = proxy.size.height
                VStack(spacing: 0) {
                    ScrollView {
                        VStack(spacing: Self.todayCardSpacing) {
                            if recordingState == .idle {
                                // Today's star, once it exists. The canvas
                                // surfaces it here rather than making you open
                                // the Journal for it. (BodyTwinIdleCards is not
                                // here: body context lives in an entry's ledger
                                // and on the Twin tab.)
                                // Its card and the reflection under it are
                                // separate cards to the window (slots 0, 10).
                                entryCardSection
                                // 1.16: one tap, no recording.
                                MoodCheckInCard(onOpenYear: { showYourYear = true })
                                    .measuredTodayCard(11)
                                if let offer = skyOffer {
                                    SkyShareOfferCard(
                                        night: offer.night,
                                        image: offer.image,
                                        imageDescription: offer.description,
                                        onShare: { shareSky(offer) },
                                        onDismiss: {
                                            withAnimation(.easeOut(duration: 0.2)) { skyOffer = nil }
                                        })
                                    .transition(.opacity)
                                    .measuredTodayCard(1)
                                }
                                pastCards(available: available)
                            }
                        }
                        .scrollTargetLayout()
                        .padding(.horizontal)
                        .frame(maxWidth: isIPad ? 700 : .infinity)
                        .frame(maxWidth: .infinity)
                    }
                    .scrollTargetBehavior(.viewAligned)
                    .scrollBounceBehavior(.basedOnSize)
                    .frame(height: TodayCardFit.windowHeight(available: available,
                                                             heights: visibleCardHeights,
                                                             spacing: Self.todayCardSpacing))
                    Spacer(minLength: 0)
                }
                .onPreferenceChange(TodayCardHeights.self) { heights in
                    cardHeights = heights
                    if !entryCardCompact, let h = heights[0], h > 0 { entryFullHeight = h }
                }
                .onAppear { cardWindowAvailable = available }
                .onChange(of: available) { _, new in cardWindowAvailable = new }
                .onPreferenceChange(TodayRecapFullHeight.self) { recapFullHeight = $0 }
            }

            questionAndMic
                .padding(.horizontal)
                .frame(maxWidth: isIPad ? 700 : .infinity)
                .frame(maxWidth: .infinity)

            // Clears the floating bar. Docked content, so the bar's own height
            // plus breathing room rather than the full scroll reservation.
            Color.clear.frame(height: DailyVoxTabBar.reservedHeight - 10)
        }
        .task { await BodyWhisperProvider.shared.refreshIfNeeded() }
        .task(id: resurfaceKey) {
            resurface = ResurfaceSnapshot.make(from: PastEntry.snapshots(of: allEntries, now: ScreenshotScene.now),
                                               now: ScreenshotScene.now,
                                               readCapsules: TimeCapsule.readOnToday)
        }
        .task(id: questionKey) {
            questionLineup = DailyQuestions.lineup(on: Date(),
                                                   entries: QuestionSource.snapshots(of: allEntries),
                                                   pilotEnabled: pilotLabelingEnabled,
                                                   read: DailyQuestions.engineReading)
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.willEnterForegroundNotification)) { _ in
            Task { await BodyWhisperProvider.shared.refreshIfNeeded() }
            resurfaceClock = Date()
        }
    }

    // MARK: - Your Past

    /// Changes when anything resurfacing depends on does: the day, whether the
    /// recap is due, and any entry added, deleted or edited.
    private var resurfaceKey: String {
        let day = Calendar.current.startOfDay(for: resurfaceClock).timeIntervalSince1970
        let recapDue = Resurfacing.recapWeekIfDue(now: resurfaceClock) != nil
        let edited = allEntries.lazy.compactMap(\.updatedAt).max()?.timeIntervalSince1970 ?? 0
        return "\(day)|\(recapDue)|\(allEntries.count)|\(edited)|\(capsulesRead)"
    }

    /// Changes when the day's question could: the day, the pilot setting,
    /// and any entry added, deleted or edited.
    private var questionKey: String {
        "\(resurfaceKey)|\(pilotLabelingEnabled)"
    }

    static let todayCardSpacing: CGFloat = 12

    /// Bumped when an opened capsule is read from Today, so its card goes.
    @State private var capsulesRead = 0

    /// Heights of the cards present now, in order, for the window above.
    private var visibleCardHeights: [CGFloat] {
        var ids: [Int] = []
        if recordingState == .idle {
            ids += [0, 10, 11]
            if skyOffer != nil { ids.append(1) }
            ids += resurface.capsules.indices.map { 20 + $0 }
            if resurface.recap != nil { ids.append(2) }
            if resurface.weekAgo != nil { ids.append(3) }
            ids += resurface.onThisDay.indices.map { 4 + $0 }
        }
        return ids.compactMap { cardHeights[$0] }.filter { $0 > 0 }
    }

    /// The recap in full only if it fits whole under the cards above it.
    private func recapIsCompact(available: CGFloat) -> Bool {
        guard recapFullHeight > 0 else { return false }
        let above = ([0, 10, 11, 1] + resurface.capsules.indices.map { 20 + $0 })
            .compactMap { cardHeights[$0] }.filter { $0 > 0 }
        let used = above.reduce(0, +) + CGFloat(above.count) * Self.todayCardSpacing
        return used + recapFullHeight > available
    }

    /// Only what exists: each card is absent, not empty, when there is no
    /// entry behind it. The recap leads on the evening it is due.
    @ViewBuilder
    private func pastCards(available: CGFloat) -> some View {
        // Opened time capsules lead: a message you sent yourself months ago
        // outranks anything the app picked.
        ForEach(Array(resurface.capsules.enumerated()), id: \.element.entryID) { i, item in
            ResurfacedEntryLink(entryID: item.entryID, entries: allEntries) {
                PastLineCard(item: item)
            }
            .simultaneousGesture(TapGesture().onEnded {
                TimeCapsule.markRead(item.entryID)
                // After the push, so the card does not vanish under the tap.
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { capsulesRead += 1 }
            })
            .measuredTodayCard(20 + i)
        }
        if let recap = resurface.recap {
            let title = String(localized: "Your week",
                               comment: "Title of the weekly recap card on the Today screen.")
            WeeklyRecapCard(recap: recap, title: title, entries: allEntries,
                            compact: recapIsCompact(available: available))
                .measuredTodayCard(2)
                // The full card's height, measured off screen, decides which
                // form shows; the shown form never feeds back into it.
                .background(alignment: .top) {
                    WeeklyRecapCard(recap: recap, title: title, entries: allEntries)
                        .fixedSize(horizontal: false, vertical: true)
                        .hidden()
                        .accessibilityHidden(true)
                        .background(GeometryReader { g in
                            Color.clear.preference(key: TodayRecapFullHeight.self, value: g.size.height)
                        })
                }
        }
        if let weekAgo = resurface.weekAgo {
            ResurfacedEntryLink(entryID: weekAgo.entryID, entries: allEntries) {
                PastLineCard(item: weekAgo)
            }
            .measuredTodayCard(3)
        }
        ForEach(Array(resurface.onThisDay.enumerated()), id: \.element.entryID) { i, item in
            VStack(alignment: .leading, spacing: 8) {
                if i == 0 {
                    Text("On this day")
                        .font(.dv(.caption, design: .rounded, weight: .bold))
                        .foregroundColor(theme.secondaryTextColor)
                        .accessibilityAddTraits(.isHeader)
                }
                ResurfacedEntryLink(entryID: item.entryID, entries: allEntries) {
                    PastLineCard(item: item)
                }
            }
            .measuredTodayCard(4 + i)
        }
    }

    // MARK: - Header Section

    /// Spec §2.2: greeting + date on the left, streak and star chips on the
    /// right, then "How was your day, really?" as the headline.
    ///
    /// This was a big date with a privacy badge beside it and the stats on
    /// their own row below — three stacked bands before the screen said
    /// anything. The date is demoted to a subtitle because you know what day it
    /// is; the question is the only thing on this screen that needs answering.
    /// The colour theme's decoration, and whether its header band is showing.
    private var decor: ThemeDecor { theme.appliedThemeID.decor }
    private var headerBanded: Bool { decor.hasBand && !theme.isNight }
    private var headerDecorated: Bool { !theme.isNight && (decor.hasBand || decor.motif != .none) }

    private var headerSection: some View {
        // On a theme's header band the text takes the band's own inks.
        let dv = theme.palette
        return VStack(alignment: .leading, spacing: 22) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    // Green by day, gold by night — the canvas colours the
                    // greeting and leaves the date quiet. It is the one warm
                    // word on the screen before you speak.
                    Text(greeting)
                        .font(.dv(size: 15, weight: .bold, design: .rounded))
                        .foregroundColor(decor.headerInk(dv) ?? (ThemeRuntime.isGrille ? theme.textColor : (theme.isNight ? theme.goldText : theme.accentColor)))
                    Text(formattedToday)
                        .font(.dv(size: 12.5))
                        .foregroundColor(decor.headerInkSoft(dv) ?? theme.secondaryTextColor)
                }
                Spacer()
                let streak = streakStatus
                if !theme.isNight && decor.streak != .none {
                    StreakMark(mark: decor.streak, colors: decor.motifColors.map { Color(hex: $0) })
                        .padding(.top, 2)
                }
                VStack(alignment: .trailing, spacing: 2) {
                    Text(streakLine(streak))
                        .font(.dv(size: 12.5, weight: .bold, design: .rounded))
                        .foregroundColor(decor.headerInk(dv) ?? theme.textColor)
                        .multilineTextAlignment(.trailing)
                    // GOLD REWARDS: the year count is a made thing, so it is
                    // the one figure up here allowed to be gold.
                    Text("\u{2726} \(daysRecordedThisYear) this year")
                        .font(.dv(size: 11, weight: .semibold, design: .rounded))
                        .foregroundColor(decor.headerGold(dv) ?? theme.goldText)
                }
                .accessibilityElement(children: .combine)
                .accessibilityValue(streak.kind == .returning
                    ? String(localized: "Your sky kept your place. Longest run \(streak.longest) days.",
                             comment: "VoiceOver, read after the Today header for someone whose run has ended. The number is their longest run in days.")
                    : "")
                Button { SettingsPresenter.shared.open() } label: {
                    Image(systemName: "ellipsis")
                        .font(.dv(size: 16, weight: .semibold))
                        .foregroundColor(decor.headerInkSoft(dv) ?? theme.secondaryTextColor)
                        // 34pt against a 44pt floor, on the app's only route to
                        // Settings.
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Settings")
                .padding(.leading, 2)
            }

        }
    }

    /// B2/C1: the question sits CENTRED, directly above the mic, as one object.
    ///
    /// It used to be left-aligned at the top of the header, which made it a page
    /// title — the screen then read as heading, cards, and a control somewhere
    /// below. In the canvas the question and the mic are a single centred unit
    /// with air above and below, so the thing being asked and the thing you
    /// answer it with are one gesture apart.
    private var questionAndMic: some View {
        VStack(spacing: 26) {
            dailyQuestionView

            recordButton

            // "TAP TO RECORD · 42 SECONDS" — DM Mono, uppercase, tracked. The
            // canvas gives this line the data register, not body copy: it is a
            // caption on an instrument. It replaces two stacked sentences that
            // said the same thing twice.
            Text(micCaption)
                .font(.dv(size: 10, weight: .semibold, design: .monospaced))
                .tracking(ThemeRuntime.isGrille ? 0 : 1.4)
                .foregroundColor(theme.secondaryTextColor)
                .multilineTextAlignment(.center)

            typeInsteadButton
                .padding(.top, -20)   // reads as the caption's second line, not a fourth object
        }
        .frame(maxWidth: .infinity)
    }

    /// The day's question, as one control: tap it, or the small link under
    /// it, for a different one. Never in the way of the mic — speaking
    /// without reading it is the main path, and the recording does not know
    /// or care which question was showing.
    private var todaysQuestion: DailyQuestion {
        // Store screenshots keep the original question whatever day they run.
        if ScreenshotScene.current != nil { return DailyQuestions.fallback }
        // Until the task has run, the day's lineup without grounding — cheap,
        // and the same first question on every day but a grounded one — so
        // the screen does not open on one question and flick to another.
        let lineup = questionLineup.isEmpty
            ? DailyQuestions.lineup(on: resurfaceClock, entries: [], pilotEnabled: pilotLabelingEnabled,
                                    read: { _ in DailyQuestions.Reading() })
            : questionLineup
        // Agrees with the greeting: no "tonight" under "Good morning".
        return DailyQuestions.agreeing(
            DailyQuestions.question(in: lineup,
                                    turn: DailyQuestions.turn(from: questionTurnStored, on: resurfaceClock)),
            hour: Calendar.current.component(.hour, from: Date()))
    }

    private func nextQuestion() {
        guard recordingState == .idle, questionLineup.count > 1 else { return }
        HapticManager.shared.selectionChanged()
        let turn = DailyQuestions.turn(from: questionTurnStored, on: resurfaceClock) + 1
        withAnimation(.easeInOut(duration: 0.25)) {
            questionTurnStored = DailyQuestions.stored(turn: turn % questionLineup.count, on: resurfaceClock)
        }
    }

    private var dailyQuestionView: some View {
        let question = todaysQuestion
        return VStack(spacing: 8) {
            Button(action: nextQuestion) {
                VStack(spacing: 8) {
                    if let lead = question.lead {
                        Text(lead)
                            .font(.dv(.subheadline, design: .rounded, weight: .semibold))
                            .foregroundColor(theme.isNight ? theme.goldText : theme.accentColor)
                    }
                    Text(question.text)
                        .font(.dv(size: question.text.count > 34 ? 25 : 30, weight: .bold, design: .rounded))
                        .foregroundColor(theme.textColor)
                    if let detail = question.detail {
                        Text(detail)
                            .font(.dv(.subheadline, design: .rounded))
                            .foregroundColor(theme.secondaryTextColor)
                    }
                }
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity)
                .contentShape(Rectangle())
                .id(question.text)
                .transition(.opacity)
            }
            .buttonStyle(.plain)
            .disabled(recordingState != .idle)
            .accessibilityLabel(question.spoken)
            .accessibilityHint(String(localized: "Double-tap for a different question. You can speak about anything.",
                                      comment: "VoiceOver hint on the question of the day above the mic."))
            .accessibilityAddTraits(.isHeader)

            if questionLineup.count > 1, ScreenshotScene.current == nil {
                Button(action: nextQuestion) {
                    Label {
                        Text("Different question")
                    } icon: {
                        Image(systemName: "arrow.triangle.2.circlepath")
                    }
                    .font(.dv(.footnote, design: .rounded, weight: .medium))
                    .foregroundColor(theme.secondaryTextColor)
                    .frame(minHeight: 44)
                    .padding(.horizontal, 12)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .padding(.vertical, -10)
                .opacity(recordingState == .idle ? 1 : 0)
                .disabled(recordingState != .idle)
                .accessibilityHidden(recordingState != .idle)
                .accessibilityLabel(String(localized: "Different question",
                                           comment: "Button under the question of the day that shows another question."))
            }
        }
    }

    /// The quiet way out of speaking. Same words as onboarding's escape hatch
    /// so the two read as one feature. A text link, not a second button: the
    /// mic stays the only primary action, and this is there for the hours of
    /// the day when speaking aloud is not possible — at work, around family.
    private var typeInsteadButton: some View {
        Button {
            HapticManager.shared.buttonTap()
            typing = true
        } label: {
            Text("I can\u{2019}t talk right now")
                .font(.dv(.footnote, design: .rounded, weight: .medium))
                .foregroundColor(theme.linkColor)
                .frame(minHeight: 44)
                .padding(.horizontal, 12)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        // Hidden rather than merely disabled while a recording is being
        // transcribed: a typed save then would race the transcript's append to
        // the same entry. Opacity, not removal, so the mic does not jump.
        .opacity(recordingState == .idle ? 1 : 0)
        .disabled(recordingState != .idle)
        .accessibilityHidden(recordingState != .idle)
        .accessibilityLabel("Type an entry instead")
        .accessibilityHint("Opens a text editor. Saves to today\u{2019}s entry without recording.")
    }

    private var micCaption: String {
        switch recordingState {
        case .idle: return String(localized: "TAP TO RECORD \u{00B7} 42 SECONDS", comment: "Today tab: small caption under the microphone button. Upper case, monospaced, about 26 characters. Before recording. Keep the number 42: it is the app's ritual length and a soft target, not a limit. Use the local word for seconds.")
        case .recording: return String(localized: "TAP TO STOP", comment: "Today tab: small caption under the microphone button. Upper case, monospaced, about 26 characters. While recording.")
        case .processing: return String(localized: "FINDING YOUR WORDS\u{2026}", comment: "Today tab: small caption under the microphone button. Upper case, monospaced, about 26 characters. While the recording is transcribed. Ends with an ellipsis character.")
        }
    }

    /// The canvas's own line, and it changes with the ground: by day it states
    /// the fact, by night it dares you to check it.
    private var privacyLine: String {
        theme.isNight
            ? String(localized: "Airplane mode on? Works exactly the same.", comment: "Today tab: privacy line on a small card, night theme. A playful dare: the app works offline. 'Airplane mode' is Apple's name for the setting. About 45 characters.")
            : String(localized: "Transcribed on this phone \u{00B7} 0 network calls, ever", comment: "Today tab: privacy line on a small card, day theme. The privacy claim must stay exact. About 50 characters.")
    }

    /// Kept, and deliberately not composed on the idle screen.
    ///
    /// It is static text making a claim you have already read, on the screen you
    /// open most — and the claim is redundant exactly where it matters, because
    /// the recording dial says "RECORDING · ON-DEVICE · 0 B OUT" while you are
    /// speaking. Reassurance belongs at the moment of risk. The onboarding
    /// ledger, the Data Shield in Settings and the shareable receipt all still
    /// make the argument to anyone who wants it.
    private var privacyCard: some View {
        HStack(spacing: 10) {
            Circle()
                .fill(theme.successColor)
                .frame(width: 9, height: 9)
            Text(privacyLine)
                .font(.dv(size: 12.5))
                .foregroundColor(theme.textColor.opacity(0.85))
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 15)
        .padding(.vertical, 13)
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(theme.cardBackgroundColor)
        )
    }

    private var greeting: String {
        let hour = Calendar.current.component(.hour, from: Date())
        let timeGreeting: String
        switch hour {
        case 5..<12: timeGreeting = String(localized: "Good morning", comment: "Today tab: greeting at the top left, by time of day. About 16 characters. 5:00 to 11:59.")
        case 12..<17: timeGreeting = String(localized: "Good afternoon", comment: "Today tab: greeting at the top left, by time of day. About 16 characters. 12:00 to 16:59.")
        case 17..<21: timeGreeting = String(localized: "Good evening", comment: "Today tab: greeting at the top left, by time of day. About 16 characters. 17:00 to 20:59.")
        default: timeGreeting = String(localized: "Good night", comment: "Today tab: greeting at the top left, by time of day. About 16 characters. 21:00 to 4:59. A greeting, not a farewell.")
        }

        // First-time warmth
        if allEntries.isEmpty {
            return String(localized: "Welcome to your sky", comment: "Today tab: greeting at the top left before the first entry. 'Sky' is the app's metaphor: each entry is a star. About 20 characters.")
        }
        return timeGreeting
    }

    // MARK: - Reflection

    /// Below the entry card, once there is something to say. While a new
    /// recording is still being transcribed into a day that already has text,
    /// the slot says so instead of showing the reflection for the earlier part
    /// of the day as if it were new. A first recording of the day needs no
    /// placeholder here — the card above already reads "Understanding your
    /// words...".
    @ViewBuilder
    private func reflectionSlot(for entry: DiaryEntry) -> some View {
        if awaitingReflection, recordingState == .processing {
            if let text = entry.text, !text.isEmpty {
                TodayReflectionCard(reflection: nil)
                    .transition(.opacity)
            }
        } else {
            if let reflection, reflection.entryID == entry.id {
                TodayReflectionCard(reflection: reflection)
                    .transition(.opacity.combined(with: .move(edge: .top)))
            }
            TodayMoodChip(entry: entry) {
                pickedMood = Mood(rawValue: entry.mood ?? "") ?? .none
                moodPickerEntry = entry
            }
            .transition(.opacity)
        }
    }

    /// Anything picked here — a mood or "No mood" — is the user's, and from
    /// then on no suggestion is ever written over it.
    private func chooseMood(_ mood: Mood, for entry: DiaryEntry) {
        entry.setMoodChosenByUser(mood.rawValue)
        // Also marks the entry changed when the user confirms the very mood
        // that was suggested, so the chip redraws as theirs.
        entry.updatedAt = Date()
        HapticManager.shared.moodSelected()
        do {
            try viewContext.save()
            WidgetCenter.shared.reloadAllTimelines()
        } catch {
            logger.error("Failed to save mood: \(error.localizedDescription)")
        }
    }

    // MARK: - Entry Card Section

    private var entryCardSection: some View {
        // A Group, not a VStack: its pieces sit in the card column's own stack
        // (same 12pt spacing) so the window can stop between them.
        Group {
            if let entry = latestEntry {
                // We have an entry for today
                NavigationLink {
                    EntryDetailView(entry: entry)
                } label: {
                    VStack(alignment: .leading, spacing: 8) {
                        // B2's Today card is ONE compact row: when, how long, one
                        // line of what you said. It was rendering the entry in
                        // full — an unbounded transcript with a titled header row
                        // and a footer of three stats — so the card grew with
                        // whatever you happened to say and pushed everything
                        // below it off the screen. The whole entry is one tap
                        // away; this is a receipt, not a copy.
                        if let text = entry.text, !text.isEmpty {
                            HStack(spacing: 8) {
                                Text(todayMetaLine(for: entry))
                                    .font(.dv(size: 9.5, weight: .semibold, design: .monospaced))
                                    .tracking(1.1)
                                    .foregroundColor(theme.secondaryTextColor)
                                Spacer(minLength: 0)
                                if let duration = entry.value(forKey: "duration") as? Double, duration > 0 {
                                    Text("\u{25B6} " + formatDuration(duration))
                                        .font(.dv(size: 10, weight: .heavy, design: .rounded))
                                        .foregroundColor(theme.linkColor)
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 5)
                                        .background(Capsule().fill(theme.warmSubtleFill))
                                }
                            }

                            // Four lines. One truncated line was a receipt for
                            // something you already knew you'd done; four is
                            // enough to re-read the thought and decide whether
                            // to open it. Two when four would not fit whole
                            // between the header and the question (a small
                            // phone under a theme's band).
                            Text(text)
                                .font(.dv(size: 13.5))
                                .lineSpacing(3)
                                .foregroundColor(theme.textColor.opacity(0.88))
                                .multilineTextAlignment(.leading)
                                .lineLimit(entryCardCompact ? 2 : 4)
                        } else {
                            // Entry exists but no text yet
                            VStack(alignment: .leading, spacing: 8) {
                                if recordingState == .processing {
                                    HStack(spacing: 10) {
                                        ProgressView()
                                            .scaleEffect(0.8)
                                        Text("Understanding your words...")
                                            .font(.dv(.subheadline))
                                            .foregroundColor(.secondary)
                                    }
                                } else {
                                    // Recording saved but no transcription (offline or failed)
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text("Recording saved")
                                            .font(.dv(.subheadline))
                                            .foregroundColor(.primary)
                                        Text("Tap to add text or play your recording")
                                            .font(.dv(.caption))
                                            .foregroundColor(.secondary)
                                    }
                                }
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.vertical, 8)
                        }
                    }
                    .padding()
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color(.secondarySystemGroupedBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                    // Soft shadow, or Sticker's die-cut edge, or High
                    // contrast's outline.
                    .themedCardEdge(cornerRadius: 20)
                }
                .buttonStyle(.plain)
                .measuredTodayCard(0)

                reflectionSlot(for: entry)
                    .measuredTodayCard(10)
            } else {
                // No entry yet - show welcome card for first-time users
                if allEntries.isEmpty {
                    VStack(spacing: 16) {
                        WelcomeCard()

                        // First-time guided hint
                        HStack(spacing: 12) {
                            Image(systemName: "arrow.down")
                                .font(.dv(.subheadline, weight: .semibold))
                                .foregroundColor(DS.Palette.gold)
                            Text("Tap the mic below to plant your first star")
                                .font(.dv(.subheadline, design: .rounded, weight: .medium))
                                .foregroundColor(.secondary)
                        }
                        .padding(.vertical, 12)
                        .padding(.horizontal, 20)
                        .background(DS.Palette.gold.opacity(0.08))
                        .clipShape(Capsule())
                    }
                    .measuredTodayCard(0)
                }
                // No "Add a star to today's sky" card when today is empty.
                //
                // It drew an 80pt circle with a mic glyph and read as a record
                // button — the first microphone on the screen, forty points
                // above the real one, and not tappable. On the one screen whose
                // job is to get someone talking in a few seconds, that is the
                // worst possible thing to put first. The canvas has no such
                // card: an empty day is a day with no star card yet.
            }
        }
    }

    // MARK: - Processing Phase Message

    private var processingPhaseMessage: String {
        switch processingPhase {
        case 0: return String(localized: "Listening to your words...", comment: "Today tab: rotating message while a recording is being transcribed. Ends with three dots. About 30 characters. First of three.")
        case 1: return String(localized: "Understanding your thoughts...", comment: "Today tab: rotating message while a recording is being transcribed. Ends with three dots. About 30 characters. Second of three.")
        case 2: return String(localized: "A new star is forming...", comment: "Today tab: rotating message while a recording is being transcribed. Ends with three dots. About 30 characters. Third of three; each entry becomes a star.")
        default: return String(localized: "Listening to your words...", comment: "Today tab: rotating message while a recording is being transcribed. Ends with three dots. About 30 characters. First of three.")
        }
    }

    // MARK: - Recording Section

    private var recordingSection: some View {
        VStack(spacing: 16) {
            // Processing indicator with phased warm messages
            if recordingState == .processing {
                HStack(spacing: 10) {
                    Circle()
                        .fill(Color.accentColor.opacity(0.6))
                        .frame(width: 10, height: 10)
                        .scaleEffect(pulseScale)
                        .animation(
                            .easeInOut(duration: 0.8).repeatForever(autoreverses: true),
                            value: pulseScale
                        )
                    Text(processingPhaseMessage)
                        .font(.dv(.subheadline, weight: .medium))
                        .foregroundColor(.secondary)
                        .animation(.easeInOut(duration: 0.3), value: processingPhase)
                }
                .padding(.vertical, 12)
                .padding(.horizontal, 20)
                .background(Color(.secondarySystemGroupedBackground))
                .clipShape(Capsule())
                .transition(.scale.combined(with: .opacity))
                .onAppear {
                    pulseScale = 1.4
                    processingPhase = 0
                    processingTimer = Timer.scheduledTimer(withTimeInterval: 2.5, repeats: true) { _ in
                        DispatchQueue.main.async {
                            withAnimation {
                                processingPhase = (processingPhase + 1) % 3
                            }
                        }
                    }
                }
                .onDisappear {
                    processingTimer?.invalidate()
                    processingTimer = nil
                    pulseScale = 1.0
                }
            }

            // Audio level meter (when recording)
            if recordingState == .recording {
                VStack(spacing: 12) {
                    // Recording time
                    Text(formatTime(recorder.currentTime))
                        .font(.dv(size: 42, weight: .light, design: .rounded))
                        .foregroundColor(ThemeManager.shared.recordingColor)

                    // Waveform-style level indicator
                    HStack(spacing: isIPad ? 5 : 3) {
                        ForEach(0..<(isIPad ? 30 : 20), id: \.self) { i in
                            RoundedRectangle(cornerRadius: 3)
                                .fill(barColor(for: i))
                                .frame(width: isIPad ? 6 : 4, height: barHeight(for: i))
                        }
                    }
                    .frame(height: isIPad ? 40 : 30)

                    Text("Speaking... tap when you're done")
                        .font(.dv(.footnote, design: .rounded, weight: .medium))
                        .foregroundColor(.secondary)
                }
                .transition(.scale.combined(with: .opacity))
            }

            // Record button stays dead-centre; photo-add was a secondary side
            // action beside it (it used to share the row and push the mic
            // off-centre to the right). Withheld behind FeatureFlags — this is
            // a voice journal, and a picker did not earn space on the one
            // screen whose job is to get you talking in a few seconds.
            ZStack {
                recordButton

                if FeatureFlags.photoAttachments && recordingState == .idle {
                    HStack {
                        Spacer()
                        PhotosPicker(
                            selection: $selectedPhotos,
                            maxSelectionCount: 5,
                            matching: .images
                        ) {
                            ZStack {
                                Circle()
                                    .fill(ThemeManager.shared.warmSubtleFill)
                                    .frame(width: isIPad ? 52 : 44, height: isIPad ? 52 : 44)
                                Image(systemName: "photo.badge.plus")
                                    .font(.dv(size: isIPad ? 20 : 17))
                                    .foregroundColor(DS.Palette.inkMute)
                            }
                        }
                        .buttonStyle(SpringPressStyle())
                        .onChange(of: selectedPhotos) { _, newItems in
                            handlePhotoPickerSelection(newItems)
                        }
                        .padding(.trailing, DS.Space.xl)
                        .accessibilityLabel("Add photos")
                    }
                }
            }

            // Status text (only when idle)
            if recordingState == .idle {
                VStack(spacing: 6) {
                    Text(statusText)
                        .font(.dv(.subheadline, design: .rounded, weight: .medium))
                        .foregroundColor(.primary)
                    Text("Your voice stays on this device")
                        .font(.dv(.caption, weight: .medium))
                        .foregroundColor(.secondary)
                }
            }
        }
        .padding(.vertical, 8)
        .animation(.spring(response: 0.4), value: recordingState)
    }

    /// Enough height that the centred unit sits in air on a tall phone and the
    /// screen still scrolls on a short one, rather than the mic being pinned to
    /// the bottom of a squeezed scroll view.
    private var minCanvasHeight: CGFloat { isIPad ? 760 : 560 }

    /// "TODAY ✦ · 8:43 AM" — the canvas's own meta line for this card.
    private func todayMetaLine(for entry: DiaryEntry) -> String {
        let when = entry.updatedAt ?? entry.date ?? Date()
        return String(localized: "TODAY \u{2726} \u{00B7} \(formattedTime(when).uppercased())", comment: "Today tab: meta line on today's entry card, as in 'TODAY ✦ · 8:43 AM'. Upper case, monospaced, about 20 characters. The placeholder is the time, already formatted for the locale.")
    }

    private var recordButtonSize: CGFloat { isIPad ? 88 : 72 }
    private var recordButtonOuterSize: CGFloat { isIPad ? 108 : 88 }

    private var recordButton: some View {
        Button {
            if recordingState != .processing {
                toggleRecording()
            }
        } label: {
            ZStack {
                // Grille: a flat disc in a hairline ring, with the grille's
                // one 4+2 row under it as the "this is the mic" marker. No
                // halo, no pulse, no orbit.
                if ThemeRuntime.isGrille {
                    Circle()
                        .stroke(theme.lineColor, lineWidth: 1)
                        .frame(width: recordButtonOuterSize + 14, height: recordButtonOuterSize + 14)
                }

                // First-time attention pulse
                if !ThemeRuntime.isGrille && allEntries.isEmpty && recordingState == .idle {
                    Circle()
                        .stroke(buttonColor.opacity(0.25), lineWidth: 2)
                        .frame(width: recordButtonOuterSize + 20, height: recordButtonOuterSize + 20)
                        .scaleEffect(firstTimePulse ? 1.3 : 1.0)
                        .opacity(firstTimePulse ? 0 : 0.5)
                        .animation(.easeOut(duration: 2.0).repeatForever(autoreverses: false), value: firstTimePulse)
                        .onAppear { firstTimePulse = true }
                }

                // Recording pulse rings — concentric, expanding outward
                if !ThemeRuntime.isGrille && recordingState == .recording {
                    ForEach(0..<3, id: \.self) { i in
                        Circle()
                            .stroke(buttonColor.opacity(0.35), lineWidth: 2)
                            .frame(width: recordButtonOuterSize, height: recordButtonOuterSize)
                            .scaleEffect(recordingRingPulse ? 1.8 : 1.0)
                            .opacity(recordingRingPulse ? 0 : 0.5)
                            .animation(
                                .easeOut(duration: 1.8).repeatForever(autoreverses: false).delay(Double(i) * 0.6),
                                value: recordingRingPulse
                            )
                    }
                }

                // A flat halo: one tint, a hard edge, no blur (no gradients).
                if !ThemeRuntime.isGrille {
                    Circle()
                        .fill(buttonColor.opacity(recordingState == .idle ? 0.12 : 0.06))
                        .frame(width: recordButtonOuterSize + 10, height: recordButtonOuterSize + 10)
                }

                // Main circle
                Circle()
                    .fill(buttonColor)
                    .frame(width: recordButtonSize, height: recordButtonSize)

                // The 42-dot tick ring (spec §2.2): one dot per second of the
                // ritual, drifting at 120s/rev with one gold star orbiting at
                // 16s — a solar-system idle rather than a progress indicator.
                //
                // THE RING IS A SHAPE, NOT A CUTOFF. It fills to 42s and keeps
                // counting quietly; a ring that stopped there would invert the
                // meaning of the whole motif.
                if ThemeRuntime.isGrille {
                    // While recording, one slot lights gold per second.
                    GrilleMark(rows: 1,
                               lit: recordingState == .recording ? min(6, Int(recorder.currentTime) / 7) : 0,
                               dimmed: recordingState == .recording)
                        .frame(width: 34)
                        .offset(y: (recordButtonOuterSize + 14) / 2 + 14)
                } else {
                    TickRing(
                        diameter: recordButtonOuterSize + 34,
                        elapsed: recordingState == .recording ? Int(recorder.currentTime) : 0,
                        recording: recordingState == .recording
                    )
                }

                // Icon
                Group {
                    if recordingState == .recording {
                        // Stop square
                        RoundedRectangle(cornerRadius: 6)
                            .fill(glyphColor)
                            .frame(width: isIPad ? 30 : 24, height: isIPad ? 30 : 24)
                            .transition(.scale.combined(with: .opacity))
                    } else if recordingState == .processing {
                        ProgressView()
                            .tint(glyphColor)
                    } else {
                        // Mic icon
                        Image(systemName: "mic.fill")
                            .font(.dv(size: isIPad ? 34 : 28))
                            .foregroundColor(glyphColor)
                            .transition(.scale.combined(with: .opacity))
                    }
                }
            }
            .animation(.spring(response: 0.4, dampingFraction: 0.7), value: recordingState)
        }
        .buttonStyle(SpringPressStyle())
        .accessibilityLabel(recordingState == .recording ? "Stop recording" : "Start recording")
        .onChange(of: recordingState) { _, newValue in
            recordingRingPulse = (newValue == .recording)
        }
    }

    /// The button's state for its colours.
    private var buttonState: RecordButtonState {
        switch recordingState {
        case .idle: return .idle
        case .recording: return .recording
        case .processing: return .processing
        }
    }

    /// The flat fill, from the palette data `ThemePaletteTests` checks.
    private var buttonFill: UInt32 {
        ThemeRuntime.palette.recordFill(buttonState, isNight: ThemeManager.shared.isNight)
    }

    /// The mic, stop square or spinner on the button: white where it reads at
    /// 3:1, otherwise the theme's dark (gold by night: white is 2.2:1 on the
    /// default gold, 1.4:1 on High contrast's yellow).
    private var glyphColor: Color { Color(hex: ThemeRuntime.palette.glyph(on: buttonFill)) }

    private var buttonColor: Color { Color(hex: buttonFill) }

    private var statusText: String {
        switch recordingState {
        case .idle: return String(localized: "Tap to record", comment: "Today tab: status under the record button (older layout). About 16 characters. Before recording.")
        case .recording: return String(localized: "Tap to stop", comment: "Today tab: status under the record button (older layout). About 16 characters. While recording.")
        case .processing: return String(localized: "Almost done...", comment: "Today tab: status under the record button (older layout). About 16 characters. While transcribing. Ends with three dots.")
        }
    }

    private func barHeight(for index: Int) -> CGFloat {
        let normalizedLevel = CGFloat(max(0, min(1, recorder.level)))
        let baseHeight: CGFloat = 8
        let maxAdditional: CGFloat = 22

        // Create wave effect based on index
        let wave = sin(Double(index) * 0.5 + Date().timeIntervalSince1970 * 8) * 0.3 + 0.7
        return baseHeight + maxAdditional * normalizedLevel * CGFloat(wave)
    }

    private func barColor(for index: Int) -> Color {
        let normalizedLevel = CGFloat(max(0, min(1, recorder.level)))
        let barCount = CGFloat(isIPad ? 30 : 20)
        let threshold = CGFloat(index) / barCount

        if normalizedLevel > threshold {
            // Warm gradient from sage to gold — NOT traffic light colors
            let t = CGFloat(index) / barCount
            let sage = DS.Palette.sage
            let gold = DS.Palette.gold
            return t < 0.6 ? sage : gold
        }
        return Color.secondary.opacity(0.12)
    }

    // MARK: - Photo Handling

    private func handlePhotoPickerSelection(_ items: [PhotosPickerItem]) {
        guard !items.isEmpty else { return }

        // Get or create today's entry
        let entry = getOrCreateTodayEntry()

        for item in items {
            item.loadTransferable(type: Data.self) { result in
                if case .success(let data) = result, let data, let image = UIImage(data: data) {
                    DispatchQueue.main.async {
                        if let fileName = PhotoStorageManager.shared.savePhoto(image) {
                            let jsonString = entry.value(forKey: "photoFileNames") as? String
                            var fileNames = PhotoStorageManager.parsePhotoFileNames(jsonString)
                            fileNames.append(fileName)
                            entry.setValue(PhotoStorageManager.encodePhotoFileNames(fileNames), forKey: "photoFileNames")
                            entry.updatedAt = Date()
                            try? viewContext.save()
                            HapticManager.shared.entrySaved()
                        }
                    }
                }
            }
        }
        selectedPhotos = []
    }

    private func getOrCreateTodayEntry() -> DiaryEntry {
        if let existing = latestEntry {
            return existing
        }
        let now = Date()
        let entry = DiaryEntry(context: viewContext)
        entry.id = UUID()
        entry.date = now
        entry.createdAt = now
        entry.text = ""
        entry.isStarred = false
        entry.updatedAt = now
        try? viewContext.save()
        return entry
    }

    // MARK: - Recording Logic

    private func toggleRecording() {
        switch recordingState {
        case .idle:
            startRecording()
        case .recording:
            stopRecording()
        case .processing:
            break
        }
    }

    private func startRecording() {
        #if os(iOS)
        AVAudioApplication.requestRecordPermission { granted in
            DispatchQueue.main.async {
                if granted {
                    do {
                        try self.recorder.startRecording()
                        self.recordingState = .recording
                        HapticManager.shared.recordingStarted()
                    } catch {
                        ReviewManager.shared.noteFailure()
                        self.errorMessage = String(localized: "Unable to start recording. Please try again.",
                                                   comment: "Speak tab: alert message under 'Recording Error' when the microphone could not start.")
                        HapticManager.shared.error()
                    }
                } else {
                    self.errorMessage = String(localized: "DailyVox needs microphone access to record your diary.",
                                               comment: "Speak tab: alert message under 'Recording Error' when microphone permission is denied.")
                    HapticManager.shared.warning()
                }
            }
        }
        #else
        errorMessage = String(localized: "Recording is only available on iOS.",
                              comment: "Speak tab: alert message on a platform without a microphone path (never on iPhone).")
        #endif
    }

    private func stopRecording() {
        HapticManager.shared.recordingStopped()

        if let result = recorder.stopRecording() {
            recordingState = .processing
            saveEntry(audioURL: result.url, duration: result.duration)
        } else {
            recordingState = .idle
        }
    }

    /// The day's one entry, created if this is the first thing said (or typed)
    /// today. Voice and typed captures both append to it, so a day that mixes
    /// the two is still one star.
    private func todayEntryForAppend(at now: Date) -> DiaryEntry {
        let calendar = Calendar.current
        let startOfDay = calendar.startOfDay(for: now)
        let endOfDay = calendar.date(byAdding: .day, value: 1, to: startOfDay) ?? now

        let fetchRequest: NSFetchRequest<DiaryEntry> = DiaryEntry.fetchRequest()
        // Never into a sealed capsule: that entry is closed until it opens.
        fetchRequest.predicate = SealedFilter.readable(NSPredicate(format: "date >= %@ AND date < %@", startOfDay as NSDate, endOfDay as NSDate))
        fetchRequest.sortDescriptors = [NSSortDescriptor(key: "date", ascending: false)]
        fetchRequest.fetchLimit = 1

        if let existing = (try? viewContext.fetch(fetchRequest))?.first {
            return existing
        }
        let entry = DiaryEntry(context: viewContext)
        entry.id = UUID()
        entry.date = now
        entry.createdAt = now
        entry.text = ""
        entry.isStarred = false
        return entry
    }

    /// "I can't talk right now" → Save. Deliberately the same path a
    /// transcript takes once it arrives (`commitText`), so a typed entry
    /// updates the Twin, widgets, streak, reminders and Live Activities
    /// exactly as a spoken one does. It touches no audio field, which is what
    /// keeps play buttons and durations off it everywhere they are drawn.
    private func saveTypedEntry() {
        let segment = typedText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !segment.isEmpty, recordingState == .idle else { return }
        if let opensOn = typedSealUntil {
            saveSealedTyped(segment, until: opensOn)
            return
        }
        let entry = todayEntryForAppend(at: Date())
        // No speech, so no duration for this segment. Passing the day's total
        // would credit typed words to a recording's length.
        guard commitText(segment, to: entry, twinDuration: 0) else {
            // A brand-new entry that failed to save must not linger unsaved in
            // the context, or the next capture would pick it up half-made.
            if entry.isInserted { viewContext.delete(entry) }
            typing = false
            ReviewManager.shared.noteFailure()
            HapticManager.shared.error()
            // After the sheet is gone: an alert raised while it is still
            // dismissing is silently dropped.
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
                errorTitle = String(localized: "Entry Not Saved",
                                    comment: "Speak tab: alert title when a typed entry could not be saved. About 20 characters.")
                errorMessage = String(localized: "Couldn\u{2019}t save your entry. What you typed is kept \u{2014} tap \u{201C}I can\u{2019}t talk right now\u{201D} to try again.",
                                      comment: "Speak tab: alert message under 'Entry Not Saved'. The quoted phrase is the label of the typing button on the Speak tab and must match its translation exactly; use the target language's quotation marks.")
            }
            return
        }
        entryCaptured(entry)
        typedText = ""
        typing = false
    }

    /// Appends a segment of text to the day's entry, saves, and tells
    /// everything downstream. Shared by the transcript and the typed path.
    ///
    /// `recognizerLocale` is the locale of the model that transcribed a spoken
    /// segment; nil for typed words, whose language is read from the text.
    @discardableResult
    private func commitText(_ segment: String, to entry: DiaryEntry, twinDuration: Double,
                            recognizerLocale: Locale? = nil) -> Bool {
        let existingText = entry.text ?? ""
        let existingLocale = entry.transcriptLocale
        if existingText.isEmpty {
            entry.text = segment
        } else {
            entry.text = existingText + "\n\n" + segment
        }
        entry.noteLanguage(ofAppended: segment, recognizerLocale: recognizerLocale,
                           entryHadText: !existingText.isEmpty)
        entry.updatedAt = Date()
        do {
            try viewContext.save()
        } catch {
            entry.text = existingText
            entry.transcriptLocale = existingLocale
            logger.error("Failed to save entry text: \(error.localizedDescription)")
            return false
        }
        HapticManager.shared.entrySaved()
        ReviewManager.shared.recordEntry()
        WidgetCenter.shared.reloadAllTimelines()

        // Show celebration for first-ever entry
        if !UserDefaults.standard.bool(forKey: "hasCompletedFirstEntry") {
            UserDefaults.standard.set(true, forKey: "hasCompletedFirstEntry")
            withAnimation(.spring(response: 0.4)) {
                self.showFirstEntryMoment = true
            }
        }

        // Feed into Digital Twin for learning. The user's mood only — a
        // suggestion is the app's reading of these same words, not a report.
        DigitalTwinEngine.shared.processEntry(
            text: segment,
            mood: entry.userMood,
            date: entry.date ?? Date(),
            duration: twinDuration,
            entryId: entry.id?.uuidString,
            // The recogniser that heard this segment; typed words are read
            // from their text by the engine.
            language: recognizerLocale.map(TranscriptLocale.tag(for:))
        )

        // Something back for what was just said. The whole day's text, as the
        // detail screen reads it, so a second recording refreshes the
        // reflection rather than answering only its last sentence.
        withAnimation(.spring(response: 0.4)) {
            reflection = EntryReflection.make(entryText: entry.text ?? "", entryID: entry.id,
                                              language: entry.transcriptLocale)
            awaitingReflection = false
            // A mood read from the whole day's words, only where there is none
            // or the one there was our own suggestion. The words are already
            // saved; a failed save here only loses the suggestion.
            if entry.refreshSuggestedMood() {
                try? viewContext.save()
            }
        }

        // Fire the "a new star appeared" Live Activity and
        // refresh the persistent streak Live Activity (if opted in).
        Task { @MainActor in
            let streak = currentStreak(in: viewContext)
            let total = totalEntryCount(in: viewContext)
            // Celebrate only the FIRST entry of the day. Subsequent
            // same-day entries must not stack a new "a new star
            // appeared" Live Activity each time.
            if entriesTodayCount(in: viewContext) <= 1 {
                LiveActivityManager.shared.fireStarBirthActivity(
                    streak: streak,
                    totalStars: total,
                    moodRaw: entry.userMood ?? ""
                )
            }
            LiveActivityManager.shared.refreshStreakActivity(
                streak: streak,
                hasEntryToday: true,
                totalEntries: total
            )
        }
        return true
    }

    /// What happens at the moment of capture: before the transcript for voice,
    /// after the text for typing. Assumes the entry has just been saved.
    private func entryCaptured(_ entry: DiaryEntry) {
        WidgetCenter.shared.reloadAllTimelines()
        // Tonight is spoken for, so drop tonight's reminder. The Settings
        // card promises "skips once you've spoken" and this is the moment
        // that makes it true.
        ReminderManager.shared.refresh(in: viewContext)
        // Body Twin: offer this moment's body signals to the review queue.
        // Fire-and-forget — never delays or fails the save. Voice and typed
        // captures on this screen are the ONLY capture sites (onboarding
        // seeds, Siri, imports and edits deliberately never snapshot).
        Task { await BodyTwinManager.shared.captureSnapshotIfEligible() }

        // Research pilot: offer the one-tap self-label right at the capture
        // moment (labels must never be retrospective). Does not wait for
        // transcription; latest-wins if the day already carries a label.
        if pilotLabelingEnabled
            || ProcessInfo.processInfo.arguments.contains("-PilotLabelDemo") {
            withAnimation(.spring(response: 0.4)) { labelTarget = entry }
        }

        offerSkyShareIfDue()
    }

    /// Nights 7, 21 and 42: offer, once each, to share the sky.
    ///
    /// Counted from a fresh fetch rather than `allEntries`, which may not have
    /// caught up with the save that just happened. `consume` marks the night
    /// offered as it decides, so the card never comes back — not after Not
    /// now, not after a relaunch with it still on screen.
    private func offerSkyShareIfDue() {
        let request: NSFetchRequest<DiaryEntry> = DiaryEntry.fetchRequest()
        guard let all = try? viewContext.fetch(request),
              let night = SkyShareOffer.consume(dates: all.compactMap(\.date))
        else { return }
        let facts = Shareables.facts(from: all)
        let image = Shareables.render(.story, facts: facts, includeNames: false, airplane: false)
        withAnimation(.easeOut(duration: 0.25)) {
            skyOffer = SkyOfferPrompt(night: night, image: image,
                                      description: Shareables.storyAccessibilityLabel(facts))
        }
    }

    /// Writes the card already on screen and hands it, with its one line of
    /// text, to the system share sheet. The app sends nothing itself.
    private func shareSky(_ offer: SkyOfferPrompt) {
        guard let url = Shareables.pngURL(.story, image: offer.image) else { return }
        skyShare = SkyShareItems(url: url, text: Shareables.storyShareText(nights: offer.night))
        withAnimation(.easeOut(duration: 0.2)) { skyOffer = nil }
    }

    // MARK: - Time capsule (1.16)

    /// dailyvox://seal: a new entry, typed, with the Seal sheet already up.
    /// Typed because a link is not consent to switch on the microphone; the
    /// spoken route to a capsule is the dial's Seal button, one tap away.
    /// Nothing happens mid-recording, and an open composer is left alone.
    private func openSealFromLink() {
        guard recordingState == .idle, !typing, !showSealSheet else { return }
        // Only one sheet at a time: close the small ones this screen owns.
        moodPickerEntry = nil
        showYourYear = false
        skyShare = nil
        typedSealUntil = nil
        sealFromLink = true
        // Long enough for a sheet being closed (here or Settings, closed by
        // the router) to finish going, and for a cold launch to settle.
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { typing = true }
    }

    /// The dial's Seal button: stop, keep the file, and ask until when. The
    /// recording is not saved anywhere until the sheet answers, so nothing —
    /// the day's entry, the Twin, the reflection — sees it first.
    private func stopRecordingForSeal() {
        HapticManager.shared.recordingStopped()
        recordingState = .idle
        guard let result = recorder.stopRecording() else { return }
        pendingSeal = PendingSealedRecording(url: result.url, duration: result.duration)
        showSealSheet = true
    }

    /// The sheet went away without a date: keep the recording, unsealed,
    /// exactly as Stop would have. Also runs after a seal, when there is
    /// nothing left pending.
    private func keepPendingSealUnsealed() {
        guard let pending = pendingSeal else { return }
        pendingSeal = nil
        recordingState = .processing
        saveEntry(audioURL: pending.url, duration: pending.duration)
    }

    /// A capsule is always its own entry, never appended to the day's. It
    /// counts as a spoken day (the streak is about speaking, and the date is
    /// all the streak reads), but nothing else hears it: no Twin, no
    /// reflection, no suggested mood, no Live Activity, no sky offer. Search
    /// and the Twin get it when it opens (`TimeCapsule.release`).
    private func newSealedEntry(until opensOn: Date) -> DiaryEntry {
        let now = Date()
        let entry = DiaryEntry(context: viewContext)
        entry.id = UUID()
        entry.date = now
        entry.createdAt = now
        entry.updatedAt = now
        entry.text = ""
        entry.isStarred = false
        TimeCapsule.seal(entry, until: opensOn)
        return entry
    }

    private func afterSealing(_ entry: DiaryEntry, until opensOn: Date) {
        if let id = entry.id { TimeCapsule.markPendingRelease(id) }
        HapticManager.shared.entrySaved()
        ReviewManager.shared.recordSeal()
        WidgetCenter.shared.reloadAllTimelines()
        ReminderManager.shared.refresh(in: viewContext)
        ReminderManager.shared.rearmCapsules(in: viewContext)
        let date = LocaleFormat.date(opensOn, template: LocaleFormat.monthDayYear)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
            reviewAfterNote = true
            errorTitle = String(localized: "Sealed", comment: "Time capsule: title of the note after an entry is sealed. One word.")
            errorMessage = String(localized: "It opens on \(date). Until then it is a locked card in your Journal.",
                                  comment: "Time capsule: note after an entry is sealed. The placeholder is the date it opens, already written out for the locale.")
        }
    }

    private func saveSealedTyped(_ text: String, until opensOn: Date) {
        let entry = newSealedEntry(until: opensOn)
        entry.text = text
        entry.noteLanguage(ofAppended: text, recognizerLocale: nil, entryHadText: false)
        do {
            try viewContext.save()
        } catch {
            viewContext.delete(entry)
            logger.error("Failed to save sealed entry: \(error.localizedDescription)")
            ReviewManager.shared.noteFailure()
            HapticManager.shared.error()
            return
        }
        typedText = ""
        typedSealUntil = nil
        typing = false
        afterSealing(entry, until: opensOn)
    }

    private func saveSealedRecording(_ pending: PendingSealedRecording, until opensOn: Date) {
        // Cleared first, so the sheet's onDismiss does not also keep it unsealed.
        pendingSeal = nil
        let entry = newSealedEntry(until: opensOn)
        let name = pending.url.lastPathComponent
        entry.setValue(AudioFileList.encode([name]), forKey: "audioFileNames")
        entry.setValue(name, forKey: "audioFileName")
        entry.setValue(pending.duration, forKey: "duration")
        do {
            try viewContext.save()
        } catch {
            viewContext.delete(entry)
            logger.error("Failed to save sealed recording: \(error.localizedDescription)")
            ReviewManager.shared.noteFailure()
            HapticManager.shared.error()
            return
        }
        afterSealing(entry, until: opensOn)

        #if os(iOS)
        // The words are written into the capsule and nowhere else.
        SpeechTranscriber.shared.transcribeDetailed(from: pending.url) { result in
            DispatchQueue.main.async {
                guard case .success(let transcription) = result, !transcription.text.isEmpty else { return }
                entry.text = transcription.text
                entry.noteLanguage(ofAppended: transcription.text, recognizerLocale: transcription.locale,
                                   entryHadText: false)
                try? viewContext.save()
            }
        }
        #endif
    }

    private func saveEntry(audioURL: URL, duration: TimeInterval) {
        let now = Date()
        let entry = todayEntryForAppend(at: now)

        entry.updatedAt = now
        let newFileName = audioURL.lastPathComponent
        // Accumulate every recording for the day instead of overwriting the last one.
        // Build the list from the existing multi-file field (falling back to the legacy
        // single field) BEFORE we update the legacy field to the newest recording.
        var fileNames = AudioFileList.parse(entry.value(forKey: "audioFileNames") as? String,
                                            legacy: entry.value(forKey: "audioFileName") as? String)
        if !fileNames.contains(newFileName) { fileNames.append(newFileName) }
        entry.setValue(AudioFileList.encode(fileNames), forKey: "audioFileNames")
        entry.setValue(newFileName, forKey: "audioFileName") // latest, kept for back-compat
        let existingDuration = entry.value(forKey: "duration") as? Double ?? 0
        entry.setValue(existingDuration + duration, forKey: "duration")

        do {
            try viewContext.save()
            entryCaptured(entry)
            awaitingReflection = true
        } catch {
            logger.error("Failed to save entry: \(error.localizedDescription)")
            ReviewManager.shared.noteFailure()
            recordingState = .idle
            return
        }

        #if os(iOS)
        SpeechTranscriber.shared.transcribeDetailed(from: audioURL) { result in
            DispatchQueue.main.async {
                switch result {
                case .success(let transcription):
                    commitText(transcription.text, to: entry, twinDuration: entry.duration,
                               recognizerLocale: transcription.locale)
                case .failure(let error):
                    // No words, so nothing to reflect on — never a guess.
                    awaitingReflection = false
                    logger.error("Transcription failed: \(error.localizedDescription)")
                    ReviewManager.shared.noteFailure()
                    // Show user-friendly message for offline/transcription errors
                    let saved = String(localized: "Recording Saved",
                                       comment: "Speak tab: alert title when the recording was kept but has no transcript yet. Not an error. About 20 characters.")
                    if let transcriptionError = error as? SpeechTranscriber.TranscriptionError {
                        self.errorMessage = transcriptionError.errorDescription
                        if transcriptionError == .onDeviceUnavailable { self.errorTitle = saved }
                    } else {
                        self.errorMessage = String(localized: "Transcription failed. Your recording is saved — tap the entry to add text manually.",
                                                   comment: "Speak tab: alert message under 'Recording Saved' when transcription failed but the audio was kept.")
                        self.errorTitle = saved
                    }
                }
                recordingState = .idle
            }
        }
        #else
        recordingState = .idle
        #endif
    }

    // MARK: - Formatting

    private var formattedToday: String {
        LocaleFormat.date(ScreenshotScene.now, template: LocaleFormat.weekdayMonthDay)
    }

    private func formattedTime(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.dateStyle = .none
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }

    private func formatTime(_ time: TimeInterval) -> String {
        let minutes = Int(time) / 60
        let seconds = Int(time) % 60
        return String(format: "%d:%02d", minutes, seconds)
    }

    private func formatDuration(_ duration: TimeInterval) -> String {
        let minutes = Int(duration) / 60
        let seconds = Int(duration) % 60
        if minutes > 0 {
            return "\(minutes)m \(seconds)s"
        }
        return "\(seconds)s"
    }

    private func wordCount(for text: String) -> Int {
        text.split { $0.isWhitespace || $0.isNewline }.count
    }

    // MARK: - Stats

    private var daysRecordedThisYear: Int {
        let calendar = Calendar.current
        let currentYear = calendar.component(.year, from: Date())

        let days: Set<Date> = Set(allEntries.compactMap { entry in
            guard let date = entry.date else { return nil }
            return calendar.startOfDay(for: date)
        })

        return days.filter { calendar.component(.year, from: $0) == currentYear }.count
    }

    private var streakStatus: Streak.Status {
        Streak.status(dates: allEntries.compactMap(\.date))
    }

    /// A returning user is not a new one: "no streak yet" is for an empty
    /// journal only.
    private func streakLine(_ status: Streak.Status) -> String {
        switch status.kind {
        case .new:
            return String(localized: "no streak yet",
                          comment: "Today header, top right, for a journal with no entries.")
        case .active:
            return String(localized: "\(status.current)-day streak",
                          comment: "Today header, top right. Spoken days in the current run; one missed day a week does not end it.")
        case .returning:
            return String(localized: "Welcome back",
                          comment: "Today header, top right, for someone with entries whose run has ended. Replaces 'no streak yet'. No guilt.")
        }
    }
}

/// A recording stopped from the dial's Seal button, before the Seal sheet
/// has said until when.
struct PendingSealedRecording: Equatable {
    let url: URL
    let duration: TimeInterval
}

// MARK: - Stat Badge Component

/// Springy scale-down press feedback for tappable controls (the "buttery" tap feel).
struct SpringPressStyle: ButtonStyle {
    var scale: CGFloat = 0.92
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? scale : 1)
            .animation(.spring(response: 0.3, dampingFraction: 0.55), value: configuration.isPressed)
    }
}

struct StatBadge: View {
    let icon: String
    let value: String
    let color: Color

    var body: some View {
        HStack(spacing: 6) {
            Image(systemName: icon)
                .font(.dv(.caption, weight: .semibold))
            Text(value)
                .font(.dsCaption2)
        }
        .foregroundColor(color)
        .padding(.horizontal, DS.Space.sm)
        .padding(.vertical, 7)
        .background(Capsule().fill(color.opacity(0.12)))
    }
}

// MARK: - Mood Chip

/// The entry's mood under the Today card, and the one tap to change it.
///
/// A suggested mood is drawn as a suggestion — dashed outline, "Sounds calm" —
/// so it never reads as something the user said about themselves. Once they
/// pick, it is solid and plainly theirs. No mood, no chip: an empty slot is
/// better than an invitation the reflection card already crowds.
struct TodayMoodChip: View {
    @ObservedObject var entry: DiaryEntry
    let onTap: () -> Void
    @ObservedObject private var theme = ThemeManager.shared

    private var mood: Mood? {
        guard let m = Mood(rawValue: entry.mood ?? ""), m != .none else { return nil }
        return m
    }

    var body: some View {
        if let mood {
            let suggested = entry.isMoodSuggested
            Button(action: onTap) {
                HStack(spacing: 8) {
                    Image(systemName: mood.icon)
                        .font(.dv(.footnote, weight: .semibold))
                        .foregroundColor(mood.color)
                    Group {
                        if suggested {
                            Text("Sounds \(mood.displayName.lowercased()) \u{2014} tap to change")
                        } else {
                            Text("Feeling \(mood.displayName.lowercased())")
                        }
                    }
                    .font(.dv(.footnote, design: .rounded, weight: .semibold))
                    .foregroundColor(theme.textColor.opacity(suggested ? 0.75 : 0.9))
                    .fixedSize(horizontal: false, vertical: true)
                    Spacer(minLength: 0)
                    Image(systemName: "chevron.forward")
                        .font(.dv(.caption2, weight: .semibold))
                        .foregroundColor(theme.secondaryTextColor)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .frame(minHeight: 44)
                // A rounded rectangle, not a capsule: at large Dynamic Type
                // the label wraps, and a capsule that tall reads as a blob.
                .background(
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .fill(mood.color.opacity(suggested ? 0.06 : 0.12))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(
                        mood.color.opacity(suggested ? 0.45 : 0.0),
                        style: StrokeStyle(lineWidth: 1, dash: suggested ? [4, 3] : []))
                )
            }
            .buttonStyle(.plain)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(suggested
                ? Text("Suggested mood: \(mood.displayName.lowercased()).")
                : Text("Mood: \(mood.displayName.lowercased())."))
            .accessibilityHint(Text("Double-tap to change."))
            .accessibilityAddTraits(.isButton)
        }
    }
}

// MARK: - Reflection Card

/// The payoff after saving: the entry's reflection, and — only when the entry
/// itself names someone or somewhere — one thread to pick up tomorrow.
/// `reflection == nil` is the quiet state while the words are still arriving.
///
/// Text styles throughout, never point sizes, so it grows with Dynamic Type
/// like the text around it. Read as one VoiceOver element: a reflection is a
/// single thought, not three things to swipe through.
struct TodayReflectionCard: View {
    let reflection: EntryReflection?
    @ObservedObject private var theme = ThemeManager.shared

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.sm) {
            HStack(spacing: 6) {
                Image(systemName: "sparkle")
                    .font(.dv(.caption, weight: .semibold))
                Text("Reflection")
                    .font(.dv(.caption, design: .rounded, weight: .bold))
                Spacer(minLength: 0)
                Text("On this iPhone")
                    .font(.dv(.caption2, design: .monospaced))
                    .foregroundColor(theme.secondaryTextColor)
            }
            .foregroundColor(theme.goldText)

            if let reflection {
                Text(reflection.reflection)
                    .font(.dv(.callout))
                    .lineSpacing(3)
                    .foregroundColor(theme.textColor.opacity(0.9))
                    .fixedSize(horizontal: false, vertical: true)

                if let anchor = reflection.anchor {
                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                        Image(systemName: "moon.stars")
                            .font(.dv(.footnote))
                            .foregroundColor(theme.linkColor)
                        Text("For tomorrow: you mentioned \(anchor). Maybe start there.")
                            .font(.dv(.footnote, design: .rounded, weight: .semibold))
                            .foregroundColor(theme.textColor.opacity(0.85))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .padding(.top, 2)
                }
            } else {
                HStack(spacing: 10) {
                    ProgressView()
                        .scaleEffect(0.8)
                    Text("Listening back to what you said\u{2026}")
                        .font(.dv(.footnote))
                        .foregroundColor(theme.secondaryTextColor)
                }
            }
        }
        .padding()
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(theme.cardBackgroundColor)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(DS.Palette.gold.opacity(0.28), lineWidth: 1)
        )
        .themedCardEdge(cornerRadius: 20, softShadow: false)
        .accessibilityElement(children: .combine)
        .accessibilityLabel(accessibilityText)
    }

    private var accessibilityText: Text {
        guard let reflection else {
            return Text("Reflection is on its way.")
        }
        var label = Text("Reflection: \(reflection.reflection)")
        if let anchor = reflection.anchor {
            label = label + Text(verbatim: " ")
                + Text("For tomorrow: you mentioned \(anchor). Maybe start there.")
        }
        return label
    }
}

/// A prompt with a short title and the longer guidance under it. Only the
/// research pilot's neutral prompts use this shape now; the everyday
/// questions live in `DailyQuestions`.
struct EntryPrompt: Equatable {
    let title: String
    let detail: String

    /// Plain, factual prompts (pilot protocol R1 §10 item 5): neutral is the
    /// scarce hard class in real diary data, and most everyday questions
    /// invite an emotional register. Pilot days periodically lead with one
    /// of these instead. Order matters: `DailyQuestions.pilotNeutral` picks
    /// by index.
    static var neutralPrompts: [EntryPrompt] {
        [
            EntryPrompt(
                title: String(localized: "Just log your day",
                              comment: "Research pilot: a neutral question of the day."),
                detail: String(localized: "Walk through your day start to finish - what you did, where, with whom. Facts are enough.",
                               comment: "Research pilot: guidance under the neutral question of the day.")
            ),
            EntryPrompt(
                title: String(localized: "Plain notes",
                              comment: "Research pilot: a neutral question of the day."),
                detail: String(localized: "What did today actually look like? No reflection needed - just what happened.",
                               comment: "Research pilot: guidance under the neutral question of the day.")
            )
        ]
    }
}

// MARK: - Streak / Count helpers (shared with LiveActivityManager)

/// Counts consecutive days (ending today, or yesterday if no entry yet today)
/// that contain at least one diary entry. Returns 0 if none.
func currentStreak(in context: NSManagedObjectContext) -> Int {
    let request = NSFetchRequest<DiaryEntry>(entityName: "DiaryEntry")
    request.sortDescriptors = [NSSortDescriptor(key: "date", ascending: false)]
    guard let entries = try? context.fetch(request) else { return 0 }
    return Streak.current(dates: entries.compactMap(\.date))
}

func totalEntryCount(in context: NSManagedObjectContext) -> Int {
    let request = NSFetchRequest<DiaryEntry>(entityName: "DiaryEntry")
    return (try? context.count(for: request)) ?? 0
}

/// Number of entries created today — used to fire the Star Birth celebration
/// only on the first entry of the day.
func entriesTodayCount(in context: NSManagedObjectContext) -> Int {
    let calendar = Calendar.current
    let startOfDay = calendar.startOfDay(for: Date())
    let endOfDay = calendar.date(byAdding: .day, value: 1, to: startOfDay) ?? Date()
    let request = NSFetchRequest<DiaryEntry>(entityName: "DiaryEntry")
    request.predicate = NSPredicate(format: "date >= %@ AND date < %@", startOfDay as NSDate, endOfDay as NSDate)
    return (try? context.count(for: request)) ?? 0
}

func hasEntryToday(in context: NSManagedObjectContext) -> Bool {
    let calendar = Calendar.current
    let startOfDay = calendar.startOfDay(for: Date())
    let endOfDay = calendar.date(byAdding: .day, value: 1, to: startOfDay) ?? Date()
    let request = NSFetchRequest<DiaryEntry>(entityName: "DiaryEntry")
    request.predicate = NSPredicate(format: "date >= %@ AND date < %@", startOfDay as NSDate, endOfDay as NSDate)
    request.fetchLimit = 1
    return ((try? context.count(for: request)) ?? 0) > 0
}

/// 42 ticks around the record button, drawn as individual capsules so each one
/// has a round cap — a dashed stroke gives square ends and reads as a gear.
private struct TickRing: View {
    let diameter: CGFloat
    let elapsed: Int
    let recording: Bool

    @Environment(\.dvTheme) private var theme
    /// §8.8. Ambient loops are the first thing that has to stop.
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var drift: Double = 0
    @State private var orbit: Double = 0

    var body: some View {
        ZStack {
            ForEach(0..<42, id: \.self) { i in
                Capsule()
                    .fill(colour(for: i))
                    .frame(width: 2.5, height: 7)
                    .offset(y: -diameter / 2)
                    .rotationEffect(.degrees(Double(i) / 42 * 360 + drift))
            }

            // One small gold star, orbiting. Faster while recording: the solar
            // system speeds up while you speak.
            Circle()
                .fill(DS.Palette.gold)
                .frame(width: 7, height: 7)
                .offset(y: -diameter / 2)
                .rotationEffect(.degrees(orbit))
        }
        .frame(width: diameter, height: diameter)
        .onAppear { restartSpin() }
        // The spin used to be started in `onAppear` alone, so the spec's
        // 16s → 12s acceleration on record never happened: this view is not
        // recreated when recording starts, and nothing re-read the flag.
        .onChange(of: recording) { _, _ in restartSpin() }
        .onChange(of: reduceMotion) { _, _ in restartSpin() }
    }

    private func restartSpin() {
        guard !reduceMotion else {
            // Park it, rather than freezing mid-rotation at a random angle.
            withAnimation(.linear(duration: 0.2)) { drift = 0; orbit = 0 }
            return
        }
        withAnimation(.linear(duration: 120).repeatForever(autoreverses: false)) {
            drift = 360
        }
        withAnimation(.linear(duration: recording ? 12 : 16).repeatForever(autoreverses: false)) {
            orbit = 360
        }
    }

    /// Lit ticks are gold — a second spoken is a thing made. Past 42 the ring
    /// stays full rather than wrapping, because it is a shape, not a cutoff.
    private func colour(for i: Int) -> Color {
        let lit = recording && i < min(elapsed, 42)
        if lit { return DS.Palette.gold }
        return theme.isNight
            ? DS.Palette.navyText.opacity(0.22)
            : DS.Palette.gold.opacity(0.35)
    }
}

// MARK: - Today's card window

struct TodayCardHeights: PreferenceKey {
    static var defaultValue: [Int: CGFloat] = [:]
    static func reduce(value: inout [Int: CGFloat], nextValue: () -> [Int: CGFloat]) {
        value.merge(nextValue(), uniquingKeysWith: { $1 })
    }
}

struct TodayRecapFullHeight: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = max(value, nextValue())
    }
}

extension View {
    /// Reports this card's height under `slot` to `TodayCardHeights`.
    func measuredTodayCard(_ slot: Int) -> some View {
        background(GeometryReader { g in
            Color.clear.preference(key: TodayCardHeights.self, value: [slot: g.size.height])
        })
    }
}

/// How tall the window onto Today's cards is: the cards that fit whole, so no
/// card is ever cut by the edge. If not even the first fits, the window is
/// all the room there is and that card scrolls inside it.
enum TodayCardFit {
    static func windowHeight(available: CGFloat, heights: [CGFloat], spacing: CGFloat) -> CGFloat {
        guard available > 0 else { return 0 }
        guard let first = heights.first else { return available }
        if first >= available { return available }
        var used = first
        for h in heights.dropFirst() {
            let next = used + spacing + h
            if next > available { break }
            used = next
        }
        // Rounding slack so a card that fits to the point is not clipped by a
        // fraction.
        return min(available, used.rounded(.up) + 1)
    }
}

