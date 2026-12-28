package biz.craftline.server.feature.sharedops;

import java.time.LocalTime;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StoreHours {
    public static final LocalTime DEFAULT_START = LocalTime.of(9, 0);
    public static final LocalTime DEFAULT_END = LocalTime.of(18, 0);
    private static final Pattern WINDOW = Pattern.compile(
            "(?i)(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\s*[-–to]+\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?");

    private StoreHours() {}

    public record Window(LocalTime start, LocalTime end) {
        public boolean contains(LocalTime startTime, int durationMinutes) {
            if (startTime == null || durationMinutes < 1) return false;
            LocalTime finish = startTime.plusMinutes(durationMinutes);
            return !startTime.isBefore(start) && !finish.isAfter(end);
        }
    }

    public static Window parse(String hours) {
        if (hours == null || hours.isBlank()) {
            return new Window(DEFAULT_START, DEFAULT_END);
        }
        Matcher matcher = WINDOW.matcher(hours);
        if (!matcher.find()) {
            return new Window(DEFAULT_START, DEFAULT_END);
        }
        LocalTime start = time(matcher.group(1), matcher.group(2), matcher.group(3));
        LocalTime end = time(matcher.group(4), matcher.group(5), matcher.group(6));
        if (start == null || end == null || !end.isAfter(start)) {
            return new Window(DEFAULT_START, DEFAULT_END);
        }
        return new Window(start, end);
    }

    private static LocalTime time(String hourText, String minuteText, String meridian) {
        int hour = Integer.parseInt(hourText);
        int minute = minuteText == null ? 0 : Integer.parseInt(minuteText);
        if (meridian != null) {
            String value = meridian.toLowerCase(Locale.ROOT);
            if (hour == 12) hour = 0;
            if ("pm".equals(value)) hour += 12;
        }
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return null;
        return LocalTime.of(hour, minute);
    }
}
