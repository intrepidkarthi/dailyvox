//
//  ThemePaletteTests.swift
//  solynTests
//

import XCTest
@testable import solyn

/// Every theme is a set of colours dropped into screens that were designed
/// once. These hold each set to the contrast those screens assume: text on
/// paper and on cards, white on the action colour (buttons do that
/// everywhere), gold text on cards, and the sky's text on the sky. High
/// contrast is held to AAA for its text.
final class ThemePaletteTests: XCTestCase {

    private func assertContrast(_ fg: UInt32, on bg: UInt32, atLeast min: Double,
                                _ what: String, _ theme: String,
                                file: StaticString = #filePath, line: UInt = #line) {
        let r = ContrastMath.ratio(fg, bg)
        XCTAssertGreaterThanOrEqual(r, min,
            "\(theme): \(what) is \(String(format: "%.2f", r)):1, needs \(min)",
            file: file, line: line)
    }

    func testEveryThemeIsReadable() {
        // Every DEFINED theme, released or not: the unreleased ones are
        // approved designs and must still be ready when they ship.
        var sets: [(String, ThemePalette, Double)] = ThemeID.allCases.map {
            ($0.displayName, $0.palette, $0 == .highContrast ? 7 : 4.5)
        }
        sets.append(("High contrast (night)", .highContrastNight, 7))
        // Grille's night set is a designed palette too. Its action colour is
        // gold, so what it must carry is the dark text `glyph(on:)` puts on it.
        sets.append(("Grille (night)", .grilleNight, 7))

        for (name, p, text) in sets {
            assertContrast(p.ink, on: p.ivory, atLeast: text, "ink on paper", name)
            assertContrast(p.ink, on: p.ivory2, atLeast: text, "ink on card", name)
            assertContrast(p.inkSoft, on: p.ivory2, atLeast: 4.5, "soft ink on card", name)
            assertContrast(p.navyText, on: p.navy, atLeast: text, "sky text on sky", name)
            assertContrast(p.navyText, on: p.navySurface, atLeast: 4.5, "sky text on sky card", name)
            assertContrast(p.glyph(on: p.sage), on: p.sage, atLeast: 4.5, "text on action colour", name)
            assertContrast(p.sage, on: p.ivory2, atLeast: 3, "action colour on card", name)
            assertContrast(p.goldDay, on: p.ivory2, atLeast: 4.5, "gold text on card", name)
            assertContrast(p.sagePositive, on: p.ivory2, atLeast: 4.5, "positive text on card", name)
        }
    }

    /// The default theme is the app as it shipped; it must not drift.
    func testDefaultIsTheShippedPalette() {
        let p = ThemeID.standard.palette
        XCTAssertEqual(p.ivory, 0xF7F3EA)
        XCTAssertEqual(p.sage, 0x2E5B44)
        XCTAssertEqual(p.gold, 0xD9A441)
        XCTAssertEqual(p.navy, 0x101B2D)
        XCTAssertEqual(p.coral, 0xD44F45)
    }

    /// Theme IDs are a save format.
    func testStoredNamesAreStable() {
        XCTAssertEqual(ThemeID.standard.rawValue, "default")
        XCTAssertEqual(ThemeID(rawValue: "monsoon"), .monsoon)
        XCTAssertEqual(ThemeID.grille.rawValue, "grille")
        XCTAssertEqual(ThemeID.allCases.count, 20)
        XCTAssertEqual(ThemeGroup.allCases.flatMap(\.themes).count, ThemeID.allCases.count)
    }

    // MARK: - What 1.15 ships

    private var gregorian: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        return c
    }

    private func day(_ y: Int, _ m: Int, _ d: Int, hour: Int = 12) -> Date {
        gregorian.date(from: DateComponents(year: y, month: m, day: d, hour: hour))!
    }

    /// Grille plus the curated seven, in picker order. The other twelve stay defined.
    func testReleasedListIsGrilleAndTheCuratedSeven() {
        XCTAssertEqual(ThemeID.released, [.grille, .standard, .sticker, .highContrast,
                                          .mist, .paperNotebook, .winter, .christmas])
        XCTAssertEqual(ThemeID.allCases.filter { !$0.isReleased }.count, 12)
        XCTAssertFalse(ThemeID.diwali.isReleased)
        XCTAssertFalse(ThemeID.monsoon.isReleased)
    }

    func testOnlyChristmasIsSeasonal() {
        XCTAssertEqual(ThemeID.released.filter { $0.seasonalWindow != nil }, [.christmas])
        XCTAssertEqual(ThemeID.christmas.seasonalWindow, .christmas)
    }

    /// 1 December to 6 January, both ends included, across New Year.
    func testChristmasWindowEdges() {
        let w = SeasonalWindow.christmas
        XCTAssertFalse(w.contains(day(2026, 11, 30, hour: 23), calendar: gregorian))
        XCTAssertTrue(w.contains(day(2026, 12, 1, hour: 0), calendar: gregorian))
        XCTAssertTrue(w.contains(day(2026, 12, 25), calendar: gregorian))
        XCTAssertTrue(w.contains(day(2026, 12, 31, hour: 23), calendar: gregorian))
        XCTAssertTrue(w.contains(day(2027, 1, 1, hour: 0), calendar: gregorian))
        XCTAssertTrue(w.contains(day(2027, 1, 6, hour: 23), calendar: gregorian))
        XCTAssertFalse(w.contains(day(2027, 1, 7, hour: 0), calendar: gregorian))
        XCTAssertFalse(w.contains(day(2027, 7, 15), calendar: gregorian))
    }

    /// The window is a local date: the same instant can be in it in one
    /// time zone and out of it in another.
    func testWindowFollowsTheLocalDate() {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        var tokyo = Calendar(identifier: .gregorian)
        tokyo.timeZone = TimeZone(identifier: "Asia/Tokyo")!
        // 30 November 20:00 UTC is 1 December 05:00 in Tokyo.
        let instant = utc.date(from: DateComponents(year: 2026, month: 11, day: 30, hour: 20))!
        XCTAssertFalse(SeasonalWindow.christmas.contains(instant, calendar: utc))
        XCTAssertTrue(SeasonalWindow.christmas.contains(instant, calendar: tokyo))
    }

    /// A window that does not wrap behaves as a plain range.
    func testNonWrappingWindow() {
        let w = SeasonalWindow(startMonth: 3, startDay: 10, endMonth: 3, endDay: 20)
        XCTAssertFalse(w.contains(day(2027, 3, 9), calendar: gregorian))
        XCTAssertTrue(w.contains(day(2027, 3, 10), calendar: gregorian))
        XCTAssertTrue(w.contains(day(2027, 3, 20), calendar: gregorian))
        XCTAssertFalse(w.contains(day(2027, 3, 21), calendar: gregorian))
    }

    func testPickerShowsChristmasOnlyInSeason() {
        let six: [ThemeID] = [.grille, .standard, .sticker, .highContrast, .mist, .paperNotebook, .winter]
        XCTAssertEqual(ThemeID.offered(on: day(2026, 11, 30), calendar: gregorian), six)
        XCTAssertEqual(ThemeID.offered(on: day(2026, 12, 1), calendar: gregorian), six + [.christmas])
        XCTAssertEqual(ThemeID.offered(on: day(2027, 1, 6), calendar: gregorian), six + [.christmas])
        XCTAssertEqual(ThemeID.offered(on: day(2027, 1, 7), calendar: gregorian), six)
    }

    /// Still in Christmas after the season: it stays on offer while chosen,
    /// and goes once something else is.
    func testChristmasStaysWhileChosenAfterTheSeason() {
        let jan7 = day(2027, 1, 7)
        XCTAssertTrue(ThemeID.offered(on: jan7, calendar: gregorian, keeping: .christmas).contains(.christmas))
        XCTAssertFalse(ThemeID.offered(on: jan7, calendar: gregorian, keeping: .winter).contains(.christmas))
    }

    /// Keeping an unreleased theme never puts it in the picker.
    func testKeepingCannotSurfaceAnUnreleasedTheme() {
        XCTAssertFalse(ThemeID.offered(on: day(2026, 12, 10), calendar: gregorian, keeping: .diwali).contains(.diwali))
    }

    func testStoredPreferenceFallsBackToGrille() {
        XCTAssertEqual(ThemeID.fromStored(nil), .grille)
        XCTAssertEqual(ThemeID.fromStored(""), .grille)
        XCTAssertEqual(ThemeID.fromStored("nonsense"), .grille)
        XCTAssertEqual(ThemeID.fromStored("diwali"), .grille)
        XCTAssertEqual(ThemeID.fromStored("monsoon"), .grille)
        XCTAssertEqual(ThemeID.fromStored("default"), .standard)
        XCTAssertEqual(ThemeID.fromStored("grille"), .grille)
        XCTAssertEqual(ThemeID.fromStored("winter"), .winter)
        XCTAssertEqual(ThemeID.fromStored("paperNotebook"), .paperNotebook)
        // Out of season, but chosen: not taken away.
        XCTAssertEqual(ThemeID.fromStored("christmas"), .christmas)
    }

    /// Every released theme name, group title and mode label is in the
    /// catalog in all five shipped languages.
    func testReleasedThemeStringsAreTranslated() throws {
        let keys = ThemeID.released.map { "theme.name.\($0.rawValue == "default" ? "classic" : $0.rawValue)" }
            + ["theme.group.bold", "theme.group.calm", "theme.group.seasons", "theme.group.festivals",
               "appearance.mode.auto", "appearance.mode.light", "appearance.mode.dark",
               "appearance.mode.sunset", "appearance.mode.title", "appearance.card.selected.a11y"]
        for lang in ["de", "es", "fr", "it", "pt-BR"] {
            let bundle = try XCTUnwrap(Bundle.main.path(forResource: lang, ofType: "lproj").flatMap(Bundle.init(path:)),
                                       "no \(lang).lproj in the app")
            for key in keys {
                let v = bundle.localizedString(forKey: key, value: "<missing>", table: nil)
                XCTAssertNotEqual(v, "<missing>", "\(lang): \(key)")
                XCTAssertNotEqual(v, key, "\(lang): \(key)")
            }
        }
    }

    /// Mood colours are a record, not decoration: they do not follow the theme.
    func testMoodColoursIgnoreTheTheme() {
        XCTAssertEqual(Mood.calm.color, DS.Brand.forest)
        XCTAssertEqual(Mood.happy.color, DS.Brand.gold)
        XCTAssertEqual(Mood.angry.color, DS.Brand.coral)
    }

    /// Old appearance values still decode to the look they meant.
    func testOldAppearanceValuesDecode() {
        XCTAssertEqual(AppTheme.decode("Ivory"), .day)
        XCTAssertEqual(AppTheme.decode("Light"), .day)
        XCTAssertEqual(AppTheme.decode("Dark"), .night)
        XCTAssertEqual(AppTheme.decode("Sunset"), .sunset)
        XCTAssertEqual(AppTheme.decode("system"), .sunset)
    }

    // MARK: - Grille (1.16)

    /// The brand spec's tokens, exactly.
    func testGrilleTokensAreTheBrandSpec() {
        let day = ThemeID.grille.palette(isNight: false)
        XCTAssertEqual(day.ivory, 0xFFFFFF)
        XCTAssertEqual(day.ink, 0x0A0E17)
        XCTAssertEqual(day.inkSoft, 0x3F4756)
        XCTAssertEqual(day.inkMute, 0x5E6676)
        XCTAssertEqual(day.line, 0xD8DDE5)
        XCTAssertEqual(day.sage, 0x0A0E17, "the day button is ink")
        XCTAssertEqual(day.gold, 0xE2AE45)
        XCTAssertEqual(day.goldDay, 0x8C6411)
        let night = ThemeID.grille.palette(isNight: true)
        XCTAssertEqual(night.ivory, 0x0A0E17)
        XCTAssertEqual(night.ivory2, 0x131A28)
        XCTAssertEqual(night.ink, 0xECEFF5)
        XCTAssertEqual(night.inkSoft, 0xAEB6C6)
        XCTAssertEqual(night.line, 0x252E42)
        XCTAssertEqual(night.slotOff, 0x2A3449)
        XCTAssertEqual(night.sage, 0xECEFF5, "the night action colour is the ink, not gold")
        XCTAssertEqual(night.glyph(on: night.sage), 0x0A0E17)
        XCTAssertTrue(ThemeID.grille.hasNightSet)
    }

    /// No green, no cream, no terracotta anywhere in Grille's two sets.
    func testGrilleHasNoGreenOrWarmGround() {
        for p in [ThemePalette.grille, .grilleNight] {
            func rgb(_ hex: UInt32) -> (Int, Int, Int) {
                (Int((hex >> 16) & 0xFF), Int((hex >> 8) & 0xFF), Int(hex & 0xFF))
            }
            for hex in [p.ivory, p.ivory2, p.ink, p.inkSoft, p.inkMute, p.sage, p.sageDeep,
                        p.sagePositive, p.forest, p.navy, p.navySurface, p.navyText,
                        p.terracotta, p.tintSage, p.tintGold, p.tintTerra, p.tintCoral, p.line] {
                let (r, g, b) = rgb(hex)
                // Green: G clearly above both R and B.
                XCTAssertFalse(g > r + 12 && g > b + 12, "green: \(String(hex, radix: 16))")
            }
            // Grounds: never a warm light (cream, beige, sand).
            for hex in [p.ivory, p.ivory2, p.navy, p.navySurface,
                        p.tintSage, p.tintGold, p.tintTerra, p.tintCoral] {
                let (r, _, b) = rgb(hex)
                XCTAssertFalse(r > 200 && r > b + 6, "warm ground: \(String(hex, radix: 16))")
            }
        }
    }

    /// Recording is gold in Grille: the one thing its gold means.
    func testGrilleRecordsInGold() {
        XCTAssertEqual(ThemePalette.grille.recordFill(.recording, isNight: false), 0xE2AE45)
        XCTAssertEqual(ThemePalette.grilleNight.recordFill(.recording, isNight: true), 0xE2AE45)
        XCTAssertEqual(ThemePalette.standard.recordFill(.recording, isNight: false), 0xD44F45)
        // Idle is the ink, not gold, in both modes.
        XCTAssertEqual(ThemePalette.grilleNight.recordFill(.idle, isNight: true), 0xECEFF5)
        XCTAssertEqual(ThemePalette.grille.recordFill(.idle, isNight: false), 0x0A0E17)
    }

    /// New installs and the old default move to Grille once; a chosen theme
    /// stays; after the move, choosing Classic again is respected.
    func testGrilleMigration() {
        XCTAssertEqual(ThemeID.migratedToGrille(stored: nil, alreadyMigrated: false), .grille)
        XCTAssertEqual(ThemeID.migratedToGrille(stored: "default", alreadyMigrated: false), .grille)
        XCTAssertEqual(ThemeID.migratedToGrille(stored: "winter", alreadyMigrated: false), .winter)
        XCTAssertEqual(ThemeID.migratedToGrille(stored: "sticker", alreadyMigrated: false), .sticker)
        XCTAssertEqual(ThemeID.migratedToGrille(stored: "default", alreadyMigrated: true), .standard)
        XCTAssertEqual(ThemeID.migratedToGrille(stored: nil, alreadyMigrated: true), .grille)
    }

    // MARK: - Record button

    /// The glyph on the record button (mic, stop square, spinner) reads at
    /// 3:1 or better (WCAG 1.4.11) on every shipped theme, light and dark, in
    /// every state. Computed from the same palette data the button paints.
    func testRecordButtonGlyphIsLegibleInEveryShippedTheme() {
        for theme in ThemeID.released {
            for isNight in [false, true] {
                let p = theme.palette(isNight: isNight)
                for state in RecordButtonState.allCases {
                    let fill = p.recordFill(state, isNight: isNight)
                    let glyph = p.glyph(on: fill)
                    let r = ContrastMath.ratio(glyph, fill)
                    XCTAssertGreaterThanOrEqual(r, 3,
                        "\(theme.rawValue) \(isNight ? "dark" : "light") \(state): glyph \(String(glyph, radix: 16)) on \(String(fill, radix: 16)) is \(String(format: "%.2f", r)):1")
                }
            }
        }
    }

    /// White stays white wherever it already read, so the day look of every
    /// theme is unchanged; only gold (by night, and while processing) moves.
    func testGlyphIsWhiteOnTheActionColourByDay() {
        for theme in ThemeID.released {
            let p = theme.palette
            XCTAssertEqual(p.glyph(on: p.recordFill(.idle, isNight: false)), 0xFFFFFF, theme.rawValue)
        }
        let d = ThemeID.standard.palette
        XCTAssertLessThan(ContrastMath.ratio(0xFFFFFF, d.gold), 3, "the case this exists for")
        XCTAssertEqual(d.glyph(on: d.gold), d.navy)
    }

    // MARK: - Today's card window

    func testCardWindowEndsAtACardEdge() {
        // 150 + 12 + 300 = 462 > 400: only the first card shows whole.
        XCTAssertEqual(TodayCardFit.windowHeight(available: 400, heights: [150, 300], spacing: 12), 151)
        // Both fit.
        XCTAssertEqual(TodayCardFit.windowHeight(available: 500, heights: [150, 300], spacing: 12), 463)
        // A later small card that would fit is not skipped to: the window stops
        // at the first card that does not fit, so order is kept.
        XCTAssertEqual(TodayCardFit.windowHeight(available: 400, heights: [150, 300, 20], spacing: 12), 151)
    }

    func testCardWindowWithNothingOrAHugeFirstCard() {
        XCTAssertEqual(TodayCardFit.windowHeight(available: 300, heights: [], spacing: 12), 300)
        XCTAssertEqual(TodayCardFit.windowHeight(available: 300, heights: [480], spacing: 12), 300)
        XCTAssertEqual(TodayCardFit.windowHeight(available: 0, heights: [100], spacing: 12), 0)
    }
}
