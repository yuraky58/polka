// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;

/** The console of an LXC container as the web page of Proxmox opens it: a ticket for one console, then a WebSocket on the same port. What is typed goes as "0:length:text", the size as "1:columns:rows:", and "2" says that somebody is there. Only over https. No Android classes here. */
final class PveTty implements Tty {
    static int BEAT = 25000; private final Inside.Talk t; private volatile boolean closing; private final Timer beat = new Timer("pve console", true);
    /** path: with the ticket in it, hello: the account and the same ticket, which the console itself checks once more. */
    PveTty(Syno.Line l, String origin, String path, String hello, int cols, int rows, final Ssh.Out out) throws IOException {
        t = new Inside.Talk(l, origin, path); boolean ok = false; final byte[] first;
        try { t.send(2, (hello + "\n").getBytes("UTF-8")); byte[] b = new byte[0]; while (b.length < 2) { byte[] n; try { n = t.raw(); } catch (EOFException e) { throw new IOException("PVE console"); } int at = b.length; b = Arrays.copyOf(b, at + n.length); System.arraycopy(n, 0, b, at, n.length); } if (b[0] != 'O' || b[1] != 'K') throw new IOException("PVE console"); first = Arrays.copyOfRange(b, 2, b.length); size(cols, rows); t.calm(); ok = true; } finally { if (!ok) close(); }
        beat.schedule(new TimerTask() { public void run() { try { t.send(2, new byte[] { '2' }); t.send(9, new byte[0]); if (t.dead()) t.close(); } catch (Throwable e) { t.close(); } } }, BEAT, BEAT);
        new Thread("pve console") { public void run() { String why = "net"; Text x = new Text();
            try { for (byte[] d = first; ; d = t.raw()) { String s = x.more(d); if (s.length() > 0) out.text(s); } } catch (EOFException e) { why = ""; } catch (IOException e) { } catch (InterruptedException e) { why = ""; }
            if (closing) why = ""; close(); out.closed(why); } }.start();
    }
    /** A letter may be cut in two by the end of a message. */
    static final class Text { private final CharsetDecoder c = Charset.forName("UTF-8").newDecoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE); private byte[] rest = new byte[0];
        String more(byte[] d) { ByteBuffer b = ByteBuffer.allocate(rest.length + d.length); b.put(rest).put(d); b.flip(); CharBuffer o = CharBuffer.allocate(b.remaining() + 1); c.reset(); c.decode(b, o, false); rest = new byte[b.remaining()]; b.get(rest); o.flip(); return o.toString(); } }
    /** In pieces: a long text that was pasted must not exceed what the server takes in one message. */
    @Override public void write(String s) throws IOException { byte[] b = s.getBytes("UTF-8"); for (int i = 0; i < b.length; i += 16384) { int n = Math.min(16384, b.length - i); byte[] h = ("0:" + n + ":").getBytes("US-ASCII"), m = Arrays.copyOf(h, h.length + n); System.arraycopy(b, i, m, h.length, n); t.send(2, m); } }
    @Override public void size(int cols, int rows) throws IOException { if (cols > 0 && rows > 0) t.send(2, ("1:" + cols + ":" + rows + ":").getBytes("US-ASCII")); }
    @Override public void close() { if (closing) return; closing = true; beat.cancel(); t.close(); }
}
