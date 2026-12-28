// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.io.*; import java.util.*;
/** The real relay, for the page test of the preview: a file name on a line of input gives its address, "off" stops serving it. */
public class PeekServer { public static void main(String[] a) throws Exception { BufferedReader r = new BufferedReader(new InputStreamReader(System.in)); for (String l; (l = r.readLine()) != null; ) { if (l.equals("off")) { Stream.unpeek(); System.out.println("ok"); } else { Stream.Entry e = new Stream.Entry(); e.file = new File(l); e.mime = l.endsWith("ogg") ? "audio/ogg" : l.endsWith("webm") ? "video/webm" : "video/x-matroska"; System.out.println(Stream.peek(e, new File(l).getName())); } System.out.flush(); } System.exit(0); } }
