// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import UIKit

/// The fold of a phone that opens like a book, in the points of the page: which way it runs, where it is, and whether the phone is half open now.
struct Fold: Equatable {
    var across: Bool, from: Int, to: Int, bent: Bool

    /// iOS tells about the fold since 27.1. Older systems and phones without one have nothing to tell.
    @MainActor static func of(_ v: UIView) -> Fold? {
        #if POLKA_TEST
        if let f = pretend { return f }
        #endif
        #if canImport(UIKit, _version: 9127.0.85) // Xcode 27.1
        if #available(iOS 27.1, *), let r = v.reservedRegions(kind: .division, options: .includeInactive).first {
            let f = r.frame, across = f.width > f.height
            return Fold(across: across, from: Int((across ? f.minY : f.minX).rounded()), to: Int((across ? f.maxY : f.maxX).rounded()), bent: r.isActive)
        }
        #endif
        return nil
    }
    #if POLKA_TEST
    static var pretend: Fold?
    #endif

    /// What the page needs to know. The panes meet at the fold itself, also when iOS has taken a strip at the side for the clock and the camera; while the phone is half open nothing to press lies on the fold.
    var css: String {
        let mid = (from + to) / 2, gap = bent ? (to - from + 1) / 2 : 0
        if across { return bent ? ":root .shade{padding-top:\(to)px}:root.wide .shade{justify-content:flex-start}:root .sh{max-height:calc(100% - 14px)}" : "" }
        var s = ":root.fold{--split:\(mid)px!important}.fold .shade{padding-left:\(mid)px}.fold .sh{width:calc(100vw - \(mid + 28)px)}"
        if gap > 0 {
            s += ".fold .page.left{padding-right:\(gap)px}.fold .side,.fold .spage:not(.master,.finder),.fold .tpage:not(.scan){padding-left:\(gap)px}.fold .spage.master>.top,.fold .spage.master>.scroll{width:calc(var(--split) - var(--rail) - \(gap)px)}.fold .shade{padding-left:\(mid + gap)px}.fold .sh{width:calc(100vw - \(mid + gap + 28)px)}.fold .dash2{grid-template-columns:calc(var(--split) - var(--rail) - \(gap)px) minmax(0,1fr);column-gap:\(gap * 2)px}"
        }
        return s
    }
    /// Stands in the page before anything else; the rules of the page (CSP) stay as they are.
    static let script = "{ const c = window.CSSStyleSheet && document.adoptedStyleSheets ? new CSSStyleSheet() : null; if (c) document.adoptedStyleSheets = [c]; Object.defineProperty(window, 'polkaFold', { value: t => { if (c) c.replaceSync(t); } }); }"
}
