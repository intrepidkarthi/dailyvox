//
//  TwinChatView.swift
//  solyn
//
//  Ask Your Twin — a conversational interface to explore your journal data.
//
//  v1.7: on Apple-Intelligence devices (iOS 26+) answers come from the
//  on-device Foundation Models Twin — free-text questions, grounded in
//  retrieved journal entries, every answer citing the entries it drew from,
//  audited before render (engine `FoundationTwinChat`). Everywhere else, and
//  whenever the brain declines a turn, the classic template chat answers via
//  the engine's eval-locked `TwinResponseGenerator`. Zero network calls on
//  either path.
//
//  The in-tree template copy was deleted in v1.7 — `TwinQuestion` and
//  `TwinResponseGenerator` now resolve to the engine's injectable,
//  eval-tested definitions (DailyVoxTwinEngine/TwinChat.swift).
//

import SwiftUI
import CoreData
import DailyVoxTwinEngine
#if canImport(FoundationModels)
import FoundationModels
#endif

// MARK: - Chat Message

struct TwinChatMessage: Identifiable {
    let id = UUID()
    let text: String
    let isUser: Bool
    let timestamp = Date()
    /// Journal entries this answer cited ("From your journal" chips).
    var citations: [TwinChatEvidence] = []
    /// Whether each citation shows its match percentage. Only English is
    /// searched by meaning; elsewhere the score is a word-overlap number and
    /// Search hides it too.
    var showsMatch: Bool = true
}

// MARK: - Twin Chat View

struct TwinChatView: View {
    /// A question to ask on open, from B4's "Ask about this".
    ///
    /// The chat is the same chat either way — seeding it just means the user
    /// arrives at an answer instead of at an empty box, which is the entire
    /// argument for the suggestion chips too.
    var seedQuestion: String? = nil

    @ObservedObject private var themeManager = ThemeManager.shared
    @ObservedObject private var brain = TwinBrainManager.shared
    @ObservedObject private var twinVoice = TwinVoiceService.shared
    @Environment(\.managedObjectContext) private var viewContext

    @State private var messages: [TwinChatMessage] = []
    @State private var askedQuestions: Set<TwinQuestion> = []
    @State private var inputText = ""
    @State private var isThinking = false
    @State private var latestFollowUps: [String] = []
    @State private var pipeline: Any?
    @State private var citationEntry: DiaryEntry?
    /// Which reply is currently being spoken, so only that bubble shows a Stop control.
    @State private var speakingMessageID: UUID?
    private let evidenceAdapter = TwinChatEvidenceAdapter()

    var body: some View {
        VStack(spacing: 0) {
            // Chat messages
            GeometryReader { viewport in
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(spacing: 16) {
                        // Welcome message. Centred in the empty screen rather
                        // than parked under the header with two thirds of the
                        // view left as dead cream beneath it — an invitation to
                        // ask something should sit in the middle of the space
                        // it is inviting you into.
                        if messages.isEmpty {
                            Spacer(minLength: 0)
                            welcomeCard
                            Spacer(minLength: 0)
                        }

                        ForEach(messages) { message in
                            chatBubble(for: message)
                        }

                        if isThinking {
                            thinkingBubble
                        }

                        // Invisible anchor for scrolling
                        Color.clear
                            .frame(height: 1)
                            .id("bottom")
                    }
                    .padding(.horizontal)
                    .padding(.bottom, 8)
                    // Only when empty: a conversation should start at the top
                    // and grow downward, so the fill must not apply once there
                    // are messages.
                    .frame(minHeight: messages.isEmpty ? viewport.size.height : 0)
                }
                .onChange(of: messages.count) { _ in
                    withAnimation(.easeOut(duration: 0.3)) {
                        proxy.scrollTo("bottom", anchor: .bottom)
                    }
                }
                .onChange(of: isThinking) { _ in
                    withAnimation(.easeOut(duration: 0.3)) {
                        proxy.scrollTo("bottom", anchor: .bottom)
                    }
                }
            }
            }

            Divider()
                .background(themeManager.secondaryTextColor.opacity(0.3))

            // Free-text input on EVERY device: the Foundation-Models brain
            // answers where available; everywhere else questions run through
            // semantic retrieval ("closest entries from your journal").
            inputBar
            if brain.status == .modelNotReady || brain.status == .appleIntelligenceOff {
                classicModeCaption
            }

            // Suggested questions chips
            questionChips
        }
        // Ask pins its input bar and chips to the bottom, so it collides with
        // the floating tab bar exactly as the record button did. barHeight, not
        // reservedHeight: this content is already inside the safe area, and the
        // larger value counted the home-indicator strip twice — that was the
        // band of dead space above the bar.
        .dailyVoxDockedBarClearance()
        .toolbar(.hidden, for: .navigationBar)
        .onAppear { askSeedIfNeeded() }
        .safeAreaInset(edge: .top) {
            // §2.6's subtitle. It is a claim the user can check — airplane mode,
            // and the answers still arrive — so it belongs on the screen making
            // the claim rather than buried in Settings.
            VStack(alignment: .leading, spacing: 2) {
                Text("Ask your Twin")
                    .font(.dv(size: 28, weight: .heavy, design: .rounded))
                    .foregroundColor(themeManager.textColor)
                Text("ANSWERS WITH RECEIPTS \u{00B7} 0 NETWORK CALLS")
                    .font(.dv(size: 10, weight: .semibold, design: .monospaced))
                    .tracking(0.8)
                    .foregroundColor(themeManager.secondaryTextColor)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .padding(.bottom, 10)
            .background(themeManager.backgroundColor)
        }
        .background(themeManager.backgroundColor.ignoresSafeArea())
        .task {
            // The chat's grounding depends on index freshness — the save path
            // in TodayView doesn't index, so catch up here (idempotent).
            SemanticSearchManager.shared.indexAll(from: viewContext)
            if pipeline == nil {
                pipeline = brain.makePipeline()
            }
        }
        .sheet(item: $citationEntry) { entry in
            NavigationView {
                EntryDetailView(entry: entry)
            }
            .environment(\.managedObjectContext, viewContext)
        }
    }

    // MARK: - Welcome Card

    private var welcomeCard: some View {
        VStack(spacing: 16) {
            // Small twin orb
            ZStack {
                Circle()
                    .fill(
                        RadialGradient(
                            colors: [
                                themeManager.accentColor.opacity(0.6),
                                themeManager.accentColor.opacity(0.2),
                                .clear
                            ],
                            center: .center,
                            startRadius: 10,
                            endRadius: 40
                        )
                    )
                    .frame(width: 80, height: 80)

                Image(systemName: "person.crop.circle.fill")
                    .font(.dv(size: 30))
                    .foregroundStyle(.white)
            }

            Text("Ask me anything about your journal")
                .font(.dv(.headline))
                .foregroundColor(themeManager.textColor)

            Text(brain.isActive
                 ? "Ask in your own words, or tap a question below. Answers come from your entries, on this device — and show which entries they drew from."
                 : "Ask in your own words and I'll surface the closest entries from your journal, or tap a question below. Everything stays on this iPhone.")
                .font(.dv(.subheadline))
                .foregroundColor(themeManager.secondaryTextColor)
                .multilineTextAlignment(.center)
                .padding(.horizontal)

            // Said up front, once, to someone who speaks a language Ask cannot
            // read yet, so the calm line under a question is not a surprise.
            if !AskLanguage.understands(speaking: SpeechTranscriber.speakerLocale) {
                Text(AskLanguage.unsupportedMessage)
                    .font(.dv(.footnote))
                    .foregroundColor(themeManager.secondaryTextColor)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal)
            }
        }
        .padding(.vertical, 24)
    }

    // MARK: - Chat Bubble

    private func chatBubble(for message: TwinChatMessage) -> some View {
        HStack(alignment: .top, spacing: 8) {
            if message.isUser {
                Spacer(minLength: 60)
            } else {
                twinOrb
                    .padding(.top, 4)
            }

            VStack(alignment: message.isUser ? .trailing : .leading, spacing: 4) {
                Text(message.text)
                    .font(.dv(.subheadline))
                    .foregroundColor(message.isUser ? .white : themeManager.textColor)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(
                        RoundedRectangle(cornerRadius: 18, style: .continuous)
                            .fill(message.isUser
                                  ? themeManager.accentColor
                                  : themeManager.cardBackgroundColor)
                    )

                if !message.citations.isEmpty {
                    citationRow(for: message.citations, showsMatch: message.showsMatch)
                }

                // Read-aloud, on the Twin's replies only — there is no reason to speak the
                // user's own question back at them.
                if !message.isUser, twinVoice.isEnabled {
                    speakButton(for: message)
                }
            }

            if !message.isUser {
                Spacer(minLength: 40)
            }
        }
    }

    private func speakButton(for message: TwinChatMessage) -> some View {
        let speakingThis = twinVoice.isSpeaking && speakingMessageID == message.id
        return Button {
            if speakingThis {
                twinVoice.stop()
                speakingMessageID = nil
            } else {
                speakingMessageID = message.id
                twinVoice.speak(message.text)
            }
        } label: {
            HStack(spacing: 5) {
                Image(systemName: speakingThis ? "stop.circle.fill" : "speaker.wave.2.fill")
                Text(speakingThis ? "Stop" : "Read aloud")
            }
            .font(.dv(.caption2))
            .foregroundColor(themeManager.secondaryTextColor)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(Capsule().fill(themeManager.cardBackgroundColor.opacity(0.6)))
        }
        .buttonStyle(.plain)
        .padding(.leading, 4)
        .accessibilityLabel(speakingThis ? "Stop reading" : "Read this reply aloud")
    }

    private var twinOrb: some View {
        ZStack {
            Circle()
                .fill(
                    RadialGradient(
                        colors: [
                            themeManager.accentColor.opacity(0.7),
                            themeManager.accentColor.opacity(0.3)
                        ],
                        center: .center,
                        startRadius: 2,
                        endRadius: 14
                    )
                )
                .frame(width: 28, height: 28)

            Image(systemName: "person.crop.circle.fill")
                .font(.dv(.caption))
                .foregroundStyle(.white)
        }
    }

    private var thinkingBubble: some View {
        HStack(alignment: .top, spacing: 8) {
            twinOrb
                .padding(.top, 4)
            HStack(spacing: 8) {
                ProgressView()
                    .controlSize(.small)
                Text("Thinking…")
                    .font(.dv(.subheadline))
                    .foregroundColor(themeManager.secondaryTextColor)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .fill(themeManager.cardBackgroundColor)
            )
            Spacer(minLength: 40)
        }
    }

    // MARK: - Citations

    private func citationRow(for citations: [TwinChatEvidence], showsMatch: Bool) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("FROM YOUR ENTRIES")
                .font(.dv(size: 9.5, weight: .semibold, design: .monospaced))
                .tracking(1.1)
                .foregroundColor(themeManager.secondaryTextColor)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    // The solid count chip that leads the row in B5. It is the
                    // claim the whole screen is making — an answer with a number
                    // of receipts behind it — so it is stated once, filled,
                    // rather than left for the reader to count the chips.
                    Text("\(citations.count) CITED \u{2726}")
                        .font(.dv(size: 9.5, weight: .semibold, design: .monospaced))
                        .tracking(0.8)
                        .foregroundColor(themeManager.isNight ? DS.Palette.navy : Color.white)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Capsule().fill(themeManager.goldText))
                        .accessibilityLabel("\(citations.count) entries cited")

                    ForEach(citations) { citation in
                        Button {
                            citationEntry = entry(for: citation.entryId)
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: "book.closed.fill")
                                    .font(.dv(.caption2))
                                Text(showsMatch
                                     ? "\(citation.date, format: .dateTime.month(.abbreviated).day()) · \(Int(citation.score * 100))%"
                                     : "\(citation.date, format: .dateTime.month(.abbreviated).day())")
                                    .font(.dv(.caption2))
                            }
                            .foregroundColor(themeManager.accentColor)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(
                                Capsule()
                                    .fill(themeManager.accentColor.opacity(0.12))
                            )
                        }
                    }
                }
            }
        }
        .padding(.leading, 4)
    }

    // MARK: - Input Bar

    private var inputBar: some View {
        HStack(spacing: 10) {
            TextField("Ask your twin anything…", text: $inputText, axis: .vertical)
                .font(.dv(.subheadline))
                .lineLimit(1...4)
                .padding(.horizontal, 14)
                .padding(.vertical, 9)
                .background(
                    Capsule()
                        .fill(themeManager.cardBackgroundColor)
                )
                .onSubmit { sendFreeText() }

            Button {
                sendFreeText()
            } label: {
                Image(systemName: "arrow.up.circle.fill")
                    .font(.dv(size: 30))
                    .foregroundColor(canSend ? themeManager.accentColor : themeManager.secondaryTextColor.opacity(0.4))
            }
            .disabled(!canSend)
        }
        .padding(.horizontal)
        .padding(.vertical, 8)
        .background(themeManager.backgroundColor)
    }

    private var canSend: Bool {
        !inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && !isThinking
    }

    private var classicModeCaption: some View {
        Text(brain.status == .modelNotReady
             ? "Classic mode — Apple Intelligence is still preparing the on-device model."
             : "Classic mode — turn on Apple Intelligence in Settings for conversational answers.")
            .font(.dv(.caption2))
            .foregroundColor(themeManager.secondaryTextColor)
            .padding(.top, 6)
    }

    // MARK: - Question Chips

    private var questionChips: some View {
        VStack(spacing: 8) {
            if offersQuestionBank && !brain.isActive && availableQuestions.isEmpty {
                Text("You've asked all the questions! Tap any to ask again.")
                    .font(.dv(.caption))
                    .foregroundColor(themeManager.secondaryTextColor)
                    .padding(.top, 8)
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    // Model-suggested follow-ups lead the row (FM path).
                    ForEach(latestFollowUps, id: \.self) { followUp in
                        Button {
                            send(text: followUp)
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "arrow.turn.down.right")
                                    .font(.dv(.caption2))
                                Text(followUp)
                                    .font(.dv(.caption))
                                    .lineLimit(1)
                            }
                            .foregroundColor(themeManager.accentColor)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(
                                Capsule()
                                    .fill(themeManager.accentColor.opacity(0.15))
                            )
                            .overlay(
                                Capsule()
                                    .strokeBorder(themeManager.accentColor.opacity(0.3), lineWidth: 1)
                            )
                        }
                    }

                    ForEach(offersQuestionBank ? displayedQuestions : []) { question in
                        Button {
                            askQuestion(question)
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: question.icon)
                                    .font(.dv(.caption2))
                                Text(question.rawValue)
                                    .font(.dv(.caption))
                                    .lineLimit(1)
                            }
                            .foregroundColor(askedQuestions.contains(question)
                                             ? themeManager.secondaryTextColor
                                             : themeManager.accentColor)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(
                                Capsule()
                                    .fill(askedQuestions.contains(question)
                                          ? themeManager.cardBackgroundColor.opacity(0.6)
                                          : themeManager.accentColor.opacity(0.15))
                            )
                            .overlay(
                                Capsule()
                                    .strokeBorder(
                                        askedQuestions.contains(question)
                                        ? Color.clear
                                        : themeManager.accentColor.opacity(0.3),
                                        lineWidth: 1
                                    )
                            )
                        }
                    }
                }
                .padding(.horizontal)
            }
            .padding(.vertical, 10)
        }
        .background(themeManager.backgroundColor)
    }

    // MARK: - Logic

    /// The ten template questions, and their answers, are English. Someone
    /// who speaks another language gets their own questions answered from
    /// their entries, and no row of English chips.
    private var offersQuestionBank: Bool {
        (LanguageGate.baseCode(SpeechTranscriber.speakerLocale.language.languageCode?.identifier) ?? "en") == "en"
    }

    private var availableQuestions: [TwinQuestion] {
        TwinQuestion.allCases.filter { !askedQuestions.contains($0) }
    }

    private var displayedQuestions: [TwinQuestion] {
        // Show unasked first, then asked ones
        let unasked = TwinQuestion.allCases.filter { !askedQuestions.contains($0) }
        let asked = TwinQuestion.allCases.filter { askedQuestions.contains($0) }
        return unasked + asked
    }

    /// Runs once. `messages.isEmpty` rather than a flag, because the sheet is
    /// rebuilt on every presentation and a `@State` bool would survive it.
    private func askSeedIfNeeded() {
        // Screenshot mode only: ask a real question so the store frame shows an
        // answer with its citation chips, which is the whole claim this screen
        // makes — an empty invitation demonstrates nothing.
        if ScreenshotScene.current == .ask, messages.isEmpty {
            // A question worth photographing ("My mornings" produced a shrug;
            // the canned one produces citations). See `ScreenshotScene.cannedAsk`.
            send(text: ScreenshotScene.cannedAsk)
            return
        }
        guard let seedQuestion, messages.isEmpty else { return }
        send(text: seedQuestion)
    }

    private func askQuestion(_ question: TwinQuestion) {
        askedQuestions.insert(question)
        if brain.isActive {
            // Chips are one-tap prompt fillers on the FM path.
            send(text: question.rawValue)
        } else {
            // Classic path — the engine's eval-locked template surface.
            let userMessage = TwinChatMessage(text: question.rawValue, isUser: true)
            messages.append(userMessage)
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
                let responseText = TwinResponseGenerator.generateResponse(
                    for: question,
                    twin: DigitalTwinEngine.shared,
                    profile: TwinChatProfile(from: LocalAIEngine.shared.userProfile))
                let twinMessage = TwinChatMessage(text: responseText, isUser: false)
                withAnimation(.easeIn(duration: 0.2)) {
                    messages.append(twinMessage)
                }
            }
        }
    }

    private func sendFreeText() {
        let trimmed = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        inputText = ""
        send(text: trimmed)
    }

    /// The Foundation-Models path: grounded, cited, audited (engine-side).
    private func send(text: String) {
        guard !isThinking else { return }
        messages.append(TwinChatMessage(text: text, isUser: true))
        latestFollowUps = []

        // A question in a language the Twin cannot read gets a calm line, not
        // an answer composed from words it could not read (plan D7, B-11).
        let language = AskLanguage.language(of: text, speaking: SpeechTranscriber.speakerLocale)
        guard LanguageGate.supports(.askTwin, languageCode: language) else {
            withAnimation(.easeIn(duration: 0.2)) {
                messages.append(TwinChatMessage(text: AskLanguage.unsupportedMessage, isUser: false))
            }
            return
        }
        isThinking = true

        Task {
            var turn: TwinChatTurn?

            #if canImport(FoundationModels)
            // The brain only where the system model also speaks the question's
            // language; otherwise the retrieval path below answers, exactly as
            // on a device with no model. English skips the check: it is the
            // language the brain has always been asked in.
            if #available(iOS 26.0, *), let brainPipeline = pipeline as? FoundationTwinChat,
               language == "en" || FoundationTwinChat.supportsLanguage(of: Locale(identifier: language)) {
                turn = await brainPipeline.ask(text, language: language)
            }
            #endif

            if turn == nil {
                // Retrieval path — every device, no model required: semantic
                // search resolves the closest entries; the deterministic
                // composer quotes them verbatim with citations.
                let evidence = await evidenceAdapter.recall(query: text, topK: 3, dateRange: nil)
                turn = RetrievalAnswerComposer.compose(
                    question: text,
                    evidence: evidence,
                    twin: DigitalTwinEngine.shared,
                    profile: TwinChatProfile(from: LocalAIEngine.shared.userProfile),
                    language: language)
            }

            isThinking = false
            withAnimation(.easeIn(duration: 0.2)) {
                messages.append(TwinChatMessage(text: turn?.answer ?? "",
                                                isUser: false,
                                                citations: turn?.citations ?? [],
                                                showsMatch: language == "en"))
            }
            latestFollowUps = turn?.suggestedFollowUps ?? []
        }
    }

    private func entry(for idString: String) -> DiaryEntry? {
        guard let uuid = UUID(uuidString: idString) else { return nil }
        let request = NSFetchRequest<DiaryEntry>(entityName: "DiaryEntry")
        // Never a sealed time capsule, even if an index still knew it.
        request.predicate = SealedFilter.readable(NSPredicate(format: "id == %@", uuid as CVarArg))
        request.fetchLimit = 1
        return (try? viewContext.fetch(request))?.first
    }
}

#Preview {
    NavigationView {
        TwinChatView()
    }
}
