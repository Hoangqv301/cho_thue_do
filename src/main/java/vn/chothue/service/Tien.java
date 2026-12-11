package vn.chothue.service;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;

/** Định dạng tiền VND: 200.000đ */
public final class Tien {

    private Tien() {
    }

    public static String so(long v) {
        DecimalFormatSymbols s = new DecimalFormatSymbols();
        s.setGroupingSeparator('.');
        return new DecimalFormat("#,##0", s).format(v);
    }

    public static String vnd(long v) {
        return so(v) + "đ";
    }
}
