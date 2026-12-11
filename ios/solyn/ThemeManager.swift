//
//  ThemeManager.swift
//  solyn
//
//  Manages app appearance themes with soft, clean color palettes.
//

import SwiftUI

// MARK: - App Theme

/// Day · Night · **Sunset** (design spec §2.8). Sunset is the default and
/// follows the real sun: paper by day, sky by night.
///
/// The old cases (`system`, `ivory`, `light`, `dark`) are still decodable so an
/// upgrade does not throw away a stored preference and silently reset someone's
/// app — `ivory`/`light` land on `.day`, `dark` on `.night`, `system` on the
/// closest thing we now have to it, which is Sunset.
enum AppTheme: String, CaseIterable, Identifiable {
    /// Follows the phone's own light/dark setting. "Auto" rather than the old
    /// "system" raw value, which still decodes to Sunset as it always has.
    case auto = "Auto"
    case day = "Day"
    case night = "Night"
    case sunset = "Sunset"

    var id: String { rawValue }

    /// The theme's name in Settings. The raw value is stored in UserDefaults
    /// and must never be localized.
    var displayName: String {
        switch self {
        case .auto: return String(localized: "appearance.mode.auto", defaultValue: "Auto", comment: "Settings > Appearance: name of the mode that follows the phone's own light/dark setting. One short word; it shares a segmented control with Light, Dark and Sunset.")
        case .day: return String(localized: "Day", comment: "Settings > Appearance: name of the light theme, under its swatch. One word, about 8 characters.")
        case .night: return String(localized: "Night", comment: "Settings > Appearance: name of the dark theme, under its swatch. One word, about 8 characters.")
        case .sunset: return String(localized: "Sunset", comment: "Settings > Appearance: name of the warm theme, under its swatch. One word, about 8 characters.")
        }
    }

    static var allCases: [AppTheme] { [.auto, .day, .night, .sunset] }

    static func decode(_ raw: String) -> AppTheme {
        switch raw {
        case "Auto": return .auto  // i18n-ignore: stored theme identifiers
        case "Day", "Ivory", "Light": return .day  // i18n-ignore: stored theme identifiers
        case "Night", "Dark": return .night  // i18n-ignore: stored theme identifiers
        default: return .sunset
        }
    }

    /// What the mode control says. Stored values stay Day/Night.
    var label: String {
        switch self {
        case .auto: return String(localized: "appearance.mode.auto", defaultValue: "Auto", comment: "Settings > Appearance: name of the mode that follows the phone's own light/dark setting. One short word; it shares a segmented control with Light, Dark and Sunset.")
        case .day: return String(localized: "appearance.mode.light", defaultValue: "Light", comment: "Settings > Appearance: segmented control, the always-light mode. One short word; it shares the control with Auto, Dark and Sunset.")
        case .night: return String(localized: "appearance.mode.dark", defaultValue: "Dark", comment: "Settings > Appearance: segmented control, the always-dark mode. One short word; it shares the control with Auto, Light and Sunset.")
        case .sunset: return String(localized: "appearance.mode.sunset", defaultValue: "Sunset", comment: "Settings > Appearance: segmented control, the mode that is light by day and dark after sunset. One short word; it shares the control with Auto, Light and Dark.")
        }
    }

    var explanation: String {
        switch self {
        case .auto: return String(localized: "Follows your iPhone's light and dark setting.", comment: "Settings > Appearance: one line under the light/dark control when Auto is chosen.")
        case .day: return String(localized: "Always light.", comment: "Settings > Appearance: one line under the light/dark control when Light is chosen.")
        case .night: return String(localized: "Always dark.", comment: "Settings > Appearance: one line under the light/dark control when Dark is chosen.")
        case .sunset: return String(localized: "Light by day, dark after sunset where you are.", comment: "Settings > Appearance: one line under the light/dark control when Sunset is chosen.")
        }
    }

    var icon: String {
        switch self {
        case .auto: return "iphone"
        case .day: return "sun.max"
        case .night: return "moon.stars"
        case .sunset: return "circle.lefthalf.filled"
        }
    }

    /// Re-read on every access rather than cached: Sunset should turn over when
    /// the evening arrives, not on next launch.
    var isNight: Bool {
        switch self {
        case .auto: return ThemeManager.shared.systemIsDark
        case .day: return false
        case .night: return true
        case .sunset: return SolarClock.isAfterSunset()
        }
    }

    /// Auto hands the decision back to the system.
    var colorScheme: ColorScheme? {
        self == .auto ? nil : (isNight ? .dark : .light)
    }

    /// GREEN ACTS. Gold is never returned here — see DS.Palette.
    var accentColor: Color { DVTheme(isNight: isNight).accentColor }
    var onAccent: Color { DVTheme(isNight: isNight).onAccent }

    var secondaryAccent: Color { DS.Palette.terracotta }

    var previewColor: Color { isNight ? DS.Palette.navy : DS.Palette.ivory }
}


/// When the sun actually sets here today.
///
/// The spec says Sunset "follows the real sun" (§2.8). This was a fixed
/// 19:00–06:00 window, which is wrong by more than an hour at the solstices and
/// wrong all year at latitude — the whole point of naming the theme after a
/// natural event is that it tracks one.
///
/// NOAA's low-precision sunrise/sunset algorithm, which is accurate to about a
/// minute and needs nothing but the date and a latitude/longitude. There is no
/// location permission here and there will not be one: a journal does not get to
/// ask where you are to pick a colour. It reads the *time zone* the phone is
/// already set to and uses its longitude, then assumes the mid-latitude of that
/// zone. That is good to within a few minutes for most people and degrades to
/// the old fixed window at the poles, where "sunset" stops being a daily event.
enum SolarClock {

    static func isAfterSunset(now: Date = Date(),
                              calendar: Calendar = .current,
                              timeZone: TimeZone = .current) -> Bool {
        guard let (sunrise, sunset) = sunTimes(on: now, calendar: calendar, timeZone: timeZone) else {
            let h = calendar.component(.hour, from: now)
            return h >= 19 || h < 6
        }
        return now >= sunset || now < sunrise
    }

    /// Longitude from the phone's UTC offset; latitude assumed mid-zone.
    /// Fifteen degrees of longitude per hour is the definition of a time zone.
    private static func coordinates(_ timeZone: TimeZone, _ now: Date) -> (lat: Double, lon: Double) {
        let hours = Double(timeZone.secondsFromGMT(for: now)) / 3600
        return (lat: 40, lon: (hours * 15).clampedLongitude)
    }

    private static func sunTimes(on date: Date,
                                 calendar: Calendar,
                                 timeZone: TimeZone) -> (Date, Date)? {
        let (lat, lon) = coordinates(timeZone, date)
        var cal = calendar
        cal.timeZone = timeZone
        let startOfDay = cal.startOfDay(for: date)
        guard let dayOfYear = cal.ordinality(of: .day, in: .year, for: date) else { return nil }

        // NOAA low-precision: fractional year, equation of time, declination,
        // then the hour angle at which the sun is 90.833° from vertical (the
        // extra 0.833° is refraction plus the solar disc's radius).
        let gamma = 2 * Double.pi / 365 * (Double(dayOfYear) - 1)
        let eqTime = 229.18 * (0.000075
            + 0.001868 * cos(gamma) - 0.032077 * sin(gamma)
            - 0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma))
        let decl = 0.006918
            - 0.399912 * cos(gamma) + 0.070257 * sin(gamma)
            - 0.006758 * cos(2 * gamma) + 0.000907 * sin(2 * gamma)
            - 0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)

        let latRad = lat * .pi / 180
        let cosHa = (cos(90.833 * .pi / 180) / (cos(latRad) * cos(decl)))
            - tan(latRad) * tan(decl)
        // Polar day or polar night: there is no sunset to follow.
        guard cosHa >= -1, cosHa <= 1 else { return nil }
        let ha = acos(cosHa) * 180 / .pi

        let offsetMinutes = Double(timeZone.secondsFromGMT(for: date)) / 60
        let sunriseMin = 720 - 4 * (lon + ha) - eqTime + offsetMinutes
        let sunsetMin  = 720 - 4 * (lon - ha) - eqTime + offsetMinutes

        return (startOfDay.addingTimeInterval(sunriseMin * 60),
                startOfDay.addingTimeInterval(sunsetMin * 60))
    }
}

private extension Double {
    /// Time zones exist past the date line; longitude does not.
    var clampedLongitude: Double { Swift.min(Swift.max(self, -180), 180) }
}

/// A resolved theme as a VALUE rather than a singleton read.
///
/// This exists for one rule: **the Twin/constellation screen renders night
/// tokens under BOTH themes** (FINAL-SPEC §1 colour rules, §2.5, §8.4). Every
/// view used to reach for `ThemeManager.shared` directly, and a singleton
/// cannot be different for one branch of the view tree — so the sky either
/// followed the app theme or the whole app went dark. Passing the theme down
/// the environment makes "always night" a property of a subtree, which is what
/// the spec is actually describing.
///
/// The member names match `ThemeManager`'s exactly, so a view switches from one
/// to the other by changing its property wrapper and nothing else.
struct DVTheme {
    let isNight: Bool

    /// Pinned night — the sky, in daylight.
    static let night = DVTheme(isNight: true)

    /// Whatever the user has chosen right now.
    static var current: DVTheme { DVTheme(isNight: ThemeManager.shared.isNight) }

    var backgroundColor: Color { isNight ? DS.Palette.navy : DS.Palette.ivory }
    var textColor: Color { isNight ? DS.Palette.navyText : DS.Palette.ink }
    var secondaryTextColor: Color {
        // Grille's night text2 (#AEB6C6) is its text at about 72%.
        isNight ? DS.Palette.navyText.opacity(ThemeRuntime.isGrille ? 0.72 : 0.6) : DS.Palette.inkSoft
    }
    var cardBackgroundColor: Color { isNight ? DS.Palette.navySurface : DS.Palette.ivory2 }

    /// GREEN ACTS. Gold by night, because on navy there is no green that reads.
    /// Grille acts in its ink: blue-black by day, near-white by night; its
    /// gold is kept for sealed, chosen and recording.
    var accentColor: Color {
        if ThemeRuntime.isGrille { return isNight ? DS.Palette.navyText : DS.Palette.sage }
        return isNight ? DS.Palette.gold : DS.Palette.sage
    }

    /// Gold TEXT, which differs by ground: #8A6A1F has contrast on cream,
    /// #EDCB86 has it on navy. Grille keeps gold for sealed, chosen and
    /// recording only, so its reward text is the quiet text colour; the
    /// sealed card reads `sealGoldText`.
    var goldText: Color { ThemeRuntime.isGrille ? secondaryTextColor : sealGoldText }

    /// Gold as text, always: what a sealed time capsule says.
    var sealGoldText: Color { isNight ? DS.Palette.goldNight : DS.Palette.goldDay }

    /// A text link or a tinted word. The accent elsewhere; Grille's ink, since
    /// its night accent is gold and gold is not for links.
    var linkColor: Color { ThemeRuntime.isGrille ? textColor : accentColor }

    /// Text or a glyph on an accent fill. White, as it always was, except in
    /// Grille, whose night accent is near-white: there, whatever reads on it.
    var onAccent: Color {
        guard ThemeRuntime.isGrille else { return .white }
        let p = ThemeRuntime.palette
        return Color(hex: p.glyph(on: isNight ? p.navyText : p.sage))
    }

    var dataColor: Color { DS.Palette.sage }
    var warmBackground: Color { backgroundColor }
    var warmCardBackground: Color { cardBackgroundColor }
    var warmSubtleFill: Color {
        isNight ? DS.Palette.navyText.opacity(0.08) : DS.Palette.tintSage
    }
    var warmSecondaryAccent: Color { DS.Palette.terracotta }

    /// Recording is coral in both themes: stop has to read as stop. Grille
    /// records in gold, the one thing its gold means.
    var recordingColor: Color { Color(hex: ThemeRuntime.palette.recording) }

    /// Hairlines and card edges.
    var lineColor: Color { Color(hex: isNight ? ThemeRuntime.palette.skyLine : ThemeRuntime.palette.line) }

    /// Day and night have DIFFERENT greens — #8FBF77 has no contrast on cream.
    var successColor: Color { isNight ? DS.Palette.forest : DS.Palette.sagePositive }
}

private struct DVThemeKey: EnvironmentKey {
    /// Computed, not stored: a view outside the injected subtree (the lock
    /// screen, onboarding) still resolves the user's real theme rather than a
    /// value frozen at launch.
    static var defaultValue: DVTheme { .current }
}

extension EnvironmentValues {
    var dvTheme: DVTheme {
        get { self[DVThemeKey.self] }
        set { self[DVThemeKey.self] = newValue }
    }
}

final class ThemeManager: ObservableObject {
    static let shared = ThemeManager()

    private let defaults = UserDefaults.standard
    private let themeKey = "selectedTheme"
    /// The colour theme, separate from Day/Night/Sunset. A new key, so nobody's
    /// stored appearance is reinterpreted: everyone upgrading lands on Default
    /// with the appearance they already had.
    private let colourThemeKey = "selectedColourTheme"
    /// Set once the old default has been moved to Grille (1.16).
    private let grilleMigrationKey = "migratedToGrille116"
    /// Mirrored into the App Group so the widgets can follow the theme once
    /// they get their theme pass. Nothing reads it there yet.
    private let sharedDefaults = UserDefaults(suiteName: "group.com.dailyvox.app")

    @Published var selectedTheme: AppTheme {
        didSet {
            defaults.set(selectedTheme.rawValue, forKey: themeKey)
        }
    }

    /// What the picker shows as chosen.
    @Published var themeID: ThemeID {
        didSet {
            defaults.set(themeID.rawValue, forKey: colourThemeKey)
            sharedDefaults?.set(themeID.rawValue, forKey: colourThemeKey)
        }
    }

    /// What the app is actually drawn in. It catches up with `themeID` when
    /// Settings closes: `DS.Palette` is read in hundreds of places that SwiftUI
    /// does not know depend on it, so the root view is rebuilt on this value
    /// (`.id` in `solynApp`) — and rebuilding while the Settings sheet is up
    /// would close it under the user's finger.
    @Published private(set) var appliedThemeID: ThemeID {
        didSet { DVFont.displayWeightBoost = appliedThemeID == .sticker ? 100 : 0 }
    }

    /// The phone's own light/dark setting, for Auto. Kept current by
    /// `SystemAppearanceReader` at the app root, so flipping the system switch
    /// with the app open re-themes it.
    @Published var systemIsDark: Bool = UIScreen.main.traitCollection.userInterfaceStyle == .dark

    /// What the root view is rebuilt on. High contrast's night set is a
    /// different palette rather than the sky colours, so for it a change of
    /// light/dark is a change of palette too.
    var rebuildKey: String {
        appliedThemeID.hasNightSet ? "\(appliedThemeID.rawValue)-\(isNight)" : appliedThemeID.rawValue
    }

    private init() {
        // A new install follows the phone's light/dark setting (Grille's day
        // and night sets, 1.16).
        let saved = defaults.string(forKey: themeKey) ?? AppTheme.auto.rawValue
        self.selectedTheme = AppTheme.decode(saved)
        // Only a theme this release ships; anything else is Grille. The old
        // default moves to Grille once (1.16); a theme someone chose stays.
        let migrated = defaults.bool(forKey: grilleMigrationKey)
        let colour = ThemeID.migratedToGrille(stored: defaults.string(forKey: colourThemeKey),
                                              alreadyMigrated: migrated)
        if !migrated {
            defaults.set(true, forKey: grilleMigrationKey)
            defaults.set(colour.rawValue, forKey: colourThemeKey)
            sharedDefaults?.set(colour.rawValue, forKey: colourThemeKey)
        }
        self.themeID = colour
        self.appliedThemeID = colour
        DVFont.displayWeightBoost = colour == .sticker ? 100 : 0
    }

    /// Called as Settings goes away.
    func applyPendingTheme() {
        guard appliedThemeID != themeID else { return }
        appliedThemeID = themeID
    }

    /// Every screen asks this rather than reading the case, so Sunset works
    /// everywhere without each view re-deriving the hour.
    var isNight: Bool { selectedTheme.isNight }

    // MARK: - Semantic Colors
    //
    // All of them delegate to `DVTheme` so there is exactly one definition of
    // what "night" looks like. A view that needs the theme of its SUBTREE
    // rather than the app's reads `@Environment(\.dvTheme)` instead of this
    // object — see the Twin screen.

    /// This manager's choice, as a value that can be handed down the tree.
    var palette: DVTheme { DVTheme(isNight: isNight) }

    var backgroundColor: Color { palette.backgroundColor }
    var textColor: Color { palette.textColor }
    var secondaryTextColor: Color { palette.secondaryTextColor }
    var cardBackgroundColor: Color { palette.cardBackgroundColor }
    var accentColor: Color { palette.accentColor }
    var goldText: Color { palette.goldText }
    var dataColor: Color { palette.dataColor }
    var warmBackground: Color { palette.warmBackground }
    var warmCardBackground: Color { palette.warmCardBackground }
    var warmSubtleFill: Color { palette.warmSubtleFill }
    var warmSecondaryAccent: Color { palette.warmSecondaryAccent }
    var recordingColor: Color { palette.recordingColor }
    var successColor: Color { palette.successColor }
    var lineColor: Color { palette.lineColor }
    var linkColor: Color { palette.linkColor }
    var onAccent: Color { palette.onAccent }
    var sealGoldText: Color { palette.sealGoldText }
}

extension View {
    /// Hands a presented sheet the USER'S theme back.
    ///
    /// The Twin screen pins its subtree to night (FINAL-SPEC §8.4) and SwiftUI
    /// sheets inherit the presenter's environment — so without this, opening
    /// Insights or a review sheet from a cream app produced a dark sheet with
    /// no explanation. Only the constellation screen is unconditional; every
    /// sheet launched from it is an ordinary screen again.
    func appThemedSheet() -> some View {
        self
            .environment(\.dvTheme, .current)
            .environment(\.colorScheme, ThemeManager.shared.isNight ? .dark : .light)
    }
}

// MARK: - Premium Warm Background

struct WarmBackground: View {
    /// The subtree's theme, not the app's: this is the page under the Twin
    /// screen, which is night in daylight.
    @Environment(\.dvTheme) private var themeManager

    var body: some View {
        ZStack {
            themeManager.backgroundColor

            // Flat colour only: the warm radial blooms that sat here were
            // gradients, and no screen has gradients any more.
        }
        .ignoresSafeArea()
    }
}
