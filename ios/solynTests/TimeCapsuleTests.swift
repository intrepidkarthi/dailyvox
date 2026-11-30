//
//  TimeCapsuleTests.swift
//  solynTests
//
//  1.16: when a capsule opens (time zones, month ends, DST), when its
//  notification fires, and when it comes back on Today.
//

import XCTest
@testable import solyn

final class TimeCapsuleTests: XCTestCase {

    private func calendar(_ tz: String) -> Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: tz)!
        return c
    }

    private func at(_ y: Int, _ m: Int, _ d: Int, _ h: Int = 12, _ min: Int = 0, in cal: Calendar) -> Date {
        cal.date(from: DateComponents(year: y, month: m, day: d, hour: h, minute: min))!
    }

    private func parts(_ date: Date, _ cal: Calendar) -> [Int] {
        let c = cal.dateComponents([.year, .month, .day, .hour, .minute], from: date)
        return [c.year!, c.month!, c.day!, c.hour!, c.minute!]
    }

    // MARK: - Opening date

    func testChoicesOpenAtTheStartOfTheLocalDay() {
        let cal = calendar("Asia/Kolkata")
        let now = at(2026, 11, 30, 22, 41, in: cal)
        XCTAssertEqual(parts(TimeCapsule.opensOn(.oneMonth, sealedAt: now, calendar: cal), cal), [2026, 12, 30, 0, 0])
        XCTAssertEqual(parts(TimeCapsule.opensOn(.sixMonths, sealedAt: now, calendar: cal), cal), [2027, 5, 30, 0, 0])
        XCTAssertEqual(parts(TimeCapsule.opensOn(.oneYear, sealedAt: now, calendar: cal), cal), [2027, 11, 30, 0, 0])
        let picked = at(2027, 2, 14, 17, in: cal)
        XCTAssertEqual(parts(TimeCapsule.opensOn(.on(picked), sealedAt: now, calendar: cal), cal), [2027, 2, 14, 0, 0])
    }

    func testMonthEndsClampInsteadOfOverflowing() {
        let cal = calendar("Europe/Berlin")
        XCTAssertEqual(parts(TimeCapsule.opensOn(.oneMonth, sealedAt: at(2027, 1, 31, in: cal), calendar: cal), cal),
                       [2027, 2, 28, 0, 0])
        XCTAssertEqual(parts(TimeCapsule.opensOn(.oneMonth, sealedAt: at(2028, 1, 31, in: cal), calendar: cal), cal),
                       [2028, 2, 29, 0, 0], "leap year")
        XCTAssertEqual(parts(TimeCapsule.opensOn(.oneYear, sealedAt: at(2028, 2, 29, in: cal), calendar: cal), cal),
                       [2029, 2, 28, 0, 0], "a year from a leap day")
        XCTAssertEqual(parts(TimeCapsule.opensOn(.sixMonths, sealedAt: at(2026, 8, 31, in: cal), calendar: cal), cal),
                       [2027, 2, 28, 0, 0])
    }

    func testSixMonthsAcrossADaylightSavingChangeIsStillLocalMidnight() {
        // Sealed in summer time, opens in winter time (and back).
        let berlin = calendar("Europe/Berlin")
        let summer = at(2026, 7, 15, 20, in: berlin)
        let opens = TimeCapsule.opensOn(.sixMonths, sealedAt: summer, calendar: berlin)
        XCTAssertEqual(parts(opens, berlin), [2027, 1, 15, 0, 0])
        // 184 days minus 20 hours, plus the hour winter time gives back.
        XCTAssertEqual(opens.timeIntervalSince(summer), 184 * 86_400 - 20 * 3600 + 3600, accuracy: 0.5)

        let ny = calendar("America/New_York")
        let winter = at(2026, 12, 1, 9, in: ny)
        XCTAssertEqual(parts(TimeCapsule.opensOn(.sixMonths, sealedAt: winter, calendar: ny), ny), [2027, 6, 1, 0, 0])
    }

    func testOpeningOnADayWhoseMidnightDoesNotExist() {
        // Chile springs forward at 24:00: on 6 Sept 2026 the day starts at 01:00.
        let santiago = calendar("America/Santiago")
        let day = at(2026, 9, 6, 12, in: santiago)
        let opens = TimeCapsule.opensOn(.on(day), sealedAt: at(2026, 8, 1, in: santiago), calendar: santiago)
        XCTAssertEqual(opens, santiago.startOfDay(for: day))
        XCTAssertTrue(santiago.isDate(opens, inSameDayAs: day))
        XCTAssertEqual(santiago.component(.hour, from: opens), 1)
    }

    func testSameMomentSealedInTwoTimeZonesOpensAtEachOnesMidnight() {
        let tokyo = calendar("Asia/Tokyo"), la = calendar("America/Los_Angeles")
        let instant = Date(timeIntervalSince1970: 1_796_000_000)
        let t = TimeCapsule.opensOn(.oneMonth, sealedAt: instant, calendar: tokyo)
        let l = TimeCapsule.opensOn(.oneMonth, sealedAt: instant, calendar: la)
        XCTAssertEqual(tokyo.component(.hour, from: t), 0)
        XCTAssertEqual(la.component(.hour, from: l), 0)
        XCTAssertNotEqual(t, l, "a stored instant, opening at the sealer's local midnight")
    }

    func testAPickedDayInThePastOrTodayBecomesTomorrow() {
        let cal = calendar("Asia/Kolkata")
        let now = at(2026, 11, 30, 10, in: cal)
        XCTAssertEqual(parts(TimeCapsule.opensOn(.on(at(2026, 11, 1, in: cal)), sealedAt: now, calendar: cal), cal), [2026, 12, 1, 0, 0])
        XCTAssertEqual(parts(TimeCapsule.opensOn(.on(now), sealedAt: now, calendar: cal), cal), [2026, 12, 1, 0, 0])
        XCTAssertEqual(parts(TimeCapsule.earliestPickableDay(from: now, calendar: cal), cal), [2026, 12, 1, 0, 0])
    }

    // MARK: - Sealed, or not

    func testSealedIsAComparisonWithNow() {
        let opens = Date(timeIntervalSince1970: 2_000_000_000)
        XCTAssertTrue(SealedFilter.isSealed(opensOn: opens, now: opens.addingTimeInterval(-1)))
        XCTAssertFalse(SealedFilter.isSealed(opensOn: opens, now: opens), "opens at the instant")
        XCTAssertFalse(SealedFilter.isSealed(opensOn: opens, now: opens.addingTimeInterval(1)))
        XCTAssertFalse(SealedFilter.isSealed(opensOn: nil, now: opens))
    }

    // MARK: - Notification

    func testNotificationFiresAtNineOnTheOpeningDay() {
        let cal = calendar("Europe/Berlin")
        let opens = TimeCapsule.opensOn(.oneMonth, sealedAt: at(2026, 10, 1, in: cal), calendar: cal)
        let fire = TimeCapsule.notificationDate(opensOn: opens, calendar: cal)!
        XCTAssertEqual(parts(fire, cal), [2026, 11, 1, 9, 0], "across the October DST change")
    }

    func testCapsuleNotificationPlan() {
        let cal = calendar("Asia/Kolkata")
        let now = at(2026, 11, 30, 8, in: cal)
        let soon = ReminderManager.SealedCapsule(id: UUID(), recordedOn: at(2026, 11, 1, in: cal),
                                                 opensOn: at(2026, 12, 15, 0, in: cal))
        let later = ReminderManager.SealedCapsule(id: UUID(), recordedOn: at(2026, 6, 1, in: cal),
                                                  opensOn: at(2027, 6, 1, 0, in: cal))
        // Opens today at midnight, but 09:00 is still ahead: notify.
        let today = ReminderManager.SealedCapsule(id: UUID(), recordedOn: at(2026, 5, 30, in: cal),
                                                  opensOn: cal.startOfDay(for: now))
        let missed = ReminderManager.SealedCapsule(id: UUID(), recordedOn: at(2026, 5, 1, in: cal),
                                                   opensOn: at(2026, 11, 1, 0, in: cal))
        let plan = ReminderManager.shared.plannedCapsuleNotifications([later, missed, soon, today], now: now, calendar: cal)
        XCTAssertEqual(plan.map(\.identifier), [today, soon, later].map { ReminderManager.capsulePrefix + $0.id.uuidString })
        XCTAssertEqual(parts(plan[0].fireDate, cal), [2026, 11, 30, 9, 0])
        for p in plan {
            XCTAssertFalse(p.title.isEmpty)
            XCTAssertFalse(p.body.isEmpty)
        }
        // Never more than the slots it is given.
        let many = (0..<60).map { i in
            ReminderManager.SealedCapsule(id: UUID(), recordedOn: now,
                                          opensOn: cal.date(byAdding: .day, value: i + 1, to: cal.startOfDay(for: now))!)
        }
        XCTAssertEqual(ReminderManager.shared.plannedCapsuleNotifications(many, now: now, calendar: cal).count,
                       ReminderManager.capsuleSlots)
    }

    // MARK: - Back on Today

    private func past(_ text: String, recorded: Date, opens: Date?) -> PastEntry {
        PastEntry(id: UUID(), date: recorded, text: text, opensOn: opens)
    }

    func testOpenedCapsuleComesBackOnTodayForTwoWeeksUntilRead() {
        let cal = calendar("Asia/Kolkata")
        let opens = at(2026, 11, 28, 0, in: cal)
        let capsule = past("Hello from six months ago, you made it through.", recorded: at(2026, 5, 28, in: cal), opens: opens)
        let ordinary = past("Just a normal day at the office with the team.", recorded: at(2026, 11, 23, in: cal), opens: nil)

        let shown = Resurfacing.openedCapsules(in: [capsule, ordinary], now: at(2026, 11, 30, in: cal), calendar: cal)
        XCTAssertEqual(shown.map(\.entryID), [capsule.id])
        XCTAssertEqual(shown.first?.kind, .capsule)
        XCTAssertEqual(shown.first?.date, capsule.date, "dated when it was recorded")

        XCTAssertTrue(Resurfacing.openedCapsules(in: [capsule], now: at(2026, 11, 27, 23, in: cal), calendar: cal).isEmpty,
                      "not before it opens")
        XCTAssertTrue(Resurfacing.openedCapsules(in: [capsule], now: at(2026, 12, 12, 1, in: cal), calendar: cal).isEmpty,
                      "an ordinary entry after two weeks")
        XCTAssertTrue(Resurfacing.openedCapsules(in: [capsule], now: at(2026, 11, 30, in: cal), read: [capsule.id],
                                                 calendar: cal).isEmpty, "gone once read")
    }

    func testAShortCapsuleStillComesBack() {
        let cal = calendar("Asia/Kolkata")
        let capsule = past("Be kind.", recorded: at(2026, 5, 1, in: cal), opens: at(2026, 11, 29, 0, in: cal))
        let shown = Resurfacing.openedCapsules(in: [capsule], now: at(2026, 11, 30, in: cal), calendar: cal)
        XCTAssertEqual(shown.first?.excerpt, "Be kind.")
    }

    func testTodayShowsTheCapsuleOnceNotAlsoAsAWeekAgo() {
        let cal = calendar("Asia/Kolkata")
        let now = at(2026, 11, 30, 19, in: cal)
        // Recorded exactly a week ago and opened yesterday (sealed early on).
        let capsule = past("A week ago I wrote this down for later, and here it is.",
                           recorded: at(2026, 11, 23, in: cal), opens: at(2026, 11, 29, 0, in: cal))
        let snap = ResurfaceSnapshot.make(from: [capsule], now: now, calendar: cal)
        XCTAssertEqual(snap.capsules.map(\.entryID), [capsule.id])
        XCTAssertNil(snap.weekAgo)
    }
}
