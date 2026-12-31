// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import UIKit
import WebKit

/// The page of the app, the same as on Android, and the bridge to it.
final class Page: UIViewController {
    static let scheme = "polka", host = "app"
    private(set) var web: WKWebView!; private var low: NSLayoutConstraint!, light = false, insets: [Int] = [], fold: Fold?, ready = false, dead = false, falls: [Date] = []
    /// Grows with every load, so an answer never gets to a page that has not asked.
    private var turn = 0
    fileprivate var serving: [ObjectIdentifier: Task<Void, Never>] = [:]
    let look = Look()

    // ---- the screen

    override func viewDidLoad() {
        super.viewDidLoad(); view.backgroundColor = UIColor(named: "Ground")
        let c = WKWebViewConfiguration(); c.setURLSchemeHandler(self, forURLScheme: Page.scheme); c.userContentController.add(Ear(self), name: "polka"); c.allowsInlineMediaPlayback = true
        c.dataDetectorTypes = []; c.preferences.javaScriptCanOpenWindowsAutomatically = false
        web = WKWebView(frame: view.bounds, configuration: c); web.navigationDelegate = self; web.uiDelegate = self; web.allowsLinkPreview = false; web.allowsBackForwardNavigationGestures = false
        web.isOpaque = false; web.backgroundColor = view.backgroundColor; web.scrollView.contentInsetAdjustmentBehavior = .never; web.scrollView.bounces = false; web.scrollView.delegate = self
        #if POLKA_TEST
        if #available(iOS 16.4, *) { web.isInspectable = true }
        Probe.start(self)
        #endif
        web.translatesAutoresizingMaskIntoConstraints = false; view.addSubview(web); low = web.bottomAnchor.constraint(equalTo: view.bottomAnchor)
        NSLayoutConstraint.activate([web.topAnchor.constraint(equalTo: view.topAnchor), low, web.leadingAnchor.constraint(equalTo: view.safeAreaLayoutGuide.leadingAnchor), web.trailingAnchor.constraint(equalTo: view.safeAreaLayoutGuide.trailingAnchor)])
        let g = UIScreenEdgePanGestureRecognizer(target: self, action: #selector(back)); g.edges = .left; view.addGestureRecognizer(g) // not of the web view: beside a camera it does not begin at the edge
        NotificationCenter.default.addObserver(self, selector: #selector(keys), name: UIResponder.keyboardWillChangeFrameNotification, object: nil)
        Home.it.page = self; load()
    }
    /// The keyboard takes its height away from the page, as it does on Android.
    @objc private func keys(_ n: Notification) {
        guard let f = n.userInfo?[UIResponder.keyboardFrameEndUserInfoKey] as? CGRect else { return }
        let k = view.convert(f, from: nil), up = k.maxY >= view.bounds.maxY - 1 ? max(0, view.bounds.maxY - k.minY) : 0 // a floating one takes nothing
        low.constant = -up; view.layoutIfNeeded(); tellInsets()
    }
    /// The way back of the phone: a swipe from the left edge.
    @objc private func back(_ g: UIScreenEdgePanGestureRecognizer) { if g.state == .ended, g.translation(in: view).x > 60 || g.velocity(in: view).x > 500, ready { web.evaluateJavaScript("__polka.back();1") } }
    override func viewSafeAreaInsetsDidChange() { super.viewSafeAreaInsetsDidChange(); tellInsets() }
    override func viewDidLayoutSubviews() { super.viewDidLayoutSubviews(); tellInsets(); tellFold() }
    /// iOS repeats this when what was read here changes: the phone is being folded, the camera has moved to another side.
    override func viewWillLayoutSubviews() { super.viewWillLayoutSubviews(); _ = Fold.of(view); _ = nowInsets() }
    func tellFold(again: Bool = false) { let f = Fold.of(web); if again || f != fold { fold = f; if ready { web.evaluateJavaScript("polkaFold(\(Json.quote(f?.css ?? "")));1") } } }
    private func tellInsets() { let v = nowInsets(); if v != insets { insets = v; emit("insets", v) } }
    private func nowInsets() -> [Int] { [Int(roof.rounded()), low == nil || low.constant < 0 ? 0 : Int(view.safeAreaInsets.bottom.rounded())] }
    /// The height taken at the top. In a window on an iPad the buttons of the window lie over its corner.
    private var roof: CGFloat {
        #if compiler(>=6.2)
        if #available(iOS 26, *), traitCollection.userInterfaceIdiom == .pad { return max(view.safeAreaInsets.top, view.edgeInsets(for: .safeArea(cornerAdaptation: .vertical)).top) }
        #endif
        return view.safeAreaInsets.top
    }
    override var preferredStatusBarStyle: UIStatusBarStyle { light ? .darkContent : .lightContent }
    override func traitCollectionDidChange(_ p: UITraitCollection?) { super.traitCollectionDidChange(p); if p?.userInterfaceStyle != traitCollection.userInterfaceStyle, UIApplication.shared.applicationState != .background { emit("dark", dark) } }
    private var dark: Bool { traitCollection.userInterfaceStyle == .dark }
    fileprivate func bars(_ c: UIColor, _ l: Bool) { view.backgroundColor = c; web.backgroundColor = c; light = l; setNeedsStatusBarAppearanceUpdate() }

    // ---- to the page

    func load() {
        turn += 1; ready = false; dead = false; for t in serving.values { t.cancel() }
        let u = web.configuration.userContentController; u.removeAllUserScripts()
        // Without maximum-scale iOS enlarges the page whenever a small field is tapped.
        u.addUserScript(WKUserScript(source: """
            (() => { const p = webkit.messageHandlers.polka; window.polkaNative = Object.freeze({ call: (i, m, a) => p.postMessage([\(turn), i, m, a]) });
            document.addEventListener('DOMContentLoaded', () => { const v = document.querySelector('meta[name=viewport]'); if (v) v.content += ',maximum-scale=1'; });
            \(Fold.script)
            for (const k of ['touchstart', 'focusin']) document.addEventListener(k, e => { const i = e.target; if (i && i.getAttribute && /^(off|none)$/.test(i.getAttribute('autocapitalize')) && !i.hasAttribute('autocorrect')) i.setAttribute('autocorrect', 'off'); }, { capture: true, passive: true }); })();
            """, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        web.load(URLRequest(url: URL(string: "\(Page.scheme)://\(Page.host)/index.html")!))
    }
    func emit(_ name: String, _ v: Any?) { if ready { web.evaluateJavaScript("__polka.ev(\(Json.quote(name)),\(Json.text(v)));1") } }
    /// iOS may end the process of the page to free memory, mostly while the app is out of sight.
    func awake() { if dead { load() } else { emit("dark", dark) } }

    fileprivate func heard(_ m: WKScriptMessage) {
        guard m.webView === web, m.frameInfo.isMainFrame, Page.own(m.frameInfo.request.url), m.frameInfo.securityOrigin.protocol == Page.scheme, m.frameInfo.securityOrigin.host == Page.host,
              let b = m.body as? [Any], b.count == 4, let t = b[0] as? Int, t == turn, let id = b[1] as? Int, let name = b[2] as? String, let text = b[3] as? String else { return }
        Task { @MainActor in
            var ok = true, r: String
            do { guard let a = Json.parse(text) as? Obj else { throw Fault("args") }; r = Json.text(try await self.handle(name, a)) } catch { ok = false; r = Json.quote(Errors.of(error)) }
            guard t == self.turn else { return }
            _ = try? await self.web.evaluateJavaScript("__polka.res(\(id),\(ok),\(r));1")
        }
    }
    static func own(_ u: URL?) -> Bool { u?.scheme == scheme && u?.host == host && u?.path == "/index.html" }

    // ---- from the page

    func need() throws -> Syno { try Home.it.store.syno(Home.it.store.current) }
    private func state() throws -> Obj { ["list": try Home.it.store.open(), "current": Home.it.store.current] }
    private var app: Obj { ["os": "ios", "lang": ["is": Tongue.saved, "have": Tongue.have], "lock": false, "docs": false] }
    private var news: Obj { ["mine": Bundle.main.infoDictionary?.str("CFBundleShortVersionString") ?? "", "asked": true, "on": false, "push": false, "at": 0, "last": NSNull()] }
    private static func words(_ o: Obj) -> [String: String] { o.keys.reduce(into: [:]) { $0[$1] = o.str($1) } }

    private func handle(_ m: String, _ a: Obj) async throws -> Any? {
        let home = Home.it, store = home.store
        switch m {
        case "boot":
            for _ in 0..<100 where !UIApplication.shared.isProtectedDataAvailable { try await nap(200) } // started before the phone was unlocked
            // a page without an answer stays empty; what is saved is not harmed, for writing fails in the same way
            var o = (try? state()) ?? ["list": [Any](), "current": ""]; insets = nowInsets(); let none = [Any]()
            o.merge(["dark": dark, "tab": "", "insets": insets, "transfers": home.transfers.json, "limit": ["pieces": NSNull(), "kb": 0, "away": true] as Obj, "players": none, "app": app, "news": news, "music": NSNull(), "hinge": false, "scanned": none, "incoming": none,
                // what is still to come, in the shape the page expects
                "backup": ["on": false, "nas": "", "wifi": true, "charge": false, "src": "camera", "dirs": none, "last": 0, "sent": 0, "had": 0, "bin": 0, "failed": 0, "error": "", "allowed": false, "always": false, "team": false, "where": "ds", "dest": "", "lay": "", "exempt": true, "running": false, "done": 0, "total": 0, "name": ""] as Obj,
                "watch": ["on": false, "gone": false, "copies": true, "logins": true, "arc": true, "docker": false, "pkgs": true, "hist": false, "cams": false, "camsOften": false, "dsm": true, "often": false, "last": 0, "allowed": false] as Obj,
                "offline": ["list": none, "running": false, "name": "", "got": 0] as Obj, "pairs": ["list": none, "running": false, "name": ""] as Obj,
                "free": ["running": false, "stage": "", "done": 0, "total": 0, "n": 0, "bytes": 0, "missing": 0, "name": "", "error": "", "im": false, "can": false] as Obj,
                "contacts": ["on": false, "nas": "", "dir": "", "last": 0, "count": 0, "error": "", "allowed": false] as Obj]) { _, n in n }
            ready = true; tellFold(again: true); DispatchQueue.main.async { self.emit("route", "main") }; return o

        // the way in
        case "alive": return await Where.alive(try a.need("url"))
        case "look": return await Where.look(try a.need("url"))
        case "where": return await Where.find(try a.need("host"))
        case "login":
            try await store.login(url: try a.need("url"), user: try a.need("user"), pass: try a.need("pass"), otp: a.str("otp"), keep: a.bool("remember"), pin: a.text("pin")); return try state()
        case "switch": let id = try a.need("id"); guard try store.find(id) != nil else { throw Fault("nas") }; try store.choose(id); emit("route", "main"); return try state()
        case "name": for k in ["name", "model", "macs"] { if let v = a[k] { try store.set(try a.need("id"), k, v) } }; return try state()
        case "leave": let n = home.transfers.left(try a.need("id")); return ["photos": false, "contacts": false, "ssh": false, "qbit": false, "immich": false, "arr": 0, "pairs": 0, "offline": 0, "edits": 0, "transfers": n]
        case "logout", "remove":
            let id = try a.need("id"), s = try store.forget(id); if m == "remove" { try store.remove(id) } // the password goes first, whatever comes of the rest
            look.close(id); await home.transfers.forget(id); await s?.logout(); s?.close(); home.wipe(id); return try state()
        case "ping": let s = try need(), old = s.underWay; guard await s.alive() else { return false }; if a.bool("down") { old.forEach { $0.drop() }; home.transfers.revive() }; return true

        // DSM
        case "api":
            let s = try need(), api = try a.need("api"), p = Page.words(a.obj("params") ?? [:]), v = a.int("version", 1), w = try a.need("method")
            return a.bool("secret") ? try await s.safely { try await s.call(api, v, w, p) } : try await s.call(api, v, w, p)
        case "set":
            let s = try need(), api = try a.need("api"), d = a.obj("data") ?? [:], v = a.int("version", 1), w = try a.need("method")
            return a.bool("secret") ? try await s.safely { try await s.data(api, v, w, d) } : try await s.data(api, v, w, d)
        case "text": return ["text": try await need().text(try a.need("api"), a.int("version", 1), try a.need("method"), Page.words(a.obj("params") ?? [:]))]
        case "has": let s = try need(), api = try a.need("api"); return ["yes": try await s.has(api), "max": try await s.most(api, want: a.int("want"))] as Obj

        // files
        case "download", "open", "share":
            _ = try need(); for case let o as Obj in a.arr("items") ?? [] { home.transfers.add(Transfers.Item(kind: m == "download" ? "down" : m, nas: store.current, spec: o)) }; return nil
        case "pause": home.transfers.pause(a.int("id")); return nil
        case "resume": home.transfers.resume(a.int("id")); return nil
        case "cancel": home.transfers.cancel(a.int("id")); return nil
        case "retry": home.transfers.retry(a.int("id")); return nil
        case "clear": home.transfers.clear(); return nil
        case "reopen": guard let t = home.transfers.find(a.int("id")), let u = t.result, FileManager.default.fileExists(atPath: u.path) else { throw Gone() }; show(t); return nil
        case "textGet":
            let s = try need(), p = try a.need("path"), t = try await s.mtime(p), b = try await s.read(p, most: 2_000_000, "BIGTEXT")
            return try Text.read(b).merging(["mtime": t]) { x, _ in x }
        case "full": return try await Pictures.whole(try need(), store.current, a)
        case "fullStop": return nil
        case "play": look.play(try need(), store.current, a.obj("item") ?? [:], from: a.int("at"), over: self); return nil
        case "players": return [Any]()

        // the phone
        case "bars": if let c = UIColor(hex: try a.need("color")) { bars(c, a.bool("light")) }; return nil
        case "copy": UIPasteboard.general.string = try a.need("text"); return nil
        case "send", "shareText": look.send([try a.need("text")], over: self); return nil
        case "browse":
            guard let u = URL(string: try a.need("url")), ["http", "https", "mailto", "tel"].contains(u.scheme?.lowercased() ?? "") else { return nil }
            if !(await UIApplication.shared.open(u)) { emit("noapp", u.scheme) }; return nil
        case "buzz": if a.str("k") == "step" { UISelectionFeedbackGenerator().selectionChanged() } else { UIImpactFeedbackGenerator(style: a.str("k") == "tick" ? .light : .medium).impactOccurred() }; return nil
        case "lang":
            let l = a.str("is"); guard l.isEmpty || l == "ru" || Tongue.have.contains(l) else { throw Fault("lang") }
            Tongue.saved = l; DispatchQueue.main.async { self.load() }; return nil
        case "restart": DispatchQueue.main.async { self.load() }; return nil
        case "news", "newsLook": return news
        case "newsSeen", "doing", "pins", "unmark": return nil
        default: throw Fault("later") // the page must hear something, or it would wait for ever
        }
    }
    /// A file that has come for looking at or for passing on.
    func show(_ t: Transfers.Item) { guard let u = t.result else { return }; if t.kind == "open" { look.open(u, t.nas, over: self) } else if t.kind == "share" { look.send([u], over: self) } }
}

/// Holds the page weakly: the configuration of a web view keeps its listeners for ever.
private final class Ear: NSObject, WKScriptMessageHandler {
    private weak var page: Page?; init(_ p: Page) { page = p }
    func userContentController(_ c: WKUserContentController, didReceive m: WKScriptMessage) { page?.heard(m) }
}

extension Page: WKNavigationDelegate, WKUIDelegate, UIScrollViewDelegate {
    func webView(_ w: WKWebView, decidePolicyFor a: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) { decisionHandler(a.targetFrame?.isMainFrame == true && Page.own(a.request.url) && !a.shouldPerformDownload ? .allow : .cancel) }
    func webView(_ w: WKWebView, createWebViewWith c: WKWebViewConfiguration, for a: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? { nil }
    func webView(_ w: WKWebView, requestMediaCapturePermissionFor o: WKSecurityOrigin, initiatedByFrame f: WKFrameInfo, type: WKMediaCaptureType, decisionHandler: @escaping (WKPermissionDecision) -> Void) { decisionHandler(.deny) }
    func webViewWebContentProcessDidTerminate(_ w: WKWebView) {
        ready = false; dead = true; falls = falls.filter { -$0.timeIntervalSinceNow < 30 } + [Date()]
        if UIApplication.shared.applicationState == .active, falls.count < 4 { load() } // one that falls again and again waits for the next return
    }
    /// The page scrolls inside itself; what iOS moves to show a field is put back.
    func scrollViewDidScroll(_ s: UIScrollView) { if s.contentOffset != .zero { s.contentOffset = .zero } }
    func viewForZooming(in s: UIScrollView) -> UIView? { nil }
}

extension Page: WKURLSchemeHandler {
    func webView(_ w: WKWebView, start t: WKURLSchemeTask) {
        let k = ObjectIdentifier(t)
        serving[k] = Task { @MainActor [weak self] in
            let r = try? await self?.serve(t.request)
            guard let self, self.serving.removeValue(forKey: k) != nil, let u = t.request.url else { return } // stopped meanwhile: answering would end the app
            var h = ["Content-Type": r?.mime ?? "text/plain", "X-Content-Type-Options": "nosniff", "Cache-Control": "no-store"]; h["Content-Length"] = String(r?.data.count ?? 0)
            t.didReceive(HTTPURLResponse(url: u, statusCode: r == nil ? 404 : 200, httpVersion: "HTTP/1.1", headerFields: h)!); t.didReceive(r?.data ?? Data()); t.didFinish()
        }
    }
    func webView(_ w: WKWebView, stop t: WKURLSchemeTask) { serving.removeValue(forKey: ObjectIdentifier(t))?.cancel() }

    private func serve(_ q: URLRequest) async throws -> (data: Data, mime: String) {
        guard q.httpMethod == "GET", let c = q.url.flatMap({ URLComponents(url: $0, resolvingAgainstBaseURL: false) }), c.scheme == Page.scheme, c.host == Page.host else { throw Gone() }
        // a plus stays a plus: the page writes spaces as %20
        let v = (c.queryItems ?? []).reduce(into: Obj()) { $0[$1.name] = $1.value ?? "" }
        switch c.percentEncodedPath {
        case "/thumb": return (try await Pictures.thumb(try need(), Home.it.store.current, v, photo: false), "image/jpeg")
        case "/photo": return (try await Pictures.thumb(try need(), Home.it.store.current, v, photo: true), "image/jpeg")
        case "/full": return (try Pictures.kept(Home.it.store.current, v.str("n")), "image/jpeg")
        case "/dict.js": if let d = Tongue.page { return (d, "text/javascript; charset=utf-8") }; fallthrough
        default:
            guard let f = assetName(c.percentEncodedPath) else { throw Gone() }
            let u = Tongue.assets.appendingPathComponent(f.name); let d = try await Task.detached { try Data(contentsOf: u) }.value; return (d, f.mime.hasPrefix("text/") ? f.mime + "; charset=utf-8" : f.mime)
        }
    }
}

extension UIColor {
    convenience init?(hex: String) {
        guard hex.fits("#[0-9A-Fa-f]{6}"), let n = Int(hex.dropFirst(), radix: 16) else { return nil }
        self.init(red: CGFloat(n >> 16) / 255, green: CGFloat(n >> 8 & 255) / 255, blue: CGFloat(n & 255) / 255, alpha: 1)
    }
}
