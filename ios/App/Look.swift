// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import AVKit
import QuickLook
import UIKit
import UniformTypeIdentifiers

/// The windows of iOS over the page: a document, a film, passing on.
final class Look: NSObject, QLPreviewControllerDataSource, QLPreviewControllerDelegate {
    private var file: URL?, nas = "", film: Film?; private weak var shown: UIViewController?

    private func top(_ v: UIViewController) -> UIViewController { var t = v; while let n = t.presentedViewController, !n.isBeingDismissed { t = n }; return t }
    func open(_ u: URL, _ n: String, over v: UIViewController) {
        guard QLPreviewController.canPreview(u as NSURL) else { return send([u], over: v) } // no idea what it is: another app may know
        if let q = shown as? QLPreviewController, q.presentingViewController != nil { return } // one is being looked at already, this one waits in the list
        file = u; nas = n; let q = QLPreviewController(); q.dataSource = self; q.delegate = self; shown = q; top(v).present(q, animated: true)
    }
    func numberOfPreviewItems(in c: QLPreviewController) -> Int { file == nil ? 0 : 1 }
    func previewController(_ c: QLPreviewController, previewItemAt i: Int) -> QLPreviewItem { (file ?? URL(fileURLWithPath: "/")) as NSURL }
    func previewController(_ c: QLPreviewController, editingModeFor i: QLPreviewItem) -> QLPreviewItemEditingMode { .disabled }
    func previewControllerDidDismiss(_ c: QLPreviewController) { file = nil }

    func send(_ l: [Any], over v: UIViewController) {
        let a = UIActivityViewController(activityItems: l, applicationActivities: nil), t = top(v)
        if let p = a.popoverPresentationController { p.sourceView = t.view; let x = Fold.of(t.view).flatMap { $0.across ? nil : (CGFloat($0.to) + t.view.bounds.maxX) / 2 } ?? t.view.bounds.midX // in a pane, not on the fold
            p.sourceRect = CGRect(x: x, y: t.view.bounds.maxY - 60, width: 1, height: 1); p.permittedArrowDirections = [] }
        t.present(a, animated: true)
    }
    func play(_ s: Syno, _ n: String, _ o: Obj, from: Int, over v: UIViewController) {
        guard let f = Film(s, o) else { return }; let p = AVPlayerViewController(); p.player = AVPlayer(playerItem: AVPlayerItem(asset: f.asset)); film = f; nas = n; shown = p
        f.failed = { [weak p] in p?.dismiss(animated: true); Home.it.page?.emit("noapp", o.str("name")) }
        try? AVAudioSession.sharedInstance().setCategory(.playback); if from > 0 { p.player?.seek(to: CMTime(value: Int64(from), timescale: 1000)) }
        f.watch(p.player!.currentItem!); top(v).present(p, animated: true) { p.player?.play() }
    }
    /// The person leaves this NAS: what is open of it closes.
    func close(_ n: String) { if n == nas { shown?.dismiss(animated: false); shown = nil; file = nil; film = nil } }
}

/// A film straight from the NAS: the player asks for its pieces and gets them through the session of the app, so neither the address nor the key goes anywhere.
final class Film: NSObject, AVAssetResourceLoaderDelegate {
    let asset: AVURLAsset; var failed: () -> Void = {}
    private let nas: Syno, api: String, ver: Int, ask: [String: String], type: String; private var going: [ObjectIdentifier: Task<Void, Never>] = [:], eye: NSKeyValueObservation?
    init?(_ s: Syno, _ o: Obj) {
        nas = s; let ext = o.str("name").cut.ext.dropFirst().lowercased()
        if let sp = o.text("space") { guard ["SYNO.Foto", "SYNO.FotoTeam"].contains(sp), let p = try? Syno.photo(o.str("unit"), o.str("key")) else { return nil }; api = sp + ".Download"; ver = 1; ask = p } else { api = "SYNO.FileStation.Download"; ver = 2; ask = Syno.file(o.str("path")) }
        type = (UTType(filenameExtension: ext) ?? .mpeg4Movie).identifier; asset = AVURLAsset(url: URL(string: "polka-film://film/\(UUID().uuidString)")!)
        super.init(); asset.resourceLoader.setDelegate(self, queue: .main)
    }
    deinit { going.values.forEach { $0.cancel() } }
    private weak var item: AVPlayerItem?
    /// Seconds that are loaded beyond what is being shown.
    private var ahead: Double {
        guard let i = item else { return 0 }; let t = i.currentTime()
        return i.loadedTimeRanges.map(\.timeRangeValue).first { $0.containsTime(t) }.map { ($0.end - t).seconds } ?? 0
    }
    func watch(_ i: AVPlayerItem) { item = i; eye = i.observe(\.status) { [weak self] i, _ in if i.status == .failed { DispatchQueue.main.async { self?.failed() } } } }

    func resourceLoader(_ l: AVAssetResourceLoader, shouldWaitForLoadingOfRequestedResource r: AVAssetResourceLoadingRequest) -> Bool {
        let nas = nas, api = api, ver = ver, ask = ask, type = type, k = ObjectIdentifier(r)
        going[k] = Task { @MainActor [weak self] in
            do {
                let d = r.dataRequest, from = d?.requestedOffset ?? 0, to = d.map { $0.requestsAllDataToEndOfResource ? "" : String(from + Int64($0.requestedLength) - 1) } ?? "1"
                var a = try await nas.open(api, ver, "download", ask, range: "bytes=\(from)-\(to)"); defer { a.drop() }
                let all = a.status == 206 ? (a.header("Content-Range")?.split(separator: "/").last).flatMap { Int64($0) } : a.length
                guard a.status == 206 || from == 0 else { throw Fault("range") } // a NAS that knows no pieces: only from the beginning
                if let i = r.contentInformationRequest { i.contentType = type; i.contentLength = all ?? 0; i.isByteRangeAccessSupported = a.status == 206 }
                var left = d.map { $0.requestsAllDataToEndOfResource ? Int64.max : Int64($0.requestedLength) } ?? 0
                var at = from, tries = 0; let cut = a.status == 206
                while left > 0, !Task.isCancelled {
                    // a long film must not gather in the memory: what is far ahead waits
                    while let me = self, me.ahead > 90, !Task.isCancelled { try await nap(500) }
                    do {
                        guard let b = try await a.next() else { break }
                        let c = Int64(b.count) > left ? b.prefix(Int(left)) : b; left -= Int64(c.count); at += Int64(c.count); tries = 0; d?.respond(with: c)
                    } catch { // the NAS hangs up on one that waits for long, the network may fail for a moment
                        a.drop(); tries += 1; guard cut, tries < 6, !Task.isCancelled else { throw error }; if tries > 1 { try await nap(1000 * tries) }
                        do { let n = try await nas.open(api, ver, "download", ask, range: "bytes=\(at)-\(to)"); guard n.status == 206 else { n.drop(); throw Fault("range") }; a = n } catch let e as URLError { if tries > 4 { throw e } }
                    }
                }
                if !Task.isCancelled { r.finishLoading() }
            } catch { if !Task.isCancelled { r.finishLoading(with: error) } }
            self?.going[k] = nil
        }
        return true
    }
    func resourceLoader(_ l: AVAssetResourceLoader, didCancel r: AVAssetResourceLoadingRequest) { going.removeValue(forKey: ObjectIdentifier(r))?.cancel() }
}
