package vn.chothue.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;

/** Thu khác / chi khác (mặt bằng, điện nước, quảng cáo...) – mục 7.1. */
@Service
public class ThuChiService {

    public static final List<String> NHOM_GOI_Y = List.of("Mat bang", "Dien nuoc", "Quang cao", "Van chuyen", "Luong",
            "Phu kien", "Thanh ly do", "Khac");

    private final DataStore store;

    public ThuChiService(DataStore store) {
        this.store = store;
    }

    public List<Row> danhSach(LocalDate tu, LocalDate den) {
        return store.all(Schema.THU_CHI).stream()
                .filter(r -> {
                    LocalDate d = r.date("Ngay");
                    return d != null && (tu == null || !d.isBefore(tu)) && (den == null || !d.isAfter(den));
                })
                .sorted(Comparator.comparing((Row r) -> r.get("Ngay")).reversed().thenComparing(Row::getMa, Comparator.reverseOrder()))
                .toList();
    }

    public String them(LocalDate ngay, String loai, String nhom, long soTien, String maBan, String ghiChu) {
        if (!"thu".equals(loai) && !"chi".equals(loai)) {
            throw new NghiepVuException("Chọn thu hoặc chi");
        }
        if (soTien <= 0) {
            throw new NghiepVuException("Nhập số tiền lớn hơn 0");
        }
        if (ngay == null) {
            throw new NghiepVuException("Chọn ngày");
        }
        return store.write(tx -> {
            if (maBan != null && !maBan.isBlank()) {
                tx.get(Schema.BAN_SAN_PHAM, maBan.trim());
            }
            Row r = new Row(Schema.THU_CHI).set("Ngay", ngay).set("Loai", loai)
                    .set("Nhom", nhom == null || nhom.isBlank() ? "Khac" : nhom.trim()).set("So tien", soTien)
                    .set("Ma ban san pham", maBan == null ? "" : maBan.trim()).set("Ghi chu", ghiChu);
            return tx.insert(r).getMa();
        });
    }

    public void xoa(String ma) {
        store.writeVoid(tx -> tx.delete(tx.get(Schema.THU_CHI, ma)));
    }
}
