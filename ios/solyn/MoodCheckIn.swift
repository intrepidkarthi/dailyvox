//
//  MoodCheckIn.swift
//  solyn
//
//  1.16: a one-tap mood for the day, without recording or typing, and the
//  rule the Your year calendar colours a day by.
//
//  A check-in is its own record (`MoodCheckIn`), never a text-less entry, so
//  older builds, search and the Twin never meet an empty entry. One per local
//  day: a second tap replaces the first. It does NOT count toward the streak,
//  which means you spoke or wrote — nothing here touches `Streak`.
//
//  It is the person's own label, so it reads the same in every language. It
//  is not mood analysis, and nothing that shows it may say so.
//

import CoreData
import Foundation

// MARK: - The day's mood (pure)

/// What a day's entries say about its mood, reduced to what the rule reads.
struct EntryMoodInput: Equatable {
    let date: Date
    /// The mood the user chose (`DiaryEntry.userMood`), never a suggestion.
    let userMood: String?
    /// The research pilot's self-label, if any.
    let selfLabel: String?
    /// Time-capsule date; a sealed entry tells the calendar nothing.
    var opensOn: Date? = nil
}

extension EntryMoodInput {
    init(_ entry: DiaryEntry) {
        self.init(date: entry.date ?? .distantPast,
                  userMood: entry.userMood,
                  selfLabel: entry.value(forKey: "selfLabelEmotion") as? String,
                  opensOn: entry.opensOn)
    }
}

enum DayMood {

    /// A self-label as one of the shared mood keys, where the two sets say
    /// the same thing. Surprise, disgust and neutral have no mood key, so
    /// they colour nothing rather than being bent into one.
    static func mood(fromSelfLabel raw: String?) -> Mood? {
        switch raw {
        case "joy": return .happy
        case "sadness": return .sad
        case "anger": return .angry
        case "fear": return .anxious
        default: return nil
        }
    }

    /// One entry's mood, as the person gave it: the mood they chose, else
    /// their self-label. Never a suggested mood.
    static func mood(of entry: EntryMoodInput) -> Mood? {
        if let raw = entry.userMood, let m = Mood(rawValue: raw), m != .none { return m }
        return mood(fromSelfLabel: entry.selfLabel)
    }

    /// The mood a day shows, in order:
    ///   1. the day's check-in;
    ///   2. otherwise the mood chosen on that day's entries, latest entry first;
    ///   3. never a suggestion, never a sealed entry.
    static func resolve(checkIn: Mood?, entries: [EntryMoodInput], now: Date = Date()) -> Mood? {
        if let checkIn, checkIn != .none { return checkIn }
        let ordered = entries
            .filter { !SealedFilter.isSealed(opensOn: $0.opensOn, now: now) }
            .sorted { $0.date > $1.date }
        for entry in ordered {
            if let m = mood(of: entry) { return m }
        }
        return nil
    }

    /// Every day with a mood, keyed by local start of day.
    static func byDay(checkIns: [(day: Date, mood: String)], entries: [EntryMoodInput],
                      calendar: Calendar = .current, now: Date = Date()) -> [Date: Mood] {
        var checked: [Date: Mood] = [:]
        for c in checkIns {
            guard let m = Mood(rawValue: c.mood), m != .none else { continue }
            checked[calendar.startOfDay(for: c.day)] = m
        }
        let grouped = Dictionary(grouping: entries) { calendar.startOfDay(for: $0.date) }
        var out: [Date: Mood] = [:]
        for day in Set(checked.keys).union(grouped.keys) {
            if let m = resolve(checkIn: checked[day], entries: grouped[day] ?? [], now: now) {
                out[day] = m
            }
        }
        return out
    }
}

// MARK: - Store

/// Reading and writing check-ins. All on the context the caller passes.
enum MoodCheckIns {

    static func dayRange(for date: Date, calendar: Calendar = .current) -> (Date, Date) {
        let start = calendar.startOfDay(for: date)
        let end = calendar.date(byAdding: .day, value: 1, to: start) ?? start.addingTimeInterval(86_400)
        return (start, end)
    }

    /// Every check-in stored for the local day of `date`, newest edit first.
    /// More than one only after two devices checked in the same day before
    /// syncing; the newest wins and `set` folds the rest away.
    static func all(on date: Date, in context: NSManagedObjectContext,
                    calendar: Calendar = .current) -> [MoodCheckIn] {
        let (start, end) = dayRange(for: date, calendar: calendar)
        let request = NSFetchRequest<MoodCheckIn>(entityName: "MoodCheckIn")
        request.predicate = NSPredicate(format: "day >= %@ AND day < %@", start as NSDate, end as NSDate)
        request.sortDescriptors = [NSSortDescriptor(key: "updatedAt", ascending: false)]
        return (try? context.fetch(request)) ?? []
    }

    /// The day's check-in, if any.
    static func current(on date: Date = Date(), in context: NSManagedObjectContext,
                        calendar: Calendar = .current) -> MoodCheckIn? {
        all(on: date, in: context, calendar: calendar).first
    }

    /// Checks in `mood` for the local day of `date`, replacing any check-in
    /// already there. Saves.
    @discardableResult
    static func set(_ mood: Mood, on date: Date = Date(), in context: NSManagedObjectContext,
                    calendar: Calendar = .current, now: Date = Date()) throws -> MoodCheckIn {
        assert(mood != .none, "a check-in is a mood; clearing is `clear`")
        let existing = all(on: date, in: context, calendar: calendar)
        let checkIn: MoodCheckIn
        if let keep = existing.first {
            checkIn = keep
            for extra in existing.dropFirst() { context.delete(extra) }
        } else {
            checkIn = MoodCheckIn(context: context)
            checkIn.id = UUID()
            checkIn.day = calendar.startOfDay(for: date)
            checkIn.createdAt = now
        }
        checkIn.mood = mood.rawValue
        checkIn.updatedAt = now
        try context.save()
        return checkIn
    }

    /// Takes the day's check-in back. Saves.
    static func clear(on date: Date = Date(), in context: NSManagedObjectContext,
                      calendar: Calendar = .current) throws {
        let existing = all(on: date, in: context, calendar: calendar)
        guard !existing.isEmpty else { return }
        for c in existing { context.delete(c) }
        try context.save()
    }

    /// Every check-in, oldest first.
    static func everything(in context: NSManagedObjectContext) -> [MoodCheckIn] {
        let request = NSFetchRequest<MoodCheckIn>(entityName: "MoodCheckIn")
        request.sortDescriptors = [NSSortDescriptor(key: "day", ascending: true)]
        return (try? context.fetch(request)) ?? []
    }
}
