//
//  DeepLinkTests.swift
//  solynTests
//
//  dailyvox://seal and dailyvox://record, for the App Store In-App Event.
//  Anything else is not a link we act on.
//

import XCTest
@testable import solyn

final class DeepLinkTests: XCTestCase {

    private func link(_ s: String) -> DeepLink? {
        URL(string: s).flatMap(DeepLink.init(url:))
    }

    func testKnownLinks() {
        XCTAssertEqual(link("dailyvox://seal"), .seal)
        XCTAssertEqual(link("dailyvox://record"), .record)
    }

    func testVariantsOfTheSameLink() {
        XCTAssertEqual(link("dailyvox://seal/"), .seal)
        XCTAssertEqual(link("DailyVox://SEAL"), .seal)
        XCTAssertEqual(link("dailyvox:///seal"), .seal)
        XCTAssertEqual(link("dailyvox://record?utm_source=appstore"), .record)
    }

    func testUnknownLinksAreIgnored() {
        XCTAssertNil(link("dailyvox://"))
        XCTAssertNil(link("dailyvox://settings"))
        XCTAssertNil(link("https://getdailyvox.com/seal"))
        XCTAssertNil(link("otherapp://seal"))
    }
}
