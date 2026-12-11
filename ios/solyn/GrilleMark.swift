//
//  GrilleMark.swift
//  solyn
//
//  The Grille brand's one mark (1.16, brand spec GRILLE.md): the app icon's
//  microphone grille, four slots on the left and two on the right — the
//  hidden 42. A full grille is 7 rows of 4+2 = 42 slots, one per second of a
//  42-second entry. One row is a divider or an active marker. Sealing slides
//  one gold bolt down the gap between the four and the two, and the slots
//  behind it dim to the line colour.
//
//  Flat SwiftUI shapes only: no gradients, no blur, no glow.
//

import SwiftUI

/// Geometry in the comp's units: a slot is 10x4 with fully rounded ends, the
/// columns sit 14 apart with a wider gap between the fourth and fifth (the
/// 4+2 split), rows are 8 apart. One row is 86 wide.
enum GrilleGeometry {
    static let slotWidth: CGFloat = 10
    static let slotHeight: CGFloat = 4
    static let columnX: [CGFloat] = [0, 14, 28, 42, 62, 76]
    static let rowPitch: CGFloat = 8
    static let width: CGFloat = 86
    /// The bolt runs down the gap between the four and the two.
    static let boltX: CGFloat = 54.5
    static let boltWidth: CGFloat = 5
    static let boltOverhang: CGFloat = 3

    static func height(rows: Int) -> CGFloat { CGFloat(rows - 1) * rowPitch + slotHeight }
}

/// A grille of `rows` rows of 4+2 slots, scaled to the width it is given.
///
/// - `lit`: how many slots, in reading order, are drawn in gold (recording:
///   one per second). The rest are `slot`, or `slotOff` when `dimmed`.
/// - `bolt`: the gold seal bar between the four and the two.
struct GrilleMark: View {
    var rows: Int = 7
    var lit: Int = 0
    var dimmed: Bool = false
    var bolt: Bool = false
    /// Colours. Nil reads the theme in force: ink for a slot, the palette's
    /// dimmed slot, and gold.
    var slot: Color? = nil
    var slotOff: Color? = nil
    var gold: Color? = nil

    var body: some View {
        let slotColour = slot ?? DS.Palette.ink
        let offColour = slotOff ?? DS.Palette.slotOff
        let goldColour = gold ?? DS.Palette.gold
        let overhang = bolt ? GrilleGeometry.boltOverhang : 0
        let unitHeight = GrilleGeometry.height(rows: rows) + overhang * 2
        Canvas { ctx, size in
            let scale = size.width / GrilleGeometry.width
            let top = overhang * scale
            var index = 0
            for row in 0..<rows {
                for x in GrilleGeometry.columnX {
                    let rect = CGRect(x: x * scale,
                                      y: top + CGFloat(row) * GrilleGeometry.rowPitch * scale,
                                      width: GrilleGeometry.slotWidth * scale,
                                      height: GrilleGeometry.slotHeight * scale)
                    let path = Path(roundedRect: rect, cornerRadius: rect.height / 2)
                    let colour: Color = index < lit ? goldColour : (dimmed ? offColour : slotColour)
                    ctx.fill(path, with: .color(colour))
                    index += 1
                }
            }
            if bolt {
                let rect = CGRect(x: GrilleGeometry.boltX * scale, y: 0,
                                  width: GrilleGeometry.boltWidth * scale,
                                  height: size.height)
                ctx.fill(Path(roundedRect: rect, cornerRadius: 1 * scale), with: .color(goldColour))
            }
        }
        .aspectRatio(GrilleGeometry.width / unitHeight, contentMode: .fit)
        .accessibilityHidden(true)
    }
}

/// One 4+2 row: the divider and the active marker.
struct GrilleRow: View {
    var width: CGFloat = 30
    var colour: Color? = nil
    var body: some View {
        GrilleMark(rows: 1, slot: colour)
            .frame(width: width)
    }
}

/// A section divider in Grille: a hairline with one 4+2 row at its start.
/// Other themes get their plain hairline.
struct GrilleDivider: View {
    @Environment(\.dvTheme) private var theme
    var body: some View {
        if ThemeRuntime.isGrille {
            HStack(spacing: 10) {
                GrilleRow(width: 26, colour: theme.isNight ? DS.Palette.navyText : DS.Palette.ink)
                Rectangle().fill(theme.lineColor).frame(height: 1)
            }
            .accessibilityHidden(true)
        } else {
            Rectangle().fill(theme.textColor.opacity(0.08)).frame(height: 1)
                .accessibilityHidden(true)
        }
    }
}

/// The choice mark: one slot, outlined, filled gold when chosen.
struct GrilleChoiceSlot: View {
    let chosen: Bool
    var outline: Color
    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 3, style: .continuous)
        ZStack {
            if chosen {
                shape.fill(DS.Palette.gold)
            } else {
                shape.stroke(outline, lineWidth: 1.4)
            }
        }
        .frame(width: 18, height: 7)
        .accessibilityHidden(true)
    }
}

/// The bolt on its own, for a Seal button.
struct GrilleBolt: View {
    var height: CGFloat = 15
    var colour: Color? = nil
    var body: some View {
        RoundedRectangle(cornerRadius: 1.2, style: .continuous)
            .fill(colour ?? DS.Palette.gold)
            .frame(width: height * 5 / 13, height: height)
            .accessibilityHidden(true)
    }
}
