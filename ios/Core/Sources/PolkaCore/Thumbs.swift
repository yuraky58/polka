// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import Foundation

/// Previews from the NAS with a cache on the disk. Each NAS has a folder of its own, so that leaving it takes all of them away.
public enum Thumbs {
    private static let gate = Gate(10)
    private static let less: [String: [String]] = ["face": ["face"], "xl": ["xl", "m", "sm"], "large": ["large", "medium"], "medium": ["medium", "large", "small"], "m": ["m", "sm"], "sm": ["sm", "m"], "small": ["small", "medium"]]

    public static func file(_ dir: URL, _ space: String?, _ size: String, _ key: String, _ id: String) -> URL { dir.appendingPathComponent(Hash.hex(.sha1, Data("\(space ?? "")|\(size)|\(key)|\(id)".utf8))) }
    /// space: nil for File Station, otherwise SYNO.Foto or SYNO.FotoTeam; id: a path or a unit.
    public static func get(_ nas: Syno, _ dir: URL, _ space: String?, _ size: String, _ key: String, _ id: String) async throws -> Data {
        let f = file(dir, space, size, key, id); if let d = try? Data(contentsOf: f), !d.isEmpty { return d }
        return try await gate.pass {
            var last: Error = Gone()
            // The size asked for may be missing on the NAS: a smaller one is better than nothing. Releases of DSM differ in whether words come in quotes.
            for s in less[size] ?? (space == nil ? ["small", "medium"] : ["sm", "m"]) { for quoted in [true, false] {
                func w(_ t: String) -> String { quoted ? Json.quote(t) : t }
                do {
                    let a = space.map { sp in (sp + ".Thumbnail", size == "face" ? 2 : 1, ["id": id, "cache_key": w(key), "type": w(size == "face" ? "person" : "unit")].merging(size == "face" ? [:] : ["size": w(s)]) { x, _ in x }) } ?? ("SYNO.FileStation.Thumb", 2, ["path": w(id), "size": w(s)])
                    let d = try await nas.open(a.0, a.1, "get", a.2).all(40 << 20); if d.isEmpty { throw Fault("EMPTY") }
                    try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true); try? d.write(to: f, options: .atomic); return d
                } catch let e as ApiError { if e.code == 102 || e.code == 105 || e.api == "SYNO.API.Auth" { throw e }; last = e }
                catch let e as Fault { if !e.word.fits("HTTP .*|NOT_DSM|EMPTY") { throw e }; last = e }
            } }
            throw last
        }
    }
}
