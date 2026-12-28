package com.keyflow;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Iterator;
import java.util.Locale;

/* loaded from: classes.dex */
public final class Diag {
    private static final ArrayDeque<String> LOG = new ArrayDeque<>();
    private static final SimpleDateFormat FMT = new SimpleDateFormat("HH:mm:ss.SSS", Locale.CHINA);
    public static volatile String service = "未连接";
    public static volatile String lastKey = "—";
    public static volatile String lastFg = "—";
    public static volatile String lastInject = "—";
    public static volatile int downs = 0;
    public static volatile int ups = 0;
    public static volatile int taps = 0;
    public static volatile int fails = 0;
    public static volatile String lastError = "—";

    private Diag() {
    }

    public static void add(String str) {
        String str2;
        if (str == null) {
            return;
        }
        synchronized (FMT) {
            str2 = FMT.format(new Date()) + "  " + str;
        }
        synchronized (LOG) {
            LOG.addFirst(str2);
            while (LOG.size() > 240) {
                LOG.removeLast();
            }
        }
    }

    public static void key(int i, String str) {
        lastKey = i + " · " + Keys.name(i) + (str == null ? "" : "  " + str);
    }

    public static String dump() {
        StringBuilder sb = new StringBuilder();
        synchronized (LOG) {
            Iterator<String> it = LOG.iterator();
            while (it.hasNext()) {
                sb.append(it.next()).append('\n');
            }
        }
        return sb.length() == 0 ? "（暂无日志）" : sb.toString();
    }

    public static int size() {
        int size;
        synchronized (LOG) {
            size = LOG.size();
        }
        return size;
    }
}
