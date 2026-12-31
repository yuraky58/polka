// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import UIKit

@main final class App: UIResponder, UIApplicationDelegate {
    func application(_ a: UIApplication, didFinishLaunchingWithOptions o: [UIApplication.LaunchOptionsKey: Any]?) -> Bool { _ = Home.it; return true }
}

@objc(Scene) final class Scene: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?; private var cover: UIWindow?
    func scene(_ s: UIScene, willConnectTo _: UISceneSession, options _: UIScene.ConnectionOptions) {
        guard let s = s as? UIWindowScene else { return }
        let w = UIWindow(windowScene: s); w.rootViewController = Page(); w.makeKeyAndVisible(); window = w
    }
    /// The picture that iOS takes for the app switcher must not show files and addresses.
    func sceneDidEnterBackground(_ s: UIScene) {
        guard cover == nil, let s = s as? UIWindowScene else { return }
        let w = UIWindow(windowScene: s), c = UIViewController(); c.view.backgroundColor = UIColor(named: "Ground"); w.windowLevel = .alert + 1; w.rootViewController = c; w.isHidden = false; w.layoutIfNeeded(); cover = w
    }
    func sceneWillEnterForeground(_ s: UIScene) { cover?.isHidden = true; cover = nil; Net.patience = 40; Home.it.page?.awake(); Home.it.transfers.revive() }
}
