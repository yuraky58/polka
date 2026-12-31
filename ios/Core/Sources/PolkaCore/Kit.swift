// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import Foundation
#if canImport(CryptoKit)
import CryptoKit
#endif

public typealias Obj = [String: Any]

public extension Dictionary where Key == String, Value == Any {
    func str(_ k: String, _ d: String = "") -> String {
        switch self[k] { case let s as String: return s; case let n as NSNumber: return n.stringValue; default: return d }
    }
    /// nil when the value is missing or null.
    func text(_ k: String) -> String? { self[k] == nil || self[k] is NSNull ? nil : str(k) }
    func int(_ k: String, _ d: Int = 0) -> Int { long(k).map(Int.init) ?? d }
    func long(_ k: String) -> Int64? {
        switch self[k] { case let n as NSNumber: return n.int64Value; case let s as String: return Int64(s); default: return nil }
    }
    func bool(_ k: String, _ d: Bool = false) -> Bool {
        switch self[k] { case let b as Bool: return b; case let s as String: return s == "true" ? true : s == "false" ? false : d; default: return d }
    }
    func obj(_ k: String) -> Obj? { self[k] as? Obj }
    func arr(_ k: String) -> [Any]? { self[k] as? [Any] }
    func need(_ k: String) throws -> String { guard let v = text(k) else { throw Fault("missing " + k) }; return v }
}

public enum Json {
    /// JSON text for the page. Anything that is not JSON becomes a string, never a bare word.
    public static func text(_ v: Any?) -> String {
        guard let v, !(v is NSNull) else { return "null" }
        if let d = v as? Double, !d.isFinite { return "null" }
        let ok = v is String || v is NSNumber || v is Bool || JSONSerialization.isValidJSONObject(v)
        guard ok, let d = try? JSONSerialization.data(withJSONObject: v, options: [.fragmentsAllowed, .withoutEscapingSlashes]) else { return text(String(describing: v)) }
        return String(decoding: d, as: UTF8.self)
    }
    public static func quote(_ s: String) -> String { text(s) }
    public static func parse(_ d: Data) -> Any? { try? JSONSerialization.jsonObject(with: d, options: [.fragmentsAllowed]) }
    public static func parse(_ s: String) -> Any? { parse(Data(s.utf8)) }
}

// ---- faults

public struct ApiError: Error { public let code: Int, api: String; public init(_ code: Int, _ api: String) { self.code = code; self.api = api } }
/// The certificate is not trusted by the system and is not the one the person agreed to.
public struct CertError: Error { public let fp: String; public init(_ fp: String) { self.fp = fp } }
/// Called off on our own side: says nothing about the network.
public struct Halt: Error { public init() {} }
/// The file turned out to be of another length than was said.
public struct SizeError: Error { public init() {} }
/// A file that is not there.
public struct Gone: Error { public init() {} }
/// Everything else, by a short word that `Errors` knows.
public struct Fault: Error { public let word: String; public init(_ w: String) { word = w } }

/// Turns faults into the short codes that the page has words for (app.js).
public enum Errors {
    private static let plain: [String: String] = Dictionary(uniqueKeysWithValues:
        "MAINDUP MAINOTHER MAINBLIND NOARC GITHUB BADNEWS NOTV TVAWAY CAST CASTFILE BIG PAIRED FOLDER LAN PLAIN PERMISSION BIGTEXT BINARY MIXED CHARS CLASH BIGKEY STORAGE SSHDROP".split(separator: " ").map { (String($0), $0.lowercased()) }
        + [("NOT_DSM", "notdsm"), ("NOT_IMAGE", "notimage"), ("ARCFILE", "arcfile"), ("ARCFORM", "arcfile"), ("later", "later"), ("lock", "lock"), ("nolock", "nolock")])
    private static let heads = [("INSIDE ", "inside:"), ("CAM ", "cam:"), ("QB ", "qb:"), ("ARR ", "arr:"), ("IM ", "im:"), ("QUICK ", "quick:"), ("SSHALG ", "sshalg:"), ("SSHBAD ", "sshbad:"), ("OTHERCERT ", "othercert:"), ("TV ", "tv:"), ("MANY ", "many:")]

    public static func of(_ e: Error) -> String {
        switch e {
        case let a as ApiError: return (a.api == "SYNO.API.Auth" ? "auth:" : "dsm:") + String(a.code)
        case let c as CertError: return "cert:" + c.fp
        case is Gone: return "gone"
        case is Halt, is CancellationError: return "net"
        case is SizeError: return "net"
        case let f as Fault:
            if let w = plain[f.word] { return w }
            for (a, b) in heads where f.word.hasPrefix(a) { return b + f.word.dropFirst(a.count).trimmingCharacters(in: .whitespaces) }
            if f.word.hasPrefix("REDIRECT") { return "redirect:" + f.word.dropFirst(8).trimmingCharacters(in: .whitespaces) }
            if ["HTTP 500", "HTTP 502", "HTTP 503", "HTTP 504"].contains(f.word) { return "busy" }
            if f.word.hasPrefix("HTTP ") { return "notdsm" }
            return "other:" + f.word
        case let u as URLError:
            switch u.code {
            case .cannotFindHost, .dnsLookupFailed: return "host"
            case .timedOut: return "timeout"
            case .appTransportSecurityRequiresSecureConnection: return "plain"
            case .cannotConnectToHost: return "refused"
            case .secureConnectionFailed, .serverCertificateUntrusted, .serverCertificateHasBadDate, .serverCertificateNotYetValid, .serverCertificateHasUnknownRoot, .clientCertificateRejected: return "tls"
            default: return "net"
            }
        default:
            let n = e as NSError
            if n.domain == NSCocoaErrorDomain { if n.code == 4 || n.code == 260 { return "gone" }; if n.code == 640 { return "storage" } }
            if n.domain == NSPOSIXErrorDomain, n.code == 28 { return "storage" }
            return n.domain == NSURLErrorDomain || n.domain == NSPOSIXErrorDomain ? "net" : "other:" + n.domain
        }
    }
    /// The request surely has not reached the other side, so it may be sent again.
    static func unsent(_ e: Error) -> Bool {
        guard let u = e as? URLError else { return false }
        return [.cannotFindHost, .dnsLookupFailed, .cannotConnectToHost, .notConnectedToInternet].contains(u.code)
    }
}

// ---- small tools

/// A value that several threads look at.
@propertyWrapper public final class Guarded<T>: @unchecked Sendable {
    private var v: T; private let lock = NSLock()
    public init(wrappedValue: T) { v = wrappedValue }
    public var wrappedValue: T { get { lock.lock(); defer { lock.unlock() }; return v } set { lock.lock(); v = newValue; lock.unlock() } }
    public var projectedValue: Guarded<T> { self }
    @discardableResult public func with<R>(_ f: (inout T) throws -> R) rethrows -> R { lock.lock(); defer { lock.unlock() }; return try f(&v) }
}

/// At most n at a time; one after another when n is 1. Held across waiting, unlike a lock.
public actor Gate {
    private var free: Int; private var line: [CheckedContinuation<Void, Never>] = []
    public init(_ n: Int = 1) { free = n }
    private func take() async { if free > 0 { free -= 1 } else { await withCheckedContinuation { line.append($0) } } }
    private func give() { if line.isEmpty { free += 1 } else { line.removeFirst().resume() } }
    public nonisolated func pass<R>(_ f: () async throws -> R) async rethrows -> R {
        await take()
        do { let r = try await f(); await give(); return r } catch { await give(); throw error }
    }
}

public func now() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
public func nap(_ ms: Int) async throws { try await Task.sleep(nanoseconds: UInt64(ms) * 1_000_000) }

private let formSafe = CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.*")
public func enc(_ s: String) -> String { s.addingPercentEncoding(withAllowedCharacters: formSafe) ?? "" }

public extension String {
    func fits(_ re: String) -> Bool { range(of: "^(?:" + re + ")$", options: .regularExpression) != nil }
    func swap(_ re: String, _ to: String) -> String { replacingOccurrences(of: re, with: to, options: .regularExpression) }
    /// What the groups of the first match have caught; nil when there is none.
    func groups(_ re: String) -> [String]? {
        guard let r = try? NSRegularExpression(pattern: re), let m = r.firstMatch(in: self, range: NSRange(startIndex..., in: self)) else { return nil }
        return (0..<m.numberOfRanges).map { Range(m.range(at: $0), in: self).map { String(self[$0]) } ?? "" }
    }
    /// Name and extension with its dot.
    var cut: (stem: String, ext: String) { guard let d = lastIndex(of: "."), d > startIndex else { return (self, "") }; return (String(self[..<d]), String(self[d...])) }
    var dir: String { guard let d = lastIndex(of: "/") else { return "" }; return String(self[..<d]) }
    var leaf: String { guard let d = lastIndex(of: "/") else { return self }; return String(self[index(after: d)...]) }
}

/// A name that a file may have here.
public func cleanName(_ n: String) -> String {
    let r = String(n.unicodeScalars.map { "\\/:*?\"<>|".unicodeScalars.contains($0) || CharacterSet.controlCharacters.contains($0) ? "_" : Character($0) })
    return r == "." || r == ".." || r.isEmpty ? "_" : r
}

public enum Hash {
    public enum Kind { case md5, sha1, sha256 }
    public static func hex(_ k: Kind, _ d: Data) -> String { let h = Running(k); h.add(d); return h.end() }
    public static func file(_ k: Kind, _ u: URL) throws -> String {
        let f = try FileHandle(forReadingFrom: u), h = Running(k); defer { try? f.close() }
        while let d = try f.read(upToCount: 1 << 20), !d.isEmpty { try Task.checkCancellation(); h.add(d) }
        return h.end()
    }
    public final class Running {
        #if canImport(CryptoKit)
        private var h: any HashFunction
        public init(_ k: Kind) { switch k { case .md5: h = Insecure.MD5(); case .sha1: h = Insecure.SHA1(); case .sha256: h = SHA256() } }
        public func add(_ d: Data) { h.update(data: d) }
        public func end() -> String { func go<H: HashFunction>(_ x: H) -> String { x.finalize().map { String(format: "%02x", $0) }.joined() }; return go(h) }
        #else // only for the tests on Linux
        private var all = Data(); private let tool: String
        public init(_ k: Kind) { switch k { case .md5: tool = "md5sum"; case .sha1: tool = "sha1sum"; case .sha256: tool = "sha256sum" } }
        public func add(_ d: Data) { all.append(d) }
        public func end() -> String {
            let f = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString), p = Process(), o = Pipe(); try? all.write(to: f); defer { try? FileManager.default.removeItem(at: f) }
            p.executableURL = URL(fileURLWithPath: "/usr/bin/" + tool); p.arguments = [f.path]; p.standardOutput = o; try? p.run(); p.waitUntilExit()
            return String(String(decoding: o.fileHandleForReading.readDataToEndOfFile(), as: UTF8.self).prefix { $0 != " " })
        }
        #endif
    }
}
