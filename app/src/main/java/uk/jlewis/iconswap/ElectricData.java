package uk.jlewis.iconswap;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the two files the Home Watch tablet copies to Google Drive every hour:
 * status.txt (right now) and days.csv (one row per day). Plain Java, so it can be tested off the phone.
 */
final class ElectricData {
    private ElectricData() {}

    static final int SPELL = 5;            // days in a row for the "quietest spell"

    /** What status.txt says. Numbers that weren't in the file are NaN. */
    static final class Status {
        LocalDateTime at;
        double houseW = Double.NaN, alwaysW = Double.NaN, alwaysBeforeW = Double.NaN;
        double kwhToday = Double.NaN, costToday = Double.NaN;
    }

    static final class Day {
        LocalDate date;
        double kwh = Double.NaN, gbp = Double.NaN;
    }

    /** An average over some whole days. */
    static final class Average {
        double watts;
        int days;
        LocalDate from, to;
    }

    static boolean isStatus(String text) { return text != null && text.trim().startsWith("Home Watch status at"); }
    static boolean isDays(String text) { return text != null && text.trim().startsWith("date,day,electric_kwh"); }

    private static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july",
            "august", "september", "october", "november", "december"};
    private static final Pattern AT = Pattern.compile("status at \\w+ (\\d{1,2}) (\\w+) (\\d{4}) (\\d{1,2}):(\\d{2})");

    static Status status(String text) {
        if (!isStatus(text)) return null;
        Status s = new Status();
        Matcher m = AT.matcher(text);
        if (m.find()) {
            for (int i = 0; i < 12; i++) if (MONTHS[i].equals(m.group(2).toLowerCase(Locale.UK))) {
                try {
                    s.at = LocalDateTime.of(Integer.parseInt(m.group(3)), i + 1, Integer.parseInt(m.group(1)),
                            Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)));
                } catch (Exception ignored) {}
            }
        }
        s.houseW = num(text, "(?m)^House right now: ([\\d,.]+) W");
        s.kwhToday = num(text, "(?m)^Electric today: ([\\d,.]+) kWh");
        s.costToday = num(text, "(?m)^Cost today so far[^:]*: \u00a3([\\d,.]+)");
        s.alwaysW = num(text, "(?m)^Always on: ([\\d,.]+) W");
        s.alwaysBeforeW = num(text, "(?m)^Always on:.*a month ago ([\\d,.]+) W");
        return s;
    }

    private static double num(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? number(m.group(1)) : Double.NaN;
    }

    private static double number(String s) {
        try { return Double.parseDouble(s.replace(",", "").trim()); } catch (Exception e) { return Double.NaN; }
    }

    /** Every day with an electric reading, by date. */
    static TreeMap<LocalDate, Day> days(String csv) {
        TreeMap<LocalDate, Day> out = new TreeMap<>();
        if (!isDays(csv)) return out;
        String[] lines = csv.trim().split("\\r?\\n");
        String[] head = lines[0].trim().split(",");
        int kwh = -1, gbp = -1;
        for (int i = 0; i < head.length; i++) {
            if (head[i].equals("electric_kwh")) kwh = i;
            if (head[i].equals("electric_gbp")) gbp = i;
        }
        for (int i = 1; i < lines.length; i++) {
            String[] c = lines[i].split(",", -1);
            try {
                Day d = new Day();
                d.date = LocalDate.parse(c[0].trim());
                if (kwh >= 0 && kwh < c.length) d.kwh = number(c[kwh]);
                if (gbp >= 0 && gbp < c.length) d.gbp = number(c[gbp]);
                if (!Double.isNaN(d.kwh)) out.put(d.date, d);
            } catch (Exception ignored) {}   // a half-written line
        }
        return out;
    }

    /** The seven days before `today`, oldest first; null where a day is missing. */
    static List<Day> lastWeek(TreeMap<LocalDate, Day> days, LocalDate today) {
        List<Day> out = new ArrayList<>();
        for (int back = 7; back >= 1; back--) out.add(days.get(today.minusDays(back)));
        return out;
    }

    /** Average watts over the whole days strictly between the two dates (leaving and coming-home days don't count). */
    static Average between(TreeMap<LocalDate, Day> days, LocalDate leave, LocalDate back) {
        if (leave == null || back == null || !leave.isBefore(back)) return null;
        double sum = 0;
        Average a = new Average();
        for (Map.Entry<LocalDate, Day> e : days.subMap(leave, false, back, false).entrySet()) {
            sum += e.getValue().kwh;
            a.days++;
            if (a.from == null) a.from = e.getKey();
            a.to = e.getKey();
        }
        if (a.days == 0) return null;
        a.watts = watts(sum, a.days);
        return a;
    }

    /** The lowest-using five days in a row before `before`: what the house used last time it was nearly empty. */
    static Average quietest(TreeMap<LocalDate, Day> days, LocalDate before) {
        Average best = null;
        for (LocalDate start : days.keySet()) {
            double sum = 0;
            int n = 0;
            while (n < SPELL) {
                LocalDate d = start.plusDays(n);
                Day x = days.get(d);
                if (x == null || !d.isBefore(before)) break;
                sum += x.kwh;
                n++;
            }
            if (n < SPELL) continue;
            double w = watts(sum, SPELL);
            if (best == null || w < best.watts) {
                best = new Average();
                best.watts = w;
                best.days = SPELL;
                best.from = start;
                best.to = start.plusDays(SPELL - 1);
            }
        }
        return best;
    }

    static double watts(double kwh, int days) { return kwh * 1000 / (24.0 * days); }

    /** "6 minutes ago", "3 hours ago", "2 days ago". */
    static String ago(long minutes) {
        if (minutes < 2) return "just now";
        if (minutes < 60) return minutes + " minutes ago";
        long h = minutes / 60;
        if (h < 48) return h + (h == 1 ? " hour ago" : " hours ago");
        return (h / 24) + " days ago";
    }
}
