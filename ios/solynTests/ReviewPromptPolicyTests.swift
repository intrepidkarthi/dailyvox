//
//  ReviewPromptPolicyTests.swift
//  solynTests
//
//  The App Store rating ask: the 3rd entry, the 15th, the first sealed
//  capsule. Never in the first session, never twice in one version, never
//  while recording, never just after something failed.
//

import XCTest
@testable import solyn

final class ReviewPromptPolicyTests: XCTestCase {

    private let now = Date()

    private func state(entries: Int = 3, sealed: Int = 0, asked: Set<String> = [],
                       firstSession: Bool = false, lastVersion: String? = nil,
                       version: String = "1.16.0", lastFailure: Date? = nil,
                       recording: Bool = false, optedOut: Bool = false) -> ReviewPromptPolicy.State {
        ReviewPromptPolicy.State(entryCount: entries, sealedCount: sealed, asked: asked,
                                 isFirstSession: firstSession, lastPromptVersion: lastVersion,
                                 currentVersion: version, lastFailure: lastFailure,
                                 isRecording: recording, optedOut: optedOut)
    }

    func testThirdEntryAsks() {
        XCTAssertFalse(ReviewPromptPolicy.shouldAsk(state(entries: 2), now: now))
        XCTAssertTrue(ReviewPromptPolicy.shouldAsk(state(entries: 3), now: now))
    }

    func testFifteenthEntryAsksAfterThirdWasAsked() {
        let asked: Set = [ReviewPromptPolicy.Moment.thirdEntry.rawValue]
        XCTAssertFalse(ReviewPromptPolicy.shouldAsk(state(entries: 14, asked: asked, lastVersion: "1.15.0"), now: now))
        XCTAssertTrue(ReviewPromptPolicy.shouldAsk(state(entries: 15, asked: asked, lastVersion: "1.15.0"), now: now))
    }

    func testFirstSealAsks() {
        let asked: Set = [ReviewPromptPolicy.Moment.thirdEntry.rawValue]
        XCTAssertFalse(ReviewPromptPolicy.shouldAsk(state(entries: 5, sealed: 0, asked: asked), now: now))
        XCTAssertTrue(ReviewPromptPolicy.shouldAsk(state(entries: 5, sealed: 1, asked: asked), now: now))
        XCTAssertEqual(ReviewPromptPolicy.dueMoments(state(entries: 5, sealed: 1, asked: asked)), [.firstSeal])
    }

    func testEveryMomentAskedMeansNoMoreAsks() {
        let all = Set(ReviewPromptPolicy.Moment.allCases.map(\.rawValue))
        XCTAssertFalse(ReviewPromptPolicy.shouldAsk(state(entries: 200, sealed: 4, asked: all), now: now))
    }

    func testNeverInFirstSession() {
        XCTAssertFalse(ReviewPromptPolicy.shouldAsk(state(firstSession: true), now: now))
    }

    func testAtMostOncePerVersion() {
        let asked: Set = [ReviewPromptPolicy.Moment.thirdEntry.rawValue]
        XCTAssertFalse(ReviewPromptPolicy.shouldAsk(state(entries: 15, asked: asked, lastVersion: "1.16.0"), now: now))
        XCTAssertTrue(ReviewPromptPolicy.shouldAsk(state(entries: 15, asked: asked, lastVersion: "1.15.0", version: "1.16.0"), now: now))
    }

    func testNeverWhileRecording() {
        XCTAssertFalse(ReviewPromptPolicy.shouldAsk(state(recording: true), now: now))
    }

    func testNeverRightAfterFailure() {
        XCTAssertFalse(ReviewPromptPolicy.shouldAsk(state(lastFailure: now.addingTimeInterval(-30)), now: now))
        let longAgo = now.addingTimeInterval(-ReviewPromptPolicy.failureCooldown - 1)
        XCTAssertTrue(ReviewPromptPolicy.shouldAsk(state(lastFailure: longAgo), now: now))
    }

    func testOptedOutNeverAsks() {
        XCTAssertFalse(ReviewPromptPolicy.shouldAsk(state(optedOut: true), now: now))
    }

    /// A 3rd entry made in the first session is not lost: it is still due at
    /// the next save in a later session.
    func testMissedMomentStaysDue() {
        XCTAssertEqual(ReviewPromptPolicy.dueMoments(state(entries: 4)), [.thirdEntry])
        XCTAssertEqual(ReviewPromptPolicy.dueMoments(state(entries: 20)), [.thirdEntry, .fifteenthEntry])
    }
}
