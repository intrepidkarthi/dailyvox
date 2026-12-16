//
//  BackupCompatTests.swift
//  solynTests
//
//  1.16: the backup carries `opensOn` on entries and a top-level
//  `moodCheckIns` array. Older backups must decode unchanged, older builds
//  must still read new backups, and a backup written by DailyVox for Android
//  (epoch-millisecond dates, no ids) must restore here.
//

import CoreData
import XCTest
@testable import solyn

final class BackupCompatTests: XCTestCase {

    private var context: NSManagedObjectContext!

    override func setUp() {
        super.setUp()
        context = PersistenceController(inMemory: true).container.viewContext
    }

    private var utc: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "UTC")!
        return c
    }

    private func entry(text: String, date: Date, opensOn: Date? = nil) -> DiaryEntry {
        let e = DiaryEntry(context: context)
        e.id = UUID()
        e.date = date
        e.createdAt = date
        e.updatedAt = date
        e.text = text
        e.mood = "calm"
        e.opensOn = opensOn
        return e
    }

    // MARK: - Round trip

    func testRoundTripCarriesOpensOnAndCheckIns() throws {
        let recorded = Date(timeIntervalSince1970: 1_764_494_100)
        let opens = Date(timeIntervalSince1970: 1_811_808_000)
        let sealed = entry(text: "Dear future me", date: recorded, opensOn: opens)
        let plain = entry(text: "An ordinary day", date: recorded.addingTimeInterval(3600))
        let checkIn = ExportableMoodCheckIn(id: UUID(), day: utc.startOfDay(for: recorded), mood: "grateful",
                                            createdAt: recorded, updatedAt: recorded)

        let data = try BackupService.encodeJSON(
            BackupData(entries: [sealed, plain].map(ExportableEntry.init(from:)), moodCheckIns: [checkIn]),
            pretty: true)
        let json = try XCTUnwrap(String(data: data, encoding: .utf8))
        XCTAssertTrue(json.contains("\"moodCheckIns\""))
        XCTAssertTrue(json.contains("\"opensOn\" : \"2027-06-01T00:00:00Z\""),
                      "opensOn uses the same ISO 8601 encoding as every other entry date")

        let back = try BackupService.decodeJSON(data)
        XCTAssertEqual(back.entries.count, 2)
        XCTAssertEqual(back.entries.first { $0.text == "Dear future me" }?.opensOn, opens)
        XCTAssertNil(back.entries.first { $0.text == "An ordinary day" }?.opensOn)
        XCTAssertEqual(back.moodCheckIns, [checkIn])

        // Restore into an empty store.
        let target = PersistenceController(inMemory: true).container.viewContext
        let added = try BackupService.shared.restore(back, into: target)
        XCTAssertEqual(added, 2)
        let restored = try target.fetch(DiaryEntry.fetchRequest())
        XCTAssertEqual(restored.first { $0.text == "Dear future me" }?.opensOn, opens)
        XCTAssertTrue(restored.first { $0.text == "Dear future me" }?.isSealed ?? false)
        XCTAssertEqual(MoodCheckIns.everything(in: target).map(\.mood), ["grateful"])

        // Restoring the same file again adds nothing.
        XCTAssertEqual(try BackupService.shared.restore(back, into: target), 0)
        XCTAssertEqual(MoodCheckIns.everything(in: target).count, 1)
    }

    func testNoCheckInsMeansNoKey() throws {
        let data = try BackupService.encodeJSON(BackupData(entries: []), pretty: false)
        let json = try XCTUnwrap(String(data: data, encoding: .utf8))
        XCTAssertFalse(json.contains("moodCheckIns"), "an older reader should not even see the key when there is nothing in it")
    }

    // MARK: - Older backups

    /// A 1.15 backup, byte for byte the shape that build wrote.
    private let backup115 = """
    {
      "deviceName" : "iPhone",
      "entries" : [
        {
          "createdAt" : "2026-10-02T08:00:00Z",
          "date" : "2026-10-02T08:00:00Z",
          "id" : "3C6A0E2B-8C1D-4E8F-9A51-6E2D3B1C0F11",
          "isStarred" : true,
          "mood" : "happy",
          "suggestedMood" : "happy",
          "text" : "Shipped the release.",
          "transcriptLocale" : "en-US",
          "updatedAt" : "2026-10-02T08:05:00Z"
        }
      ],
      "entryCount" : 1,
      "exportDate" : "2026-10-03T09:00:00Z",
      "version" : "1.0"
    }
    """

    func testBackupWithoutTheNewKeysDecodesUnchanged() throws {
        let backup = try BackupService.decodeJSON(Data(backup115.utf8))
        XCTAssertEqual(backup.version, "1.0")
        XCTAssertEqual(backup.deviceName, "iPhone")
        XCTAssertEqual(backup.entryCount, 1)
        XCTAssertNil(backup.moodCheckIns)
        XCTAssertNil(backup.bodyTwin)
        let e = try XCTUnwrap(backup.entries.first)
        XCTAssertEqual(e.id, UUID(uuidString: "3C6A0E2B-8C1D-4E8F-9A51-6E2D3B1C0F11"))
        XCTAssertTrue(e.hasStableID)
        XCTAssertEqual(e.text, "Shipped the release.")
        XCTAssertEqual(e.mood, "happy")
        XCTAssertEqual(e.suggestedMood, "happy")
        XCTAssertTrue(e.isStarred)
        XCTAssertEqual(e.transcriptLocale, "en-US")
        XCTAssertEqual(e.updatedAt, ISO8601DateFormatter().date(from: "2026-10-02T08:05:00Z"))
        XCTAssertNil(e.opensOn)

        XCTAssertEqual(try BackupService.shared.restore(backup, into: context), 1)
        let restored = try XCTUnwrap(try context.fetch(DiaryEntry.fetchRequest()).first)
        XCTAssertNil(restored.opensOn)
        XCTAssertFalse(restored.isSealed)
    }

    /// What a 1.15 build decodes with: the synthesized Codable of the old
    /// shapes. A 1.16 backup must still decode under it (new keys ignored).
    private struct OldEntry: Codable {
        let id: UUID; let date: Date; let text: String; let mood: String?; let isStarred: Bool
        let createdAt: Date; let updatedAt: Date
        let audioFileName: String?; let audioFileNames: String?; let photoFileNames: String?
        let selfLabelEmotion: String?; let selfLabelIntensity: Int?
        let suggestedMood: String?; let transcriptLocale: String?
    }
    private struct OldBackup: Codable {
        let version: String; let exportDate: Date; let deviceName: String; let entryCount: Int
        let entries: [OldEntry]
    }

    func testOlderBuildsStillReadANewBackup() throws {
        let sealed = entry(text: "sealed words", date: Date(timeIntervalSince1970: 1_764_494_100),
                           opensOn: Date(timeIntervalSince1970: 1_811_808_000))
        let checkIn = ExportableMoodCheckIn(id: UUID(), day: Date(timeIntervalSince1970: 1_764_460_800),
                                            mood: "calm", createdAt: Date(), updatedAt: Date())
        let data = try BackupService.encodeJSON(
            BackupData(entries: [ExportableEntry(from: sealed)], moodCheckIns: [checkIn]), pretty: false)
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        let old = try decoder.decode(OldBackup.self, from: data)
        XCTAssertEqual(old.entries.first?.text, "sealed words",
                       "an older build shows the entry unsealed: a known, documented fact")
    }

    // MARK: - Android

    private func androidFixture() throws -> Data {
        let url = try XCTUnwrap(Bundle(for: BackupCompatTests.self)
            .url(forResource: "android_backup_1_5", withExtension: "json"),
            "Fixtures/android_backup_1_5.json must be in the test bundle")
        return try Data(contentsOf: url)
    }

    func testAndroidBackupDecodes() throws {
        let backup = try BackupService.decodeJSON(try androidFixture())
        XCTAssertEqual(backup.version, "android")
        XCTAssertEqual(backup.entries.count, 2)

        let walk = try XCTUnwrap(backup.entries.first)
        XCTAssertFalse(walk.hasStableID, "Android writes no ids")
        XCTAssertEqual(walk.date, Date(timeIntervalSince1970: 1_764_494_100), "epoch milliseconds")
        XCTAssertEqual(walk.createdAt, walk.date)
        XCTAssertEqual(walk.transcriptLocale, "en", "Android's `language` is our transcriptLocale")
        XCTAssertNil(walk.mood)
        XCTAssertFalse(walk.isStarred)
        XCTAssertNil(walk.opensOn)

        let capsule = backup.entries[1]
        XCTAssertEqual(capsule.opensOn, Date(timeIntervalSince1970: 1_811_808_000))

        let checkIns = try XCTUnwrap(backup.moodCheckIns)
        XCTAssertEqual(checkIns.count, 4)
        XCTAssertEqual(checkIns[0].id, UUID(uuidString: "6F9619FF-8B86-D011-B42D-00C04FC964FF"))
        XCTAssertEqual(checkIns[0].day, Date(timeIntervalSince1970: 1_764_460_800))
        XCTAssertEqual(checkIns[0].mood, "calm")
        XCTAssertEqual(checkIns[0].updatedAt, Date(timeIntervalSince1970: 1_764_496_800))
        XCTAssertNotNil(checkIns[2].id, "a malformed id gets a fresh one instead of failing the restore")
    }

    func testAndroidBackupRestoresCheckInsAndEntries() throws {
        let backup = try BackupService.decodeJSON(try androidFixture())
        XCTAssertEqual(try BackupService.shared.restore(backup, into: context), 2)

        let entries = try context.fetch(DiaryEntry.fetchRequest())
        XCTAssertEqual(entries.count, 2)
        XCTAssertTrue(entries.first { $0.text?.hasPrefix("Note to future me") == true }?.isSealed ?? false)

        // Three valid check-ins; "elated" is not a shared mood key and is skipped.
        let moods = Set(MoodCheckIns.everything(in: context).compactMap(\.mood))
        XCTAssertEqual(moods, ["calm", "tired", "grateful"])

        // Importing the same Android file twice: entries are matched on date
        // and words, check-ins on their day.
        XCTAssertEqual(try BackupService.shared.restore(backup, into: context), 0)
        XCTAssertEqual(try context.count(for: DiaryEntry.fetchRequest()), 2)
        XCTAssertEqual(MoodCheckIns.everything(in: context).count, 3)
    }

    func testCheckInMergeKeepsTheNewerEditPerDay() throws {
        let day = utc.date(from: DateComponents(year: 2026, month: 11, day: 30))!
        try MoodCheckIns.set(.sad, on: day, in: context, calendar: utc, now: day.addingTimeInterval(7200))

        let older = ExportableMoodCheckIn(id: UUID(), day: day, mood: "happy",
                                          createdAt: day, updatedAt: day.addingTimeInterval(3600))
        XCTAssertFalse(BackupService.mergeCheckIns([older], into: context, calendar: utc))
        XCTAssertEqual(MoodCheckIns.current(on: day, in: context, calendar: utc)?.mood, "sad")

        let newer = ExportableMoodCheckIn(id: UUID(), day: day, mood: "happy",
                                          createdAt: day, updatedAt: day.addingTimeInterval(9000))
        XCTAssertTrue(BackupService.mergeCheckIns([newer], into: context, calendar: utc))
        XCTAssertEqual(MoodCheckIns.current(on: day, in: context, calendar: utc)?.mood, "happy")
        XCTAssertEqual(MoodCheckIns.all(on: day, in: context, calendar: utc).count, 1, "still one per day")
    }

    func testBackupDatesReadEitherPlatformsEncoding() {
        XCTAssertEqual(BackupDate.date(fromNumber: 1_764_494_100_000), Date(timeIntervalSince1970: 1_764_494_100))
        XCTAssertEqual(BackupDate.date(fromNumber: 1_764_494_100), Date(timeIntervalSince1970: 1_764_494_100))
        XCTAssertEqual(BackupDate.date(fromString: "2025-11-30T09:15:00Z"), Date(timeIntervalSince1970: 1_764_494_100))
        XCTAssertEqual(BackupDate.date(fromString: "2025-11-30T09:15:00.000Z"), Date(timeIntervalSince1970: 1_764_494_100))
        XCTAssertEqual(BackupDate.date(fromString: "2025-11-30T14:45:00+05:30"), Date(timeIntervalSince1970: 1_764_494_100))
        XCTAssertNil(BackupDate.date(fromString: "30/11/2025"))
    }

    // MARK: - Readable exports

    func testReadableExportsPrintASealedEntryAsSealed() throws {
        let sealed = entry(text: "the secret words", date: Date(),
                           opensOn: Date().addingTimeInterval(86_400 * 60))
        let open = entry(text: "plain words here", date: Date())
        let url = try BackupService.shared.exportToText(entries: [sealed, open])
        let text = try String(contentsOf: url, encoding: .utf8)
        XCTAssertFalse(text.contains("the secret words"))
        XCTAssertTrue(text.contains("plain words here"))
        let csv = try String(contentsOf: try BackupService.shared.exportToCSV(entries: [sealed]), encoding: .utf8)
        XCTAssertFalse(csv.contains("the secret words"))
        XCTAssertFalse(csv.contains("calm"), "a sealed entry's mood is sealed with it")
    }
}
