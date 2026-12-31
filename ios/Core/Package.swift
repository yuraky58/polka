// swift-tools-version:5.9
// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
import PackageDescription

let package = Package(
    name: "PolkaCore",
    platforms: [.iOS(.v16), .macOS(.v13)],
    products: [.library(name: "PolkaCore", targets: ["PolkaCore"])],
    targets: [
        .target(name: "PolkaCore"),
        .executableTarget(name: "probe", dependencies: ["PolkaCore"]),
    ]
)
