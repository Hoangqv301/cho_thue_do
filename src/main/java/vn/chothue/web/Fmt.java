package vn.chothue.web;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

import vn.chothue.service.Tien;
import vn.chothue.service.TrangThai;
import vn.chothue.util.Ngay;

/** Dùng trong template: ${@fmt.vnd(x)}, ${@fmt.ngay(s)}, ${@fmt.nhan(s)}. */
@Component("fmt")
public class Fmt {

    private final Clock clock;

    public Fmt(Clock clock) {
        this.clock = clock;
    }

    public String vnd(long v) {
        return Tien.vnd(v);
    }

    public String so(long v) {
        return Tien.so(v);
    }

    public String ngay(Object o) {
        if (o == null) {
            return "";
        }
        if (o instanceof LocalDate d) {
            return Ngay.vn(d);
        }
        LocalDate d = Ngay.parse(o.toString());
        return d == null ? o.toString() : Ngay.vn(d);
    }

    /** dd/MM ngắn gọn. */
    public String ngayNgan(Object o) {
        String s = ngay(o);
        return s.length() >= 5 ? s.substring(0, 5) : s;
    }

    public String nhan(String v) {
        return TrangThai.nhan(v);
    }

    public String phanTram(double v) {
        return Math.round(v * 1000) / 10.0 + "%";
    }

    public LocalDate homNay() {
        return LocalDate.now(clock);
    }

    public String iso(LocalDate d) {
        return Ngay.iso(d);
    }

    public String thu(LocalDate d) {
        return switch (d.getDayOfWeek()) {
            case MONDAY -> "T2";
            case TUESDAY -> "T3";
            case WEDNESDAY -> "T4";
            case THURSDAY -> "T5";
            case FRIDAY -> "T6";
            case SATURDAY -> "T7";
            case SUNDAY -> "CN";
        };
    }

    /** Lớp CSS theo trạng thái để tô màu nhãn. */
    public String css(String trangThai) {
        if (trangThai == null) {
            return "";
        }
        return switch (trangThai) {
            case TrangThai.BAN_SAN_SANG, TrangThai.DON_HOAN_TAT -> "ok";
            case TrangThai.BAN_DANG_THUE, TrangThai.DON_DA_NHAN -> "info";
            case TrangThai.DON_DAT_CHO -> "plan";
            case TrangThai.BAN_HONG_NANG, TrangThai.BAN_MAT, TrangThai.DON_HUY -> "bad";
            case TrangThai.BAN_NGUNG -> "muted";
            default -> "warn";
        };
    }
}
