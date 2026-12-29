package ru.polka.nas;
import android.content.Context; import java.io.*;
/** What the backup leans on, as little as it needs. */
class BackupJob { } class Watcher { static void keep(Context c) { } } class TransferService { static void start(Context c) { } } class Pics { static byte[] phone(Context c, long id, boolean v, int s) { return new byte[0]; } }
class Transfers { static void load(Context c) { } static void ping(boolean b) { } static File spool(Context c, Syno.Source s, Syno.Progress p) { return null; } } class Throttle { static void take(long n, boolean h) { } }
class Store { Store(Context c) { } Syno syno(String id) { return new Syno(); } }
class Syno { interface Source { InputStream open() throws IOException; } interface Progress { void at(long d) throws IOException; } static class Halt extends IOException { } static class SizeError extends IOException { } static class ApiError extends IOException { String api = ""; int code; }
  interface Sent { void one(String space, String name) throws IOException; } static Sent to; static boolean noIm; Immich im() throws IOException { if (noIm) throw new IOException("IM unset"); return null; } boolean atHome() { return true; } void checkHome() throws IOException { } boolean backupPhoto(String space, String name, long size, long mtime, Source s, Progress p) throws IOException { to.one(space, name); return true; } boolean backupFile(String dir, String name, long size, long mtime, Source s, Progress p) throws IOException { to.one(dir, name); return true; } }
class Errors { static String of(Throwable e) { e.printStackTrace(); return String.valueOf(e); } }
class Immich { static final String SPACE = "IMMICH"; static final ThreadLocal<Boolean> binned = new ThreadLocal<Boolean>(); static final class Bad extends IOException { final String why; Bad(String w) { super("IM bad " + w); why = w; } } }
