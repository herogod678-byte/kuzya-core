package ru.kuzya.core;

import java.util.Locale;

/** Разбор и вывод сроков: 30m, 2h, 7d, 1w. */
final class Dur {
    private Dur() {}

    /** Миллисекунды или -1, если формат неверный. */
    static long parse(String s) {
        s = s.toLowerCase(Locale.ROOT).trim();
        if (s.length() < 2) return -1;
        char u = s.charAt(s.length() - 1);
        long n;
        try {
            n = Long.parseLong(s.substring(0, s.length() - 1));
        } catch (NumberFormatException ex) {
            return -1;
        }
        if (n <= 0) return -1;
        switch (u) {
            case 's': return n * 1000L;
            case 'm': return n * 60_000L;
            case 'h': case 'ч': return n * 3_600_000L;
            case 'd': case 'д': return n * 86_400_000L;
            case 'w': case 'н': return n * 7 * 86_400_000L;
            default: return -1;
        }
    }

    static String left(long ms) {
        long s = Math.max(0, ms / 1000);
        long d = s / 86400;
        long h = (s % 86400) / 3600;
        long m = (s % 3600) / 60;
        StringBuilder b = new StringBuilder();
        if (d > 0) b.append(d).append("д ");
        if (h > 0) b.append(h).append("ч ");
        if (m > 0 || b.length() == 0) b.append(m).append("м");
        return b.toString().trim();
    }
}
