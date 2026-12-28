// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import org.json.*;

/** A text file for the editor, written back the way it came: same encoding, same mark at the start, same line ends. Pure Java. */
final class Text {
    static JSONObject read(byte[] b) throws IOException, JSONException {
        boolean bom = b.length > 2 && (b[0] & 255) == 0xEF && (b[1] & 255) == 0xBB && (b[2] & 255) == 0xBF; String enc = "UTF-8", s;
        for (int i = 0; i < b.length && i < 8192; i++) if (b[i] == 0) throw new IOException("BINARY");
        try { s = decode(b, bom ? 3 : 0, "UTF-8"); } catch (CharacterCodingException e) { enc = "windows-1251"; try { s = decode(b, 0, enc); } catch (CharacterCodingException x) { throw new IOException("BINARY"); } }
        int crlf = 0, lf = 0; for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '\n') { lf++; if (i > 0 && s.charAt(i - 1) == '\r') crlf++; }
        if (crlf > 0 && crlf < lf || s.replace("\r\n", "").indexOf('\r') >= 0) throw new IOException("MIXED"); // saving would change lines nobody touched
        return new JSONObject().put("text", s.replace("\r\n", "\n")).put("enc", enc).put("bom", bom).put("crlf", crlf > 0);
    }
    private static String decode(byte[] b, int from, String enc) throws CharacterCodingException { return Charset.forName(enc).newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b, from, b.length - from)).toString(); }
    static byte[] write(String s, String enc, boolean bom, boolean crlf) throws IOException {
        s = s.replace("\r\n", "\n"); if (crlf) s = s.replace("\n", "\r\n"); if (bom) s = "\uFEFF" + s; ByteBuffer r;
        try { r = Charset.forName(enc).newEncoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(s)); } catch (CharacterCodingException e) { throw new IOException("CHARS"); }
        byte[] b = new byte[r.remaining()]; r.get(b); return b;
    }
}
