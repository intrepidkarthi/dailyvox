//
//  DesignSystem.swift
//  solyn
//
//  The canonical design language for DailyVox — "warm calm wellness".
//  One source of truth for spacing, radii, shadows, typography, brand color,
//  and the reusable card / button / stat components every screen should use.
//  Theme-aware surfaces still come from ThemeManager; the fixed brand palette
//  and the structural tokens live here.
//

import SwiftUI

// MARK: - Tokens

enum DS {

    /// 4-pt spacing scale. Use these instead of magic numbers.
    enum Space {
        static let xxs: CGFloat = 4
        static let xs:  CGFloat = 8
        static let sm:  CGFloat = 12
        static let md:  CGFloat = 16
        static let lg:  CGFloat = 20
        static let xl:  CGFloat = 28
        static let xxl: CGFloat = 40
        static let xxxl: CGFloat = 56
    }

    /// Corner radii. Continuous (squircle) corners everywhere for the soft
    /// feel; Grille is square-ish: 12 for cards, 10 for buttons and inputs.
    enum Radius {
        static var sm:   CGFloat { ThemeRuntime.isGrille ? 10 : 12 }
        static var md:   CGFloat { ThemeRuntime.isGrille ? 12 : 18 }
        static var lg:   CGFloat { ThemeRuntime.isGrille ? 12 : 24 }
        static var xl:   CGFloat { ThemeRuntime.isGrille ? 14 : 32 }
        static let pill: CGFloat = 999
        /// A button's corners: a pill, or Grille's 10.
        static var button: CGFloat { ThemeRuntime.isGrille ? 10 : 999 }
    }

    /// The Evergreen & Gold Hour palette (design system v2.0).
    ///
    /// COLOUR GRAMMAR, and it is the whole system: **green acts, gold rewards,
    /// navy is sky, cream is paper.** Green is every action the user takes —
    /// record, send, save. Gold is every thing they have made — stars, streaks,
    /// insights. They are never swapped, which is why `gold` is deliberately not
    /// reachable as a day accent: if it were, a Material-style component could
    /// request it for a button and the grammar would break silently.
    ///
    /// Token NAMES are unchanged from the sage palette on purpose. Twenty files
    /// read them, and renaming would have meant twenty diffs where the real
    /// change is a set of hex values.
    /// The original palette, fixed. For things that must not move with the
    /// theme: mood colours (a record of how someone felt), and the images and
    /// documents that leave the app — share cards and PDF exports — which keep
    /// the brand look until they get a theme pass of their own.
    enum Brand {
        // Day — cream paper, forest ink.
        static let ink        = Color(red: 0.118, green: 0.165, blue: 0.149)   // #1E2A26
        static let inkSoft    = Color(red: 0.361, green: 0.416, blue: 0.392)   // #5C6A64
        static let inkMute    = Color(red: 0.545, green: 0.588, blue: 0.565)   // #8B9690
        static let ivory      = Color(red: 0.969, green: 0.953, blue: 0.918)   // #F7F3EA page
        static let ivory2     = Color(red: 1.0,   green: 1.0,   blue: 1.0)     // #FFFFFF card

        // Green ACTS.
        static let sage       = Color(red: 0.180, green: 0.357, blue: 0.267)   // #2E5B44 action
        static let sageDeep   = Color(red: 0.129, green: 0.267, blue: 0.196)   // #214432
        /// NIGHT positive. On cream it has no contrast — use `sagePositive`.
        static let forest     = Color(red: 0.561, green: 0.749, blue: 0.467)   // #8FBF77 positive
        /// DAY positive. The canvas names #4A7C59, which measures 4.39:1 on
        /// cream — under the 4.5 AA floor §8.6 asks for. Darkened to #446F51
        /// (4.72:1); indistinguishable at these sizes and correct for body text.
        static let sagePositive = Color(red: 0.267, green: 0.435, blue: 0.318)

        // Gold REWARDS. Never an action colour.
        static let gold       = Color(red: 0.851, green: 0.643, blue: 0.255)   // #D9A441
        static let goldDay    = Color(red: 0.541, green: 0.416, blue: 0.122)   // #8A6A1F on cream
        static let goldNight  = Color(red: 0.929, green: 0.796, blue: 0.525)   // #EDCB86 on navy

        // Navy is SKY.
        static let navy       = Color(red: 0.063, green: 0.106, blue: 0.176)   // #101B2D
        static let navySurface = Color(red: 0.110, green: 0.165, blue: 0.259)  // #1C2A42
        static let navyText   = Color(red: 0.945, green: 0.929, blue: 0.886)   // #F1EDE2
        static let starBlue   = Color(red: 0.616, green: 0.757, blue: 0.894)   // #9DC1E4

        static let terracotta = Color(red: 0.769, green: 0.584, blue: 0.416)   // #C4956A
        static let coral      = Color(red: 0.831, green: 0.310, blue: 0.271)   // #D44F45 recording

        // Soft card tints
        static let tintSage   = Color(red: 0.894, green: 0.929, blue: 0.894)   // #E4EDE4
        static let tintGold   = Color(red: 0.953, green: 0.906, blue: 0.804)   // #F3E7CD
        static let tintTerra  = Color(red: 0.953, green: 0.910, blue: 0.863)
        static let tintCoral  = Color(red: 0.973, green: 0.898, blue: 0.875)
    }

    /// The palette IN FORCE: the same role names as always, resolved through
    /// the selected theme (`ThemePalette`). The comment block above `Brand`
    /// still describes the grammar every theme keeps.
    enum Palette {
        static var ink: Color { Color(hex: ThemeRuntime.palette.ink) }
        static var inkSoft: Color { Color(hex: ThemeRuntime.palette.inkSoft) }
        static var inkMute: Color { Color(hex: ThemeRuntime.palette.inkMute) }
        static var ivory: Color { Color(hex: ThemeRuntime.palette.ivory) }
        static var ivory2: Color { Color(hex: ThemeRuntime.palette.ivory2) }
        static var sage: Color { Color(hex: ThemeRuntime.palette.sage) }
        static var sageDeep: Color { Color(hex: ThemeRuntime.palette.sageDeep) }
        static var forest: Color { Color(hex: ThemeRuntime.palette.forest) }
        static var sagePositive: Color { Color(hex: ThemeRuntime.palette.sagePositive) }
        static var gold: Color { Color(hex: ThemeRuntime.palette.gold) }
        static var goldDay: Color { Color(hex: ThemeRuntime.palette.goldDay) }
        static var goldNight: Color { Color(hex: ThemeRuntime.palette.goldNight) }
        static var navy: Color { Color(hex: ThemeRuntime.palette.navy) }
        static var navySurface: Color { Color(hex: ThemeRuntime.palette.navySurface) }
        static var navyText: Color { Color(hex: ThemeRuntime.palette.navyText) }
        static var starBlue: Color { Color(hex: ThemeRuntime.palette.starBlue) }
        static var terracotta: Color { Color(hex: ThemeRuntime.palette.terracotta) }
        static var coral: Color { Color(hex: ThemeRuntime.palette.coral) }
        static var tintSage: Color { Color(hex: ThemeRuntime.palette.tintSage) }
        static var tintGold: Color { Color(hex: ThemeRuntime.palette.tintGold) }
        static var tintTerra: Color { Color(hex: ThemeRuntime.palette.tintTerra) }
        static var tintCoral: Color { Color(hex: ThemeRuntime.palette.tintCoral) }
        /// Hairlines and card edges (Grille: #D8DDE5 by day, #252E42 by night).
        static var line: Color { Color(hex: ThemeRuntime.palette.line) }
        /// A dimmed grille slot.
        static var slotOff: Color { Color(hex: ThemeRuntime.palette.slotOff) }
        /// What reads on the action colour: white, or dark on gold.
        static var onSage: Color { Color(hex: ThemeRuntime.palette.glyph(on: ThemeRuntime.palette.sage)) }
    }
}

// MARK: - Typography (Grille: Funnel Display heads, Funnel Sans UI, Reddit Mono data)

extension Font {
    // The roles are unchanged since the first bundled faces; only what draws
    // them (see DVFont.swift). `.rounded` is the heading face and falls to
    // Funnel Sans below 17pt.

    /// Funnel Display — screen titles and big numbers.
    static func dsDisplay(_ size: CGFloat = 32) -> Font { .dv(size: size, weight: .bold, design: .rounded) }
    static let dsTitle    = Font.dv(size: 24, weight: .bold,     design: .rounded)
    static let dsTitle2   = Font.dv(size: 19, weight: .semibold, design: .rounded)
    static let dsHeadline = Font.dv(size: 17, weight: .semibold, design: .rounded)
    /// Funnel Sans — body copy.
    static let dsBody     = Font.dv(size: 16, weight: .regular)
    static let dsCallout  = Font.dv(size: 15, weight: .medium,   design: .rounded)
    static let dsCaption  = Font.dv(size: 13, weight: .medium,   design: .rounded)
    static let dsCaption2 = Font.dv(size: 11, weight: .semibold, design: .rounded)
    static let dsStat     = Font.dv(size: 30, weight: .bold,     design: .rounded)
    /// Reddit Mono — dates, times, durations.
    static let dsMono     = Font.dv(size: 12, weight: .medium,   design: .monospaced)
}

// MARK: - Shadows (warm-tinted, soft, layered — the "smooth" feel)

extension View {
    /// Soft resting elevation for cards. Grille has no shadows: the card is
    /// edged with a hairline instead (see `dsHairlineEdge`).
    @ViewBuilder
    func dsShadowSoft() -> some View {
        if ThemeRuntime.palette.flatCards {
            dsHairlineEdge()
        } else {
            shadow(color: Color(red: 0.357, green: 0.298, blue: 0.227).opacity(0.06), radius: 8, x: 0, y: 3)
        }
    }
    /// Medium elevation for primary surfaces / hovered cards.
    @ViewBuilder
    func dsShadowMedium() -> some View {
        if ThemeRuntime.palette.flatCards {
            dsHairlineEdge()
        } else {
            shadow(color: Color(red: 0.357, green: 0.298, blue: 0.227).opacity(0.12), radius: 22, x: 0, y: 10)
        }
    }

    /// A 1px edge in the line colour around whatever shape this view fills,
    /// for call sites that apply "elevation" without knowing their corner
    /// radius. Four hard, zero-blur copies of the silhouette offset by one
    /// pixel each way: an outline, not a shadow or a glow.
    func dsHairlineEdge() -> some View {
        let c = ThemeManager.shared.palette.lineColor
        let px = 1 / UIScreen.main.scale * 2
        return self
            .shadow(color: c, radius: 0, x: px, y: 0)
            .shadow(color: c, radius: 0, x: -px, y: 0)
            .shadow(color: c, radius: 0, x: 0, y: px)
            .shadow(color: c, radius: 0, x: 0, y: -px)
    }
    /// Was a blurred coloured glow. Flat design has no glows: a hard offset
    /// in the colour, no blur. `radius` is kept for call sites and ignored.
    @ViewBuilder
    func dsGlow(_ color: Color, radius: CGFloat = 18) -> some View {
        if ThemeRuntime.palette.flatCards {
            self
        } else {
            shadow(color: color.opacity(0.35), radius: 0, x: 0, y: 4)
        }
    }
}

// MARK: - List rows

extension View {
    /// Grille: list and form rows sit on the theme's raised surface (white by
    /// day, #131A28 by night) rather than the system's grouped grey. Other
    /// themes keep the system row.
    func grilleRowBackground() -> some View {
        listRowBackground(ThemeRuntime.isGrille ? ThemeManager.shared.cardBackgroundColor : nil)
    }
}

// MARK: - Card

struct DSCard<Content: View>: View {
    @ObservedObject private var theme = ThemeManager.shared
    var padding: CGFloat = DS.Space.lg
    @ViewBuilder var content: Content

    var body: some View {
        content
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: DS.Radius.lg, style: .continuous)
                    .fill(theme.warmCardBackground)
            )
            .overlay(
                RoundedRectangle(cornerRadius: DS.Radius.lg, style: .continuous)
                    .stroke(flat ? theme.palette.lineColor : DS.Palette.ink.opacity(0.04), lineWidth: 1)
            )
            .modifier(SoftShadowUnlessFlat(flat: flat))
    }

    private var flat: Bool { ThemeRuntime.palette.flatCards }
}

/// The soft shadow, except on a flat theme whose card already has its edge.
struct SoftShadowUnlessFlat: ViewModifier {
    let flat: Bool
    func body(content: Content) -> some View {
        if flat { content } else { content.dsShadowSoft() }
    }
}

extension View {
    /// Apply the standard card surface to any view.
    func dsCard(padding: CGFloat = DS.Space.lg) -> some View {
        DSCard(padding: padding) { self }
    }
}

// MARK: - Stat card (the white number+label tile used across the app)

struct DSStatCard: View {
    let value: String
    let label: String
    var tint: Color = DS.Palette.sage

    var body: some View {
        VStack(spacing: DS.Space.xxs) {
            Text(value)
                .font(.dsStat)
                .foregroundColor(tint)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            Text(label)
                .font(.dsCaption)
                .foregroundColor(DS.Palette.inkMute)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, DS.Space.md)
        .padding(.horizontal, DS.Space.xs)
        .background(
            RoundedRectangle(cornerRadius: DS.Radius.md, style: .continuous)
                .fill(ThemeManager.shared.warmCardBackground)
        )
        .overlay(
            RoundedRectangle(cornerRadius: DS.Radius.md, style: .continuous)
                .stroke(ThemeRuntime.palette.flatCards ? ThemeManager.shared.palette.lineColor : .clear, lineWidth: 1)
        )
        .modifier(SoftShadowUnlessFlat(flat: ThemeRuntime.palette.flatCards))
    }
}

// MARK: - Section header

struct DSSectionHeader: View {
    @Environment(\.dvTheme) private var theme
    let title: String
    var subtitle: String? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.xxs) {
            Text(title).font(.dsTitle2).foregroundColor(theme.textColor)
            if let subtitle {
                Text(subtitle).font(.dsCaption).foregroundColor(DS.Palette.inkMute)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - Buttons (pill, the primary CTA shape)

struct DSPrimaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.dsHeadline)
            .foregroundColor(DS.Palette.onSage)
            .padding(.vertical, 15)
            .padding(.horizontal, DS.Space.xl)
            .frame(maxWidth: .infinity)
            .background(
                RoundedRectangle(cornerRadius: DS.Radius.button, style: .continuous)
                    .fill(configuration.isPressed ? DS.Palette.sageDeep : DS.Palette.sage)
            )
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.spring(response: 0.3, dampingFraction: 0.7), value: configuration.isPressed)
    }
}

struct DSSecondaryButtonStyle: ButtonStyle {
    @ObservedObject private var theme = ThemeManager.shared
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.dsHeadline)
            .foregroundColor(theme.textColor)
            .padding(.vertical, 15)
            .padding(.horizontal, DS.Space.xl)
            .frame(maxWidth: .infinity)
            .background(RoundedRectangle(cornerRadius: DS.Radius.button, style: .continuous).fill(theme.warmCardBackground))
            .overlay(RoundedRectangle(cornerRadius: DS.Radius.button, style: .continuous)
                .stroke(ThemeRuntime.palette.flatCards ? theme.palette.lineColor : DS.Palette.ink.opacity(0.06), lineWidth: 1))
            .modifier(SoftShadowUnlessFlat(flat: ThemeRuntime.palette.flatCards))
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.spring(response: 0.3, dampingFraction: 0.7), value: configuration.isPressed)
    }
}

extension ButtonStyle where Self == DSPrimaryButtonStyle {
    static var dsPrimary: DSPrimaryButtonStyle { .init() }
}
extension ButtonStyle where Self == DSSecondaryButtonStyle {
    static var dsSecondary: DSSecondaryButtonStyle { .init() }
}

// MARK: - Pill tag / chip

struct DSTag: View {
    let text: String
    var tint: Color = DS.Palette.sage
    var body: some View {
        Text(text)
            .font(.dsCaption2)
            .foregroundColor(tint)
            .padding(.horizontal, DS.Space.sm)
            .padding(.vertical, 6)
            .background(Capsule().fill(tint.opacity(0.12)))
    }
}

#if DEBUG
struct DesignSystem_Previews: PreviewProvider {
    static var previews: some View {
        ScrollView {
            VStack(spacing: DS.Space.lg) {
                DSSectionHeader(title: "Your week", subtitle: "Built from 47 entries")
                HStack(spacing: DS.Space.sm) {
                    DSStatCard(value: "47", label: "Stars earned", tint: DS.Palette.gold)
                    DSStatCard(value: "5", label: "Clusters", tint: DS.Palette.sage)
                    DSStatCard(value: "4", label: "Moods", tint: DS.Palette.terracotta)
                }
                VStack(alignment: .leading, spacing: DS.Space.xs) {
                    Text("A quieter day").font(.dsHeadline)
                    Text("Reflective · 1m 12s").font(.dsCaption).foregroundColor(DS.Palette.inkMute)
                }.dsCard()
                HStack { DSTag(text: "On-device", tint: DS.Palette.sage); DSTag(text: "Voice-first", tint: DS.Palette.gold) }
                Button("Start your sky tonight") {}.buttonStyle(.dsPrimary)
                Button("See how it works") {}.buttonStyle(.dsSecondary)
            }
            .padding(DS.Space.lg)
        }
        .background(WarmBackground().ignoresSafeArea())
    }
}
#endif
