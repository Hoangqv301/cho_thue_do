package vn.chothue.sheet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import vn.chothue.util.Ngay;

/** Một dòng dữ liệu, ánh xạ theo tên cột. Giá trị luôn lưu dạng chuỗi. */
public final class Row {

    private final TabDef tab;
    private final LinkedHashMap<String, String> values = new LinkedHashMap<>();
    /** Số dòng trong Sheet (1 = dòng tiêu đề); 0 = dòng mới chưa ghi. */
    private int rowNumber;

    public Row(TabDef tab) {
        this.tab = tab;
    }

    Row(TabDef tab, int rowNumber) {
        this.tab = tab;
        this.rowNumber = rowNumber;
    }

    public TabDef tab() {
        return tab;
    }

    public int rowNumber() {
        return rowNumber;
    }

    void rowNumber(int n) {
        this.rowNumber = n;
    }

    public String getMa() {
        return get(tab.keyColumn());
    }

    public String get(String col) {
        String v = values.get(col);
        return v == null ? "" : v;
    }

    public boolean isBlank(String col) {
        return get(col).isBlank();
    }

    /** Đọc số nguyên (VND). Chấp nhận "200000", "200000.0", "200.000", "200,000". */
    public long num(String col) {
        return parseLong(get(col));
    }

    public LocalDate date(String col) {
        return Ngay.parse(get(col));
    }

    public Row set(String col, Object value) {
        if (!tab.hasColumn(col) && !values.containsKey(col)) {
            throw new IllegalArgumentException("Tab " + tab.name() + " không có cột '" + col + "'");
        }
        values.put(col, toCell(value));
        return this;
    }

    void putRaw(String col, String value) {
        values.put(col, value == null ? "" : value);
    }

    public Map<String, String> asMap() {
        return java.util.Collections.unmodifiableMap(values);
    }

    boolean isEmpty() {
        return values.values().stream().allMatch(String::isBlank);
    }

    public Row copy() {
        Row r = new Row(tab, rowNumber);
        r.values.putAll(values);
        return r;
    }

    static String toCell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof LocalDate d) {
            return Ngay.iso(d);
        }
        if (value instanceof BigDecimal b) {
            return b.stripTrailingZeros().toPlainString();
        }
        if (value instanceof Double d) {
            return BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
        }
        return value.toString().trim();
    }

    public static long parseLong(String s) {
        if (s == null) {
            return 0;
        }
        String t = s.trim();
        if (t.isEmpty()) {
            return 0;
        }
        boolean negative = t.startsWith("-");
        // dạng hiển thị tiếng Việt: 200.000 / 1.500.000 (dấu chấm phân cách hàng nghìn)
        if (t.matches("-?\\d{1,3}(\\.\\d{3})+")) {
            long v = Long.parseLong(t.replaceAll("[^0-9]", ""));
            return negative ? -v : v;
        }
        // dạng số máy: 200000 hoặc 200000.5
        if (t.matches("-?\\d+(\\.\\d+)?([eE]\\d+)?")) {
            return new BigDecimal(t).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
        }
        // dạng hiển thị: 200.000 / 200,000 / 200.000đ
        String digits = t.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return 0;
        }
        long v = Long.parseLong(digits);
        return negative ? -v : v;
    }

    @Override
    public String toString() {
        return tab.name() + "#" + rowNumber + values;
    }
}
