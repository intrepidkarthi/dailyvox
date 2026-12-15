//
//  TimeCapsuleViews.swift
//  solyn
//
//  1.16 time capsule surfaces: the Seal sheet, the locked card in the
//  Journal, and the locked page with "Open early" behind a confirmation.
//
//  The copy never says a capsule cannot be opened. It is hidden, not locked
//  away: the honest sentence is "nothing in DailyVox reads it until then".
//

import SwiftUI
import CoreData

// MARK: - Seal sheet

/// "Seal it": 1 month, 6 months, 1 year, or a date. Used by the typed
/// composer and by the recording dial's Seal button.
struct SealSheet: View {
    /// The label of the way out. "Cancel" from the composer; from the dial,
    /// where the recording already exists, "Keep it unsealed".
    let dismissTitle: String
    let onSeal: (Date) -> Void
    let onDismiss: () -> Void

    @Environment(\.dvTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// Set by the Seal button: the letter closes and is stamped, then the
    /// sheet seals and goes.
    @State private var sealing = false
    // A screenshot run shows the year-long seal the store copy talks about.
    @State private var choice: Choice = ScreenshotScene.current == .seal ? .oneYear : .sixMonths
    @State private var pickedDay: Date = Calendar.current.date(byAdding: .month, value: 3, to: Date()) ?? Date()
    private let now = Date()

    enum Choice: Hashable, CaseIterable {
        case oneMonth, sixMonths, oneYear, pick
    }

    private func capsuleChoice(_ c: Choice) -> TimeCapsule.Choice {
        switch c {
        case .oneMonth: return .oneMonth
        case .sixMonths: return .sixMonths
        case .oneYear: return .oneYear
        case .pick: return .on(pickedDay)
        }
    }

    /// The Seal button: the action colour, except Grille by night, where
    /// sealing is gold (the one thing its gold means).
    private var sealFillHex: UInt32 {
        let p = ThemeRuntime.palette
        return theme.isNight ? p.gold : p.sage
    }
    private var sealFill: Color { Color(hex: sealFillHex) }
    private var onAccent: Color { Color(hex: ThemeRuntime.palette.glyph(on: sealFillHex)) }

    private var opensOn: Date { TimeCapsule.opensOn(capsuleChoice(choice), sealedAt: now) }

    private func title(_ c: Choice) -> String {
        switch c {
        case .oneMonth: return String(localized: "1 month", comment: "Seal sheet (time capsule): option, open this entry in one month. About 12 characters.")
        case .sixMonths: return String(localized: "6 months", comment: "Seal sheet (time capsule): option, open this entry in six months. About 12 characters.")
        case .oneYear: return String(localized: "1 year", comment: "Seal sheet (time capsule): option, open this entry in one year. About 12 characters.")
        case .pick: return String(localized: "Pick a date", comment: "Seal sheet (time capsule): option that shows a calendar to choose the day the entry opens. About 14 characters.")
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    // The letter, open; sealing closes it and stamps the wax.
                    SealedLetterView(state: sealing ? .sealed : .open, width: 150)
                        .frame(maxWidth: .infinity)
                    HStack(spacing: 10) {
                        Text("Seal it", comment: "Typed-entry sheet and recording dial: control that saves the entry as a time capsule, opened on a later date. Two short words.")
                            .font(.dv(.title2, design: .rounded, weight: .bold))
                            .foregroundColor(theme.textColor)
                            .accessibilityAddTraits(.isHeader)
                        Spacer(minLength: 0)
                        GrilleRow(width: 34, colour: theme.textColor)
                    }
                    Text("A message to your future self. Until the day it opens it is a locked card in your Journal, and nothing in DailyVox reads it \u{2014} not search, Ask, your Twin or your mood calendar.")
                        .font(.dv(.subheadline))
                        .foregroundColor(theme.secondaryTextColor)
                        .fixedSize(horizontal: false, vertical: true)

                    VStack(spacing: 0) {
                        ForEach(Choice.allCases, id: \.self) { c in
                            Button {
                                withAnimation(.easeOut(duration: 0.15)) { choice = c }
                                HapticManager.shared.selectionChanged()
                            } label: {
                                HStack(spacing: 12) {
                                    // The grille's choice mark: one slot, gold when chosen.
                                    GrilleChoiceSlot(chosen: choice == c, outline: theme.secondaryTextColor)
                                    Text(title(c))
                                        .font(.dv(.body, weight: choice == c ? .semibold : .regular))
                                        .foregroundColor(theme.textColor)
                                    Spacer()
                                    if c != .pick {
                                        Text(LocaleFormat.date(TimeCapsule.opensOn(capsuleChoice(c), sealedAt: now),
                                                               template: LocaleFormat.monthDayYear))
                                            .font(.dv(.footnote, design: .monospaced))
                                            .foregroundColor(theme.secondaryTextColor)
                                    }
                                }
                                .padding(.horizontal, 16)
                                .frame(minHeight: 52)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            .accessibilityAddTraits(choice == c ? .isSelected : [])
                            if c != Choice.allCases.last {
                                Rectangle().fill(theme.lineColor).frame(height: 1)
                                    .padding(.leading, 16)
                            }
                        }
                    }
                    .background(RoundedRectangle(cornerRadius: DS.Radius.lg, style: .continuous).fill(theme.cardBackgroundColor))
                    .overlay(RoundedRectangle(cornerRadius: DS.Radius.lg, style: .continuous).stroke(theme.lineColor, lineWidth: 1))

                    if choice == .pick {
                        DatePicker(String(localized: "Opens on", comment: "Seal sheet (time capsule): label of the calendar for the day the entry opens. About 12 characters."),
                                   selection: $pickedDay,
                                   in: TimeCapsule.earliestPickableDay(from: now)...,
                                   displayedComponents: .date)
                            .datePickerStyle(.graphical)
                            .tint(theme.accentColor)
                            .padding(8)
                            .background(RoundedRectangle(cornerRadius: DS.Radius.lg, style: .continuous).fill(theme.cardBackgroundColor))
                            .overlay(RoundedRectangle(cornerRadius: DS.Radius.lg, style: .continuous).stroke(theme.lineColor, lineWidth: 1))
                    }

                    Text("You can open it early from the Journal. It is hidden, not encrypted: anyone who can open your journal can open it.")
                        .font(.dv(.footnote))
                        .foregroundColor(theme.secondaryTextColor)
                        .fixedSize(horizontal: false, vertical: true)

                    Button {
                        guard !sealing else { return }
                        let date = opensOn
                        sealing = true
                        // Flap 0.45s, then the stamp; the sheet goes once the
                        // stamp has been seen. The letter plays the haptic.
                        let wait = reduceMotion ? 0.5 : 1.05
                        DispatchQueue.main.asyncAfter(deadline: .now() + wait) { onSeal(date) }
                    } label: {
                        HStack(spacing: 10) {
                            // The bolt that seals it. On a gold button it
                            // takes the button's text colour.
                            GrilleBolt(height: 15, colour: theme.isNight ? onAccent : nil)
                            Text("Seal until \(LocaleFormat.date(opensOn, template: LocaleFormat.monthDayYear))")
                                .font(.dv(.body, weight: .semibold))
                                .foregroundColor(onAccent)
                                .multilineTextAlignment(.center)
                        }
                        .frame(maxWidth: .infinity, minHeight: 50)
                        .background(RoundedRectangle(cornerRadius: DS.Radius.button == 999 ? 14 : DS.Radius.button, style: .continuous).fill(sealFill))
                    }
                    .buttonStyle(.plain)
                    .disabled(sealing)
                    .accessibilityIdentifier("sealConfirm")

                    Button(action: onDismiss) {
                        Text(dismissTitle)
                            .font(.dv(.subheadline, design: .rounded, weight: .semibold))
                            .foregroundColor(theme.linkColor)
                            .frame(maxWidth: .infinity, minHeight: 44)
                    }
                    .buttonStyle(.plain)
                }
                .padding(20)
            }
            .background(theme.backgroundColor.ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
        }
        // Mid-stamp, a swipe would dismiss as "unsealed" and then seal anyway.
        .interactiveDismissDisabled(sealing)
        .allowsHitTesting(!sealing)
    }
}

// MARK: - Locked card (Journal row)

/// What a sealed entry shows in the Journal: that it exists, when it was
/// recorded and when it opens. No words, no mood, no audio, no preview.
struct SealedEntryRow: View {
    let entry: DiaryEntry
    @ObservedObject private var theme = ThemeManager.shared

    var body: some View {
        HStack(spacing: DS.Space.md) {
            // The sealed letter: the flap down, the gold wax seal with the 42.
            SealedLetterView(state: .sealed, width: 58)
            VStack(alignment: .leading, spacing: 4) {
                Text(SealedCopy.sealedUntil(entry))
                    .font(.dv(size: 17, weight: .semibold, design: .rounded))
                    .foregroundColor(theme.textColor)
                Text(SealedCopy.recorded(entry))
                    .font(.dv(size: 12, design: .monospaced))
                    .foregroundColor(theme.sealGoldText)
            }
            Spacer(minLength: 0)
        }
        .padding(DS.Space.sm)
        .background(RoundedRectangle(cornerRadius: DS.Radius.lg, style: .continuous).fill(theme.cardBackgroundColor))
        .overlay(RoundedRectangle(cornerRadius: DS.Radius.lg, style: .continuous).stroke(theme.lineColor, lineWidth: 1))
        .padding(.vertical, DS.Space.xxs)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text("Time capsule. \(SealedCopy.sealedUntil(entry)). \(SealedCopy.recorded(entry))."))
        .accessibilityHint(Text("Opens the sealed entry, where you can open it early."))
    }
}

enum SealedCopy {
    static func sealedUntil(_ entry: DiaryEntry) -> String {
        let opens = entry.opensOn ?? Date()
        return String(localized: "Sealed until \(LocaleFormat.date(opens, template: LocaleFormat.monthDayYear))",
                      comment: "Time capsule: shown in place of a sealed entry's words, on its locked card and in readable exports. The placeholder is the date it opens, already written out for the locale. About 30 characters.")
    }

    static func recorded(_ entry: DiaryEntry) -> String {
        let when = entry.date ?? Date()
        return String(localized: "Recorded \(LocaleFormat.date(when, template: LocaleFormat.monthDayYear))",
                      comment: "Time capsule: line on a sealed entry's locked card. The placeholder is the date it was recorded or typed, already written out for the locale. About 25 characters.")
    }
}

// MARK: - Locked page

/// A sealed entry, opened from the Journal. Says when it opens and offers to
/// open it now, behind a confirmation.
struct SealedEntryView: View {
    @ObservedObject var entry: DiaryEntry
    @Environment(\.managedObjectContext) private var viewContext
    @Environment(\.dvTheme) private var theme
    @State private var confirmOpen = false

    var body: some View {
        ZStack {
            WarmBackground()
            VStack(spacing: 18) {
                Spacer()
                // The sealed letter, as on its Journal card: the flap down,
                // the gold wax seal with the 42. Static; "Open early" swaps
                // this page for the entry itself.
                SealedLetterView(state: .sealed, width: 140, animated: false)
                    .padding(.bottom, 6)
                Text(SealedCopy.sealedUntil(entry))
                    .font(.dv(.title2, design: .rounded, weight: .bold))
                    .foregroundColor(theme.textColor)
                    .multilineTextAlignment(.center)
                    .accessibilityAddTraits(.isHeader)
                Text(SealedCopy.recorded(entry))
                    .font(.dv(.subheadline))
                    .foregroundColor(theme.secondaryTextColor)
                Text("A message from you to you. Nothing in DailyVox reads it until it opens.")
                    .font(.dv(.callout))
                    .foregroundColor(theme.textColor.opacity(0.85))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 24)
                Spacer()
                Button {
                    confirmOpen = true
                } label: {
                    Text("Open early")
                        .font(.dv(.body, weight: .semibold))
                        .foregroundColor(theme.textColor)
                        .frame(maxWidth: .infinity, minHeight: 50)
                        .overlay(RoundedRectangle(cornerRadius: DS.Radius.button == 999 ? 14 : DS.Radius.button, style: .continuous)
                            .stroke(theme.lineColor, lineWidth: 1))
                }
                .buttonStyle(.plain)
                .padding(.horizontal, 24)
                .accessibilityIdentifier("openEarly")
                Color.clear.frame(height: DailyVoxTabBar.reservedHeight)
            }
            .frame(maxWidth: 560)
        }
        .confirmationDialog(String(localized: "Open it now?", comment: "Time capsule: title of the confirmation before opening a sealed entry early. About 16 characters."),
                            isPresented: $confirmOpen, titleVisibility: .visible) {
            Button(String(localized: "Open now", comment: "Time capsule: confirmation button that opens a sealed entry early. About 12 characters.")) {
                HapticManager.shared.buttonTap()
                withAnimation(.easeOut(duration: 0.25)) {
                    TimeCapsule.openEarly(entry, in: viewContext)
                }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("You meant it for \(LocaleFormat.date(entry.opensOn ?? Date(), template: LocaleFormat.monthDayYear)). Once open, it is an ordinary entry again.")
        }
    }
}
