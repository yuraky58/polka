// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import Foundation

/// A text file for the page, with all that is needed to write it back the way it came.
public enum Text {
    public static func read(_ b: Data) throws -> Obj {
        if b.prefix(8192).contains(0) { throw Fault("BINARY") }
        let bom = b.starts(with: [0xEF, 0xBB, 0xBF]); var code = "UTF-8", s: String
        if let t = String(data: bom ? b.dropFirst(3) : b, encoding: .utf8) { s = t } else if let t = String(data: b, encoding: .windowsCP1251) { s = t; code = "windows-1251" } else { throw Fault("BINARY") }
        var crlf = 0, lf = 0, cr = 0, last: UInt8 = 0
        for c in s.utf8 { if c == 10 { lf += 1; if last == 13 { crlf += 1 } }; if c == 13 { cr += 1 }; last = c }
        if crlf > 0 && crlf < lf || cr != crlf { throw Fault("MIXED") }
        s = s.replacingOccurrences(of: "\r\n", with: "\n"); return ["text": s, "enc": code, "bom": bom, "crlf": crlf > 0]
    }
}

/// The language of the page: Russian is written in it, others come from a dictionary.
public enum Say {
    private static let near: Set = ["ru", "be", "kk", "ky", "uz", "tg", "tk", "hy", "az", "tt", "ba"]
    /// saved: chosen in the settings, empty for "as the phone has it"; have: languages there is a dictionary for.
    public static func pick(saved: String, phone: String, have: [String]) -> String {
        if saved == "ru" || have.contains(saved) { return saved }
        let p = phone.lowercased().split(whereSeparator: { "-_".contains($0) }).first.map(String.init) ?? ""
        return have.contains(p) ? p : near.contains(p) || !have.contains("en") ? "ru" : "en"
    }
}

/// Which file of the package an address of the page means. nil for anything that is not a plain name in the folder.
public func assetName(_ path: String) -> (name: String, mime: String)? {
    guard path.hasPrefix("/") else { return nil }; let n = String(path.dropFirst())
    guard n.fits("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*\\.(html|js|css|woff2)") else { return nil }
    return (n, ["html": "text/html", "js": "text/javascript", "css": "text/css", "woff2": "font/woff2"][n.cut.ext.dropFirst().description]!)
}
