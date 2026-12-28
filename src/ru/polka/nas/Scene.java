// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;

/** The place on the screen where the decoder of the phone draws the live picture of a camera. It lies over the page exactly where the page keeps a place for it, and hides whenever the page says that something covers that place. Everything but surface() and size() runs on the main thread. */
final class Scene implements TextureView.SurfaceTextureListener {
    private static final float FAR = 100000f;
    private final FrameLayout root; private final Handler main = new Handler(Looper.getMainLooper()); private FrameLayout box; private TextureView view; private SurfaceTexture kept; private volatile Surface surf; private int id, no, vw, vh; private boolean shown, locked; private int[] r = new int[12];
    Scene(FrameLayout root) { this.root = root; }
    void open(int id) { close(); this.id = id; no = 0; Context c = root.getContext(); box = new FrameLayout(c); box.setTranslationX(FAR); box.setClipToOutline(true); box.setClipChildren(false); view = new TextureView(c); view.setSurfaceTextureListener(this); box.addView(view, new FrameLayout.LayoutParams(1, 1)); if (locked) box.setVisibility(View.INVISIBLE); root.addView(box, new FrameLayout.LayoutParams(1, 1)); place(); }
    void close(int id) { if (id == this.id) close(); }
    void close() { id = 0; shown = false; vw = vh = 0; r = new int[12]; Surface s = surf; surf = null; if (box != null) { view.setSurfaceTextureListener(null); root.removeView(box); box = null; view = null; } if (s != null) s.release(); if (kept != null) { kept.release(); kept = null; } }
    /** In pixels: the part of the page that may be covered, the whole place of the picture, whether nothing lies over it, how round its corners are, whether it is turned on its side, and how much and where to it is enlarged by the fingers (thousandths, pixels). */
    void move(int id, int no, int[] to) { if (id != this.id || box == null || no < this.no) return; this.no = no; r = to; shown = to[6] == 1; place(); }
    void cover(boolean on) { locked = on; if (box != null) box.setVisibility(on ? View.INVISIBLE : View.VISIBLE); }
    /** Where to draw, or null if there is no such place now. */
    Surface surface() { for (int i = 0; i < 20 && surf == null && id != 0; i++) try { Thread.sleep(50); } catch (InterruptedException e) { return null; } return surf; }
    void size(final int w, final int h) { main.post(new Runnable() { public void run() { if (box == null || w == vw && h == vh || w <= 0 || h <= 0) return; vw = w; vh = h; place(); } }); }
    private void place() {
        if (box == null) return; final boolean side = r[8] == 1; final int cw = Math.max(1, r[2]), ch = Math.max(1, r[3]), top = side ? 0 : r[4] - r[1], fh = side ? ch : Math.max(1, r[5]), round = r[7];
        FrameLayout.LayoutParams b = (FrameLayout.LayoutParams) box.getLayoutParams(); b.gravity = Gravity.TOP | Gravity.LEFT; b.leftMargin = r[0]; b.topMargin = r[1]; b.width = cw; b.height = ch; box.setLayoutParams(b);
        int aw = side ? ch : cw, ah = side ? cw : fh; double k = vw > 0 ? Math.min((double) aw / vw, (double) ah / vh) : 0; int w = vw > 0 ? Math.max(1, (int) Math.round(vw * k)) : aw, h = vw > 0 ? Math.max(1, (int) Math.round(vh * k)) : ah;
        FrameLayout.LayoutParams v = (FrameLayout.LayoutParams) view.getLayoutParams(); v.gravity = Gravity.TOP | Gravity.LEFT; v.width = w; v.height = h; v.leftMargin = (cw - w) / 2; v.topMargin = top + (fh - h) / 2; view.setLayoutParams(v); view.setPivotX(w / 2f); view.setPivotY(h / 2f); view.setRotation(side ? 90 : 0); float z = r[9] > 1000 ? r[9] / 1000f : 1; view.setScaleX(z); view.setScaleY(z); view.setTranslationX(z > 1 ? r[10] : 0); view.setTranslationY(z > 1 ? r[11] : 0); box.setTranslationX(shown ? 0f : FAR);
        box.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View x, Outline o) { o.setRoundRect(0, top, cw, top + fh, round); } });
    }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture t, int w, int h) { if (kept != null && view != null) { if (kept != t) view.setSurfaceTexture(kept); return; } kept = t; surf = new Surface(t); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) { }
    /** Kept while the page is open: the decoder goes on drawing on it when the app comes back. */
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) { return t != kept; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture t) { }
}
