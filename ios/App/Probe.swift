// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
// Only for test/run on a simulator: this file is empty in every build a person gets (POLKA_FLAGS is set by the workflow alone).
#if POLKA_TEST
import AVKit
import UIKit

/// Asks the test for the next piece of JavaScript and tells what came of it.
enum Probe {
    private static weak var page: Page?; private static var on = false, covered = false
    static func start(_ p: Page) {
        page = p; guard !on, let port = ProcessInfo.processInfo.environment["POLKA_PORT"] else { return }; on = true
        NotificationCenter.default.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { _ in
            let w = page?.view.window?.windowScene?.windows.filter { !$0.isHidden }.max { $0.windowLevel < $1.windowLevel }; covered = w.map { $0.windowLevel > .alert && $0.bounds.size == page?.view.window?.bounds.size } ?? false
        }
        Task.detached { while true { do { try await step("http://127.0.0.1:\(port)/") } catch { try? await nap(300) } } }
    }
    private static let line = URLSession(configuration: .ephemeral)
    private static func post(_ u: String, _ o: Obj) async throws -> Data { var r = URLRequest(url: URL(string: u)!); r.httpMethod = "POST"; r.httpBody = Data(Json.text(o).utf8); r.timeoutInterval = 40; return try await line.data(for: r).0 }
    private static func step(_ u: String) async throws {
        guard let q = Json.parse(try await post(u + "next", [:])) as? Obj, let n = q["n"] as? Int else { return }
        var a: Obj = ["n": n]
        do {
            if let js = q.text("js") {
                a["v"] = try await MainActor.run { page!.web! }.evaluateJavaScript(js) as Any
            } else if let w = q.text("do") { a["v"] = try await act(w, q.str("arg")) }
        } catch { a["e"] = (error as NSError).userInfo["WKJavaScriptExceptionMessage"] as? String ?? "\(error)" }
        _ = try await post(u + "said", a)
    }
    /// WebKit opens the keyboard only after a real finger; a test has none, so it says that there was one.
    private static func freeKeys() -> Bool {
        typealias F = @convention(c) (Any, Selector, UnsafeRawPointer, Bool, Bool, Bool, Any?) -> Void
        let s = sel_getUid("_elementDidFocus:userIsInteracting:blurPreviousNode:activityStateChanges:userObject:")
        guard let c = NSClassFromString("WKContentView"), let m = class_getInstanceMethod(c, s) else { return false }
        let old = unsafeBitCast(method_getImplementation(m), to: F.self)
        let new: @convention(block) (Any, UnsafeRawPointer, Bool, Bool, Bool, Any?) -> Void = { me, a, _, b, c, d in old(me, s, a, true, b, c, d) }
        method_setImplementation(m, imp_implementationWithBlock(new)); return true
    }
    @MainActor private static func act(_ w: String, _ arg: String) async throws -> Any {
        guard let p = page else { return NSNull() }
        func top() -> UIViewController { var t: UIViewController = p; while let n = t.presentedViewController { t = n }; return t }
        switch w {
        case "turn": p.view.window?.windowScene?.requestGeometryUpdate(.iOS(interfaceOrientations: arg == "side" ? .landscapeRight : .portrait)); return true
        case "top": return String(describing: type(of: top()))
        case "shut": top().dismiss(animated: false); return true
        case "go": _ = p.web.load(URLRequest(url: URL(string: arg)!)); try await nap(700); return p.web.url?.absoluteString ?? ""
        case "film": return (top() as? AVPlayerViewController)?.player?.currentTime().seconds ?? -1
        case "covered": return covered
        case "keys": return freeKeys()
        case "field": // a field of iOS itself: does this simulator show a keyboard at all?
            if let f = p.view.viewWithTag(77) as? UITextField { f.resignFirstResponder(); f.removeFromSuperview(); return true }
            let f = UITextField(frame: CGRect(x: 0, y: 90, width: 200, height: 40)); f.tag = 77; p.view.addSubview(f); return f.becomeFirstResponder()
        case "told": // what iOS tells when a keyboard of this height comes
            let b = p.view.window!.bounds, h = CGFloat(Int(arg) ?? 0)
            NotificationCenter.default.post(name: UIResponder.keyboardWillChangeFrameNotification, object: nil, userInfo: [UIResponder.keyboardFrameEndUserInfoKey: CGRect(x: 0, y: b.height - h, width: b.width, height: max(h, 300))]); return true
        case "fold": // x,from,to,bent as if the phone said so; empty: what it really says
            let v = arg.split(separator: ",").compactMap { Int($0) }; Fold.pretend = v.count == 4 ? Fold(across: v[0] == 1, from: v[1], to: v[2], bent: v[3] == 1) : nil; p.tellFold(); return true
        case "size": // a window of another size, as in half of an iPad; empty: the whole screen again
            let v = arg.split(separator: ",").compactMap { Double($0) }; if let w = p.view.window { w.frame = v.count == 2 ? CGRect(x: 0, y: 0, width: v[0], height: v[1]) : w.windowScene!.screen.bounds; w.layoutIfNeeded() }; return true
        case "look": return try await p.web.takeSnapshot(configuration: nil).jpegData(compressionQuality: 0.8)?.base64EncodedString() ?? ""
        case "room":
            let i = p.view.safeAreaInsets, w = p.web.frame; var o: Obj = ["view": [Int(p.view.bounds.width), Int(p.view.bounds.height)], "web": [w.minX, w.minY, w.maxX, w.maxY].map { Int($0) }, "safe": [i.top, i.left, i.bottom, i.right].map { Int($0) }, "wide": p.traitCollection.horizontalSizeClass == .regular]
            if let f = Fold.of(p.web) { o["fold"] = [f.across ? 1 : 0, f.from, f.to, f.bent ? 1 : 0] }; return o
        default: return NSNull()
        }
    }
}
#endif
