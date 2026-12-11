package vn.chothue.service;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;

@Service
public class KhachService {

    private final DataStore store;

    public KhachService(DataStore store) {
        this.store = store;
    }

    public List<Row> danhSach(String q) {
        String k = khongDau(q == null ? "" : q.trim());
        String so = k.replaceAll("\\D", "");
        return store.all(Schema.KHACH_HANG).stream()
                .filter(r -> !"Khong".equalsIgnoreCase(r.get("Dang dung")))
                .filter(r -> k.isEmpty() || khongDau(r.get("Ho ten")).contains(k)
                        || (so.length() >= 3 && r.get("So dien thoai").replaceAll("\\D", "").contains(so))
                        || r.getMa().toLowerCase().contains(k))
                .sorted(Comparator.comparing(r -> r.get("Ho ten").toLowerCase()))
                .toList();
    }

    public Row get(String ma) {
        return store.get(Schema.KHACH_HANG, ma);
    }

    public String luu(String ma, Map<String, String> f) {
        String ten = f.getOrDefault("hoTen", "").trim();
        String sdt = f.getOrDefault("sdt", "").trim();
        if (ten.isEmpty()) {
            throw new NghiepVuException("Nhập họ tên khách");
        }
        String email = f.getOrDefault("email", "").trim();
        if (!email.isEmpty() && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new NghiepVuException("Email không hợp lệ");
        }
        return store.write(tx -> {
            if (!sdt.isEmpty()) {
                String so = sdt.replaceAll("\\D", "");
                tx.all(Schema.KHACH_HANG).stream()
                        .filter(r -> !r.getMa().equals(ma) && r.get("So dien thoai").replaceAll("\\D", "").equals(so))
                        .findFirst().ifPresent(r -> {
                            throw new NghiepVuException("Số điện thoại đã có ở khách " + r.getMa() + " – " + r.get("Ho ten"));
                        });
            }
            Row r = ma == null || ma.isBlank() ? new Row(Schema.KHACH_HANG) : tx.get(Schema.KHACH_HANG, ma);
            r.set("Ho ten", ten).set("So dien thoai", sdt)
                    .set("Zalo", f.getOrDefault("zalo", "").trim())
                    .set("Email", email)
                    .set("Ghi chu", f.getOrDefault("ghiChu", ""))
                    .set("Danh sach den", "on".equals(f.get("danhSachDen")) ? "Co" : "")
                    .set("Dang dung", "Co");
            if (r.rowNumber() == 0) {
                tx.insert(r);
            } else {
                tx.update(r);
            }
            return r.getMa();
        });
    }

    public static boolean laDanhSachDen(Row k) {
        String v = k.get("Danh sach den").trim();
        return !v.isEmpty() && !v.equalsIgnoreCase("Khong");
    }

    /** Số Zalo dạng 84xxxxxxxxx cho link zalo.me. */
    public static String soZalo(Row k) {
        String so = k.get("Zalo").isBlank() ? k.get("So dien thoai") : k.get("Zalo");
        so = so.replaceAll("\\D", "");
        if (so.startsWith("0")) {
            so = "84" + so.substring(1);
        }
        return so;
    }

    public static String khongDau(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase();
    }
}
