//
//  StatsView.swift
//  solyn
//
//  Writing streaks and mood trends
//

import SwiftUI
import DailyVoxTwinEngine
import CoreData

struct StatsView: View {
    @Environment(\.dvTheme) private var theme
    @Environment(\.managedObjectContext) private var viewContext
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @ObservedObject private var goalManager = GoalManager.shared

    @FetchRequest(
        sortDescriptors: [NSSortDescriptor(keyPath: \DiaryEntry.date, ascending: false)],
        animation: .default)
    private var entries: FetchedResults<DiaryEntry>

    @State private var showMilestone: Int? = nil

    /// The latest weekly recap — the one Today shows on recap evening, kept
    /// here all week. Counted from the entries in a task, not in `body`.
    @State private var recap: WeeklyRecap?

    /// Moves when the app comes forward, so the recap week rolls over even
    /// while Insights stays open.
    @State private var recapClock = Date()

    /// Embodied insights, computed off the render path in onAppear — the
    /// correlation math must never run inside body (Twin-perf lesson).
    @State private var bodyInsights: [BodyInsight] = []

    /// Cache key for `bodyInsights`: recompute only when the calendar day or
    /// the kept-snapshot count changes, so tab-switching to Insights never
    /// re-walks a multi-year history for the same answer.
    @State private var bodyInsightsKey: BodyInsightsCacheKey?

    private struct BodyInsightsCacheKey: Equatable {
        let day: Date
        let keptCount: Int
    }

    private var isIPad: Bool { horizontalSizeClass == .regular }

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                if entries.isEmpty {
                    emptyStateCard
                } else {
                    if let recap {
                        WeeklyRecapCard(recap: recap, title: recapTitle(recap), entries: entries)
                    }

                    // First week: counts, not claims, until the patterns
                    // below have enough to go on. Top of the screen, because
                    // the first week is when someone opens this to see whether
                    // the app is doing anything with what they said.
                    if let early = EarlySignals.report(for: entries) {
                        EarlySignalsCard(report: early)
                    }

                    // Shareable Weekly Insights
                    WeeklyInsightsSection(entries: Array(entries))

                    // No "AI Insights" card. "AI" is the category this product
                    // defines itself against, and EntryDetailView already
                    // removed its own copy of that card for exactly this
                    // reason: two names on one screen teach people the Twin is
                    // a skin over something generic. Its content also said what
                    // "Your Twin noticed" says, ten points further down the
                    // same scroll.

                    // Streak Card
                    streakCard

                    // Goal Progress Card
                    if goalManager.isEnabled {
                        goalProgressCard
                    }

                    // This Week Activity
                    weekActivityCard

                    // Mood Trends
                    moodTrendsCard

                    // Body & Mood — absent entirely until honest patterns exist
                    if !bodyInsights.isEmpty {
                        bodyCorrelationsCard
                    }

                    // B6: "Your Twin noticed ✦" — the list the spec puts at the
                    // bottom of Insights, and the only part of this screen that
                    // makes a claim rather than reporting a number.
                    twinNoticedSection

                    // Stats Summary
                    statsSummaryCard

                    // Weekly Summary
                    weeklySummaryCard
                }
            }
            .padding()
            .frame(maxWidth: isIPad ? 700 : .infinity)
            .frame(maxWidth: .infinity)
        }
        .background { WarmBackground() }
        .navigationTitle("Insights")
        .task(id: recapKey) { refreshRecap() }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.willEnterForegroundNotification)) { _ in
            recapClock = Date()
        }
        .onAppear {
            refreshBodyInsights()
            // Reached milestones now surface as a gold line INSIDE the streak
            // card, rather than a full-screen gold trophy thrown over the
            // content before the user has read a word of it — "Milestone! Your
            // dedication to self-reflection is paying off", dismissible only by
            // tapping out. That is the gamification the design rules out, on
            // the screen most at risk of it. The haptic stays; the interrupt
            // does not. `checkMilestone` still records what has been seen, so
            // each one is marked once.
            if let milestone = goalManager.checkMilestone(currentStreak: currentStreak) {
                HapticManager.shared.streakMilestone()
                withAnimation(.easeOut(duration: 0.4)) {
                    showMilestone = milestone
                }
            }
        }
    }

    // MARK: - Weekly Recap

    /// Changes when anything the recap reads does: the week it covers, and
    /// any entry added, deleted or edited — an edit must never leave the
    /// recap quoting words the entry no longer has.
    private var recapKey: String {
        let week = Resurfacing.latestRecapWeek(now: recapClock)?.start.timeIntervalSince1970 ?? 0
        let edited = entries.lazy.compactMap(\.updatedAt).max()?.timeIntervalSince1970 ?? 0
        return "\(week)|\(entries.count)|\(edited)"
    }

    private func refreshRecap() {
        let now = Date()
        guard let week = Resurfacing.latestRecapWeek(now: now) else { recap = nil; return }
        // Only the week's entries are snapshotted and read.
        let inWeek = entries.filter { ($0.date).map { $0 >= week.start && $0 < week.end } ?? false }
        recap = Resurfacing.recap(of: PastEntry.snapshots(of: inWeek), week: week,
                                  candidates: Resurfacing.engineCandidates)
    }

    private func recapTitle(_ recap: WeeklyRecap) -> String {
        recap.interval.contains(Date())
            ? String(localized: "This week", comment: "Title of the weekly recap in Insights once the current week's recap is due.")
            : String(localized: "Last week", comment: "Title of the weekly recap in Insights for the previous full week.")
    }

    // MARK: - Empty State

    private var emptyStateCard: some View {
        VStack(spacing: 16) {
            ZStack {
                Circle()
                    .fill(Color.accentColor.opacity(0.08))
                    .frame(width: 80, height: 80)
                Image(systemName: "chart.bar.xaxis")
                    .font(.dv(size: 32))
                    .foregroundColor(.accentColor)
            }

            Text("Your patterns will appear here")
                .font(.dv(.headline, design: .rounded))

            Text("Record a few entries and DailyVox will show streaks, mood trends, and gentle summaries of your writing.")
                .font(.dv(.subheadline))
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 32)
        .padding(.horizontal, 16)
        .background(Color(.secondarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
    }

    // MARK: - Streak Card

    private var streakCard: some View {
        streakCard(streakStatus)
    }

    /// Takes the status once, so one render walks the journal once.
    private func streakCard(_ streakStatus: Streak.Status) -> some View {
        VStack(spacing: 16) {
            HStack {
                // The colour theme's streak mark (paper boat, mug, leaf,
                // ribbon…) where it has one; the flame otherwise.
                let decor = ThemeManager.shared.appliedThemeID.decor
                if decor.streak != .none && !ThemeManager.shared.isNight {
                    StreakMark(mark: decor.streak, colors: decor.motifColors.map { Color(hex: $0) })
                } else {
                    Image(systemName: "flame.fill")
                        .font(.dv(.title2))
                        .foregroundColor(DS.Palette.terracotta)
                }
                Text("Writing Streak")
                    .font(.dv(.headline, design: .rounded))
                Spacer()
            }

            if streakStatus.kind == .returning {
                // Not a flame reading "0 days". Someone who came back has a
                // longest run and days spoken, and both stay on this card.
                VStack(alignment: .leading, spacing: 4) {
                    Text(String(localized: "Welcome back. Your sky kept your place.",
                                comment: "Insights streak card, for someone with entries whose run has ended. Warm, no guilt."))
                        .font(.dv(.title3, design: .rounded, weight: .bold))
                        .foregroundColor(DS.Palette.terracotta)
                    Text(String(localized: "\(streakStatus.daysSpoken) days spoken so far. A new run starts whenever you speak.",
                                comment: "Insights streak card, under the welcome-back line. The number is distinct days with an entry."))
                        .font(.dv(.subheadline))
                        .foregroundColor(.secondary)
                }
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityElement(children: .combine)
            } else {
                HStack(alignment: .bottom, spacing: 4) {
                    Text("\(streakStatus.current)")
                        .font(.dv(size: 48, weight: .bold, design: .rounded))
                        .foregroundColor(DS.Palette.terracotta)
                    Text(streakStatus.current == 1 ? "day" : "days")
                        .font(.dv(.title3))
                        .foregroundColor(.secondary)
                        .padding(.bottom, 8)
                    Spacer()
                }
                .accessibilityElement(children: .combine)
            }

            // The grace rule, in one line, where the number it changes is.
            Text(streakStatus.restingYesterday
                 ? String(localized: "Yesterday was a rest day, and your run is held. One missed day is forgiven once a week.",
                          comment: "Insights streak card: yesterday had no entry and the grace day is keeping the run.")
                 : String(localized: "One missed day won't break a run \u{2014} once a week.",
                          comment: "Insights streak card: explains the grace day rule in one line."))
                .font(.dv(.caption))
                .foregroundColor(.secondary)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: .leading)

            // The milestone, where it belongs: one gold line on the card that
            // is already about the streak. Gold rewards.
            if let milestone = showMilestone {
                HStack(spacing: 8) {
                    Image(systemName: "sparkle")
                        .font(.dv(.caption, weight: .semibold))
                    Text("\(milestone) days. That is a habit now.")
                        .font(.dv(size: 13, weight: .semibold, design: .rounded))
                    Spacer(minLength: 0)
                }
                .foregroundColor(DS.Palette.gold)
                .padding(.vertical, 10)
                .padding(.horizontal, 12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(DS.Palette.gold.opacity(0.12))
                )
            }

            // Streak info
            HStack(spacing: 20) {
                VStack(alignment: .leading) {
                    Text("Longest")
                        .font(.dv(.caption))
                        .foregroundColor(.secondary)
                    Text("\(streakStatus.longest) days")
                        .font(.dv(.subheadline, weight: .medium))
                }

                Divider()
                    .frame(height: 30)

                VStack(alignment: .leading) {
                    Text("This Month")
                        .font(.dv(.caption))
                        .foregroundColor(.secondary)
                    Text("\(entriesThisMonth) entries")
                        .font(.dv(.subheadline, weight: .medium))
                }

                Divider()
                    .frame(height: 30)

                VStack(alignment: .leading) {
                    Text("Total")
                        .font(.dv(.caption))
                        .foregroundColor(.secondary)
                    Text("\(entries.count) entries")
                        .font(.dv(.subheadline, weight: .medium))
                }

                Spacer()
            }
        }
        .dsCard()
    }

    // MARK: - Week Activity Card

    private var weekActivityCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("This Week")
                .font(.dv(.headline, design: .rounded))

            HStack(spacing: 8) {
                ForEach(last7Days, id: \.self) { date in
                    let hasEntry = hasEntryOn(date)
                    VStack(spacing: 6) {
                        Circle()
                            .fill(hasEntry ? Color.accentColor : Color.secondary.opacity(0.2))
                            .frame(width: isIPad ? 44 : 32, height: isIPad ? 44 : 32)
                            .overlay {
                                if hasEntry {
                                    Image(systemName: "checkmark")
                                        .font(.dv(.caption, weight: .bold))
                                        .foregroundColor(.white)
                                }
                            }
                        Text(dayAbbreviation(date))
                            .font(.dv(.caption2))
                            .foregroundColor(.secondary)
                    }
                }
            }
            .frame(maxWidth: .infinity)
        }
        .dsCard()
    }

    // MARK: - Your Twin noticed

    @ViewBuilder
    private var twinNoticedSection: some View {
        let patterns = TwinPatterns.find(
            Array(entries),
            people: DigitalTwinEngine.shared.knowledgeGraph
                .topNodes(ofType: .person, limit: 6)
                .map(\.label)
        )

        VStack(alignment: .leading, spacing: 10) {
            Text("YOUR TWIN NOTICED \u{2726}")
                .font(.dv(size: 10, weight: .semibold, design: .monospaced))
                .tracking(1.2)
                .foregroundColor(ThemeManager.shared.secondaryTextColor)
                .frame(maxWidth: .infinity, alignment: .leading)

            if patterns.isEmpty {
                Text(notEnoughYetCopy)
                    .font(.dv(.subheadline))
                    .foregroundColor(ThemeManager.shared.secondaryTextColor)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(16)
                    .background(RoundedRectangle(cornerRadius: 20, style: .continuous)
                        .fill(ThemeManager.shared.cardBackgroundColor))
            } else {
                ForEach(patterns) { pattern in
                    HStack(alignment: .top, spacing: 11) {
                        // A tinted square with the four-point mark, matching
                        // Android's list exactly — gold, because a pattern is
                        // something the journal MADE.
                        Text("\u{2726}")
                            .font(.dv(size: 13, weight: .bold, design: .rounded))
                            .foregroundColor(ThemeManager.shared.goldText)
                            .frame(width: 28, height: 28)
                            .background(RoundedRectangle(cornerRadius: 9, style: .continuous)
                                .fill(DS.Palette.gold.opacity(0.16)))

                        VStack(alignment: .leading, spacing: 2) {
                            Text(pattern.lead)
                                .font(.dv(size: 14, weight: .bold, design: .rounded))
                                .foregroundColor(ThemeManager.shared.textColor)
                            Text(pattern.detail)
                                .font(.dv(size: 13))
                                .foregroundColor(ThemeManager.shared.secondaryTextColor)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(16)
                    .background(RoundedRectangle(cornerRadius: 20, style: .continuous)
                        .fill(ThemeManager.shared.cardBackgroundColor))
                }
            }
        }
    }

    /// The "not enough yet" line, pointing at the early signals while they
    /// are what there is.
    private var notEnoughYetCopy: String {
        let base = String(localized: "Not enough yet. Patterns appear once there is enough to be sure one is real rather than a coincidence.",
                          comment: "Insights: shown under 'Your Twin noticed' when no pattern has passed its gates.")
        if EarlySignals.report(for: entries) != nil {
            return base + " " + String(localized: "Until then, Early signals at the top shows what can already be counted.",
                                       comment: "Insights: appended to the 'not enough yet' line while the early signals card is showing.")
        }
        if entries.lazy.filter({ $0.date != nil }).count < EarlySignals.minimumEntries {
            return base + " " + String(localized: "Early signals appear from your third entry.",
                                       comment: "Insights: appended to the 'not enough yet' line before the third entry.")
        }
        return base
    }

    // MARK: - Mood Trends Card

    private var moodTrendsCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("Mood Trends")
                    .font(.dv(.headline, design: .rounded))
                Spacer()
                // §2.7's delta badge. Stated against the fortnight BEFORE, so it
                // answers "compared to what" instead of leaving the reader to
                // guess — a bare arrow is a mood ring, not a measurement.
                if let d = moodDelta {
                    Text("\(d >= 0 ? "\u{25B2}" : "\u{25BC}") \(LocaleFormat.decimal(d, fractionDigits: 1, signed: true))")
                        .font(.dv(size: 11, weight: .bold, design: .rounded))
                        .foregroundColor(d >= 0 ? ThemeManager.shared.goldText : DS.Palette.coral)
                }
            }

            if moodData.isEmpty {
                Text("Moods appear here as you record \u{2014} suggested from your words, or set by you.")
                    .multilineTextAlignment(.center)
                    .font(.dv(.subheadline))
                    .foregroundColor(.secondary)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .padding(.vertical, 20)
            } else {
                // Mood distribution
                HStack(spacing: 12) {
                    ForEach(topMoods, id: \.mood) { item in
                        VStack(spacing: 6) {
                            Image(systemName: item.mood.icon)
                                .font(.dv(.body, weight: .semibold))
                                .foregroundColor(item.mood.color)
                                .frame(width: 40, height: 40)
                                .background(
                                    Circle().fill(item.mood.color.opacity(0.14))
                                )
                            Text("\(item.count)")
                                .font(.dv(.title3, design: .rounded, weight: .bold))
                                .foregroundColor(item.mood.color)
                            Text(item.mood.displayName)
                                .font(.dsCaption)
                                .foregroundColor(DS.Palette.inkMute)
                        }
                        .frame(maxWidth: .infinity)
                    }
                }

                // Mood over the last 14 days
                moodStrip
                    .padding(.top, DS.Space.sm)

                if moodChartData.contains(where: \.suggested) {
                    Text("Lighter bars are moods suggested from your words. Tap the mood on an entry to change it.")
                        .font(.dsCaption2)
                        .foregroundColor(DS.Palette.inkMute)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
        .dsCard()
    }

    /// Compact 14-day mood strip — bar height by valence, color by mood, faint dot
    /// for days with no entry. Reads as an intentional trend even with sparse data.
    private var moodStrip: some View {
        let maxH: CGFloat = 66
        return VStack(spacing: DS.Space.xs) {
            HStack(alignment: .bottom, spacing: 5) {
                ForEach(moodChartData, id: \.date) { item in
                    ZStack(alignment: .bottom) {
                        Color.clear.frame(height: maxH)
                        if let mood = item.mood {
                            RoundedRectangle(cornerRadius: 4, style: .continuous)
                                .fill(
                                    LinearGradient(
                                        colors: [mood.color, mood.color.opacity(0.75)],
                                        startPoint: .top, endPoint: .bottom
                                    )
                                )
                                // A suggested mood is drawn lighter: it counts,
                                // but it is the words' reading, not the user's.
                                .opacity(item.suggested ? 0.45 : 1)
                                .frame(height: max(12, maxH * CGFloat(mood.moodValue) / 5.0))
                        } else {
                            Circle()
                                .fill(DS.Palette.inkMute.opacity(0.18))
                                .frame(width: 5, height: 5)
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            HStack {
                Text("2 weeks ago").font(.dsCaption2).foregroundColor(DS.Palette.inkMute)
                Spacer()
                Text("Today").font(.dsCaption2).foregroundColor(DS.Palette.inkMute)
            }
        }
    }

    // MARK: - Body & Mood Card

    /// Patterns between the body signals the user chose to keep and how the
    /// same days felt. The engine (BodyCorrelations) stays silent below 14
    /// paired days or |r| < 0.35, so this card only ever shows real patterns —
    /// and the card itself disappears when there are none.
    private var bodyCorrelationsCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Image(systemName: "figure.mind.and.body")
                    .foregroundColor(DS.Palette.terracotta)
                Text("Body & Mood")
                    .font(.dv(.headline, design: .rounded))
            }

            ForEach(bodyInsights) { insight in
                HStack(alignment: .top, spacing: DS.Space.md) {
                    Image(systemName: bodyInsightIcon(insight.kind))
                        .font(.dv(.subheadline, weight: .semibold))
                        .foregroundColor(bodyInsightColor(insight.kind))
                        .frame(width: 38, height: 38)
                        .background(
                            RoundedRectangle(cornerRadius: 11, style: .continuous)
                                .fill(bodyInsightColor(insight.kind).opacity(0.12))
                        )

                    VStack(alignment: .leading, spacing: 3) {
                        Text(bodyInsightTitle(insight))
                            .font(.dsHeadline)
                        Text(bodyInsightDescription(insight))
                            .font(.dsCaption)
                            .foregroundColor(DS.Palette.inkMute)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    Spacer(minLength: 0)
                }
                .padding(.vertical, 4)
            }

            Text("Patterns from the body signals you chose to keep — a noticing, not a prescription.")
                .font(.dsCaption2)
                .foregroundColor(DS.Palette.inkMute)
        }
        .dsCard()
    }

    /// Feeds kept snapshots + the per-day mood series into the engine.
    ///
    /// Cached and computed off-main: for a Body Twin user with years of
    /// history this walks every entry (Calendar.startOfDay dominates) plus
    /// every kept snapshot — tens of ms that must not ride the tab-switch
    /// frame on every Insights visit. Only the raw (date, mood) pairs are
    /// gathered on the main actor (managed objects are not thread-safe);
    /// the day-bucketing and Pearson math run at utility QoS.
    private func refreshBodyInsights() {
        let kept = KeptSnapshotStore.shared.loadAll()
        guard !kept.isEmpty else {
            bodyInsights = []
            bodyInsightsKey = nil
            return
        }

        let key = BodyInsightsCacheKey(day: Calendar.current.startOfDay(for: Date()),
                                       keptCount: kept.count)
        guard key != bodyInsightsKey else { return }
        bodyInsightsKey = key

        // Main-thread extraction only — no Core Data access off-main.
        // Chosen moods only: "how the day felt" against sleep or steps is a
        // claim about the user, and a mood read from their words is not one.
        let moodPairs: [(date: Date, mood: String)] = entries.compactMap { entry in
            guard let date = entry.date,
                  let moodString = entry.userMood else { return nil }
            return (date, moodString)
        }
        let snapshots = kept.map(\.snapshot)

        Task.detached(priority: .utility) {
            // Mood valence (1–5) per calendar day, real moods only — `.none`
            // is a placeholder, not a reading, and would flatten every
            // correlation. First entry in fetch order (newest) wins a day.
            let calendar = Calendar.current
            var moodByDay: [Date: Double] = [:]
            for pair in moodPairs {
                guard let mood = Mood(rawValue: pair.mood), mood != .none else { continue }
                let day = calendar.startOfDay(for: pair.date)
                if moodByDay[day] == nil { moodByDay[day] = Double(mood.moodValue) }
            }
            let result = BodyCorrelations.compute(snapshots: snapshots, moodByDay: moodByDay)
            await MainActor.run { bodyInsights = result }
        }
    }

    private func bodyInsightIcon(_ kind: BodyInsight.Kind) -> String {
        switch kind {
        case .sleepAndMood: return "moon.zzz.fill"
        case .stepsAndMood: return "figure.walk"
        case .hrvAndMood: return "waveform.path.ecg"
        }
    }

    /// Same signal→color mapping as the review sheet, invite sheet, and
    /// Settings → Health: sleep is sage, steps gold, HRV terracotta.
    private func bodyInsightColor(_ kind: BodyInsight.Kind) -> Color {
        switch kind {
        case .sleepAndMood: return DS.Palette.sage
        case .stepsAndMood: return DS.Palette.gold
        case .hrvAndMood: return DS.Palette.terracotta
        }
    }

    private func bodyInsightTitle(_ insight: BodyInsight) -> String {
        switch insight.kind {
        case .sleepAndMood:
            return insight.movesTogether
                ? String(localized: "Rest and brightness rise together", comment: "Stats tab, Body & Mood card: bold title of a finding that links a Health signal to the user's mood. Brighter days = days whose entries read more positive. About 40 characters. More sleep went with brighter days.")
                : String(localized: "Your sleep writes its own pattern", comment: "Stats tab, Body & Mood card: bold title of a finding that links a Health signal to the user's mood. Brighter days = days whose entries read more positive. About 40 characters. Sleep and mood did not move together.")
        case .stepsAndMood:
            return insight.movesTogether
                ? String(localized: "Moving days glow a little brighter", comment: "Stats tab, Body & Mood card: bold title of a finding that links a Health signal to the user's mood. Brighter days = days whose entries read more positive. About 40 characters. More steps went with brighter days.")
                : String(localized: "Your stiller days glow brighter", comment: "Stats tab, Body & Mood card: bold title of a finding that links a Health signal to the user's mood. Brighter days = days whose entries read more positive. About 40 characters. Fewer steps went with brighter days.")
        case .hrvAndMood:
            return insight.movesTogether
                ? String(localized: "Your calm shows in your morning rhythm", comment: "Stats tab, Body & Mood card: bold title of a finding that links a Health signal to the user's mood. Brighter days = days whose entries read more positive. About 40 characters. Morning heart rate variability (HRV) moved with mood.")
                : String(localized: "Your morning rhythm runs its own way", comment: "Stats tab, Body & Mood card: bold title of a finding that links a Health signal to the user's mood. Brighter days = days whose entries read more positive. About 40 characters. Morning heart rate variability (HRV) did not move with mood.")
        }
    }

    /// The two group means tell the pattern honestly in either direction.
    private func bodyInsightDescription(_ insight: BodyInsight) -> String {
        let days = String(localized: "across \(String(insight.sampleDays)) days", comment: "Stats tab, Body & Mood card: ends the line under a finding ('… — across 42 days.'). The placeholder is how many days the finding rests on. It arrives as digits in a string placeholder, exactly as the English has always printed it (never grouped), so the catalog cannot vary it by count: phrase it so one form reads right for every count.")
        switch insight.kind {
        case .sleepAndMood:
            let bright = LocaleFormat.decimal(insight.signalMeanOnBrighterDays, fractionDigits: 1)
            let dim = LocaleFormat.decimal(insight.signalMeanOnDimmerDays, fractionDigits: 1)
            return String(localized: "Your brighter days followed about \(bright)h of sleep; dimmer ones about \(dim)h — \(days).", comment: "Stats tab, Body & Mood card: line under the finding's title, giving the numbers. 'Brighter' and 'dimmer' days are days whose entries read more or less positive. About 100 characters. The last placeholder is the phrase 'across N days'. First and second placeholders: average hours of sleep with one decimal, already formatted for the locale. 'h' abbreviates hours.")
        case .stepsAndMood:
            let bright = Int(insight.signalMeanOnBrighterDays).formatted()
            let dim = Int(insight.signalMeanOnDimmerDays).formatted()
            return String(localized: "Brighter days carried around \(bright) steps; dimmer ones around \(dim) — \(days).", comment: "Stats tab, Body & Mood card: line under the finding's title, giving the numbers. 'Brighter' and 'dimmer' days are days whose entries read more or less positive. About 100 characters. The last placeholder is the phrase 'across N days'. First and second placeholders: average step counts, already formatted with the locale's grouping.")
        case .hrvAndMood:
            let bright = Int(insight.signalMeanOnBrighterDays.rounded())
            let dim = Int(insight.signalMeanOnDimmerDays.rounded())
            return String(localized: "Morning rhythm (HRV) averaged \(bright) ms on brighter days and \(dim) ms on dimmer ones — \(days).", comment: "Stats tab, Body & Mood card: line under the finding's title, giving the numbers. 'Brighter' and 'dimmer' days are days whose entries read more or less positive. About 100 characters. The last placeholder is the phrase 'across N days'. First and second placeholders: average morning heart rate variability in milliseconds. HRV and ms are the abbreviations Apple Health uses.")
        }
    }

    // MARK: - Stats Summary Card

    private var statsSummaryCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Writing Stats")
                .font(.dv(.headline, design: .rounded))

            LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: isIPad ? 4 : 2), spacing: 16) {
                StatItem(title: String(localized: "Total Words", comment: "Stats tab, Writing Stats card: label under a number in a grid of four. About 16 characters. "), value: "\(totalWords)", icon: "text.word.spacing", color: DS.Palette.sage)
                StatItem(title: String(localized: "Avg Words/Entry", comment: "Stats tab, Writing Stats card: label under a number in a grid of four. About 16 characters. Average words per entry; abbreviate as needed."), value: "\(avgWordsPerEntry)", icon: "chart.bar.fill", color: DS.Palette.forest)
                StatItem(title: String(localized: "Starred", comment: "Stats tab, Writing Stats card: label under a number in a grid of four. About 16 characters. How many entries are starred."), value: "\(starredCount)", icon: "star.fill", color: DS.Palette.gold)
                StatItem(title: String(localized: "With Audio", comment: "Stats tab, Writing Stats card: label under a number in a grid of four. About 16 characters. How many entries keep their audio recording."), value: "\(audioCount)", icon: "waveform", color: DS.Palette.terracotta)
            }
        }
        .dsCard()
    }

    // MARK: - AI Insights Card


    // MARK: - Weekly Summary Card

    private var weeklySummaryCard: some View {
        let summary = InsightsEngine.generateWeeklySummary(from: entries.map(\.twinInput))

        return VStack(alignment: .leading, spacing: 12) {
            HStack {
                Image(systemName: "calendar")
                    .foregroundColor(theme.accentColor)
                Text("Weekly reflection")
                    .font(.dv(.headline, design: .rounded))
            }

            Text(summary)
                .font(.dv(.subheadline))
                .foregroundColor(.secondary)
        }
        .dsCard()
    }

    // MARK: - Goal Progress Card

    private var goalProgressCard: some View {
        let progress = goalManager.progressThisWeek(from: Array(entries))
        let count = goalManager.entriesThisWeek(from: Array(entries))
        let remaining = goalManager.daysRemainingInWeek()

        return VStack(spacing: 16) {
            HStack {
                Image(systemName: "target")
                    .font(.dv(.title2))
                    .foregroundColor(theme.accentColor)
                Text("Weekly Goal")
                    .font(.dv(.headline, design: .rounded))
                Spacer()
                Text("\(count)/\(goalManager.weeklyTarget)")
                    .font(.dv(.subheadline, weight: .medium))
                    .foregroundColor(theme.accentColor)
            }

            ZStack {
                Circle()
                    .stroke(DS.Palette.inkMute.opacity(0.2), lineWidth: 8)
                Circle()
                    .trim(from: 0, to: progress)
                    .stroke(DS.Palette.sage, style: StrokeStyle(lineWidth: 8, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .animation(.spring(response: 0.6), value: progress)

                VStack(spacing: 2) {
                    Text("\(Int(progress * 100))%")
                        .font(.dv(.title2, weight: .bold))
                        .foregroundColor(theme.accentColor)
                    Text("\(remaining) days left")
                        .font(.dv(.caption2))
                        .foregroundColor(.secondary)
                }
            }
            .frame(width: 100, height: 100)

            if progress >= 1.0 {
                Text("Goal reached! Great work this week.")
                    .font(.dv(.caption))
                    .foregroundColor(DS.Palette.forest)
            }
        }
        .dsCard()
    }

    // MARK: - Milestone Overlay


    private func colorFromName(_ name: String) -> Color {
        switch name {
        case "orange": return DS.Palette.terracotta  // terracotta
        case "green": return DS.Palette.forest   // forest green
        case "blue": return DS.Palette.sage    // sage green
        case "yellow": return DS.Palette.gold  // warm gold
        case "pink": return DS.Palette.terracotta    // dusty rose
        case "purple": return DS.Palette.terracotta  // muted plum
        case "indigo": return DS.Palette.starBlue  // twilight blue
        default: return .secondary
        }
    }

    // MARK: - Computed Properties

    // Both streaks go through `Streak` now. Insights was the one screen that
    // had the rule RIGHT, and it still had its own copy of it — which is how
    // the Record tab's wrong copy survived unnoticed.
    private var streakStatus: Streak.Status {
        Streak.status(days: entryDays)
    }

    private var currentStreak: Int {
        streakStatus.current
    }


    private var entryDays: Set<Date> {
        Set(entries.compactMap { $0.date }.map { Calendar.current.startOfDay(for: $0) })
    }

    private var entriesThisMonth: Int {
        let calendar = Calendar.current
        let now = Date()
        return entries.filter { entry in
            guard let date = entry.date else { return false }
            return calendar.isDate(date, equalTo: now, toGranularity: .month)
        }.count
    }

    private var last7Days: [Date] {
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: Date())
        return (0..<7).compactMap { calendar.date(byAdding: .day, value: -$0, to: today) }.reversed()
    }

    private func hasEntryOn(_ date: Date) -> Bool {
        let calendar = Calendar.current
        return entries.contains { entry in
            guard let entryDate = entry.date else { return false }
            return calendar.isDate(entryDate, inSameDayAs: date)
        }
    }

    private func dayAbbreviation(_ date: Date) -> String {
        // The narrow weekday ("M"), which the locale defines, rather than the
        // first letter of the short one: not every script abbreviates that way.
        LocaleFormat.date(date, template: LocaleFormat.narrowWeekday)
    }

    /// Last fortnight against the one before it, on the 1–5 mood scale remapped
    /// to −1…1. Nil until BOTH windows have three entries: a delta computed
    /// from one day on either side is noise wearing a decimal point.
    private var moodDelta: Double? {
        let cal = Calendar.current
        let now = Date()
        guard let cutoff = cal.date(byAdding: .day, value: -14, to: now),
              let priorStart = cal.date(byAdding: .day, value: -28, to: now)
        else { return nil }

        func mean(_ window: [(date: Date, mood: Mood?, suggested: Bool)]) -> Double? {
            let values = window.compactMap { $0.mood }.map { (Double($0.moodValue) - 3) / 2 }
            guard values.count >= 3 else { return nil }
            return values.reduce(0, +) / Double(values.count)
        }

        let all = moodChartData
        let recent = all.filter { $0.date >= cutoff }
        let prior = all.filter { $0.date < cutoff && $0.date >= priorStart }
        guard let r = mean(recent), let p = mean(prior) else { return nil }
        return r - p
    }

    private var moodData: [(mood: Mood, count: Int)] {
        var counts: [Mood: Int] = [:]
        for entry in entries {
            if let moodString = entry.value(forKey: "mood") as? String,
               let mood = Mood(rawValue: moodString),
               mood != .none {
                counts[mood, default: 0] += 1
            }
        }
        return counts.map { ($0.key, $0.value) }.sorted { $0.count > $1.count }
    }

    private var topMoods: [(mood: Mood, count: Int)] {
        Array(moodData.prefix(4))
    }

    /// Suggested and chosen moods both fill the strip — otherwise it stays
    /// empty for nearly everyone — with `suggested` kept so it can be drawn
    /// lighter. "No mood" is no bar, not a middling one.
    private var moodChartData: [(date: Date, mood: Mood?, suggested: Bool)] {
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: Date())

        return (0..<14).compactMap { offset -> (Date, Mood?, Bool)? in
            guard let date = calendar.date(byAdding: .day, value: -offset, to: today) else { return nil }
            let entry = entries.first { entry in
                guard let entryDate = entry.date else { return false }
                return calendar.isDate(entryDate, inSameDayAs: date)
            }
            guard let moodString = entry?.value(forKey: "mood") as? String,
                  let mood = Mood(rawValue: moodString), mood != .none
            else { return (date, nil, false) }
            return (date, mood, entry?.isMoodSuggested ?? false)
        }.reversed()
    }

    private var totalWords: Int {
        entries.reduce(0) { total, entry in
            let text = entry.text ?? ""
            return total + text.split { $0.isWhitespace || $0.isNewline }.count
        }
    }

    private var avgWordsPerEntry: Int {
        guard entries.count > 0 else { return 0 }
        return totalWords / entries.count
    }

    private var starredCount: Int {
        entries.filter { $0.isStarred }.count
    }

    private var audioCount: Int {
        entries.filter { entry in
            let fileName = entry.value(forKey: "audioFileName") as? String
            return fileName != nil && !fileName!.isEmpty
        }.count
    }
}

// MARK: - Stat Item

struct StatItem: View {
    let title: String
    let value: String
    let icon: String
    let color: Color

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.xs) {
            Image(systemName: icon)
                .font(.dv(.subheadline, weight: .semibold))
                .foregroundColor(color)
                .frame(width: 34, height: 34)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(color.opacity(0.14))
                )
            Text(value)
                .font(.dv(size: 26, weight: .bold, design: .rounded))
                .foregroundColor(color)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            Text(title)
                .font(.dsCaption)
                .foregroundColor(DS.Palette.inkMute)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(DS.Space.md)
        .background(
            RoundedRectangle(cornerRadius: DS.Radius.md, style: .continuous)
                .fill(ThemeManager.shared.warmSubtleFill)
        )
    }
}

// MARK: - Mood Extension for Chart

extension Mood {
    var moodValue: Int {
        switch self {
        case .happy, .excited, .grateful: return 5
        case .calm: return 4
        case .tired: return 3
        case .anxious: return 2
        case .sad, .angry: return 1
        case .none: return 3
        }
    }
}

#Preview {
    NavigationStack {
        StatsView()
            .environment(\.managedObjectContext, PersistenceController.preview.container.viewContext)
    }
}
