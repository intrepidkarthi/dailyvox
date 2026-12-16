//
//  SealedFilterTests.swift
//  solynTests
//
//  1.16: "Sealed means nothing reads it." One sealed entry and one ordinary
//  entry, said on the same days in the same words, run through every
//  consumer the design lists. The sealed one must never come out the other
//  side — and must, once its date passes.
//

import CoreData
import XCTest
@testable import solyn

final class SealedFilterTests: XCTestCase {

    private var context: NSManagedObjectContext!
    private let now = Date()
    private var future: Date { now.addingTimeInterval(86_400 * 90) }

    override func setUp() {
        super.setUp()
        context = PersistenceController(inMemory: true).container.viewContext
    }

    @discardableResult
    private func entry(_ text: String, daysAgo: Int, mood: String = "happy",
                       opensOn: Date? = nil) -> DiaryEntry {
        let e = DiaryEntry(context: context)
        e.id = UUID()
        let cal = Calendar.current
        let day = cal.date(byAdding: .day, value: -daysAgo, to: now)!
        e.date = cal.date(bySettingHour: 12, minute: 0, second: 0, of: day)
        e.createdAt = e.date
        e.updatedAt = e.date
        e.text = text
        e.mood = mood
        e.transcriptLocale = "en-US"
        e.opensOn = opensOn
        try? context.save()
        return e
    }

    private let secret = "The secret words nobody should read yet, sealed away for later."
    private let open = "The ordinary words anybody may read, a plain day like any other."

    // MARK: - The predicate (search, Ask, widgets, Stats, Twin, share sheet, calendar)

    func testPredicateKeepsOnlyReadableEntries() throws {
        let sealed = entry(secret, daysAgo: 1, opensOn: future)
        let plain = entry(open, daysAgo: 1)
        let opened = entry("Opened already, a capsule from the past that came due.", daysAgo: 200,
                           opensOn: now.addingTimeInterval(-60))

        let request = NSFetchRequest<DiaryEntry>(entityName: "DiaryEntry")
        request.predicate = SealedFilter.readablePredicate(now: now)
        let ids = Set(try context.fetch(request).compactMap(\.id))
        XCTAssertEqual(ids, [plain.id!, opened.id!])

        // Composed with another predicate, as search, Ask and Siri resolve by id.
        let byID = NSFetchRequest<DiaryEntry>(entityName: "DiaryEntry")
        byID.predicate = SealedFilter.readable(NSPredicate(format: "id == %@", sealed.id! as CVarArg), now: now)
        XCTAssertTrue(try context.fetch(byID).isEmpty, "search/Ask never resolve a sealed hit")

        // When the day comes, it is readable — no flag to flip.
        request.predicate = SealedFilter.readablePredicate(now: future)
        XCTAssertEqual(try context.count(for: request), 3)
    }

    func testInMemoryFilterAgreesWithThePredicate() {
        let sealed = entry(secret, daysAgo: 1, opensOn: future)
        let plain = entry(open, daysAgo: 1)
        XCTAssertEqual([sealed, plain].readable(at: now).map(\.id), [plain.id])
        XCTAssertTrue(sealed.isSealed)
        XCTAssertFalse(plain.isSealed)
    }

    // MARK: - A week ago, On this day, the weekly recap, the reminder's quote

    func testResurfacingNeverQuotesASealedEntry() throws {
        let cal = Calendar.current
        entry(secret, daysAgo: 7, opensOn: future)
        let snapshots = PastEntry.snapshots(of: try context.fetch(DiaryEntry.fetchRequest()), now: now)
        XCTAssertTrue(snapshots.isEmpty, "the one guard every resurfacing path reads through")

        XCTAssertNil(Resurfacing.weekAgo(in: snapshots, now: now, calendar: cal))
        XCTAssertTrue(Resurfacing.onThisDay(in: snapshots, now: now, calendar: cal).isEmpty)
        let week = DateInterval(start: now.addingTimeInterval(-86_400 * 8), end: now)
        XCTAssertNil(Resurfacing.recap(of: snapshots, week: week, calendar: cal, candidates: { _ in .init() }))
        let plan = ReminderManager.shared.plannedReminders(spokenDays: [], now: now, pastEntries: snapshots,
                                                          quotePast: true)
        XCTAssertFalse(plan.contains { $0.body.contains("secret") })
    }

    func testResurfacingStillQuotesTheOrdinaryEntry() throws {
        entry(open, daysAgo: 7)
        let snapshots = PastEntry.snapshots(of: try context.fetch(DiaryEntry.fetchRequest()), now: now)
        XCTAssertNotNil(Resurfacing.weekAgo(in: snapshots, now: now))
    }

    func testOnThisDayAYearAgoSkipsASealedEntry() throws {
        let e = entry(secret, daysAgo: 0, opensOn: future)
        e.date = Calendar.current.date(byAdding: .year, value: -1, to: now)
        try context.save()
        let snapshots = PastEntry.snapshots(of: [e], now: now)
        XCTAssertTrue(Resurfacing.onThisDay(in: snapshots, now: now).isEmpty)
    }

    // MARK: - The question of the day

    func testQuestionGroundingSkipsSealed() {
        let sealed = entry(secret, daysAgo: 1, opensOn: future)
        let plain = entry(open, daysAgo: 1)
        XCTAssertEqual(QuestionSource.snapshots(of: [sealed, plain]).map(\.id), [plain.id!])
    }

    // MARK: - Share cards

    @MainActor
    func testShareCardsNeverSeeASealedEntry() {
        let sealed = entry(secret, daysAgo: 1, opensOn: future)
        let plain = entry(open, daysAgo: 2)
        let facts = Shareables.facts(from: [sealed, plain])
        XCTAssertEqual(facts.count, 1)
        XCTAssertFalse(facts.contains { $0.text.contains("secret") })
    }

    // MARK: - Mood trends / insights

    func testEarlySignalsCountOnlyReadableEntries() {
        let sealed = (0..<3).map { entry(secret + " \($0)", daysAgo: $0 + 1, opensOn: future) }
        let plain = (0..<3).map { entry(open + " \($0)", daysAgo: $0 + 1) }
        let report = EarlySignals.report(for: sealed + plain)
        XCTAssertEqual(report?.entryCount, 3)
        XCTAssertNil(EarlySignals.report(for: sealed), "three sealed entries are no entries")
    }

    // MARK: - The calendar

    func testCalendarSkipsSealedEntries() {
        let sealed = entry(secret, daysAgo: 1, mood: "angry", opensOn: future)
        XCTAssertNil(DayMood.resolve(checkIn: nil, entries: [EntryMoodInput(sealed)], now: now))
        let map = DayMood.byDay(checkIns: [], entries: [EntryMoodInput(sealed)], now: now)
        XCTAssertTrue(map.isEmpty)
        // Opened, it counts.
        XCTAssertEqual(DayMood.resolve(checkIn: nil, entries: [EntryMoodInput(sealed)], now: future), .angry)
    }

    // MARK: - Exports a person reads

    func testResearchExportLeavesSealedOut() throws {
        let sealed = entry(secret, daysAgo: 1, opensOn: future)
        sealed.setValue("joy", forKey: "selfLabelEmotion")
        let url = try BackupService.shared.exportResearchJSON(entries: [sealed])
        XCTAssertFalse(try String(contentsOf: url, encoding: .utf8).contains("secret"))
    }
}
