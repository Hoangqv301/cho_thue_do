package vn.chothue.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;
import vn.chothue.sheet.TabDef;

/** Chỉ mục dữ liệu đơn thuê dựng một lần cho mỗi request (tránh lặp lại việc lọc). */
public final class DuLieu {

    final Map<String, Row> don = new HashMap<>();
    final Map<String, Row> khach = new HashMap<>();
    final Map<String, Row> ban = new HashMap<>();
    final Map<String, Row> sp = new HashMap<>();
    final Map<String, List<Row>> ctTheoDon = new HashMap<>();
    final Map<String, List<Row>> ctTheoBan = new HashMap<>();
    final Map<String, List<Row>> ttTheoDon = new HashMap<>();

    private DuLieu(Function<TabDef, List<Row>> src) {
        src.apply(Schema.DON_THUE).forEach(r -> don.put(r.getMa(), r));
        src.apply(Schema.KHACH_HANG).forEach(r -> khach.put(r.getMa(), r));
        src.apply(Schema.BAN_SAN_PHAM).forEach(r -> ban.put(r.getMa(), r));
        src.apply(Schema.SAN_PHAM).forEach(r -> sp.put(r.getMa(), r));
        for (Row ct : src.apply(Schema.CHI_TIET_DON)) {
            ctTheoDon.computeIfAbsent(ct.get("Ma don"), k -> new ArrayList<>()).add(ct);
            ctTheoBan.computeIfAbsent(ct.get("Ma ban san pham"), k -> new ArrayList<>()).add(ct);
        }
        for (Row tt : src.apply(Schema.THANH_TOAN)) {
            ttTheoDon.computeIfAbsent(tt.get("Ma don"), k -> new ArrayList<>()).add(tt);
        }
    }

    public static DuLieu of(DataStore store) {
        return new DuLieu(store::all);
    }

    public static DuLieu of(DataStore.Tx tx) {
        return new DuLieu(tx::all);
    }

    public List<Row> ct(String maDon) {
        return ctTheoDon.getOrDefault(maDon, List.of());
    }

    public List<Row> tt(String maDon) {
        return ttTheoDon.getOrDefault(maDon, List.of());
    }

    public Row spCuaBan(Row b) {
        return b == null ? null : sp.get(b.get("Ma san pham"));
    }

    public Map<String, Row> ban() {
        return ban;
    }

    public Map<String, Row> sp() {
        return sp;
    }

    public Map<String, Row> don() {
        return don;
    }

    public Map<String, Row> khach() {
        return khach;
    }

    public List<Row> ctTheoBan(String maBan) {
        return ctTheoBan.getOrDefault(maBan, List.of());
    }
}
