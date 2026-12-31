// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
#if canImport(Security)
import Security
#endif

public struct Ask {
    public var method = "GET", url: String, headers: [String: String] = [:], body: Data?, file: URL?
    /// Seconds without a single byte.
    public var wait: Double = 60
    /// The home address: its certificate is judged by other rules.
    public var home = false
    public var sent: ((Int64) -> Void)?
    public init(_ url: String) { self.url = url }
}

/// An answer whose body comes piece by piece. When nobody takes the pieces, the connection is held back.
public final class Answer: @unchecked Sendable {
    public fileprivate(set) var status = 0
    fileprivate var head: HTTPURLResponse?
    fileprivate weak var task: URLSessionTask?
    private let lock = NSLock(); private var parts: [Data] = [], size = 0, over = false, fault: Error?, held = false
    private var reader: CheckedContinuation<Data?, Error>?
    fileprivate var opening: CheckedContinuation<Answer, Error>?
    fileprivate var badFp: String?, sent: ((Int64) -> Void)?, home = false

    public func header(_ n: String) -> String? { head?.value(forHTTPHeaderField: n) }
    public var length: Int64? { header("Content-Length").flatMap { Int64($0.trimmingCharacters(in: .whitespaces)) } }
    public var cookies: [String] { guard let h = head, let u = h.url else { return [] }
        var f: [String: String] = [:]; for (k, v) in h.allHeaderFields { f[String(describing: k)] = String(describing: v) }
        return HTTPCookie.cookies(withResponseHeaderFields: f, for: u).map { $0.name + "=" + $0.value } }

    fileprivate func push(_ d: Data) {
        lock.lock()
        if let r = reader { reader = nil; lock.unlock(); r.resume(returning: d); return }
        parts.append(d); size += d.count
        if size > 4 << 20, !held { held = true; task?.suspend() }
        lock.unlock()
    }
    fileprivate func finish(_ e: Error?) {
        lock.lock(); over = true; fault = e; let r = reader, o = opening; reader = nil; opening = nil; lock.unlock()
        if let o { o.resume(throwing: e ?? URLError(.badServerResponse)) } else if let r { if let e { r.resume(throwing: e) } else { r.resume(returning: nil) } }
    }
    fileprivate func open(_ h: HTTPURLResponse) { lock.lock(); head = h; status = h.statusCode; let o = opening; opening = nil; lock.unlock(); o?.resume(returning: self) }
    fileprivate func begin(_ c: CheckedContinuation<Answer, Error>) { lock.lock(); opening = c; lock.unlock() }

    /// The next piece, nil after the last one.
    public func next() async throws -> Data? {
        try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { (c: CheckedContinuation<Data?, Error>) in
                lock.lock()
                if !parts.isEmpty { let d = parts.removeFirst(); size -= d.count; if held, size < 1 << 20 { held = false; task?.resume() }; lock.unlock(); c.resume(returning: d); return }
                if over { let e = fault; lock.unlock(); if let e { c.resume(throwing: e) } else { c.resume(returning: nil) }; return }
                reader = c; lock.unlock()
            }
        } onCancel: { drop() }
    }
    public func all(_ most: Int = 64 << 20, _ word: String = "BIG") async throws -> Data {
        var r = Data(); while let d = try await next() { r.append(d); if r.count > most { drop(); throw Fault(word) } }; return r
    }
    /// Must be called when the rest is not wanted.
    public func drop() { task?.cancel() }
}

/// One set of connections with its own opinion about certificates. Cookies, caches and redirects are off: nothing secret is ever sent on to another address.
public final class Net: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    #if canImport(Security)
    /// host, whether it is the home address, the chain and the fingerprint of its first certificate
    public typealias Judge = (String, Bool, SecTrust, String) -> Bool
    public var judge: Judge = { _, _, t, _ in SecTrustEvaluateWithError(t, nil) }
    #endif
    private var session: URLSession!; private let lock = NSLock(); private var live: [Int: Answer] = [:], closed = false
    @Guarded private var lastBad: (host: String, fp: String, at: Int64)?

    public override init() {
        super.init(); let c = URLSessionConfiguration.ephemeral
        c.httpCookieStorage = nil; c.httpShouldSetCookies = false; c.urlCache = nil; c.requestCachePolicy = .reloadIgnoringLocalCacheData; c.urlCredentialStorage = nil
        #if canImport(Security)
        c.tlsMinimumSupportedProtocolVersion = .TLSv12
        #endif
        c.httpMaximumConnectionsPerHost = 12; c.timeoutIntervalForResource = 7 * 86400
        let q = OperationQueue(); q.maxConcurrentOperationCount = 1
        session = URLSession(configuration: c, delegate: self, delegateQueue: q)
    }
    public func close() { lock.withLock { closed = true }; session.finishTasksAndInvalidate() }
    /// Requests left on a network that is gone would wait for a minute.
    public func dropAll() { lock.lock(); let l = Array(live.values); lock.unlock(); l.forEach { $0.drop() } }

    /// Does the phone have a network at all? Set by the app.
    @Guarded public static var online: () -> Bool = { false }
    /// How often to ask again while iOS shows its question about the local network. None after it has been in vain.
    @Guarded public static var patience = 40
    /// Requests under way, to be dropped when it turns out that their connections are dead.
    public var underWay: [Answer] { lock.withLock { Array(live.values) } }

    public func send(_ a: Ask) async throws -> Answer {
        var n = 0
        while true {
            do { let r = try await once(a); Net.patience = 40; return r }
            // "Not connected" while there is a network: the person has not yet answered the question about the local network. Nothing has been sent.
            catch let e as URLError where e.code == .notConnectedToInternet && Net.online() { n += 1; if n > Net.patience { Net.patience = 0; throw e }; try await nap(500) }
        }
    }
    private func once(_ a: Ask) async throws -> Answer {
        guard let u = URL(string: a.url) else { throw URLError(.badURL) }
        var r = URLRequest(url: u); r.httpMethod = a.method; r.timeoutInterval = a.wait; r.httpShouldHandleCookies = false
        for (k, v) in a.headers { r.setValue(v, forHTTPHeaderField: k) }
        let ans = Answer(); ans.sent = a.sent; ans.home = a.home
        let t: URLSessionTask = try lock.withLock {
            if closed { throw Halt() } // the person has left this NAS meanwhile; a task made now would end the app
            let t: URLSessionTask = if let f = a.file { session.uploadTask(with: r, fromFile: f) } else if let b = a.body { session.uploadTask(with: r, from: b) } else { session.dataTask(with: r) }
            ans.task = t; live[t.taskIdentifier] = ans; return t
        }
        do {
            return try await withTaskCancellationHandler {
                try await withCheckedThrowingContinuation { c in ans.begin(c); t.resume() }
            } onCancel: { t.cancel() }
        } catch let e as URLError {
            if e.code == .cancelled, ans.badFp == nil { if Task.isCancelled { throw Halt() }; throw URLError(.networkConnectionLost) }
            if let f = ans.badFp { throw CertError(f) }
            if Errors.of(e) == "tls", let b = lastBad, b.host == u.host, now() - b.at < 5000 { throw CertError(b.fp) } // several requests shared the connection that was refused
            throw e
        }
    }
    private func ans(_ t: URLSessionTask) -> Answer? { lock.lock(); defer { lock.unlock() }; return live[t.taskIdentifier] }

    public func urlSession(_ s: URLSession, task: URLSessionTask, willPerformHTTPRedirection r: HTTPURLResponse, newRequest: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) { completionHandler(nil) }
    public func urlSession(_ s: URLSession, dataTask: URLSessionDataTask, didReceive r: URLResponse, completionHandler: @escaping (URLSession.ResponseDisposition) -> Void) {
        if let h = r as? HTTPURLResponse { ans(dataTask)?.open(h) }; completionHandler(.allow)
    }
    public func urlSession(_ s: URLSession, dataTask: URLSessionDataTask, didReceive d: Data) { ans(dataTask)?.push(d) }
    public func urlSession(_ s: URLSession, task: URLSessionTask, didSendBodyData n: Int64, totalBytesSent: Int64, totalBytesExpectedToSend: Int64) { ans(task)?.sent?(totalBytesSent) }
    public func urlSession(_ s: URLSession, task: URLSessionTask, didCompleteWithError e: Error?) {
        let a = ans(task); lock.lock(); live[task.taskIdentifier] = nil; lock.unlock(); a?.finish(e)
    }
    #if canImport(Security)
    public func urlSession(_ s: URLSession, task: URLSessionTask, didReceive c: URLAuthenticationChallenge, completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void) {
        guard c.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust, let t = c.protectionSpace.serverTrust,
              let l = (SecTrustCopyCertificateChain(t) as? [SecCertificate])?.first else { return completionHandler(c.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust ? .cancelAuthenticationChallenge : .performDefaultHandling, nil) }
        let fp = Net.fingerprint(SecCertificateCopyData(l) as Data), a = ans(task)
        if judge(c.protectionSpace.host, a?.home ?? false, t, fp) { completionHandler(.useCredential, URLCredential(trust: t)) }
        else { a?.badFp = fp; lastBad = (c.protectionSpace.host, fp, now()); completionHandler(.cancelAuthenticationChallenge, nil) }
    }
    #endif
    public static func fingerprint(_ der: Data) -> String {
        let h = Array(Hash.hex(.sha256, der).uppercased()); return stride(from: 0, to: h.count, by: 2).map { String(h[$0...($0 + 1)]) }.joined(separator: ":")
    }
    /// For addresses that are not a NAS: the usual rules of the system.
    public static let plain = Net()
}

/// The host, the port and the scheme of an address.
public func hostOf(_ u: String) -> String { URLComponents(string: u)?.host ?? u }
