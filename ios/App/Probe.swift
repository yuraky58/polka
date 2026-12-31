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
    private static func post(_ u: String, _ o: Obj) async throws -> Data { var r = URLRequest(url: URL(string: u)!); r.httpMethod = "POST"; r.httpBody = Data(Json.text(o).utf8); r.timeoutInterval = 40; return try await URLSession.shared.data(for: r).0 }
    private static func step(_ u: String) async throws {
        guard let q = Json.parse(try await post(u + "next", [:])) as? Obj, let n = q["n"] as? Int else { return }
        var a: Obj = ["n": n]
        do {
            if let js = q.text("js") {
                a["v"] = try await MainActor.run { page!.web! }.evaluateJavaScript(js) ?? NSNull()
            } else if let w = q.text("do") { a["v"] = try await act(w, q.str("arg")) }
        } catch { a["e"] = (error as NSError).userInfo["WKJavaScriptExceptionMessage"] as? String ?? "\(error)" }
        _ = try await post(u + "said", a)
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
        default: return NSNull()
        }
    }
}
#endif
