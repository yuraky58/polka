// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import Foundation

/// The queue of downloads. It lives as long as the app does.
public final class Transfers: @unchecked Sendable {
    public final class Item: @unchecked Sendable {
        public fileprivate(set) var id = 0; public let kind: String, name: String, path: String, nas: String, dir: Bool, space: String?, unit: String, key: String
        public fileprivate(set) var size: Int64, done: Int64 = 0, state = "wait", error = "", result: URL?
        fileprivate var work: URL?, mark: String?, task: Task<Void, Never>?, held = false, off = false, turn = 0
        /// kind: down (kept in the downloads), open or share (a copy for a while)
        public init(kind: String, nas: String, spec o: Obj) {
            self.kind = kind; self.nas = nas; name = o.str("name"); path = o.str("path"); dir = o.bool("dir"); space = o.text("space"); unit = o.str("unit"); key = o.str("key"); size = o.bool("dir") ? -1 : o.long("size") ?? -1
        }
        var json: Obj { ["id": id, "kind": kind, "space": space ?? NSNull(), "name": name, "path": path, "size": size, "done": done, "state": state, "error": error, "edit": false, "clash": false] }
        var busy: Bool { state == "wait" || state == "run" }
    }
    private let lock = NSRecursiveLock(), gate = Gate(2); private var list: [Item] = [], next = 1, said: Int64 = 0
    private let store: Store, keep: URL, lend: URL
    /// The list has changed; an item is ready.
    public var changed: () -> Void = {}, ready: (Item) -> Void = { _ in }
    /// keep: where downloads stay; lend: copies to look at, one folder for each NAS.
    public init(_ s: Store, keep: URL, lend: URL) { store = s; self.keep = keep; self.lend = lend }

    public var json: Obj { lock.withLock { ["list": list.suffix(300).map(\.json), "active": list.filter(\.busy).count, "held": list.filter { $0.state == "hold" }.count, "total": list.count] } }
    public var active: Int { lock.withLock { list.filter(\.busy).count } }
    public func left(_ nas: String) -> Int { lock.withLock { list.filter { $0.nas == nas && ($0.busy || $0.state == "hold" || $0.state == "err") }.count } }
    public func find(_ id: Int) -> Item? { lock.withLock { list.first { $0.id == id } } }
    public func add(_ t: Item) { lock.withLock { t.id = next; next += 1; list.append(t); start(t) } }
    /// id -1: all of them.
    public func cancel(_ id: Int) { lock.withLock { for t in list where (id < 0 || t.id == id) && ["wait", "run", "hold"].contains(t.state) { t.off = true; if t.state != "run" { t.state = "cancel"; waste(t) }; t.task?.cancel() } }; tell(true) }
    public func pause(_ id: Int) { lock.withLock { for t in list where (id < 0 || t.id == id) && t.busy { t.held = true; if t.state == "wait" { t.state = "hold" }; t.task?.cancel() } }; tell(true) }
    public func resume(_ id: Int) { lock.withLock { for t in list where (id < 0 || t.id == id) && t.state == "hold" { start(t) } } }
    public func retry(_ id: Int) { lock.withLock { if let t = find(id), !t.busy { start(t) } } }
    public func revive() { lock.withLock { for t in list where t.state == "err" && ["net", "timeout", "refused", "host", "busy"].contains(t.error) { start(t) } } }
    public func clear() { lock.withLock { list.removeAll { t in if t.busy || t.state == "hold" { return false }; if t.state == "err" { waste(t) }; return true } }; tell(true) }
    /// The person has left this NAS: what is under way stops, what was fetched to look at goes away.
    public func forget(_ nas: String) async {
        let l: [Task<Void, Never>] = lock.withLock { list.filter { $0.nas == nas }.compactMap { t in let runs = t.state == "run"; if t.busy || t.state == "hold" { t.off = true; if t.state != "run" { t.state = "cancel" } }; t.task?.cancel(); return runs ? t.task : nil } }
        for t in l { await t.value }
        lock.withLock { for t in list where t.nas == nas { waste(t) }; list.removeAll { $0.nas == nas } }; try? FileManager.default.removeItem(at: lend.appendingPathComponent(nas)); tell(true)
    }
    private func waste(_ t: Item) { if let w = t.work { try? FileManager.default.removeItem(at: w.deletingLastPathComponent()) }; t.work = nil; t.mark = nil; t.done = 0 }
    private func tell(_ at: Bool) { let go: Bool = lock.withLock { if !at, now() - said < 250 { return false }; said = now(); return true }; if go { changed() } }

    private func start(_ t: Item) {
        t.state = "wait"; t.error = ""; t.held = false; t.off = false; t.turn += 1; let before = t.task, mine = t.turn
        t.task = Task.detached { [self] in
            await before?.value
            await gate.pass {
                guard lock.withLock({ if t.state != "wait" || t.turn != mine { return false }; t.state = "run"; return true }) else { return }
                tell(true); var end = "ok", why = ""
                do { try await patient(t) } catch { end = t.off ? "cancel" : t.held ? "hold" : "err"; if end == "err" { why = Errors.of(error) } }
                lock.withLock { t.state = end; t.error = why; if end == "ok", t.size > 0 { t.done = t.size }; if end == "cancel" { waste(t) } }
                tell(true); if end == "ok" { ready(t) }
            }
        }
        tell(true)
    }
    /// A connection that broke off is taken up again by itself, other faults are not.
    private func patient(_ t: Item) async throws {
        var i = 0, was: Int64 = 0
        while true {
            do { return try await fetch(t) } catch {
                if t.done > was + 4 << 20 { was = t.done; i = 0 } // it does move, so the patience starts anew
                if t.off || t.held || Task.isCancelled || i == 3 || !["net", "timeout", "refused", "host", "busy"].contains(Errors.of(error)) { throw error }
                t.error = "again"; tell(true); try await nap([3000, 10000, 30000][i]); t.error = ""; i += 1
            }
        }
    }
    private func fetch(_ t: Item) async throws {
        let fm = FileManager.default, s = try store.syno(t.nas), name = cleanName(t.name) + (t.dir ? ".zip" : "")
        if t.work == nil || !fm.fileExists(atPath: t.work!.deletingLastPathComponent().path) {
            let d = lend.appendingPathComponent(t.nas).appendingPathComponent(UUID().uuidString); try fm.createDirectory(at: d, withIntermediateDirectories: true); t.work = d.appendingPathComponent(name); t.mark = nil
        }
        var mark = t.mark; defer { t.mark = mark }; let f = t.work!, at: (Int64) -> Void = { t.done = $0; self.tell(false) }
        if let sp = t.space { try await s.fetch(sp + ".Download", 1, try Syno.photo(t.unit, t.key), to: f, size: t.size, mark: &mark, at: at) }
        else { try await s.fetch("SYNO.FileStation.Download", 2, Syno.file(t.path), to: f, size: t.size, mark: &mark, at: at) }
        if t.kind == "down" {
            try fm.createDirectory(at: keep, withIntermediateDirectories: true); let c = name.cut; var to = keep.appendingPathComponent(name), n = 1
            while fm.fileExists(atPath: to.path) { n += 1; to = keep.appendingPathComponent("\(c.stem) (\(n))\(c.ext)") }
            try fm.moveItem(at: f, to: to); try? fm.removeItem(at: f.deletingLastPathComponent()); t.result = to
        } else { t.result = f }
        t.work = nil
    }
}
