//
//  DVFont.swift
//  solyn
//
//  The three bundled faces — FINAL-SPEC §1 Type, acceptance criterion §8.2.
//

import SwiftUI
import UIKit
import CoreText

/// Funnel Display, Funnel Sans and Reddit Mono, shipped with the app
/// (the Grille brand, 2026-12-11; all three SIL Open Font License, see
/// Fonts/OFL.txt and Fonts/OFL-RedditMono.txt).
///
/// Display for headings, Sans for every line of UI and body, Mono for data
/// only: dates, times, durations. They replaced Nunito, Inter and DM Mono.
///
/// That rule covers Latin text. Scripts the three faces have no glyphs for
/// (Devanagari for Hindi, and later others) fall back to the system face for
/// that script, at the requested weight; see `cascade(weight:)`.
///
/// ## Variable fonts
///
/// All three are variable, and their DEFAULT instances are not what screens
/// ask for: both Funnel faces default to 300 (Light). `Font.custom(...)
/// .weight(.bold)` does not move the `wght` axis, so every weight here is
/// produced by setting the axis on a `UIFontDescriptor` and handing the
/// resulting `UIFont` to SwiftUI.
enum DVFont {

    // Variation-axis identifiers are the four-character tags read as big-endian
    // UInt32: 'wght'.
    private static let wghtAxis = 0x77676874

    /// PostScript names, which are what `UIFontDescriptor` matches on. They are
    /// the DEFAULT instance's names, not the family's — see the note above.
    enum Face {
        static let display = "FunnelDisplay-Light"  // i18n-ignore: font name
        static let sans    = "FunnelSans-Light"  // i18n-ignore: font name
        static let mono    = "RedditMono-Regular"  // i18n-ignore: font name
    }

    /// Registered lazily as well as via `UIAppFonts`.
    ///
    /// Belt and braces on purpose: if the Info.plist entry is ever dropped, or
    /// the resource lands in a subdirectory the plist does not name, the app
    /// would silently render in SF again — the exact failure this file exists to
    /// end, and one that no test catches because everything still lays out.
    /// `registerIfNeeded` makes that impossible to do quietly.
    private static let registered: Bool = {
        var ok = true
        for file in ["FunnelDisplay-Variable", "FunnelSans-Variable", "RedditMono-Variable"] {  // i18n-ignore: font name
            guard let url = Bundle.main.url(forResource: file, withExtension: "ttf") else { continue }
            var error: Unmanaged<CFError>?
            if !CTFontManagerRegisterFontsForURL(url as CFURL, .process, &error) {
                // The common, benign failure is "already registered", because
                // UIAppFonts got there first — that is success as far as this
                // is concerned. Anything else is a real miss.
                let code = CFErrorGetCode(error?.takeUnretainedValue())
                if code != CTFontManagerError.alreadyRegistered.rawValue { ok = false }
            }
        }
        return ok
    }()

    /// True when all three faces resolve. Surfaced so a debug build can assert
    /// rather than quietly falling back to the system face.
    static var isAvailable: Bool {
        _ = registered
        return [Face.display, Face.sans, Face.mono].allSatisfy {
            UIFont(name: $0, size: 12) != nil
        }
    }

    // MARK: - Builders

    private static func varied(_ name: String, size: CGFloat,
                               axes: [Int: CGFloat]) -> UIFont {
        _ = registered
        var attrs: [UIFontDescriptor.AttributeName: Any] = [.name: name]
        if !axes.isEmpty {
            attrs[kCTFontVariationAttribute as UIFontDescriptor.AttributeName] = axes
        }
        attrs[.cascadeList] = cascade(weight: axes[wghtAxis] ?? 400)
        let descriptor = UIFontDescriptor(fontAttributes: attrs)
        return UIFont(descriptor: descriptor, size: size)
    }

    // MARK: - Non-Latin scripts (plan B-16, decision D9)

    /// Where glyphs the three bundled faces do not have come from.
    ///
    /// The "never fall back to SF" rule above is about LATIN text, and it
    /// stands: every Latin glyph still comes from Funnel or Reddit Mono.
    /// But none of the three has a single Devanagari (or Tamil, CJK, Arabic…)
    /// glyph, and bundling Noto for each script would multiply the app's size.
    /// So for scripts the bundled faces do not cover, the rule is relaxed on
    /// purpose (D9): those glyphs fall back to the system's own face for the
    /// script, which for Hindi is Kohinoor Devanagari.
    ///
    /// Listed explicitly, with the requested weight, rather than left to the
    /// default cascade: that is what makes a bold Funnel heading in Hindi come
    /// out bold, not the fallback's regular. Anything not listed still falls
    /// through to the system's default cascade.
    static func cascade(weight: CGFloat) -> [UIFontDescriptor] {
        let traits: [UIFontDescriptor.TraitKey: Any] = [.weight: uiWeight(axis: weight)]
        return nonLatinFamilies.map {
            UIFontDescriptor(fontAttributes: [.family: $0, .traits: traits])
        }
    }

    /// System faces for scripts the bundled fonts lack, in cascade order.
    /// Devanagari is the one Tier 1 needs (Hindi); later scripts add a row.
    static let nonLatinFamilies = ["Kohinoor Devanagari"]  // i18n-ignore: font name

    /// The `wght` axis value as a `UIFont.Weight` trait, for the cascade.
    static func uiWeight(axis: CGFloat) -> UIFont.Weight {
        switch axis {
        case ..<225: return .ultraLight
        case ..<275: return .thin
        case ..<350: return .light
        case ..<450: return .regular
        case ..<550: return .medium
        case ..<650: return .semibold
        case ..<750: return .bold
        case ..<850: return .heavy
        default:     return .black
        }
    }

    /// SwiftUI `Font.Weight` has no numeric value, so the axis mapping is
    /// spelled out. Funnel runs 300–800 and Reddit Mono 200–900; the values
    /// are clamped to each face's range in `varied`.
    static func axisWeight(_ w: Font.Weight) -> CGFloat {
        switch w {
        case .ultraLight: return 200
        case .thin:       return 250
        case .light:      return 300
        case .regular:    return 400
        case .medium:     return 500
        case .semibold:   return 600
        case .bold:       return 700
        case .heavy:      return 800
        case .black:      return 900
        default:          return 400
        }
    }

    /// How far text is allowed to grow with the user's content-size setting.
    ///
    /// Every screen in this app was drawn at fixed point sizes and reviewed that
    /// way, so unbounded scaling would break layouts nobody has looked at. A cap
    /// is the honest middle: someone who needs larger text gets meaningfully
    /// larger text, and no card silently loses its last line at AX5. 1.6× is
    /// roughly the jump from Large to Accessibility Medium.
    private static let maxScale: CGFloat = 1.6

    /// Scaled against the text style whose default size is nearest, so a caption
    /// and a headline grow at the rates iOS expects rather than uniformly.
    private static func scaled(_ font: UIFont, base: CGFloat) -> UIFont {
        let style: UIFont.TextStyle
        switch base {
        case ..<12:  style = .caption2
        case ..<13:  style = .caption1
        case ..<15:  style = .footnote
        case ..<16:  style = .subheadline
        case ..<17:  style = .callout
        case ..<20:  style = .body
        case ..<23:  style = .title3
        case ..<28:  style = .title2
        default:     style = .title1
        }
        return UIFontMetrics(forTextStyle: style)
            .scaledFont(for: font, maximumPointSize: base * maxScale)
    }

    /// Extra `wght` on every display face. The Sticker theme sets it so its
    /// headings read as chunky sticker lettering without a new font file.
    /// Set by `ThemeManager`; 0 everywhere else, including the widgets.
    static var displayWeightBoost: CGFloat = 0

    /// Below this size a "display" request is drawn in Funnel Sans: the
    /// display cut is for headings, and small labels read better in the UI
    /// face.
    static let displayMinimumSize: CGFloat = 17

    /// Funnel Display: screen titles, big numbers, headings.
    static func display(_ size: CGFloat, _ weight: Font.Weight = .semibold) -> UIFont {
        let w = min(800, max(300, axisWeight(weight) + displayWeightBoost))
        return scaled(varied(Face.display, size: size, axes: [wghtAxis: w]), base: size)
    }

    /// Funnel Sans: every line of UI and body text.
    static func sans(_ size: CGFloat, _ weight: Font.Weight = .regular) -> UIFont {
        let w = min(800, max(300, axisWeight(weight)))
        return scaled(varied(Face.sans, size: size, axes: [wghtAxis: w]), base: size)
    }

    /// Reddit Mono: dates, times, durations. Tabular by construction.
    static func mono(_ size: CGFloat, _ weight: Font.Weight = .regular) -> UIFont {
        let w = min(900, max(200, axisWeight(weight)))
        return scaled(varied(Face.mono, size: size, axes: [wghtAxis: w]), base: size)
    }

    /// The face for a SwiftUI `design`: `.rounded` was always the heading
    /// face and `.monospaced` the data face, so call sites keep their
    /// meaning. A heading below `displayMinimumSize` is set in Sans.
    static func font(size: CGFloat, weight: Font.Weight, design: Font.Design) -> UIFont {
        switch design {
        case .rounded:
            return size >= displayMinimumSize ? display(size, weight) : sans(size, weight)
        case .monospaced:
            // Data lines are quiet: no heavier than medium.
            return mono(size, weight == .regular ? .regular : .medium)
        default:
            return sans(size, weight)
        }
    }
}

// MARK: - SwiftUI surface

extension Font {

    /// Drop-in for `Font.system(size:weight:design:)`.
    ///
    /// Same signature on purpose: converting the app was then a rename at every
    /// call site rather than a judgement at every call site, and the compiler
    /// checked the whole sweep. `design` keeps its meaning — `.rounded` is the
    /// heading face (Funnel Display) and `.monospaced` the data face (Reddit Mono).
    static func dv(size: CGFloat,
                   weight: Font.Weight = .regular,
                   design: Font.Design = .default) -> Font {
        Font(DVFont.font(size: size, weight: weight, design: design))
    }

    /// Drop-in for the text-style forms — `.font(.dv(.caption))`,
    /// `.font(.dv(.headline, design: .rounded))` and their `.weight(...)`
    /// chains.
    ///
    /// Sizes are Apple's default metrics at the Large content size, so a screen
    /// keeps the proportions it was built and reviewed at — and then scales from
    /// there with the user's content-size setting, capped (see `maxScale`).
    static func dv(_ style: Font.TextStyle,
                   design: Font.Design = .default,
                   weight: Font.Weight? = nil) -> Font {
        let (size, defaultWeight) = metrics(style)
        return dv(size: size, weight: weight ?? defaultWeight, design: design)
    }

    private static func metrics(_ style: Font.TextStyle) -> (CGFloat, Font.Weight) {
        switch style {
        case .largeTitle: return (34, .regular)
        case .title:      return (28, .regular)
        case .title2:     return (22, .regular)
        case .title3:     return (20, .regular)
        case .headline:   return (17, .semibold)
        case .body:       return (17, .regular)
        case .callout:    return (16, .regular)
        case .subheadline: return (15, .regular)
        case .footnote:   return (13, .regular)
        case .caption:    return (12, .regular)
        case .caption2:   return (11, .regular)
        @unknown default: return (17, .regular)
        }
    }
}
