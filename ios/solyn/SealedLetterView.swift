//
//  SealedLetterView.swift
//  solyn
//
//  The time capsule, drawn as a letter (1.16): a soft rounded envelope closed
//  by a gold wax seal stamped with the icon's 42 — four notches on the left,
//  two on the right, like the mic grille. One view for the three places a
//  capsule shows: open on the Seal sheet (it closes and is stamped when you
//  seal), sealed on the Journal card, and opening on Today the morning it
//  comes back (the seal melts, the flap lifts, the note rises out).
//
//  Flat SwiftUI shapes only, drawn in the comp's 150-wide units so it is crisp
//  at any size: no images, no gradients, no blur.
//

import SwiftUI

/// The comp's geometry, in a 150-wide box. The body sits at y 30...108 and
/// the flap folds on the body's top edge (y 30).
enum LetterGeometry {
    static let width: CGFloat = 150
    static let height: CGFloat = 120
    /// Extra room above the comp for the flap once it is lifted and the note
    /// once it has risen. Only a letter that can open reserves it.
    static let openHeadroom: CGFloat = 30
    static let fold: CGFloat = 30
    static let body = CGRect(x: 15, y: 30, width: 120, height: 78)
    static let corner: CGFloat = 16
    static let sealCentre = CGPoint(x: 75, y: 80)
    /// The note inside, at rest: hidden by the closed flap, its top showing
    /// in the pocket's V when the flap is open.
    static let note = CGRect(x: 40, y: 38, width: 70, height: 62)
    /// How far the note rises out when the capsule opens.
    static let noteRise: CGFloat = 44
}

/// The letter's colours, by the palette's roles, so every theme keeps it:
/// gold strokes and seals, the card colour is the paper, the night surface is
/// the paper after dark.
struct LetterColours {
    let body: Color
    let flap: Color
    let stroke: Color
    let seal: Color
    let rim: Color
    let notch: Color
    let note: Color
    let noteLine: Color

    static func current(isNight: Bool) -> LetterColours {
        let p = ThemeRuntime.palette
        let paper = isNight ? p.navySurface : p.ivory2
        // The seal's rim is the deep gold where the theme has one that reads
        // against its gold, otherwise its gold in shadow.
        let rim = ContrastMath.ratio(p.gold, p.goldDay) >= 2 ? p.goldDay : ContrastMath.mix(p.gold, 0x000000, 0.62)
        let cream = ContrastMath.mix(p.gold, 0xFFFFFF, 0.1)
        return LetterColours(
            body: Color(hex: paper),
            flap: Color(hex: isNight ? ContrastMath.mix(p.navyText, paper, 0.045) : cream),
            stroke: Color(hex: p.gold),
            seal: Color(hex: p.gold),
            rim: Color(hex: rim),
            notch: Color(hex: ContrastMath.mix(rim, 0x000000, 0.64)),
            note: Color(hex: cream),
            noteLine: Color(hex: p.gold)
        )
    }
}

struct SealedLetterView: View {
    enum LetterState: Equatable {
        /// Flap up, the note resting inside: the Seal sheet before you seal.
        case open
        /// Flap down, the wax seal on it: a capsule waiting.
        case sealed
        /// The morning it opens. Animated: sealed → seal melts, flap lifts,
        /// note rises. Not animated: the end state, the note out.
        case opening
    }

    let state: LetterState
    var width: CGFloat = 150
    /// False draws the end state with no motion: screenshots, a capsule whose
    /// opening has already played. Reduce Motion forces it false.
    var animated: Bool = true

    @Environment(\.dvTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// 0 closed, 1 lifted.
    @State private var flap: Double
    @State private var sealOpacity: Double
    @State private var sealScale: CGFloat = 1
    /// 0 whole, 1 melted away.
    @State private var melt: Double = 0
    /// 0 resting inside, 1 risen out.
    @State private var rise: Double
    @State private var played = false

    /// Fixed for the view's life, so closing the flap never resizes it.
    private let headroom: CGFloat

    static var screenshotRun: Bool { ProcessInfo.processInfo.arguments.contains("-ScreenshotMode") }

    init(state: LetterState, width: CGFloat = 150, animated: Bool = true) {
        self.state = state
        self.width = width
        let moves = animated && !UIAccessibility.isReduceMotionEnabled && !Self.screenshotRun
        self.animated = moves
        self.headroom = state == .sealed ? 0 : LetterGeometry.openHeadroom
        switch state {
        case .open:
            _flap = State(initialValue: 1); _sealOpacity = State(initialValue: 0); _rise = State(initialValue: 0)
        case .sealed:
            _flap = State(initialValue: 0); _sealOpacity = State(initialValue: 1); _rise = State(initialValue: 0)
        case .opening:
            // Starts sealed when it is going to play; otherwise already open.
            _flap = State(initialValue: moves ? 0 : 1)
            _sealOpacity = State(initialValue: moves ? 1 : 0)
            _rise = State(initialValue: moves ? 0 : 1)
        }
    }

    private var scale: CGFloat { width / LetterGeometry.width }
    private var height: CGFloat { (LetterGeometry.height + headroom) * scale }
    /// The small card's seal is a little larger than the comp scales to, so
    /// the 42 still reads at 58 points; at icon size (the Seal it buttons) it
    /// is held to the flap so it never covers the envelope.
    private var sealRadiusUnits: CGFloat { width < 100 ? min(7.5 / scale, 24) : 17 }
    private var lineWidth: CGFloat { width < 40 ? 1.2 : width < 100 ? 1.5 : min(2.6, 2 * scale + 0.2) }
    private var moves: Bool { animated && !reduceMotion }

    var body: some View {
        let c = LetterColours.current(isNight: theme.isNight)
        ZStack(alignment: .topLeading) {
            // The lifted flap is behind everything: it is the envelope's back.
            flapLayer(front: false, colours: c)
            LetterBodyShape(headroom: headroom).fill(c.body)
            LetterBodyShape(headroom: headroom).stroke(c.stroke, lineWidth: lineWidth)
            note(c)
            LetterPocketShape(headroom: headroom).fill(c.body)
            LetterBodyShape(headroom: headroom).stroke(c.stroke, lineWidth: lineWidth)
            LetterPocketVShape(headroom: headroom)
                .stroke(c.stroke, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round, lineJoin: .round))
            flapLayer(front: true, colours: c)
            seal(c)
        }
        .frame(width: width, height: height)
        .accessibilityHidden(true)
        .onAppear(perform: playOpeningIfDue)
        .onChange(of: state) { old, new in
            if old == .open && new == .sealed { playSeal() }
        }
    }

    // MARK: Layers

    private func flapLayer(front: Bool, colours c: LetterColours) -> some View {
        ZStack {
            LetterFlapShape(progress: flap, front: front, headroom: headroom).fill(c.flap)
            LetterFlapShape(progress: flap, front: front, headroom: headroom)
                .stroke(c.stroke, style: StrokeStyle(lineWidth: lineWidth, lineJoin: .round))
        }
    }

    private func note(_ c: LetterColours) -> some View {
        let r = LetterGeometry.note
        let w = r.width * scale, h = r.height * scale
        return ZStack(alignment: .topLeading) {
            RoundedRectangle(cornerRadius: 4 * scale, style: .continuous).fill(c.note)
            RoundedRectangle(cornerRadius: 4 * scale, style: .continuous)
                .stroke(c.noteLine.opacity(0.55), lineWidth: max(0.75, lineWidth * 0.5))
            VStack(alignment: .leading, spacing: 7 * scale) {
                ForEach(0..<3, id: \.self) { i in
                    Capsule().fill(c.noteLine)
                        .frame(width: (i == 2 ? 30 : 50) * scale, height: max(1, 3 * scale))
                }
            }
            .padding(.leading, 10 * scale)
            .padding(.top, 11 * scale)
        }
        .frame(width: w, height: h)
        .offset(x: r.minX * scale,
                y: (r.minY + headroom - LetterGeometry.noteRise * rise) * scale)
    }

    private func seal(_ c: LetterColours) -> some View {
        let rU = sealRadiusUnits
        let r = rU * scale
        let k = rU / 17 * scale
        let centre = CGPoint(x: LetterGeometry.sealCentre.x * scale,
                             y: (LetterGeometry.sealCentre.y + headroom) * scale)
        return ZStack {
            Circle().fill(c.seal)
            Circle()
                .inset(by: r * 0.16)
                .stroke(c.rim, style: StrokeStyle(lineWidth: max(0.6, 1.1 * k), dash: [2.2 * k, 1.8 * k]))
            SealNotches(k: k).fill(c.notch)
        }
        .frame(width: r * 2, height: r * 2)
        .scaleEffect(sealScale)
        // Melting: it sinks and slumps toward its foot as it fades.
        .scaleEffect(x: 1, y: 1 - 0.7 * melt, anchor: .bottom)
        .offset(y: 18 * melt)
        .opacity(sealOpacity * (1 - melt))
        .position(centre)
    }

    // MARK: Motion

    /// Seal sheet: the flap closes, then the seal is stamped down.
    private func playSeal() {
        guard moves else {
            flap = 0; sealScale = 1; sealOpacity = 1
            HapticManager.shared.sealStamped()
            return
        }
        withAnimation(.easeInOut(duration: 0.45)) { flap = 0 }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) {
            var t = Transaction(); t.disablesAnimations = true
            withTransaction(t) { sealScale = 2.2; sealOpacity = 0 }
            withAnimation(.easeOut(duration: 0.12)) { sealOpacity = 1 }
            // A spring from 2.2 that dips to about 0.86 and settles on 1.
            withAnimation(.spring(response: 0.42, dampingFraction: 0.58)) { sealScale = 1 }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.14) {
                HapticManager.shared.sealStamped()
            }
        }
    }

    /// Today: the seal melts, the flap lifts, the note rises out. Once.
    private func playOpeningIfDue() {
        guard state == .opening, !played else { return }
        played = true
        guard moves else {
            flap = 1; sealOpacity = 0; rise = 1
            return
        }
        let start = 0.3
        DispatchQueue.main.asyncAfter(deadline: .now() + start) {
            withAnimation(.easeIn(duration: 1.0)) { melt = 1 }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + start + 0.6) {
            withAnimation(.easeInOut(duration: 0.5)) { flap = 1 }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + start + 1.1) {
            withAnimation(.easeOut(duration: 0.9)) { rise = 1 }
        }
    }
}

// MARK: - Shapes (in the comp's units, scaled to the rect's width)

private func letterTransform(_ rect: CGRect, headroom: CGFloat) -> CGAffineTransform {
    let s = rect.width / LetterGeometry.width
    return CGAffineTransform(translationX: rect.minX, y: rect.minY)
        .scaledBy(x: s, y: s)
        .translatedBy(x: 0, y: headroom)
}

/// The envelope: a rounded rectangle, corner about a fifth of its height.
struct LetterBodyShape: Shape {
    var headroom: CGFloat
    func path(in rect: CGRect) -> Path {
        Path(roundedRect: LetterGeometry.body, cornerRadius: LetterGeometry.corner, style: .continuous)
            .applying(letterTransform(rect, headroom: headroom))
    }
}

/// The front pocket: the body with a V cut from its top corners, so the note
/// inside shows above it.
struct LetterPocketShape: Shape {
    var headroom: CGFloat
    func path(in rect: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: 15, y: 40))
        p.addLine(to: CGPoint(x: 75, y: 74))
        p.addLine(to: CGPoint(x: 135, y: 40))
        p.addLine(to: CGPoint(x: 135, y: 92))
        p.addQuadCurve(to: CGPoint(x: 119, y: 108), control: CGPoint(x: 135, y: 108))
        p.addLine(to: CGPoint(x: 31, y: 108))
        p.addQuadCurve(to: CGPoint(x: 15, y: 92), control: CGPoint(x: 15, y: 108))
        p.closeSubpath()
        return p.applying(letterTransform(rect, headroom: headroom))
    }
}

/// The pocket's V edges, stroked on their own.
struct LetterPocketVShape: Shape {
    var headroom: CGFloat
    func path(in rect: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: 15, y: 40))
        p.addLine(to: CGPoint(x: 75, y: 74))
        p.addLine(to: CGPoint(x: 135, y: 40))
        return p.applying(letterTransform(rect, headroom: headroom))
    }
}

/// The flap, folded on the body's top edge. `progress` 0 is closed (a V down
/// to y 84), 1 is lifted (the same V mirrored above the fold); in between it
/// is the flap seen turning, foreshortened by cos(progress·π). The front
/// layer draws while the flap lies over the body, the back layer once it has
/// turned past upright, so it passes behind the note.
struct LetterFlapShape: Shape {
    var progress: Double
    var front: Bool
    var headroom: CGFloat

    var animatableData: Double {
        get { progress }
        set { progress = newValue }
    }

    func path(in rect: CGRect) -> Path {
        let c = CGFloat(cos(progress * .pi))
        guard front ? c >= 0 : c < 0 else { return Path() }
        let f = LetterGeometry.fold
        func pt(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: x, y: f + (y - f) * c) }
        var p = Path()
        if c >= 0 {
            // Over the body: the comp's flap, following the rounded corners.
            p.move(to: pt(15, 46))
            p.addQuadCurve(to: pt(31, 30), control: pt(15, 30))
            p.addLine(to: pt(119, 30))
            p.addQuadCurve(to: pt(135, 46), control: pt(135, 30))
            p.addLine(to: pt(75, 84))
        } else {
            // Lifted: a plain triangle hinged just inside the body's corners,
            // so its base never hooks round them.
            p.move(to: CGPoint(x: 22, y: 33))
            p.addLine(to: CGPoint(x: 128, y: 33))
            p.addLine(to: pt(75, 84))
        }
        p.closeSubpath()
        return p.applying(letterTransform(rect, headroom: headroom))
    }
}

/// The 42 pressed into the wax: four short pills on the left, two on the
/// right (rows two and three of the four), in a 34-unit seal scaled by `k`.
struct SealNotches: Shape {
    var k: CGFloat
    func path(in rect: CGRect) -> Path {
        var p = Path()
        let cx = rect.midX, cy = rect.midY
        let w = 9 * k, h = 3 * k
        let left: [CGFloat] = [-9, -4, 1, 6]
        let right: [CGFloat] = [-4, 1]
        for y in left {
            p.addRoundedRect(in: CGRect(x: cx - 12 * k, y: cy + y * k, width: w, height: h),
                             cornerSize: CGSize(width: h / 2, height: h / 2))
        }
        for y in right {
            p.addRoundedRect(in: CGRect(x: cx + 3 * k, y: cy + y * k, width: w, height: h),
                             cornerSize: CGSize(width: h / 2, height: h / 2))
        }
        return p
    }
}

#Preview("Letter states") {
    HStack(spacing: 24) {
        SealedLetterView(state: .open, width: 150, animated: false)
        SealedLetterView(state: .sealed, width: 58)
        SealedLetterView(state: .opening, width: 110, animated: false)
    }
    .padding()
}
