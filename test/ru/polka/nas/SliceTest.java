// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
public class SliceTest { static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  /* turned by brute force and compared point by point */
  static int[][] turn(int[][] a) { int h = a.length, w = a[0].length; int[][] r = new int[w][h]; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) r[x][h - 1 - y] = a[y][x]; return r; }
  static int[][] cut(int[][] a, int l, int t, int r, int b) { int[][] o = new int[b - t][r - l]; for (int y = t; y < b; y++) for (int x = l; x < r; x++) o[y - t][x - l] = a[y][x]; return o; }
  public static void main(String[] q) { int rw = 7, rh = 5; int[][] raw = new int[rh][rw]; for (int y = 0; y < rh; y++) for (int x = 0; x < rw; x++) raw[y][x] = y * 10 + x;
    int[][] up = raw; for (int t = 0; t < 360; t += 90) { boolean all = true; int W = up[0].length, H = up.length; for (int x = 0; x < W; x++) for (int y = 0; y < H; y++) for (int w = 1; x + w <= W; w++) for (int h = 1; y + h <= H; h++) { int[] r = Slice.raw(t, rw, rh, x, y, w, h); int[][] c = cut(raw, r[0], r[1], r[2], r[3]); for (int i = 0; i < t; i += 90) c = turn(c); if (!java.util.Arrays.deepEquals(c, cut(up, x, y, x + w, y + h))) all = false; } ok(all, "parts of a picture turned by " + t); up = turn(up); }
    int[] r = Slice.raw(90, 7, 5, -3, 100, 999, 999); ok(r[0] >= 0 && r[1] >= 0 && r[2] <= 7 && r[3] <= 5 && r[0] < r[2] && r[1] < r[3], "never outside of the file"); ok(Slice.step(8160, 2251) == 2 && Slice.step(4080, 2251) == 1 && Slice.step(16320, 2251) == 4 && Slice.step(100, 0) == 1, "how much smaller"); ok(Slice.turn(6) == 90 && Slice.turn(0) == 0 && Slice.turn(5) == -1 && Slice.turn(77) == 0, "what the camera wrote"); } }
