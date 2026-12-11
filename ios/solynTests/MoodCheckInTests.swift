//
//  MoodCheckInTests.swift
//  solynTests
//
//  1.16: the one-check-in-per-day rule, and the rule the Your year calendar
//  colours a day by: check-in, else the latest chosen mood on the day's
//  entries, never a suggestion, never a sealed entry.
//

import CoreData
import SwiftUI
import XCTest
@testable import solyn

final class MoodCheckInTests: XCTestCase {

    private var context: NSManagedObjectContext!

    override func setUp() {
        super.setUp()
        context = PersistenceController(inMemory: true).container.viewContext
    }

    private func calendar(_ tz: String = "Asia/Kolkata") -> Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: tz)!
        return c
    }

    private func at(_ y: Int, _ m: Int, _ d: Int, _ h: Int = 12, in cal: Calendar) -> Date {
        cal.date(from: DateComponents(year: y, month: m, day: d, hour: h))!
    }

    // MARK: - The model

    func testMoodCheckInIsCloudKitShaped() throws {
        let model = PersistenceController(inMemory: true).container.managedObjectModel
        let entity = try XCTUnwrap(model.entitiesByName["MoodCheckIn"])
        XCTAssertEqual(Set(entity.attributesByName.keys), ["id", "day", "mood", "createdAt", "updatedAt"])
        for attribute in entity.attributesByName.values {
            // CloudKit: every attribute optional or defaulted, no uniqueness.
            XCTAssertTrue(attribute.isOptional, attribute.name)
        }
        XCTAssertTrue(entity.uniquenessConstraints.isEmpty)
        let opensOn = try XCTUnwrap(model.entitiesByName["DiaryEntry"]?.attributesByName["opensOn"])
        XCTAssertEqual(opensOn.attributeType, .dateAttributeType)
        XCTAssertTrue(opensOn.isOptional)
        XCTAssertNil(opensOn.defaultValue)
    }

    // MARK: - One per day

    func testASecondTapReplacesTheFirst() throws {
        let cal = calendar()
        let morning = at(2026, 11, 30, 8, in: cal)
        let evening = at(2026, 11, 30, 21, in: cal)
        try MoodCheckIns.set(.tired, on: morning, in: context, calendar: cal, now: morning)
        let first = try XCTUnwrap(MoodCheckIns.current(on: morning, in: context, calendar: cal))
        try MoodCheckIns.set(.grateful, on: evening, in: context, calendar: cal, now: evening)

        let all = MoodCheckIns.all(on: evening, in: context, calendar: cal)
        XCTAssertEqual(all.count, 1)
        XCTAssertEqual(all.first?.mood, "grateful")
        XCTAssertEqual(all.first?.id, first.id, "replaced in place, not a second record")
        XCTAssertEqual(all.first?.day, cal.startOfDay(for: morning), "stored as the local start of the day")
        XCTAssertEqual(all.first?.createdAt, morning)
        XCTAssertEqual(all.first?.updatedAt, evening)
    }

    func testDaysAreLocalDays() throws {
        let cal = calendar()
        // 23:50 and 00:10 are different days.
        try MoodCheckIns.set(.calm, on: at(2026, 11, 29, 23, in: cal).addingTimeInterval(50 * 60), in: context, calendar: cal)
        try MoodCheckIns.set(.sad, on: at(2026, 11, 30, 0, in: cal).addingTimeInterval(10 * 60), in: context, calendar: cal)
        XCTAssertEqual(MoodCheckIns.everything(in: context).count, 2)
        XCTAssertEqual(MoodCheckIns.current(on: at(2026, 11, 29, in: cal), in: context, calendar: cal)?.mood, "calm")
        XCTAssertEqual(MoodCheckIns.current(on: at(2026, 11, 30, in: cal), in: context, calendar: cal)?.mood, "sad")
    }

    func testTwoDevicesSameDayFoldIntoOne() throws {
        let cal = calendar()
        let day = at(2026, 11, 30, in: cal)
        // What a sync from a second device can leave: two rows for one day.
        for (mood, offset) in [("calm", 0.0), ("happy", 60.0)] {
            let c = MoodCheckIn(context: context)
            c.id = UUID(); c.day = cal.startOfDay(for: day); c.mood = mood
            c.createdAt = day; c.updatedAt = day.addingTimeInterval(offset)
        }
        try context.save()
        XCTAssertEqual(MoodCheckIns.current(on: day, in: context, calendar: cal)?.mood, "happy", "newest edit wins")
        try MoodCheckIns.set(.anxious, on: day, in: context, calendar: cal)
        XCTAssertEqual(MoodCheckIns.all(on: day, in: context, calendar: cal).map(\.mood), ["anxious"])
    }

    func testClearTakesTheCheckInBack() throws {
        let cal = calendar()
        let day = at(2026, 11, 30, in: cal)
        try MoodCheckIns.set(.angry, on: day, in: context, calendar: cal)
        try MoodCheckIns.clear(on: day, in: context, calendar: cal)
        XCTAssertNil(MoodCheckIns.current(on: day, in: context, calendar: cal))
    }

    func testACheckInIsNotAnEntryAndDoesNotTouchTheStreak() throws {
        try MoodCheckIns.set(.happy, in: context)
        XCTAssertEqual(try context.count(for: DiaryEntry.fetchRequest()), 0,
                       "a check-in is its own record, never a text-less entry")
        XCTAssertEqual(currentStreak(in: context), 0)
        XCTAssertFalse(hasEntryToday(in: context))
    }

    // MARK: - Which mood a day shows

    func testCheckInWinsOverEntries() {
        let d = Date()
        let mood = DayMood.resolve(checkIn: .calm,
                                   entries: [EntryMoodInput(date: d, userMood: "angry", selfLabel: nil)])
        XCTAssertEqual(mood, .calm)
    }

    func testOtherwiseTheLatestChosenEntryMoodWins() {
        let d = Date()
        let mood = DayMood.resolve(checkIn: nil, entries: [
            EntryMoodInput(date: d.addingTimeInterval(-3600), userMood: "sad", selfLabel: nil),
            EntryMoodInput(date: d, userMood: "excited", selfLabel: nil),
        ])
        XCTAssertEqual(mood, .excited)
    }

    func testNeverASuggestedMood() throws {
        // A suggested mood never reaches EntryMoodInput: `userMood` is nil
        // while `mood == suggestedMood`.
        let e = DiaryEntry(context: context)
        e.id = UUID(); e.date = Date(); e.text = "words"
        e.mood = "sad"; e.suggestedMood = "sad"
        let input = EntryMoodInput(e)
        XCTAssertNil(input.userMood)
        XCTAssertNil(DayMood.resolve(checkIn: nil, entries: [input]))
        // Once the user confirms it, it counts.
        e.setMoodChosenByUser("sad")
        XCTAssertEqual(DayMood.resolve(checkIn: nil, entries: [EntryMoodInput(e)]), .sad)
    }

    func testSelfLabelCountsWhereItMapsToAMoodKey() {
        let d = Date()
        XCTAssertEqual(DayMood.resolve(checkIn: nil, entries: [EntryMoodInput(date: d, userMood: nil, selfLabel: "fear")]), .anxious)
        XCTAssertEqual(DayMood.resolve(checkIn: nil, entries: [EntryMoodInput(date: d, userMood: nil, selfLabel: "joy")]), .happy)
        XCTAssertNil(DayMood.resolve(checkIn: nil, entries: [EntryMoodInput(date: d, userMood: nil, selfLabel: "neutral")]))
        XCTAssertNil(DayMood.resolve(checkIn: nil, entries: [EntryMoodInput(date: d, userMood: nil, selfLabel: "surprise")]))
        // The user's mood beats their self-label on the same entry.
        XCTAssertEqual(DayMood.resolve(checkIn: nil, entries: [EntryMoodInput(date: d, userMood: "calm", selfLabel: "anger")]), .calm)
        // "No mood" chosen falls through to the self-label.
        XCTAssertEqual(DayMood.resolve(checkIn: nil, entries: [EntryMoodInput(date: d, userMood: "", selfLabel: "sadness")]), .sad)
    }

    func testLatestEntryWithoutAMoodFallsBackToAnEarlierOne() {
        let d = Date()
        XCTAssertEqual(DayMood.resolve(checkIn: nil, entries: [
            EntryMoodInput(date: d.addingTimeInterval(-60), userMood: "tired", selfLabel: nil),
            EntryMoodInput(date: d, userMood: nil, selfLabel: nil),
        ]), .tired)
    }

    func testByDayGroupsByLocalDay() {
        let cal = calendar("America/New_York")
        let monday = at(2026, 3, 2, 23, in: cal)
        let tuesday = at(2026, 3, 3, 1, in: cal)
        let map = DayMood.byDay(
            checkIns: [(day: cal.startOfDay(for: tuesday), mood: "grateful"), (day: tuesday, mood: "bogus")],
            entries: [EntryMoodInput(date: monday, userMood: "sad", selfLabel: nil),
                      EntryMoodInput(date: tuesday, userMood: "angry", selfLabel: nil)],
            calendar: cal)
        XCTAssertEqual(map[cal.startOfDay(for: monday)], .sad)
        XCTAssertEqual(map[cal.startOfDay(for: tuesday)], .grateful)
        XCTAssertEqual(map.count, 2)
    }

    // MARK: - Fixed colours

    func testSwatchesMatchTheMoodColours() {
        for mood in Mood.allCases {
            let hex = MoodSwatch.hex(mood)
            let ui = UIColor(mood.color)
            var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
            ui.getRed(&r, green: &g, blue: &b, alpha: &a)
            XCTAssertEqual(Int((r * 255).rounded()), Int((hex >> 16) & 0xFF), accuracy: 1, "\(mood) red")
            XCTAssertEqual(Int((g * 255).rounded()), Int((hex >> 8) & 0xFF), accuracy: 1, "\(mood) green")
            XCTAssertEqual(Int((b * 255).rounded()), Int(hex & 0xFF), accuracy: 1, "\(mood) blue")
        }
    }

    func testCheckInGlyphsReadOnTheirSwatch() {
        for mood in Mood.selectableMoods {
            let fill = MoodSwatch.hex(mood)
            let glyph: UInt32 = ContrastMath.ratio(0xFFFFFF, fill) >= 3 ? 0xFFFFFF : 0x1E2A26
            XCTAssertGreaterThanOrEqual(ContrastMath.ratio(glyph, fill), 3, "\(mood)")
        }
    }
}
