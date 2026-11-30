//
//  SealedFilter.swift
//  solyn
//
//  The one rule for time capsules (1.16): an entry whose `opensOn` is still
//  in the future is SEALED, and nothing reads it — not search, not Ask, not
//  the Twin, not mood trends, the recap, "A week ago", "On this day", share
//  cards, the Your year calendar or the widgets.
//
//  Foundation only, because the widget extension compiles this file too
//  (project membership exception), so the Home Screen and the app can never
//  disagree about what is sealed.
//
//  Sealed means HIDDEN, not encrypted: the words are in the store like any
//  other entry, and "Open early" is one confirmation away. Copy must never
//  claim otherwise.
//

import Foundation

enum SealedFilter {

    /// The Core Data attribute (and the backup key).
    static let attribute = "opensOn"

    /// Sealed while `now` is before the opening instant. An entry with no
    /// date was never sealed; one whose date has passed has opened.
    static func isSealed(opensOn: Date?, now: Date = Date()) -> Bool {
        guard let opensOn else { return false }
        return now < opensOn
    }

    /// Entries that may be read at `now`: never sealed, or already open.
    static func readablePredicate(now: Date = Date()) -> NSPredicate {
        NSPredicate(format: "%K == nil OR %K <= %@", attribute, attribute, now as NSDate)
    }

    /// `base` narrowed to readable entries; just the readable rule when there
    /// is no base.
    static func readable(_ base: NSPredicate?, now: Date = Date()) -> NSPredicate {
        guard let base else { return readablePredicate(now: now) }
        return NSCompoundPredicate(andPredicateWithSubpredicates: [base, readablePredicate(now: now)])
    }
}
