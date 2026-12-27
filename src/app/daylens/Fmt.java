package app.daylens;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

final class Fmt {
    private Fmt() {}

    /** "2h 41m", "52m", "<1m". */
    static String duration(long ms) {
        long min = ms / 60_000;
        if (min >= 60) return min / 60 + "h " + min % 60 + "m";
        return min == 0 && ms > 0 ? "<1m" : min + "m";
    }

    static String clock(long time) {
        LocalTime t = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalTime();
        return t.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
    }
}
