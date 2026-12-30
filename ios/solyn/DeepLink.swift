//
//  DeepLink.swift
//  solyn
//
//  dailyvox:// links, for the App Store In-App Event and anything else that
//  wants to open a particular screen.
//
//    dailyvox://seal    the typed composer, with the Seal sheet up
//    dailyvox://record  the Speak tab. The microphone is NOT started: a link
//                       is not consent to record.
//
//  Anything else opens the app as it would have opened anyway.
//

import Foundation
import SwiftUI

enum DeepLink: Equatable {
    case seal
    case record

    static let scheme = "dailyvox"

    /// `dailyvox://seal` puts the name in the host, `dailyvox:///seal` in the
    /// path. Both are accepted.
    init?(url: URL) {
        guard url.scheme?.lowercased() == Self.scheme else { return nil }
        let name = url.host?.isEmpty == false
            ? url.host
            : url.path.split(separator: "/").first.map(String.init)
        switch name?.lowercased() {
        case "seal": self = .seal
        case "record": self = .record
        default: return nil
        }
    }
}

/// Holds a link until the screen that handles it is on screen and unlocked.
///
/// Same shape as `SettingsPresenter`: a shared object the app root writes and
/// the views read. A link that arrives on a cold launch, during onboarding or
/// behind the lock screen waits here instead of being dropped.
@MainActor
final class DeepLinkRouter: ObservableObject {
    static let shared = DeepLinkRouter()

    @Published private(set) var pending: DeepLink?

    private init() {}

    /// `onOpenURL`. Unknown links are ignored.
    func open(_ url: URL) {
        guard let link = DeepLink(url: url) else { return }
        // A sheet from the app root would sit over whatever the link opens.
        SettingsPresenter.shared.isPresented = false
        pending = link
    }

    func consume() {
        pending = nil
    }
}
