//
//  MoodCheckInViews.swift
//  solyn
//
//  1.16: the one-tap check-in on Today, and the Your year calendar it feeds.
//
//  Mood colours are FIXED (DS.Brand via `Mood.color`) — they mean the same
//  thing under every theme. Everything around them follows the theme.
//  Flat colour throughout: no gradients, no glows.
//

import SwiftUI
import CoreData
import WidgetKit

// MARK: - Swatches

/// The fixed mood colours as hex, so a glyph drawn on one can be picked for
/// contrast the same way the record button's is (`ThemePalette.glyph`).
/// Must match `Mood.color`; `MoodCheckInTests` holds the two together.
enum MoodSwatch {
    static func hex(_ mood: Mood) -> UInt32 {
        switch mood {
        case .none:     return 0x8B9690   // inkMute
        case .happy:    return 0xD9A441   // gold
        case .excited:  return 0xC4956A   // terracotta
        case .grateful: return 0x446F51   // sagePositive
        case .calm:     return 0x8FBF77   // forest
        case .tired:    return 0x5C6A64   // inkSoft
        case .anxious:  return 0x9DC1E4   // starBlue
        case .sad:      return 0x1C2A42   // navySurface
        case .angry:    return 0xD44F45   // coral
        }
    }

    /// The hairline around a swatch. Sad is navy, which all but vanishes
    /// on a night ground; there the edge carries the shape.
    static func edge(_ mood: Mood?, ink: Color, isNight: Bool) -> Color {
        guard let mood else { return .clear }
        return isNight && ContrastMath.ratio(hex(mood), 0x101B2D) < 1.5
            ? ink.opacity(0.5) : ink.opacity(0.14)
    }

    /// White where it reads at 3:1 on the swatch, otherwise near-black.
    static func glyph(on mood: Mood) -> Color {
        let fill = hex(mood)
        return ContrastMath.ratio(0xFFFFFF, fill) >= 3 ? .white : Color(hex: 0x1E2A26)
    }
}

// MARK: - Today card

/// One tap, no recording, no typing. Optional and quiet: it never asks twice
/// and never says you missed a day.
struct MoodCheckInCard: View {
    let onOpenYear: () -> Void

    @Environment(\.managedObjectContext) private var viewContext
    @ObservedObject private var theme = ThemeManager.shared
    /// Today's check-in(s). Keyed on the day the view was made; Today is
    /// rebuilt when the app comes forward on a new day.
    @FetchRequest private var todays: FetchedResults<MoodCheckIn>

    init(onOpenYear: @escaping () -> Void, now: Date = Date()) {
        self.onOpenYear = onOpenYear
        let (start, end) = MoodCheckIns.dayRange(for: now)
        _todays = FetchRequest<MoodCheckIn>(
            sortDescriptors: [NSSortDescriptor(key: "updatedAt", ascending: false)],
            predicate: NSPredicate(format: "day >= %@ AND day < %@", start as NSDate, end as NSDate),
            animation: .default)
    }

    private var current: Mood? {
        guard let raw = todays.first?.mood, let m = Mood(rawValue: raw), m != .none else { return nil }
        return m
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                Group {
                    if let current {
                        Text("Today: \(current.displayName)")
                    } else {
                        Text("How is today, in one tap?")
                    }
                }
                .font(.dv(.caption, design: .rounded, weight: .bold))
                .foregroundColor(theme.goldText)
                .accessibilityAddTraits(.isHeader)
                Spacer(minLength: 8)
                Button(action: onOpenYear) {
                    HStack(spacing: 3) {
                        Text("Your year")
                        Image(systemName: "chevron.forward").font(.dv(.caption2, weight: .semibold))
                    }
                    .font(.dv(.caption, design: .rounded, weight: .semibold))
                    .foregroundColor(theme.accentColor)
                    .frame(minHeight: 32)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("Your year"))
                .accessibilityHint(Text("Opens a calendar of your year, coloured by the moods you chose."))
                .accessibilityIdentifier("openYourYear")
            }

            HStack(spacing: 4) {
                ForEach(Mood.selectableMoods) { mood in
                    moodButton(mood)
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(theme.cardBackgroundColor))
        .themedCardEdge(cornerRadius: 20, softShadow: false)
    }

    private func moodButton(_ mood: Mood) -> some View {
        let selected = current == mood
        let dimmed = current != nil && !selected
        return Button {
            tap(mood)
        } label: {
            ZStack {
                Circle()
                    .fill(mood.color)
                    .frame(width: 34, height: 34)
                    .overlay(Circle().stroke(MoodSwatch.edge(mood, ink: theme.textColor, isNight: theme.isNight),
                                             lineWidth: theme.isNight && mood == .sad ? 1 : 0.5))
                Image(systemName: mood.icon)
                    .font(.dv(size: 14, weight: .semibold))
                    .foregroundColor(MoodSwatch.glyph(on: mood))
                if selected {
                    Circle()
                        .stroke(theme.textColor, lineWidth: 2)
                        .frame(width: 41, height: 41)
                }
            }
            .opacity(dimmed ? 0.6 : 1)
            .frame(maxWidth: .infinity, minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(SpringPressStyle(scale: 0.88))
        .accessibilityLabel(Text(mood.displayName))
        .accessibilityAddTraits(selected ? .isSelected : [])
        .accessibilityHint(selected
            ? Text("Double-tap to take today's check-in back.")
            : Text("Double-tap to check in this mood for today."))
        .accessibilityIdentifier("checkIn.\(mood.rawValue)")
    }

    /// A second tap on another mood replaces the check-in; a tap on the one
    /// already chosen takes it back, so a mis-tap is never stuck.
    private func tap(_ mood: Mood) {
        do {
            if current == mood {
                try MoodCheckIns.clear(in: viewContext)
            } else {
                try MoodCheckIns.set(mood, in: viewContext)
            }
            HapticManager.shared.moodSelected()
            WidgetCenter.shared.reloadAllTimelines()
        } catch {
            HapticManager.shared.error()
        }
    }
}

// MARK: - Your year

/// One cell per day of the year, coloured by the mood that day was given:
/// the check-in, else the mood chosen on that day's entries, latest first.
/// Never a suggested mood, never a sealed entry. Swipe for earlier years.
struct YourYearView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dvTheme) private var theme

    @FetchRequest(sortDescriptors: [NSSortDescriptor(key: "day", ascending: true)])
    private var checkIns: FetchedResults<MoodCheckIn>
    @FetchRequest(
        sortDescriptors: [NSSortDescriptor(keyPath: \DiaryEntry.date, ascending: true)],
        // The calendar skips sealed time capsules until they open.
        predicate: SealedFilter.readablePredicate())
    private var entries: FetchedResults<DiaryEntry>

    @State private var year: Int = Calendar.current.component(.year, from: Date())
    @State private var moods: [Date: Mood] = [:]
    @State private var selectedDay: DaySelection?

    private let calendar = Calendar.current

    private var years: [Int] {
        let current = calendar.component(.year, from: Date())
        let firstEntry = entries.first?.date.map { calendar.component(.year, from: $0) }
        let firstCheckIn = checkIns.first?.day.map { calendar.component(.year, from: $0) }
        let first = [firstEntry, firstCheckIn, current].compactMap { $0 }.min() ?? current
        return Array(first...current)
    }

    private var dataKey: String {
        let edited = entries.lazy.compactMap(\.updatedAt).max()?.timeIntervalSince1970 ?? 0
        let checked = checkIns.lazy.compactMap(\.updatedAt).max()?.timeIntervalSince1970 ?? 0
        return "\(entries.count)|\(edited)|\(checkIns.count)|\(checked)"
    }

    var body: some View {
        VStack(spacing: 0) {
            header
            TabView(selection: $year) {
                ForEach(years, id: \.self) { y in
                    ScrollView {
                        VStack(alignment: .leading, spacing: 16) {
                            YearGrid(year: y, moods: moods, calendar: calendar) { day in
                                selectedDay = DaySelection(day: day)
                            }
                            legend
                            Text("Coloured by the mood you chose: a check-in first, otherwise the mood on that day\u{2019}s latest entry. Suggested moods and sealed entries are left out.")
                                .font(.dv(.footnote))
                                .foregroundColor(theme.secondaryTextColor)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        .padding(.horizontal, 16)
                        .padding(.bottom, 24)
                    }
                    .tag(y)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
        }
        .background(theme.backgroundColor.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .task(id: dataKey) {
            moods = DayMood.byDay(
                checkIns: checkIns.compactMap { c in
                    guard let day = c.day, let mood = c.mood else { return nil }
                    return (day: day, mood: mood)
                },
                entries: entries.map(EntryMoodInput.init),
                calendar: calendar)
        }
        .sheet(item: $selectedDay) { selection in
            DayDetailSheet(day: selection.day)
                .appThemedSheet()
                .presentationDetents([.medium, .large])
        }
    }

    private var header: some View {
        HStack(spacing: 6) {
            Button { dismiss() } label: {
                Text("Done")
                    .font(.dv(.body, design: .rounded, weight: .semibold))
                    .foregroundColor(theme.accentColor)
                    .frame(minHeight: 44)
            }
            .buttonStyle(.plain)
            Spacer()
            Button { step(-1) } label: {
                Image(systemName: "chevron.backward")
                    .font(.dv(.body, weight: .semibold))
                    .frame(width: 44, height: 44)
            }
            .buttonStyle(.plain)
            .foregroundColor(year > (years.first ?? year) ? theme.accentColor : theme.secondaryTextColor.opacity(0.4))
            .disabled(year <= (years.first ?? year))
            .accessibilityLabel(Text("Previous year"))
            VStack(spacing: 0) {
                Text("Your year")
                    .font(.dv(.caption, design: .rounded, weight: .bold))
                    .foregroundColor(theme.goldText)
                Text(verbatim: String(year))
                    .font(.dv(size: 22, weight: .heavy, design: .rounded))
                    .foregroundColor(theme.textColor)
                    .monospacedDigit()
            }
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isHeader)
            Button { step(1) } label: {
                Image(systemName: "chevron.forward")
                    .font(.dv(.body, weight: .semibold))
                    .frame(width: 44, height: 44)
            }
            .buttonStyle(.plain)
            .foregroundColor(year < (years.last ?? year) ? theme.accentColor : theme.secondaryTextColor.opacity(0.4))
            .disabled(year >= (years.last ?? year))
            .accessibilityLabel(Text("Next year"))
            Spacer()
            // Balances "Done" so the year sits centred.
            Text("Done").font(.dv(.body, design: .rounded, weight: .semibold)).hidden()
                .accessibilityHidden(true)
        }
        .padding(.horizontal, 16)
        .padding(.top, 8)
    }

    private func step(_ by: Int) {
        let next = year + by
        guard years.contains(next) else { return }
        withAnimation(.easeInOut(duration: 0.25)) { year = next }
        HapticManager.shared.selectionChanged()
    }

    private var legend: some View {
        let columns = [GridItem(.adaptive(minimum: 92), spacing: 8, alignment: .leading)]
        return LazyVGrid(columns: columns, alignment: .leading, spacing: 8) {
            ForEach(Mood.selectableMoods) { mood in
                HStack(spacing: 6) {
                    RoundedRectangle(cornerRadius: 3, style: .continuous)
                        .fill(mood.color)
                        .overlay(RoundedRectangle(cornerRadius: 3, style: .continuous)
                            .stroke(MoodSwatch.edge(mood, ink: theme.textColor, isNight: theme.isNight), lineWidth: 1))
                        .frame(width: 14, height: 14)
                    Text(mood.displayName)
                        .font(.dv(.caption))
                        .foregroundColor(theme.textColor)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
            }
        }
        .accessibilityElement(children: .combine)
    }
}

struct DaySelection: Identifiable, Hashable {
    let day: Date
    var id: Date { day }
}

/// Twelve columns, one per month; thirty-one rows, one per day. A day that
/// does not exist (30 February) is not drawn; a day with no mood is a faint
/// empty cell.
struct YearGrid: View {
    let year: Int
    let moods: [Date: Mood]
    let calendar: Calendar
    let onSelect: (Date) -> Void

    @Environment(\.dvTheme) private var theme
    private let labelWidth: CGFloat = 18

    var body: some View {
        let today = calendar.startOfDay(for: Date())
        VStack(spacing: 3) {
            // Month initials.
            HStack(spacing: 3) {
                Color.clear.frame(width: labelWidth, height: 1)
                ForEach(0..<12, id: \.self) { m in
                    Text(verbatim: monthInitial(m))
                        .font(.dv(size: 10, weight: .bold, design: .rounded))
                        .foregroundColor(theme.secondaryTextColor)
                        .frame(maxWidth: .infinity)
                        .accessibilityHidden(true)
                }
            }
            ForEach(1...31, id: \.self) { d in
                HStack(spacing: 3) {
                    Text(verbatim: d % 5 == 0 || d == 1 ? "\(d)" : "")
                        .font(.dv(size: 9, weight: .semibold, design: .monospaced))
                        .foregroundColor(theme.secondaryTextColor)
                        .frame(width: labelWidth, alignment: .trailing)
                        .accessibilityHidden(true)
                    ForEach(1...12, id: \.self) { m in
                        cell(month: m, day: d, today: today)
                    }
                }
            }
        }
        .accessibilityElement(children: .contain)
    }

    private func monthInitial(_ index: Int) -> String {
        let symbols = calendar.veryShortStandaloneMonthSymbols
        return index < symbols.count ? symbols[index] : ""
    }

    @ViewBuilder
    private func cell(month: Int, day: Int, today: Date) -> some View {
        if let date = calendar.date(from: DateComponents(year: year, month: month, day: day)),
           calendar.component(.month, from: date) == month {
            let start = calendar.startOfDay(for: date)
            let mood = moods[start]
            let isToday = start == today
            Button { onSelect(start) } label: {
                RoundedRectangle(cornerRadius: 3, style: .continuous)
                    .fill(mood?.color ?? theme.textColor.opacity(start > today ? 0.025 : 0.06))
                    .overlay(
                        RoundedRectangle(cornerRadius: 3, style: .continuous)
                            .stroke(isToday ? theme.textColor : MoodSwatch.edge(mood, ink: theme.textColor, isNight: theme.isNight),
                                    lineWidth: isToday ? 1.5 : 1))
                    .frame(maxWidth: .infinity)
                    .frame(height: 13)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(start > today)
            .accessibilityLabel(Text(verbatim: accessibilityText(date: date, mood: mood)))
            .accessibilityAddTraits(.isButton)
        } else {
            Color.clear.frame(maxWidth: .infinity).frame(height: 13)
                .accessibilityHidden(true)
        }
    }

    private func accessibilityText(date: Date, mood: Mood?) -> String {
        let day = LocaleFormat.date(date, template: LocaleFormat.monthDayYear)
        if let mood {
            return "\(day): \(mood.displayName)"
        }
        return String(localized: "\(day): no mood", comment: "Your year calendar: VoiceOver label of a day with no mood. The placeholder is the date, already written out for the locale.")
    }
}

// MARK: - A day

/// What a tapped day holds: its check-in and its entries (never a sealed one).
struct DayDetailSheet: View {
    let day: Date

    @Environment(\.managedObjectContext) private var viewContext
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dvTheme) private var theme
    @FetchRequest private var entries: FetchedResults<DiaryEntry>
    @FetchRequest private var checkIns: FetchedResults<MoodCheckIn>

    init(day: Date) {
        self.day = day
        let (start, end) = MoodCheckIns.dayRange(for: day)
        _entries = FetchRequest<DiaryEntry>(
            sortDescriptors: [NSSortDescriptor(keyPath: \DiaryEntry.date, ascending: false)],
            predicate: SealedFilter.readable(NSPredicate(format: "date >= %@ AND date < %@", start as NSDate, end as NSDate)))
        _checkIns = FetchRequest<MoodCheckIn>(
            sortDescriptors: [NSSortDescriptor(key: "updatedAt", ascending: false)],
            predicate: NSPredicate(format: "day >= %@ AND day < %@", start as NSDate, end as NSDate))
    }

    private var checkIn: Mood? {
        guard let raw = checkIns.first?.mood, let m = Mood(rawValue: raw), m != .none else { return nil }
        return m
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    if let checkIn {
                        HStack(spacing: 10) {
                            Image(systemName: checkIn.icon)
                                .font(.dv(.footnote, weight: .semibold))
                                .foregroundColor(MoodSwatch.glyph(on: checkIn))
                                .frame(width: 28, height: 28)
                                .background(Circle().fill(checkIn.color))
                            Text("Checked in: \(checkIn.displayName)")
                                .font(.dv(.body, design: .rounded, weight: .semibold))
                                .foregroundColor(theme.textColor)
                        }
                    } else {
                        Text("No check-in this day.")
                            .font(.dv(.subheadline))
                            .foregroundColor(theme.secondaryTextColor)
                    }
                }
                .listRowBackground(theme.cardBackgroundColor)

                Section {
                    if entries.isEmpty {
                        Text("No entries this day.")
                            .font(.dv(.subheadline))
                            .foregroundColor(theme.secondaryTextColor)
                    } else {
                        ForEach(entries) { entry in
                            NavigationLink {
                                EntryDetailView(entry: entry)
                            } label: {
                                VStack(alignment: .leading, spacing: 4) {
                                    HStack(spacing: 6) {
                                        Text(LocaleFormat.date(entry.date ?? day, template: LocaleFormat.time))
                                            .font(.dv(size: 10, weight: .semibold, design: .monospaced))
                                            .foregroundColor(theme.secondaryTextColor)
                                        if let mood = DayMood.mood(of: EntryMoodInput(entry)) {
                                            Text(mood.displayName)
                                                .font(.dv(.caption2, weight: .semibold))
                                                .foregroundColor(theme.textColor)
                                                .padding(.horizontal, 6).padding(.vertical, 2)
                                                .background(Capsule().fill(mood.color.opacity(0.22)))
                                        }
                                    }
                                    Group {
                                        if let text = entry.text, !text.isEmpty {
                                            Text(verbatim: text)
                                        } else {
                                            Text("Recording saved")
                                        }
                                    }
                                        .font(.dv(.subheadline))
                                        .foregroundColor(theme.textColor)
                                        .lineLimit(3)
                                }
                                .padding(.vertical, 2)
                            }
                        }
                    }
                } header: {
                    Text("Entries")
                }
                .listRowBackground(theme.cardBackgroundColor)
            }
            .scrollContentBackground(.hidden)
            .background(theme.backgroundColor.ignoresSafeArea())
            .navigationTitle(LocaleFormat.date(day, template: LocaleFormat.weekdayMonthDayYear))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}
