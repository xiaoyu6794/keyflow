package com.dsh.keyflow;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** 内存里的诊断日志，诊断页直接读。 */
public final class Diag {
    private static final ArrayDeque<String> LOG = new ArrayDeque<>();
    private static final SimpleDateFormat FMT = new SimpleDateFormat("HH:mm:ss.SSS", Locale.CHINA);

    public static volatile String service = "未连接";
    public static volatile String lastKey = "—";
    public static volatile String lastFg = "—";
    public static volatile String lastInject = "—";
    public static volatile int downs = 0, ups = 0, taps = 0, fails = 0;
    public static volatile String lastError = "—";

    private Diag() {}

    public static void add(String s) {
        if (s == null) return;
        String line;
        synchronized (FMT) { line = FMT.format(new Date()) + "  " + s; }
        synchronized (LOG) {
            LOG.addFirst(line);
            while (LOG.size() > 240) LOG.removeLast();
        }
    }

    public static void key(int code, String text) {
        lastKey = code + " · " + Keys.name(code) + (text == null ? "" : "  " + text);
    }

    public static String dump() {
        StringBuilder b = new StringBuilder();
        synchronized (LOG) {
            for (String s : LOG) b.append(s).append('\n');
        }
        return b.length() == 0 ? "（暂无日志）" : b.toString();
    }

    public static int size() {
        synchronized (LOG) { return LOG.size(); }
    }
}
