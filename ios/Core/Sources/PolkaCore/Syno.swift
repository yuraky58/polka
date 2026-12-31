// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import Foundation
#if canImport(Security)
import Security
#endif

/// DSM Web API by one address. The home address and QuickConnect are to come later.
public final class Syno: @unchecked Sendable {
    public let base: String, pin: String?
    private let user: String, pass: String, net = Net()
    @Guarded public private(set) var device: String?
    private struct Session { let sid: String, token: String? }
    @Guarded private var session: Session?
    @Guarded private var info: Obj?
    @Guarded private var infoAt: Int64 = 0
    private let signing = Gate(), asking = Gate()
    /// Set while passwords and keys are on their way: then only https will do.
    @TaskLocal private static var secret = false

    public init(base: String, user: String, pass: String, device: String? = nil, pin: String? = nil) {
        self.base = base; self.user = user; self.pass = pass; self.device = device; self.pin = pin
        #if canImport(Security)
        net.judge = { _, _, trust, fp in fp == pin || SecTrustEvaluateWithError(trust, nil) }
        #endif
    }
    public var secure: Bool { base.lowercased().hasPrefix("https:") }

    // ---- one request

    private func ask(_ path: String, secrets: Bool) -> Ask {
        var a = Ask(base + path)
        if secrets, let s = session { a.headers["Cookie"] = "id=" + s.sid; if let t = s.token { a.headers["X-SYNO-TOKEN"] = t } }
        return a
    }
    private static func good(_ a: Answer) throws {
        if a.status / 100 == 3 { a.drop(); throw Fault("REDIRECT " + (a.header("Location") ?? "")) }
        if a.status != 200 { a.drop(); throw Fault("HTTP \(a.status)") }
    }
    private static func parse(_ a: Answer, _ api: String) async throws -> Obj {
        try good(a)
        guard let o = Json.parse(try await a.all()) as? Obj else { throw Fault("NOT_DSM") }
        if !o.bool("success") {
            let e = o.obj("error"); var code = e?.int("code", 100) ?? 100
            if let f = e?.arr("errors")?.first as? Obj { code = f.int("code", code) }
            throw ApiError(code, api)
        }
        if let l = o.arr("data") { return ["list": l] }
        return o.obj("data") ?? [:]
    }
    private static func form(_ p: [(String, String)]) -> Data { Data(p.map { enc($0) + "=" + enc($1) }.joined(separator: "&").utf8) }

    private func post(_ cgi: String, _ api: String, _ p: [(String, String)], signed: Bool = true, wait: Double = 60) async throws -> Obj {
        var a = ask("/webapi/" + cgi, secrets: signed); a.method = "POST"; a.body = Syno.form(p)
        a.wait = api.hasSuffix("Package.Server") ? 180 : api.hasSuffix("LetsEncrypt") ? 600 : wait
        a.headers["Content-Type"] = "application/x-www-form-urlencoded; charset=UTF-8"
        return try await Syno.parse(try await net.send(a), api)
    }

    private static let hello = "/webapi/query.cgi?api=SYNO.API.Info&version=1&method=query&query=SYNO.API.Auth"
    /// Asks this very address whether it is DSM. Neither login nor password is sent.
    public func greet(wait: Double = 8) async throws {
        var a = ask(Syno.hello, secrets: false); a.wait = wait
        if try await Syno.parse(try await net.send(a), "SYNO.API.Info")["SYNO.API.Auth"] == nil { throw Fault("NOT_DSM") }
    }
    public func alive() async -> Bool { (try? await greet(wait: 6)) != nil }
    public var underWay: [Answer] { net.underWay }
    /// The phone is on another network: what hangs on the old one would wait for a minute.
    public func moved() { net.dropAll() }

    // ---- what this DSM knows

    private func learn() async throws {
        info = try await post("query.cgi", "SYNO.API.Info", [("api", "SYNO.API.Info"), ("version", "1"), ("method", "query"), ("query", "all")], signed: false); infoAt = now()
    }
    private func cgi(_ api: String) async throws -> String {
        try await asking.pass {
            // asked again for an unknown one: a package may have been installed since
            if info == nil || info?[api] == nil && now() - infoAt > 30000 { try await learn() }
        }
        guard let i = info?.obj(api) else { throw ApiError(102, api) }
        let s = i.str("path", "entry.cgi"); return s.fits("[A-Za-z0-9_./]+") && !s.contains("..") ? s : "entry.cgi"
    }
    /// A package that was updated meanwhile may know more than the list says that was read before.
    private func renew(_ api: String, _ ver: Int, age: Int64) async {
        await asking.pass {
            guard let i = info?.obj(api), i.int("maxVersion", ver) < ver, now() - infoAt >= age else { return }
            try? await learn(); infoAt = now()
        }
    }
    /// The wanted version, brought into the range of this NAS.
    private func fit(_ api: String, _ ver: Int) async -> Int {
        await renew(api, ver, age: 5 * 60000); guard let i = info?.obj(api) else { return ver }
        return max(i.int("minVersion", 1), min(ver, i.int("maxVersion", ver)))
    }
    public func has(_ api: String) async throws -> Bool { _ = try await cgi("SYNO.API.Auth"); return info?[api] != nil }
    public func most(_ api: String, want: Int) async throws -> Int {
        _ = try await cgi("SYNO.API.Auth"); await renew(api, want, age: 5000); return info?.obj(api)?.int("maxVersion", 1) ?? 0
    }

    // ---- the session

    /// Returns the token of this phone, if DSM has given one: next time it stands for the second factor.
    @discardableResult public func login(otp: String = "") async throws -> String? { try await signing.pass { try await enter(otp) } }
    private func enter(_ otp: String) async throws -> String? {
        let cgi = try await cgi("SYNO.API.Auth"), top = info?.obj("SYNO.API.Auth")?.int("maxVersion", 3) ?? 3; session = nil
        var p = [("api", "SYNO.API.Auth"), ("version", String(min(top, 6))), ("method", "login"), ("account", user), ("passwd", pass), ("format", "sid"), ("enable_syno_token", "yes"), ("device_name", "Polka iOS")]
        if !otp.isEmpty { p += [("otp_code", otp), ("enable_device_token", "yes")] } else if let d = device { p.append(("device_id", d)) }
        let d = try await post(cgi, "SYNO.API.Auth", p, signed: false), sid = d.str("sid"), t = d.str("synotoken")
        // both go into headings
        guard sid.fits("[A-Za-z0-9._~-]+"), t.fits("[A-Za-z0-9._~-]*") else { throw Fault("NOT_DSM") }
        session = Session(sid: sid, token: t.isEmpty ? nil : t)
        let dev = d.str("did", d.str("device_id")); if !otp.isEmpty, !dev.isEmpty { device = dev }
        return device
    }
    /// A session other than the dead one, unless somebody else has just opened it.
    private func open(not dead: String?) async throws -> String {
        try await signing.pass {
            if let s = session?.sid, s != dead { return s }
            _ = try await enter(""); guard let s = session?.sid else { throw ApiError(119, "SYNO.API.Auth") }; return s
        }
    }
    private static func over(_ e: ApiError) -> Bool { [106, 107, 119, 150].contains(e.code) && e.api != "SYNO.API.Auth" }
    public func logout() async {
        guard let s = session?.sid else { return }
        _ = try? await post((try? await cgi("SYNO.API.Auth")) ?? "entry.cgi", "SYNO.API.Auth", [("api", "SYNO.API.Auth"), ("version", "1"), ("method", "logout"), ("_sid", s)], wait: 6)
        session = nil
    }
    /// Nothing goes out any more.
    public func close() { net.dropAll(); net.close(); session = nil }

    // ---- calls

    /// Runs f with a session; when DSM says that it is over, signs in and runs f once more.
    private func signed<R>(_ f: (String) async throws -> R) async throws -> R {
        if Syno.secret, !secure { throw Fault("PLAIN") }
        var s = try await open(not: nil)
        for i in 0... {
            do { return try await f(s) } catch let e as ApiError { if i > 1 || !Syno.over(e) { throw e }; s = try await open(not: s) }
        }
        throw Halt()
    }
    public func call(_ api: String, _ ver: Int, _ method: String, _ p: [String: String] = [:]) async throws -> Obj {
        try await signed { s in
            let cgi = try await cgi(api), v = await fit(api, ver); var tries = 0
            while true {
                do { return try await post(cgi, api, [("api", api), ("version", String(v)), ("method", method)] + p.sorted { $0.key < $1.key }.map { ($0.key, $0.value) } + [("_sid", s)]) }
                catch { tries += 1; if tries > 1 || !Errors.unsent(error) { throw error } }
            }
        }
    }
    public func safely<R>(_ f: () async throws -> R) async throws -> R { try await Syno.$secret.withValue(true) { if !secure { throw Fault("PLAIN") }; return try await f() } }
    /// A settings call: values keep their types and are written as this API of this DSM wants them.
    public func data(_ api: String, _ ver: Int, _ method: String, _ d: Obj) async throws -> Obj {
        _ = try await cgi(api); let json = info?.obj(api)?.str("requestFormat") == "JSON"
        return try await call(api, ver, method, d.mapValues { v in if let s = v as? String { return json ? Json.quote(s) : s }; return Json.text(v) })
    }
    /// Some long jobs answer with their output instead of JSON; of a large one the end is kept.
    public func text(_ api: String, _ ver: Int, _ method: String, _ p: [String: String]) async throws -> String {
        _ = try await call("SYNO.DSM.Network", 1, "list") // the session is alive: the job itself is sent only once
        let s = try await open(not: nil); var a = ask("/webapi/" + (try await cgi(api)), secrets: true); a.method = "POST"; a.wait = 900
        a.headers["Content-Type"] = "application/x-www-form-urlencoded; charset=UTF-8"
        a.body = Syno.form([("api", api), ("version", String(await fit(api, ver))), ("method", method)] + p.map { ($0.key, $0.value) } + [("_sid", s)])
        let r = try await net.send(a); try Syno.good(r); var o = Data()
        while let d = try await r.next() { o.append(d); if o.count > 500_000 { o = Data(o.suffix(400_000)) } }
        let t = String(decoding: o, as: UTF8.self)
        if t.trimmingCharacters(in: .whitespacesAndNewlines).hasPrefix("{"), let j = Json.parse(o) as? Obj, !j.bool("success", true) { throw ApiError(j.obj("error")?.int("code", 100) ?? 100, api) }
        return t
    }

    // ---- files

    /// A picture or a file. DSM tells of a fault in JSON instead.
    public func open(_ api: String, _ ver: Int, _ method: String, _ p: [String: String], range: String? = nil) async throws -> Answer {
        try await signed { s in
            let path = try await cgi(api), v = await fit(api, ver)
            var a = ask("/webapi/\(path)?api=\(api)&version=\(v)&method=\(method)" + p.sorted { $0.key < $1.key }.map { "&" + enc($0.key) + "=" + enc($0.value) }.joined(), secrets: true)
            a.headers["Accept-Encoding"] = "identity"; if let r = range { a.headers["Range"] = r } // packed on the way, a file would not have the length it is said to have
            let r = try await net.send(a); if range == nil || r.status != 206 { try Syno.good(r) }
            let t = r.header("Content-Type") ?? ""
            // a real .json file is sent with a Content-Disposition, a fault is not
            if t.contains("json") || t.hasPrefix("text/plain"), r.header("Content-Disposition") == nil { _ = try await Syno.parse(r, api); throw Fault("NOT_DSM") }
            return r
        }
    }
    public static func file(_ path: String) -> [String: String] { ["path": Json.text([path]), "mode": "download"] }
    public static func photo(_ unit: String, _ key: String) throws -> [String: String] {
        guard unit.fits("\\d{1,18}") else { throw Fault("unit") }
        return ["unit_id": "[" + unit + "]"].merging(key.isEmpty ? [:] : ["cache_key": Json.quote(key)]) { a, _ in a }
    }
    /// Into memory, for what is known to be small.
    public func read(_ path: String, most: Int, _ word: String = "BIG") async throws -> Data { try await open("SYNO.FileStation.Download", 2, "download", Syno.file(path)).all(most, word) }

    /// Fetches into a file; what is already there is not asked for again if the NAS still has the same one. mark: what the file was like, kept by the caller.
    public func fetch(_ api: String, _ ver: Int, _ p: [String: String], to f: URL, size: Int64, mark: inout String?, most: Int64 = .max, at: (Int64) -> Void = { _ in }) async throws {
        let fm = FileManager.default; var have = size > 0 && mark != nil ? ((try? fm.attributesOfItem(atPath: f.path)[.size] as? NSNumber)?.int64Value ?? 0) : 0; if have >= size { have = 0 }
        var r: Answer?
        if have > 0 {
            do {
                let a = try await open(api, ver, "download", p, range: "bytes=\(have)-"), c = a.header("Content-Range") ?? ""
                if a.status == 206, c.hasPrefix("bytes \(have)-"), c.hasSuffix("/\(size)"), Syno.mark(a, size) == mark { r = a } else { a.drop(); have = 0 }
            } catch let e as Fault where e.word == "HTTP 416" { have = 0 }
        }
        let a: Answer; if let r { a = r } else { a = try await open(api, ver, "download", p); mark = Syno.mark(a, size); guard fm.createFile(atPath: f.path, contents: nil) else { throw Fault("STORAGE") } }
        let o = try FileHandle(forWritingTo: f); defer { try? o.close() }; if have > 0 { try o.seekToEnd() }
        let want = a.length.map { $0 + have }; var d = have; at(d)
        do {
            while let b = try await a.next() { try Task.checkCancellation(); d += Int64(b.count); if d > most { throw Fault("BIG") }; try o.write(contentsOf: b); at(d) }
        } catch { a.drop(); throw error }
        if let want, d != want { throw URLError(.networkConnectionLost) }
    }
    private static func mark(_ a: Answer, _ size: Int64) -> String { "\(size)|" + (a.header("ETag") ?? "") + "|" + (a.header("Last-Modified") ?? "") }

    public func md5(_ path: String) async throws -> String {
        let id = Json.quote(try await call("SYNO.FileStation.MD5", 2, "start", ["file_path": Json.quote(path)]).str("taskid"))
        for i in 0..<1200 {
            let r = try await call("SYNO.FileStation.MD5", 2, "status", ["taskid": id]); if r.bool("finished") { return r.str("md5").lowercased() }
            try await nap(i < 10 ? 60 : 400)
        }
        throw URLError(.timedOut)
    }
    /// When the file was changed, in milliseconds, as the page has it.
    public func mtime(_ path: String) async throws -> Int64 {
        let r = try await call("SYNO.FileStation.List", 2, "getinfo", ["path": Json.text([path]), "additional": "[\"size\",\"time\"]"])
        guard let o = r.arr("files")?.first as? Obj, o["isdir"] != nil else { throw ApiError(408, "SYNO.FileStation.List") }
        return (o.obj("additional")?.obj("time")?.long("mtime") ?? 0) * 1000
    }
}

/// Looks where DSM lives before any password is sent.
public enum Where {
    /// ok: DSM with a good certificate; self: DSM with one that the system does not know; otherwise why not.
    public static func look(_ url: String) async -> String {
        func why(_ e: Error) -> String { if let f = e as? Fault, let g = f.word.groups("^HTTP (\\d+)$"), !["500", "502", "503", "504"].contains(g[1]) { return "notdsm:" + g[1] }; return Errors.of(e) }
        func hi(_ pin: String?) async throws { let s = Syno(base: url, user: "", pass: "", pin: pin); defer { s.close() }; try await s.greet() }
        do { try await hi(nil); return "ok" } catch let c as CertError { do { try await hi(c.fp); return "self" } catch { return why(error) } } catch { return why(error) }
    }
    /// A name without a port. DSM's own port wins, a certificate that is known wins over one that is not.
    public static func find(_ host: String, ports: [Int] = [5001, 443]) async -> Obj {
        var seen: [String: String] = [:]
        await withTaskGroup(of: (Int, String).self) { g in for p in ports { g.addTask { (p, await look("https://\(host):\(p)")) } }; for await (p, r) in g { seen[String(p)] = r } }
        for want in ["ok", "self"] { for p in ports where seen[String(p)] == want { return ["seen": seen, "url": "https://\(host):\(p)", "st": want] } }
        return ["seen": seen]
    }
    /// Does anything answer there? A fault of the certificate is an answer too.
    public static func alive(_ url: String) async -> Bool { let r = await look(url); return !["host", "timeout", "refused", "net"].contains(r) }
}
