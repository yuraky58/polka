// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import ImageIO
import UIKit
import UniformTypeIdentifiers

/// Pictures for the page.
enum Pictures {
    static func thumb(_ s: Syno, _ nas: String, _ v: Obj, photo: Bool) async throws -> Data {
        let size = v.str("s"), id = v.str("p"), key = v.str("t"), space: String? = !photo ? nil : v.str("x") == "team" ? "SYNO.FotoTeam" : "SYNO.Foto", dir = Home.it.folder("thumbs", nas)
        do { return try await Thumbs.get(s, dir, space, size, key, id) } catch {
            guard size == "large" || size == "xl", v["v"] == nil, !Task.isCancelled else { throw error } // never a whole video for its preview
            let d = try await original(s, space, id, key, 2048).data, f = Thumbs.file(dir, space, size, key, id); try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true); try? d.write(to: f, options: .atomic); return d
        }
    }
    /// The original for zooming in, made into what the page can hold.
    static func whole(_ s: Syno, _ nas: String, _ a: Obj) async throws -> Obj {
        if a.bool("auto"), Home.it.dear { throw Fault("dear") }
        let space = a.text("space"), id = try a.need("id"), key = a.str("key"), dir = Home.it.folder("full", nas), n = Hash.hex(.sha1, Data("\(space ?? "")|\(key)|\(id)".utf8)), o = try await original(s, space, id, key, 4096)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true); try o.data.write(to: dir.appendingPathComponent(n), options: .atomic)
        return ["n": n, "w": o.w, "h": o.h, "bw": o.bw, "parts": false]
    }
    static func kept(_ nas: String, _ n: String) throws -> Data { guard n.fits("[0-9a-f]{40}") else { throw Gone() }; return try Data(contentsOf: Home.it.folder("full", nas).appendingPathComponent(n)) }

    private static let gate = Gate(2)
    private static func original(_ s: Syno, _ space: String?, _ id: String, _ key: String, _ most: Int) async throws -> (data: Data, w: Int, h: Int, bw: Int) {
        try await gate.pass {
            let b = try await space == nil ? s.read(id, most: 80_000_000) : s.open(space! + ".Download", 1, "download", Syno.photo(id, key)).all(80_000_000)
            return try await Task.detached { try shrink(b, most) }.value
        }
    }
    /// Decoded, turned the way it was taken and made smaller. Nothing of the original but its pixels goes on.
    static func shrink(_ b: Data, _ most: Int) throws -> (data: Data, w: Int, h: Int, bw: Int) {
        guard let i = CGImageSourceCreateWithData(b as CFData, [kCGImageSourceShouldCache: false] as CFDictionary), let p = CGImageSourceCopyPropertiesAtIndex(i, 0, nil) as? [CFString: Any],
              let w = p[kCGImagePropertyPixelWidth] as? Int, let h = p[kCGImagePropertyPixelHeight] as? Int,
              let m = CGImageSourceCreateThumbnailAtIndex(i, 0, [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceCreateThumbnailWithTransform: true, kCGImageSourceThumbnailMaxPixelSize: min(most, max(w, h))] as CFDictionary) else { throw Fault("NOT_IMAGE") }
        let o = NSMutableData(); guard let d = CGImageDestinationCreateWithData(o, UTType.jpeg.identifier as CFString, 1, nil) else { throw Fault("NOT_IMAGE") }
        CGImageDestinationAddImage(d, m, [kCGImageDestinationLossyCompressionQuality: 0.88] as CFDictionary); guard CGImageDestinationFinalize(d) else { throw Fault("NOT_IMAGE") }
        let side = (p[kCGImagePropertyOrientation] as? Int ?? 1) > 4; return (o as Data, side ? h : w, side ? w : h, m.width)
    }
}
