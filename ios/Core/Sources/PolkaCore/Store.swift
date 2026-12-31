// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import Foundation

/// A safe place. A fault must not look like an empty place: what is thought empty gets written over.
public protocol Vault: Sendable { func get(_ k: String) throws -> Data?; func set(_ k: String, _ v: Data?) throws }

/// The list of NAS. Everything lies in the vault, the addresses and the accounts too.
public final class Store: @unchecked Sendable {
    private let vault: Vault, lock = NSRecursiveLock(); private var live: [String: Syno] = [:]
    public init(_ v: Vault) { vault = v }

    private func list() throws -> [Obj] { guard let d = try vault.get("list") else { return [] }; return Json.parse(d) as? [Obj] ?? [] }
    private func keep(_ l: [Obj]) throws { try vault.set("list", Data(Json.text(l).utf8)) }
    private func change(_ id: String, _ f: (inout Obj) -> Void) throws { try lock.withLock { var l = try list(); if let i = l.firstIndex(where: { $0.str("id") == id }) { f(&l[i]); try keep(l) } } }
    public func find(_ id: String) throws -> Obj? { try list().first { $0.str("id") == id } }
    public var current: String { ((try? vault.get("current")) ?? nil).map { String(decoding: $0, as: UTF8.self) } ?? "" }
    public func choose(_ id: String) throws { try vault.set("current", Data(id.utf8)) }
    public func set(_ id: String, _ k: String, _ v: Any) throws { try change(id) { $0[k] = v } }

    /// What the page may know: no secrets.
    public func open() throws -> [Obj] {
        try lock.withLock {
            try list().map { x in
                let id = x.str("id")
                return ["id": id, "url": x.str("url"), "user": x.str("user"), "name": x.str("name"), "model": x.str("model"), "macs": x["macs"] ?? NSNull(), "home": "", "qc": "", "qb": NSNull(), "arr": [Any](), "im": NSNull(), "signed": live[id] != nil || x["pass"] != nil]
            }
        }
    }
    @discardableResult public func login(url: String, user: String, pass: String, otp: String, keep k: Bool, pin: String?) async throws -> String {
        let was = try list().first { $0.str("url") == url && $0.str("user") == user }, id = was?.str("id") ?? UUID().uuidString, pin = pin ?? was?.text("pin")
        let s = Syno(base: url, user: user, pass: pass, device: was?.text("device"), pin: pin), dev: String?
        do { dev = try await s.login(otp: otp) } catch { s.close(); throw error }
        try lock.withLock {
            var l = try list(); var o = l.first { $0.str("id") == id } ?? ["id": id, "url": url, "user": user] // something may have been saved meanwhile
            o["pass"] = nil; o["device"] = nil; if let pin { o["pin"] = pin }
            if k { o["pass"] = pass; if let dev { o["device"] = dev } }
            if let i = l.firstIndex(where: { $0.str("id") == id }) { l[i] = o } else { l.append(o) }
            try keep(l); live[id]?.close(); live[id] = s; try choose(id)
        }
        return id
    }
    public func syno(_ id: String) throws -> Syno {
        try lock.withLock {
            if let s = live[id] { return s }
            guard let o = try find(id), let p = o.text("pass") else { throw ApiError(400, "SYNO.API.Auth") }
            let s = Syno(base: o.str("url"), user: o.str("user"), pass: p, device: o.text("device"), pin: o.text("pin")); live[id] = s; return s
        }
    }
    /// The address and the account stay in the list, the password goes away.
    public func forget(_ id: String) throws -> Syno? { try change(id) { $0["pass"] = nil; $0["device"] = nil }; return lock.withLock { live.removeValue(forKey: id) } }
    public func remove(_ id: String) throws { try lock.withLock { let l = try list().filter { $0.str("id") != id }; try keep(l); live[id] = nil; if current == id { try choose(l.first?.str("id") ?? "") } } }
    public func moved() { lock.withLock { live.values.forEach { $0.moved() } } }
}
