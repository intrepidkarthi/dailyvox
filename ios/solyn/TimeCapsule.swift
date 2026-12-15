//
//  TimeCapsule.swift
//  solyn
//
//  1.16: "Seal it". An entry can be saved sealed until a date — 1 month,
//  6 months, 1 year, or a day you pick — and until then it is a locked card
//  in the Journal and nothing in the app reads it (`SealedFilter`).
//
//  On the day it opens it comes back on Today through the resurfacing path,
//  with a local notification if notifications are allowed. If the
//  notification is lost (a reboot, permission turned off) nothing is lost:
//  the entry is readable in the app on or after the date either way, because
//  "sealed" is only ever a comparison of `opensOn` with now.
//
//  Hidden, not time-locked: the words sit in the store like any other entry
//  and "Open early" is one confirmation away.
//

import CoreData
import Foundation
import UserNotifications
import DailyVoxTwinEngine
import os.log

private let logger = Logger(subsystem: "com.dailyvox.app", category: "TimeCapsule")

extension DiaryEntry {
    /// Still sealed at this moment.
    var isSealed: Bool { SealedFilter.isSealed(opensOn: opensOn) }

    /// Readable at `now`: the one test every in-memory consumer applies.
    func isReadable(at now: Date = Date()) -> Bool {
        !SealedFilter.isSealed(opensOn: opensOn, now: now)
    }
}

extension Sequence where Element == DiaryEntry {
    /// Only the entries that may be read at `now`.
    func readable(at now: Date = Date()) -> [DiaryEntry] {
        filter { $0.isReadable(at: now) }
    }
}

enum TimeCapsule {

    /// What the Seal sheet offers.
    enum Choice: Hashable {
        case oneMonth
        case sixMonths
        case oneYear
        /// A day the user picked. Only its calendar day matters.
        case on(Date)
    }

    // MARK: - Date math

    /// The instant a capsule sealed at `now` with `choice` opens: the START
    /// of the opening day in `calendar`'s time zone.
    ///
    /// Months are calendar months, so 31 January + 1 month is the last day
    /// of February (Foundation clamps), and a year from 29 February is 28
    /// February. Start of day, not "the same time of day", so it opens with
    /// the morning rather than at whatever minute you happened to seal it —
    /// and `startOfDay` is right on days whose midnight does not exist (a
    /// daylight-saving change at 00:00 starts the day at 01:00).
    ///
    /// It is stored as an absolute instant. Someone who flies east opens it a
    /// few hours early by their new clock, west a few hours late; it is never
    /// a day out unless they cross most of the globe, and never "sealed
    /// forever".
    static func opensOn(_ choice: Choice, sealedAt now: Date, calendar: Calendar = .current) -> Date {
        let target: Date
        switch choice {
        case .oneMonth:  target = calendar.date(byAdding: .month, value: 1, to: now) ?? now
        case .sixMonths: target = calendar.date(byAdding: .month, value: 6, to: now) ?? now
        case .oneYear:   target = calendar.date(byAdding: .year, value: 1, to: now) ?? now
        case .on(let day): target = day
        }
        let start = calendar.startOfDay(for: target)
        // Never in the past or today: a capsule that opens the moment it is
        // sealed is not one. The picker already starts tomorrow.
        let tomorrow = earliestPickableDay(from: now, calendar: calendar)
        return max(start, tomorrow)
    }

    /// The first day the date picker offers: tomorrow.
    static func earliestPickableDay(from now: Date, calendar: Calendar = .current) -> Date {
        let today = calendar.startOfDay(for: now)
        return calendar.date(byAdding: .day, value: 1, to: today) ?? today
    }

    /// When the "it has opened" notification fires: 09:00 on the opening day.
    static func notificationDate(opensOn: Date, calendar: Calendar = .current) -> Date? {
        var comps = calendar.dateComponents([.year, .month, .day], from: opensOn)
        comps.hour = 9
        comps.minute = 0
        return calendar.date(from: comps)
    }

    // MARK: - Seal and open

    /// Seals `entry` until `opensOn`. The caller saves.
    static func seal(_ entry: DiaryEntry, until opensOn: Date) {
        entry.opensOn = opensOn
        entry.updatedAt = Date()
    }

    /// Open early, from the confirmation on the locked card. Clears the date
    /// rather than setting it to now, so the entry is an ordinary entry from
    /// here on, on every device it syncs to.
    @MainActor
    static func openEarly(_ entry: DiaryEntry, in context: NSManagedObjectContext) {
        entry.opensOn = nil
        entry.updatedAt = Date()
        do {
            try context.save()
        } catch {
            logger.error("Open early failed: \(error.localizedDescription)")
            return
        }
        release(entry)
        ReminderManager.shared.rearmCapsules(in: context)
    }

    // MARK: - Letting the rest of the app see it

    private static let releasedKey = "timeCapsule.releasedToTwin.v1"

    private static var released: Set<String> {
        get { Set(UserDefaults.standard.stringArray(forKey: releasedKey) ?? []) }
        set { UserDefaults.standard.set(Array(newValue), forKey: releasedKey) }
    }

    /// Ids of entries sealed on THIS device and not yet handed to the Twin.
    /// Only those are released when they open: an entry that synced in sealed
    /// from another device is handed to the Twin by the device that sealed it
    /// (the Twin's state syncs), so releasing it here too would count it twice.
    private static let pendingKey = "timeCapsule.pendingRelease.v1"

    private static var pending: Set<String> {
        get { Set(UserDefaults.standard.stringArray(forKey: pendingKey) ?? []) }
        set { UserDefaults.standard.set(Array(newValue), forKey: pendingKey) }
    }

    /// A capsule sealed on this device, held back from the Twin until it opens.
    static func markPendingRelease(_ id: UUID) {
        pending.insert(id.uuidString)
    }

    /// Hands an opened capsule to what it was hidden from: the Twin learns
    /// it, and search indexes it. Once per entry.
    @MainActor
    static func release(_ entry: DiaryEntry) {
        guard let id = entry.id, entry.isReadable() else { return }
        let key = id.uuidString
        guard !released.contains(key) else { return }
        released.insert(key)
        pending.remove(key)
        let text = entry.text ?? ""
        guard !text.isEmpty else { return }
        DigitalTwinEngine.shared.processEntry(
            text: text,
            mood: entry.userMood,
            date: entry.date ?? Date(),
            duration: entry.duration,
            entryId: key,
            language: entry.transcriptLocale
        )
        SemanticSearchManager.shared.indexEntry(id: id, text: text, date: entry.date ?? Date(),
                                                language: entry.transcriptLocale)
    }

    /// Every capsule sealed here that has opened since the app last looked.
    /// Run when the app comes forward. Search picks up opened capsules on
    /// its own (`indexAll` skips only sealed rows), so this is the Twin's
    /// half of the job.
    @MainActor
    static func releaseOpened(in context: NSManagedObjectContext, now: Date = Date()) {
        let waiting = pending
        guard !waiting.isEmpty else { return }
        let request = NSFetchRequest<DiaryEntry>(entityName: "DiaryEntry")
        request.predicate = SealedFilter.readablePredicate(now: now)
        guard let entries = try? context.fetch(request) else { return }
        for entry in entries where entry.id.map({ waiting.contains($0.uuidString) }) == true {
            release(entry)
        }
    }

    // MARK: - Today

    /// Opened capsules stay on Today for this long after they open, unless
    /// you have already read them.
    static let todayDays = 14

    private static let readKey = "timeCapsule.readOnToday.v1"

    static var readOnToday: Set<UUID> {
        get { Set((UserDefaults.standard.stringArray(forKey: readKey) ?? []).compactMap(UUID.init)) }
        set { UserDefaults.standard.set(newValue.map(\.uuidString), forKey: readKey) }
    }

    static func markRead(_ id: UUID) {
        readOnToday.insert(id)
    }

    private static let letterOpenedKey = "timeCapsule.letterOpened.v1"

    /// Capsules whose letter has already opened on Today. The seal melts and
    /// the note rises once per capsule; after that the card shows it open.
    static var letterOpened: Set<UUID> {
        get { Set((UserDefaults.standard.stringArray(forKey: letterOpenedKey) ?? []).compactMap(UUID.init)) }
        set { UserDefaults.standard.set(newValue.map(\.uuidString), forKey: letterOpenedKey) }
    }

    static func markLetterOpened(_ id: UUID) {
        letterOpened.insert(id)
    }
}

// MARK: - Notifications

extension ReminderManager {

    /// The notification slot for one capsule.
    static let capsulePrefix = "solyn_capsule."

    /// A capsule that has not opened yet, reduced to what its notification
    /// needs. Its words are not here: the notification never quotes them.
    struct SealedCapsule: Equatable {
        let id: UUID
        let recordedOn: Date
        let opensOn: Date
    }

    /// iOS holds 64 pending notifications; the reminders use eight. The
    /// nearest capsules get the rest of a comfortable margin, and re-arming
    /// on every launch moves later ones up as earlier ones fire.
    static let capsuleSlots = 40

    /// Which capsule notifications to arm — no side effects, so tests can
    /// check the plan without notification permission.
    func plannedCapsuleNotifications(_ capsules: [SealedCapsule], now: Date = Date(),
                                     calendar: Calendar = .current) -> [PlannedReminder] {
        capsules
            .compactMap { capsule -> (SealedCapsule, Date)? in
                guard let fire = TimeCapsule.notificationDate(opensOn: capsule.opensOn, calendar: calendar),
                      fire > now else { return nil }
                return (capsule, fire)
            }
            .sorted { $0.1 != $1.1 ? $0.1 < $1.1 : $0.0.id.uuidString < $1.0.id.uuidString }
            .prefix(Self.capsuleSlots)
            .map { capsule, fire in
                let recorded = LocaleFormat.date(capsule.recordedOn, template: LocaleFormat.monthDayYear)
                return PlannedReminder(
                    identifier: Self.capsulePrefix + capsule.id.uuidString,
                    fireDate: fire,
                    title: String(localized: "A message from you, recorded \(recorded)",
                                  comment: "Time capsule: notification title on the day a sealed entry opens. The placeholder is the date it was recorded, already written out for the locale. About 45 characters."),
                    body: String(localized: "It opens today. Tap to read it.",
                                 comment: "Time capsule: notification body under 'A message from you, recorded <date>'. Never quotes the entry. About 35 characters."))
            }
    }

    /// Re-arms every capsule notification from the store: on launch, when
    /// the app comes forward, and after a seal or an early open. Only when
    /// notifications are already allowed — sealing never asks for permission.
    func rearmCapsules(in context: NSManagedObjectContext) {
        let now = Date()
        let request = NSFetchRequest<DiaryEntry>(entityName: "DiaryEntry")
        request.predicate = NSPredicate(format: "%K > %@", SealedFilter.attribute, now as NSDate)
        let capsules: [SealedCapsule] = ((try? context.fetch(request)) ?? []).compactMap { entry in
            guard let id = entry.id, let opens = entry.opensOn else { return nil }
            return SealedCapsule(id: id, recordedOn: entry.date ?? opens, opensOn: opens)
        }
        let planned = plannedCapsuleNotifications(capsules, now: now)
        let center = UNUserNotificationCenter.current()
        center.getPendingNotificationRequests { pendingRequests in
            let stale = pendingRequests.map(\.identifier).filter { $0.hasPrefix(Self.capsulePrefix) }
            center.removePendingNotificationRequests(withIdentifiers: stale)
            center.getNotificationSettings { settings in
                let allowed: Set<UNAuthorizationStatus> = [.authorized, .provisional, .ephemeral]
                guard allowed.contains(settings.authorizationStatus) else { return }
                let cal = Calendar.current
                for plan in planned {
                    let content = UNMutableNotificationContent()
                    content.title = plan.title
                    content.body = plan.body
                    content.sound = .default
                    let trigger = UNCalendarNotificationTrigger(
                        dateMatching: cal.dateComponents([.year, .month, .day, .hour, .minute], from: plan.fireDate),
                        repeats: false)
                    center.add(UNNotificationRequest(identifier: plan.identifier, content: content, trigger: trigger)) { error in
                        if let error { logger.error("Capsule notification failed: \(error.localizedDescription)") }
                    }
                }
            }
        }
    }
}
