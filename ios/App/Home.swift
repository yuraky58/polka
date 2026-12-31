// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import Network
import UIKit

/// What lives as long as the app does, whatever becomes of the page.
final class Home: @unchecked Sendable {
    static let it = Home()
    let store: Store, transfers: Transfers, docs: URL, cache: URL
    weak var page: Page?
    private let paths = NWPathMonitor(); private var was: String?, rest = UIBackgroundTaskIdentifier.invalid
    /// Money or battery may be at stake: mobile data, somebody's hotspot, the saving mode.
    @Guarded private(set) var dear = false

    private init() {
        let fm = FileManager.default; docs = fm.urls(for: .documentDirectory, in: .userDomainMask)[0]; cache = fm.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("polka")
        Safe.fresh(fm.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("installed"))
        store = Store(Safe()); let lend = cache.appendingPathComponent("lend"); transfers = Transfers(store, keep: docs, lend: lend)
        try? fm.removeItem(at: lend) // copies to look at do not outlive the app
        for d in [cache, lend] { try? fm.createDirectory(at: d, withIntermediateDirectories: true, attributes: [.protectionKey: FileProtectionType.completeUnlessOpen]) }
        // as on Android, nothing goes into a backup: neither what the page remembers nor copies of what is on the NAS
        for d in [docs, cache, fm.urls(for: .libraryDirectory, in: .userDomainMask)[0].appendingPathComponent("WebKit")] { var u = d, v = URLResourceValues(); v.isExcludedFromBackup = true; try? u.setResourceValues(v) }
        let c = cache; Task.detached(priority: .background) { Home.trim(c.appendingPathComponent("thumbs")); Home.trim(c.appendingPathComponent("full")) }
        transfers.changed = { [weak self] in DispatchQueue.main.async { self?.told() } }
        transfers.ready = { [weak self] t in DispatchQueue.main.async { self?.done(t) } }
        let p = paths; Net.online = { p.currentPath.status == .satisfied }
        paths.pathUpdateHandler = { [weak self] p in self?.moved(p) }; paths.start(queue: .main)
    }
    /// Nobody needs last month's previews.
    private static func trim(_ d: URL) {
        let fm = FileManager.default; guard let l = fm.enumerator(at: d, includingPropertiesForKeys: [.contentModificationDateKey]) else { return }
        for case let f as URL in l where !f.hasDirectoryPath { if let t = try? f.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate, -t.timeIntervalSinceNow > 30 * 86400 { try? fm.removeItem(at: f) } }
    }
    func folder(_ kind: String, _ nas: String) -> URL { cache.appendingPathComponent(kind).appendingPathComponent(cleanName(nas)) }
    func wipe(_ nas: String) { for k in ["thumbs", "full"] { try? FileManager.default.removeItem(at: folder(k, nas)) } }

    // ---- the network

    private func moved(_ p: NWPath) {
        dear = p.isExpensive || p.isConstrained; let on = p.status == .satisfied, now = on ? p.availableInterfaces.first.map { "\($0.type) \($0.name)" } ?? "?" : ""
        defer { was = now }; guard let was, was != now else { return }
        store.moved(); page?.emit("net", on); if on { transfers.revive() }
    }

    // ---- transfers

    /// Leaving the app gives a started download about half a minute more; what is left is taken up again on return.
    private func told() {
        page?.emit("transfers", transfers.json); let on = transfers.active > 0
        if on, rest == .invalid { rest = UIApplication.shared.beginBackgroundTask { [weak self] in self?.enough() } } else if !on { enough() }
    }
    private func enough() { if rest != .invalid { UIApplication.shared.endBackgroundTask(rest); rest = .invalid } }
    private func done(_ t: Transfers.Item) { page?.emit("done", t.json); if UIApplication.shared.applicationState == .active { page?.show(t) } }
}

/// What the app keeps openly: only the language.
enum Tongue {
    static var saved: String { get { UserDefaults.standard.string(forKey: "lang") ?? "" } set { UserDefaults.standard.set(newValue, forKey: "lang") } }
    static let assets = Bundle.main.bundleURL.appendingPathComponent("assets")
    static let have: [String] = ((try? FileManager.default.contentsOfDirectory(atPath: assets.appendingPathComponent("lang").path)) ?? []).filter { $0.fits("[a-z]{2}\\.json") }.map { String($0.prefix(2)) }.sorted()
    static var now: String { Say.pick(saved: saved, phone: Locale.preferredLanguages.first ?? "", have: have) }
    /// dict.js for the page; nil: the one in the package will do.
    static var page: Data? {
        let l = now; guard l != "ru", let d = try? Data(contentsOf: assets.appendingPathComponent("lang/\(l).json")), Json.parse(d) is [String: String] else { return nil }
        return Data("const LANG = \(Json.quote(l)), DICT = ".utf8) + d + Data(";".utf8)
    }
}
