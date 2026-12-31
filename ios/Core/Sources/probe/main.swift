// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
// The core against the pretend NAS of test/mock_dsm.py: swift run probe http://127.0.0.1:5900 [http://127.0.0.1:5899, a server that sends elsewhere]
import Foundation
import PolkaCore

setvbuf(stdout, nil, _IONBF, 0)
var bad = 0
func ck(_ ok: Bool, _ what: String) { print((ok ? "PASS " : "FAIL ") + what); if !ok { bad += 1 } }
func fault(_ f: () async throws -> Void) async -> String { do { try await f(); return "" } catch { return Errors.of(error) } }
final class Box: Vault, @unchecked Sendable { var d: [String: Data] = [:], broken = false; func get(_ k: String) throws -> Data? { if broken { throw Fault("STORAGE") }; return d[k] }; func set(_ k: String, _ v: Data?) throws { d[k] = v } }

let at = CommandLine.arguments[1], pass = "p&ss=ё", box = Box(), st = Store(box), tmp = FileManager.default.temporaryDirectory.appendingPathComponent("probe-" + UUID().uuidString)

// words
ck(Json.text("a\"b\n") == "\"a\\\"b\\n\"" && Json.text(nil) == "null" && Json.text(true) == "true" && Json.text(["a": NSNull()]) == "{\"a\":null}" && Json.text(Double.nan) == "null", "values become JSON, never bare words")
ck((Json.parse("{\"a\":true,\"b\":1}") as? Obj).map { $0.bool("a") && $0.int("b") == 1 && Json.text(["a": $0["a"]!]) == "{\"a\":true}" } == true, "true stays true")
for (a, b) in [("../../x", ".._.._x"), ("..", "_"), ("a/b\\c:d", "a_b_c_d"), ("", "_"), ("a\u{0}b\n", "a_b_"), ("Смета 1.xlsx", "Смета 1.xlsx")] { ck(cleanName(a) == b, "a safe name: \(b)") }
for p in ["/../Info.plist", "/lang/en.json", "/%2e%2e/a.js", "/a/../b.js", "//a.js", "/.js", "/a.js/..", "/a.txt", ""] { ck(assetName(p) == nil, "not a page: \(p)") }
ck(assetName("/app.js")?.mime == "text/javascript" && assetName("/addon-fit.js") != nil && assetName("/index.html") != nil, "pages")
ck(Say.pick(saved: "", phone: "de-DE", have: ["en"]) == "en" && Say.pick(saved: "", phone: "kk", have: ["en"]) == "ru" && Say.pick(saved: "ru", phone: "en", have: ["en"]) == "ru", "the language")
ck(Net.fingerprint(Data()).hasPrefix("E3:B0:C4"), "a fingerprint as Android writes it")
ck((try? Text.read(Data("a\r\nb\r\n".utf8)))?.bool("crlf") == true && (try? Text.read(Data("a\r\nb\n".utf8))) == nil, "a text and its line ends")
#if canImport(CryptoKit) // Foundation on Linux does not know this encoding
ck((try? Text.read(Data([0xCF, 0xF0, 0xE8])))?.str("text") == "При", "an old Russian text")
#endif
ck((try? Text.read(Data([1, 0]))) == nil, "not a text")

// signing in
ck(await Where.look(at) == "ok", "DSM is found before any password")
ck(await fault { try await st.login(url: at, user: "anna", pass: "wrong", otp: "", keep: true, pin: nil) } == "auth:400", "a wrong password")
ck(try st.open().isEmpty, "and nothing is kept of it")
ck(await fault { try await st.login(url: at, user: "otp", pass: pass, otp: "", keep: true, pin: nil) } == "auth:403", "a second factor is asked for")
let two = try await st.login(url: at, user: "otp", pass: pass, otp: "123456", keep: true, pin: nil)
ck(try st.find(two)?.str("device") == "DEV", "the phone is remembered"); ck(await fault { try await st.login(url: at, user: "otp", pass: pass, otp: "", keep: true, pin: nil) } == "", "and needs no code again")
let id = try await st.login(url: at, user: "anna", pass: pass, otp: "", keep: true, pin: nil)
ck(st.current == id, "signed in"); let seen = Json.text(try st.open()); ck(!seen.contains("p&ss") && !seen.contains("DEV") && seen.contains("anna"), "the page is told no secrets")

// calls
let s = try st.syno(id), shares = try await s.call("SYNO.FileStation.List", 2, "list_share"); ck((shares.arr("shares") ?? []).count > 3, "shared folders")
ck(await fault { _ = try await s.call("SYNO.No.Such", 1, "get") } == "dsm:102", "an unknown API")
ck(await fault { _ = try await s.safely { try await s.call("SYNO.FileStation.List", 2, "list_share") } } == "plain", "a secret does not go over plain http")
_ = try await st.login(url: at, user: "otp", pass: pass, otp: "", keep: true, pin: nil) // the pretend NAS keeps one session, so the first is over now
try await withThrowingTaskGroup(of: Int.self) { g in for _ in 0..<8 { g.addTask { (try await s.call("SYNO.FileStation.List", 2, "list_share").arr("shares") ?? []).count } }; for try await n in g { ck(n > 3, "eight at once") } }
ck(true, "a session that is over is opened again, by eight at once")

// files
let dir = "/Документы", th = tmp.appendingPathComponent("th"), pic = try await Thumbs.get(s, th, nil, "small", "1", dir + "/IMG_2041.jpg"); ck(try pic.count > 500 && (FileManager.default.contentsOfDirectory(atPath: th.path)).count == 1, "a preview, and it is kept")
let tr = Transfers(st, keep: tmp.appendingPathComponent("keep"), lend: tmp.appendingPathComponent("lend")), files = (try await s.call("SYNO.FileStation.List", 2, "list", ["folder_path": Json.quote(dir), "additional": "[\"size\"]"]).arr("files") ?? []).compactMap { $0 as? Obj }
func run(_ kind: String, _ o: Obj) async throws -> Transfers.Item { let t = Transfers.Item(kind: kind, nas: id, spec: o); tr.add(t); for _ in 0..<300 { if ["ok", "err", "cancel"].contains(t.state) { break }; try await nap(100) }; return t }
ck(files.count > 5, "a folder")
let one = try await run("down", ["name": "../../x.txt", "path": dir + "/заметки.txt"]); ck(one.state == "ok" && one.result?.deletingLastPathComponent().lastPathComponent == "keep", "a download stays in its folder: \(one.state) \(one.error)")
let more = try await run("down", ["name": "../../x.txt", "path": dir + "/заметки.txt"]); ck(more.result?.lastPathComponent == ".._.._x (2).txt", "and does not take the place of another")
let lent = try await run("open", ["name": "заметки.txt", "path": dir + "/заметки.txt"]); ck(lent.result?.path.contains(id) == true, "a copy to look at")
let zip = try await run("down", ["name": "Дача", "path": dir + "/Дача", "dir": true]); ck(zip.state == "ok" && zip.result?.pathExtension == "zip", "a folder comes as an archive: \(zip.error)")
let brk = try await run("down", ["name": "brk.bin", "path": "/backup/brk.bin", "size": 3_072_000]), whole = (try? brk.result.map { try Data(contentsOf: $0) }) ?? nil; ck(whole?.count == 3_072_000 && whole == Data((0..<12000).flatMap { _ in 0...UInt8.max }), "a line broken in the middle: the rest is fetched: \(brk.state) \(brk.error) \(whole?.count ?? 0)")
ck(tr.json.int("active") == 0 && tr.json.int("total") == 5, "the list of transfers")

// three at once: two run, the third waits
let q = (0..<3).map { _ in Transfers.Item(kind: "open", nas: id, spec: ["name": "slow.bin", "path": "/backup/slow.bin", "size": 1_000_000]) }; q.forEach { tr.add($0) }; try await nap(500)
let third = q.first { $0.state == "wait" }; ck(third != nil && q.filter { $0.state == "run" }.count == 2, "two at a time"); if let t = third { tr.pause(t.id); ck(t.state == "hold", "a waiting one is held"); tr.resume(t.id); for _ in 0..<150 { if ["ok", "err"].contains(t.state) { break }; try await nap(100) }; ck(t.state == "ok", "and goes on afterwards: \(t.state) \(t.error)") }
let far = (0..<2).map { _ in Transfers.Item(kind: "open", nas: id, spec: ["name": "slow.bin", "path": "/backup/slow.bin", "size": 1_000_000]) }, near = Transfers.Item(kind: "open", nas: two, spec: ["name": "a.txt", "path": dir + "/заметки.txt"])
far.forEach { tr.add($0) }; try await nap(300); tr.add(near); try await nap(100); let t0 = now(); await tr.forget(two); ck(now() - t0 < 700, "leaving one NAS does not wait for the downloads of another: \(now() - t0) ms"); tr.cancel(-1)

// another server that sends the client elsewhere
if CommandLine.arguments.count > 2 { let r = await fault { try await Store(Box()).login(url: CommandLine.arguments[2], user: "anna", pass: pass, otp: "", keep: true, pin: nil) }; ck(r.hasPrefix("redirect:"), "a redirect is not followed: \(r)") }
ck(await fault { try await Syno(base: "http://127.0.0.1:1", user: "", pass: "").greet() } == "refused", "nobody there"); 

// one that was closed while somebody still used it
do { let c = Syno(base: at, user: "anna", pass: pass); try await c.greet(); c.close(); ck(await fault { try await c.greet() } == "net", "a closed session answers with a fault") }

// leaving
await tr.forget(id); let gone = try st.forget(id); await gone?.logout(); ck(!FileManager.default.fileExists(atPath: lent.result!.path) && one.result.map { FileManager.default.fileExists(atPath: $0.path) } == true, "what was fetched to look at is gone, downloads stay")
ck(await fault { _ = try st.syno(id) } == "auth:400" && !String(decoding: box.d["list"]!, as: UTF8.self).contains("p&ss=ё\",\"url\":\"\(at)\",\"user\":\"anna"), "the password is gone"); ck(try st.find(id)?["pass"] == nil, "from the vault too")
box.broken = true; let kept = box.d["list"]; ck(await fault { try st.set(id, "name", "x") } != "" && box.d["list"] == kept, "a vault that does not answer is not taken for an empty one")
try? FileManager.default.removeItem(at: tmp)
print(bad == 0 ? "core: all right" : "core: \(bad) FAILED"); exit(bad == 0 ? 0 : 1)
