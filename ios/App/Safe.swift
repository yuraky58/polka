// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import Foundation
import Security

/// The Keychain of this very phone: nothing goes to iCloud or into a backup that another device could read.
struct Safe: Vault {
    private static let service = "ru.polka.ios"
    private func key(_ k: String) -> [String: Any] { [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: Safe.service, kSecAttrAccount as String: k, kSecAttrSynchronizable as String: false] }
    func get(_ k: String) throws -> Data? {
        var q = key(k), r: CFTypeRef?; q[kSecReturnData as String] = true; q[kSecMatchLimit as String] = kSecMatchLimitOne
        let st = SecItemCopyMatching(q as CFDictionary, &r); if st == errSecItemNotFound { return nil }
        guard st == errSecSuccess, let d = r as? Data else { throw Fault("lock") }; return d // locked phone: not the same as empty
    }
    func set(_ k: String, _ v: Data?) throws {
        guard let v else { let st = SecItemDelete(key(k) as CFDictionary); if st != errSecSuccess && st != errSecItemNotFound { throw Fault("STORAGE") }; return }
        var st = SecItemUpdate(key(k) as CFDictionary, [kSecValueData as String: v] as CFDictionary)
        if st == errSecItemNotFound { st = SecItemAdd(key(k).merging([kSecValueData as String: v, kSecAttrAccessible as String: kSecAttrAccessibleWhenUnlockedThisDeviceOnly]) { a, _ in a } as CFDictionary, nil) }
        if st != errSecSuccess { throw Fault("STORAGE") }
    }
    /// The Keychain outlives the app: what an earlier installation has left is erased before anything is read. The mark lies in the folder of the app, which goes away with it.
    static func fresh(_ mark: URL) {
        let fm = FileManager.default; if fm.fileExists(atPath: mark.path) { return }
        let st = SecItemDelete([kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service] as CFDictionary)
        guard st == errSecSuccess || st == errSecItemNotFound else { return }
        try? fm.createDirectory(at: mark.deletingLastPathComponent(), withIntermediateDirectories: true); fm.createFile(atPath: mark.path, contents: Data())
    }
}
