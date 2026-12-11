package vn.chothue.util;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

/** Tiện ích ngày: lưu yyyy-MM-dd, hiển thị dd/MM/yyyy. */
public final class Ngay {

    private static final DateTimeFormatter VN = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter VN_LOOSE = DateTimeFormatter.ofPattern("d/M/yyyy");

    private Ngay() {
    }

    /** Đọc ngày từ ô Sheet hoặc form. Trả về null nếu trống hoặc không đọc được. */
    public static LocalDate parse(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.trim();
        try {
            if (t.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                return LocalDate.parse(t.substring(0, 10));
            }
            if (t.matches("\\d{1,2}/\\d{1,2}/\\d{4}")) {
                return LocalDate.parse(t, VN_LOOSE);
            }
            // số serial của Google Sheets (ngày 0 = 30/12/1899)
            if (t.matches("\\d{5}(\\.\\d+)?")) {
                return LocalDate.of(1899, 12, 30).plusDays((long) Double.parseDouble(t));
            }
        } catch (DateTimeParseException | NumberFormatException e) {
            return null;
        }
        return null;
    }

    public static String iso(LocalDate d) {
        return d == null ? "" : d.toString();
    }

    public static String vn(LocalDate d) {
        return d == null ? "" : d.format(VN);
    }

    /** Số ngày tính cả hai đầu (mục 4.1). */
    public static long soNgayTinhCaHaiDau(LocalDate from, LocalDate to) {
        return ChronoUnit.DAYS.between(from, to) + 1;
    }

    public static long between(LocalDate from, LocalDate to) {
        return ChronoUnit.DAYS.between(from, to);
    }

    public static LocalDate dauTuan(LocalDate d) {
        return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static boolean overlap(LocalDate a1, LocalDate a2, LocalDate b1, LocalDate b2) {
        return !a1.isAfter(b2) && !b1.isAfter(a2);
    }
}
