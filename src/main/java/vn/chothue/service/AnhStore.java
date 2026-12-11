package vn.chothue.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;
import vn.chothue.sheet.SheetBackend;

/**
 * Ảnh sản phẩm lưu base64 trong file Sheet "Anh" (mục 5.2). Chỉ đọc các cột nhỏ (mã, ảnh nhỏ) rồi cache trong RAM;
 * ảnh lớn chỉ đọc khi mở chi tiết.
 */
public class AnhStore {

    /** Mỗi ô tối đa 50.000 ký tự; chừa biên an toàn. */
    public static final int O_TOI_DA = 45_000;
    public static final int SO_O_ANH_LON = 3;

    public record AnhMeta(String ma, String maSp, String mau, long thuTu, int rowNumber, long kb) {
    }

    private static final String TAB = Schema.ANH.name();
    private static final List<String> COT_INDEX = List.of("Ma", "Ma san pham", "Mau", "Thu tu", "Anh nho", "Kich thuoc KB");

    private final SheetBackend backend;
    private final Clock clock;
    private final ReentrantLock lock = new ReentrantLock();
    private volatile List<String> headers;
    private volatile List<AnhMeta> index;
    private volatile Map<String, byte[]> thumbs = new HashMap<>();
    private final Map<String, byte[]> lonCache = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, byte[]> e) {
            return size() > 20;
        }
    });

    public AnhStore(SheetBackend backend, Clock clock) {
        this.backend = backend;
        this.clock = clock;
    }

    public void invalidate() {
        index = null;
        headers = null;
        lonCache.clear();
    }

    private void ensureLoaded() {
        if (index != null) {
            return;
        }
        lock.lock();
        try {
            if (index == null) {
                load();
            }
        } finally {
            lock.unlock();
        }
    }

    private void load() {
        List<List<Object>> h = backend.batchGet(List.of(SheetBackend.quote(TAB) + "!1:1")).get(0);
        List<String> hd = new ArrayList<>();
        if (!h.isEmpty()) {
            h.get(0).forEach(o -> hd.add(o == null ? "" : o.toString().trim()));
        }
        List<String> ranges = new ArrayList<>();
        for (String c : COT_INDEX) {
            int i = hd.indexOf(c);
            if (i < 0) {
                throw new IllegalStateException("Tab " + TAB + " thiếu cột " + c);
            }
            String l = SheetBackend.columnLetter(i);
            ranges.add(SheetBackend.quote(TAB) + "!" + l + ":" + l);
        }
        List<List<List<Object>>> cols = backend.batchGet(ranges);
        int n = cols.stream().mapToInt(List::size).max().orElse(0);
        List<AnhMeta> idx = new ArrayList<>();
        Map<String, byte[]> th = new HashMap<>();
        for (int r = 1; r < n; r++) { // bỏ dòng tiêu đề
            String ma = cell(cols.get(0), r);
            if (ma.isEmpty()) {
                continue;
            }
            idx.add(new AnhMeta(ma, cell(cols.get(1), r), cell(cols.get(2), r), Row.parseLong(cell(cols.get(3), r)), r + 1,
                    Row.parseLong(cell(cols.get(5), r))));
            String b64 = cell(cols.get(4), r);
            if (!b64.isEmpty()) {
                try {
                    th.put(ma, Base64.getDecoder().decode(b64));
                } catch (IllegalArgumentException ignored) {
                    // ô bị sửa tay hỏng: bỏ qua
                }
            }
        }
        headers = hd;
        thumbs = th;
        index = idx;
    }

    private static String cell(List<List<Object>> col, int r) {
        if (r >= col.size() || col.get(r).isEmpty() || col.get(r).get(0) == null) {
            return "";
        }
        return col.get(r).get(0).toString();
    }

    public List<AnhMeta> cuaMau(String maSp) {
        ensureLoaded();
        return index.stream().filter(a -> a.maSp().equals(maSp))
                .sorted(Comparator.comparing((AnhMeta a) -> a.mau().isEmpty() ? 0 : 1).thenComparingLong(AnhMeta::thuTu))
                .toList();
    }

    /** Ảnh đại diện của mẫu (ảnh chung đầu tiên, không có thì ảnh bất kỳ). */
    public Map<String, String> anhDaiDien() {
        ensureLoaded();
        Map<String, String> m = new HashMap<>();
        index.stream().sorted(Comparator.comparing((AnhMeta a) -> a.mau().isEmpty() ? 0 : 1).thenComparingLong(AnhMeta::thuTu))
                .forEach(a -> m.putIfAbsent(a.maSp(), a.ma()));
        return m;
    }

    public byte[] nho(String ma) {
        ensureLoaded();
        return thumbs.get(ma);
    }

    public byte[] lon(String ma) {
        byte[] c = lonCache.get(ma);
        if (c != null) {
            return c;
        }
        ensureLoaded();
        AnhMeta m = index.stream().filter(a -> a.ma().equals(ma)).findFirst().orElse(null);
        if (m == null) {
            return null;
        }
        List<List<Object>> row = backend.batchGet(List.of(SheetBackend.quote(TAB) + "!" + m.rowNumber() + ":" + m.rowNumber())).get(0);
        if (row.isEmpty()) {
            return null;
        }
        List<Object> v = row.get(0);
        List<String> hd = headers;
        StringBuilder sb = new StringBuilder();
        for (int k = 1; k <= SO_O_ANH_LON; k++) {
            int i = hd.indexOf("Anh lon " + k);
            if (i >= 0 && i < v.size() && v.get(i) != null) {
                sb.append(v.get(i).toString());
            }
        }
        if (sb.isEmpty()) {
            return thumbs.get(ma);
        }
        byte[] bytes = Base64.getDecoder().decode(sb.toString());
        lonCache.put(ma, bytes);
        return bytes;
    }

    /** Ghi một ảnh mới (một lần ghi). Trả về mã ảnh. */
    public String them(String maSp, String mau, String nhoB64, String lonB64, long kb) {
        lock.lock();
        try {
            load();
            long max = 0;
            long thuTu = 0;
            for (AnhMeta a : index) {
                if (a.ma().matches("ANH-\\d+")) {
                    max = Math.max(max, Long.parseLong(a.ma().substring(4)));
                }
                if (a.maSp().equals(maSp)) {
                    thuTu = Math.max(thuTu, a.thuTu());
                }
            }
            String ma = String.format("ANH-%06d", max + 1);
            Map<String, Object> v = new HashMap<>();
            v.put("Ma", ma);
            v.put("Ma san pham", maSp);
            v.put("Mau", mau == null ? "" : mau.trim());
            v.put("Thu tu", thuTu + 1);
            v.put("Anh nho", nhoB64);
            for (int k = 0; k < SO_O_ANH_LON; k++) {
                int from = k * O_TOI_DA;
                v.put("Anh lon " + (k + 1), from < lonB64.length() ? lonB64.substring(from, Math.min(lonB64.length(), from + O_TOI_DA)) : "");
            }
            v.put("Kich thuoc KB", kb);
            v.put("Ngay tao", LocalDate.now(clock).toString());
            List<Object> row = new ArrayList<>();
            for (String h : headers) {
                row.add(v.getOrDefault(h, ""));
            }
            backend.apply(List.of(new SheetBackend.Append(TAB, row)));
            return ma;
        } finally {
            invalidate();
            lock.unlock();
        }
    }

    public void xoa(String ma) {
        lock.lock();
        try {
            load();
            AnhMeta m = index.stream().filter(a -> a.ma().equals(ma)).findFirst()
                    .orElseThrow(() -> new NghiepVuException("Không có ảnh " + ma));
            List<Object> blank = new ArrayList<>();
            headers.forEach(h -> blank.add(""));
            backend.apply(List.of(new SheetBackend.Update(TAB, m.rowNumber(), blank)));
        } finally {
            invalidate();
            lock.unlock();
        }
    }
}
