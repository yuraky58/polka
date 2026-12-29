// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

/** Where a part of an upright picture lies in the file, whose rows may run sideways. No Android here. */
final class Slice {
    /** The turn, clockwise, that makes a picture upright; -1: mirrored, which cameras do not write. */
    static int turn(int exif) { return exif <= 1 || exif > 8 ? 0 : exif == 6 ? 90 : exif == 3 ? 180 : exif == 8 ? 270 : -1; }
    /** rw, rh: the size in the file; x, y, w, h: the part of the upright picture. Gives left, top, right, bottom in the file, never outside of it. */
    static int[] raw(int turn, int rw, int rh, int x, int y, int w, int h) {
        int W = turn % 180 == 0 ? rw : rh, H = turn % 180 == 0 ? rh : rw; x = Math.max(0, Math.min(W - 1, x)); y = Math.max(0, Math.min(H - 1, y)); w = Math.max(1, Math.min(W - x, w)); h = Math.max(1, Math.min(H - y, h));
        return turn == 90 ? new int[] { y, rh - x - w, y + h, rh - x } : turn == 180 ? new int[] { rw - x - w, rh - y - h, rw - x, rh - y } : turn == 270 ? new int[] { rw - y - h, x, rw - y, x + w } : new int[] { x, y, x + w, y + h };
    }
    /** The largest power of two that still leaves at least out points of w. */
    static int step(int w, int out) { int s = 1; while (out > 0 && w / (s * 2) >= out) s *= 2; return s; }
}
