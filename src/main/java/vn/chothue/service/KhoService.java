package vn.chothue.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;

import static vn.chothue.service.TrangThai.*;

/** Mẫu (SanPham), bản vật lý (BanSanPham) và vòng đời trạng thái đồ (mục 3, 4.6). */
@Service
public class KhoService {

    /** Một bản kèm mẫu của nó. */
    public record BanInfo(Row ban, Row sp) {
        public String ma() {
            return ban.getMa();
        }

        public String ten() {
            return sp == null ? "(mẫu đã xóa)" : sp.get("Ten san pham");
        }

        public String moTaNgan() {
            return ten() + " · " + ban.get("Size") + " · " + ban.get("Mau");
        }
    }

    private final DataStore store;
    private final Clock clock;

    public KhoService(DataStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- mẫu

    public List<Row> danhSachMau(boolean caNgungDung) {
        return store.all(Schema.SAN_PHAM).stream()
                .filter(r -> caNgungDung || !"Khong".equalsIgnoreCase(r.get("Dang dung")))
                .sorted(Comparator.comparing(r -> r.get("Ten san pham").toLowerCase()))
                .toList();
    }

    public Row mau(String ma) {
        return store.get(Schema.SAN_PHAM, ma);
    }

    public String luuMau(String ma, Map<String, String> f) {
        String ten = f.getOrDefault("ten", "").trim();
        if (ten.isEmpty()) {
            throw new NghiepVuException("Nhập tên sản phẩm");
        }
        String cheDo = f.getOrDefault("cheDoPhiTre", "").trim();
        if (!cheDo.isEmpty() && !cheDo.equals("NGAY") && !cheDo.equals("PHAN_TRAM")) {
            throw new NghiepVuException("Chế độ phí trễ chỉ nhận NGAY hoặc PHAN_TRAM");
        }
        return store.write(tx -> {
            Row r = ma == null || ma.isBlank() ? new Row(Schema.SAN_PHAM) : tx.get(Schema.SAN_PHAM, ma);
            r.set("Ten san pham", ten)
                    .set("Danh muc", f.getOrDefault("danhMuc", ""))
                    .set("Mo ta", f.getOrDefault("moTa", ""))
                    .set("Gia thue ngay", Row.parseLong(f.get("giaThue")))
                    .set("Gia tri thay the", Row.parseLong(f.get("giaTriThayThe")))
                    .set("Che do phi tre", cheDo)
                    .set("Gia tri phi tre", f.getOrDefault("giaTriPhiTre", "").isBlank() ? "" : Row.parseLong(f.get("giaTriPhiTre")))
                    .set("Tran phi tre", f.getOrDefault("tranPhiTre", "").trim().toUpperCase())
                    .set("Dang dung", "on".equals(f.get("ngungDung")) ? "Khong" : "Co");
            if (r.rowNumber() == 0) {
                tx.insert(r);
            } else {
                tx.update(r);
            }
            return r.getMa();
        });
    }

    // ---------------------------------------------------------------- bản

    public List<BanInfo> danhSachBan() {
        Map<String, Row> sp = new java.util.HashMap<>();
        store.all(Schema.SAN_PHAM).forEach(r -> sp.put(r.getMa(), r));
        List<BanInfo> out = new ArrayList<>();
        for (Row b : store.all(Schema.BAN_SAN_PHAM)) {
            out.add(new BanInfo(b, sp.get(b.get("Ma san pham"))));
        }
        out.sort(Comparator.comparing((BanInfo b) -> b.ten().toLowerCase())
                .thenComparing(b -> b.ban().get("Size")).thenComparing(b -> b.ban().get("Mau"))
                .thenComparing(BanInfo::ma));
        return out;
    }

    public List<Row> banCuaMau(String maSp) {
        return store.where(Schema.BAN_SAN_PHAM, r -> r.get("Ma san pham").equals(maSp));
    }

    public BanInfo ban(String maBan) {
        Row b = store.get(Schema.BAN_SAN_PHAM, maBan);
        return new BanInfo(b, store.find(Schema.SAN_PHAM, b.get("Ma san pham")).orElse(null));
    }

    /** Thêm nhiều bản một lúc: mỗi tổ hợp size × màu × số lượng. */
    public List<String> themBan(String maSp, String sizes, String maus, int soLuong, LocalDate ngayNhap, long giaNhap,
            String ncc, String ghiChu) {
        List<String> sz = tach(sizes);
        List<String> ms = tach(maus);
        if (sz.isEmpty()) {
            sz = List.of("Free");
        }
        if (ms.isEmpty()) {
            throw new NghiepVuException("Nhập ít nhất một màu");
        }
        if (soLuong < 1 || soLuong > 50) {
            throw new NghiepVuException("Số lượng mỗi size/màu từ 1 đến 50");
        }
        List<String> finalSz = sz;
        return store.write(tx -> {
            tx.get(Schema.SAN_PHAM, maSp);
            List<String> ma = new ArrayList<>();
            for (String s : finalSz) {
                for (String m : ms) {
                    for (int i = 0; i < soLuong; i++) {
                        Row r = new Row(Schema.BAN_SAN_PHAM).set("Ma san pham", maSp).set("Size", s).set("Mau", m)
                                .set("Ngay nhap", ngayNhap == null ? LocalDate.now(clock) : ngayNhap)
                                .set("Gia nhap", giaNhap).set("Nha cung cap", ncc).set("Ghi chu", ghiChu)
                                .set("Trang thai", BAN_SAN_SANG).set("Ngay cap nhat trang thai", LocalDate.now(clock));
                        ma.add(tx.insert(r).getMa());
                    }
                }
            }
            return ma;
        });
    }

    public void suaBan(String maBan, Map<String, String> f) {
        store.writeVoid(tx -> {
            Row r = tx.get(Schema.BAN_SAN_PHAM, maBan);
            r.set("Size", f.getOrDefault("size", r.get("Size")))
                    .set("Mau", f.getOrDefault("mau", r.get("Mau")))
                    .set("Ngay nhap", f.getOrDefault("ngayNhap", r.get("Ngay nhap")))
                    .set("Gia nhap", Row.parseLong(f.getOrDefault("giaNhap", r.get("Gia nhap"))))
                    .set("Nha cung cap", f.getOrDefault("ncc", r.get("Nha cung cap")))
                    .set("Ghi chu", f.getOrDefault("ghiChu", r.get("Ghi chu")));
            tx.update(r);
        });
    }

    /**
     * Đổi trạng thái bản (chủ cập nhật tay). Vào Dang giat/ui/sua: mở một dòng LichSuGiatSua; rời trạng thái đó:
     * đóng dòng đang làm (ngày xong, chi phí).
     */
    public void doiTrangThai(String maBan, String moi, LocalDate duKienXong, Long chiPhi, String noi, String ghiChu) {
        if (!BAN_DAT_TAY.contains(moi)) {
            throw new NghiepVuException("Trạng thái không hợp lệ: " + moi);
        }
        LocalDate homNay = LocalDate.now(clock);
        store.writeVoid(tx -> {
            Row b = tx.get(Schema.BAN_SAN_PHAM, maBan);
            String cu = b.get("Trang thai");
            if (BAN_DANG_THUE.equals(cu)) {
                throw new NghiepVuException("Bản đang cho thuê – ghi nhận trả đồ ở đơn thuê trước");
            }
            if (cu.equals(moi)) {
                return;
            }
            boolean daGhiChiPhi = false;
            // đóng việc giặt/sửa đang làm
            for (Row gs : tx.where(Schema.GIAT_SUA, r -> r.get("Ma ban san pham").equals(maBan) && GS_DANG_LAM.equals(r.get("Trang thai")))) {
                gs.set("Ngay xong", homNay).set("Trang thai", GS_XONG);
                if (chiPhi != null && chiPhi > 0 && !daGhiChiPhi) {
                    gs.set("Chi phi", gs.num("Chi phi") + chiPhi);
                    daGhiChiPhi = true;
                }
                if (ghiChu != null && !ghiChu.isBlank()) {
                    gs.set("Ghi chu", (gs.get("Ghi chu") + " " + ghiChu).trim());
                }
                tx.update(gs);
            }
            if (BAN_GIAT_SUA.contains(moi) || BAN_DA_KIEM_TRA.equals(moi)) {
                String viec = switch (moi) {
                    case BAN_DANG_GIAT -> "giat";
                    case BAN_DANG_UI -> "ui";
                    case BAN_DANG_SUA -> "sua";
                    default -> "kiem tra";
                };
                boolean xongNgay = BAN_DA_KIEM_TRA.equals(moi);
                Row gs = new Row(Schema.GIAT_SUA).set("Ma ban san pham", maBan).set("Viec", viec)
                        .set("Ngay bat dau", homNay).set("Ngay du kien xong", xongNgay ? homNay : duKienXong)
                        .set("Ngay xong", xongNgay ? homNay : null)
                        .set("Chi phi", daGhiChiPhi || chiPhi == null ? 0 : chiPhi)
                        .set("Noi thuc hien", noi).set("Trang thai", xongNgay ? GS_XONG : GS_DANG_LAM)
                        .set("Ghi chu", daGhiChiPhi ? "" : ghiChu);
                tx.insert(gs);
            }
            b.set("Trang thai", moi).set("Ngay cap nhat trang thai", homNay);
            tx.update(b);
        });
    }

    public List<Row> lichSuGiatSua(String maBan) {
        return store.where(Schema.GIAT_SUA, r -> r.get("Ma ban san pham").equals(maBan)).stream()
                .sorted(Comparator.comparing((Row r) -> r.get("Ngay bat dau")).reversed()).toList();
    }

    public List<Row> giatSuaDangLam() {
        return store.where(Schema.GIAT_SUA, r -> GS_DANG_LAM.equals(r.get("Trang thai")));
    }

    static List<String> tach(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) {
            return out;
        }
        for (String p : s.split("[,;]")) {
            if (!p.isBlank()) {
                out.add(p.trim());
            }
        }
        return out;
    }
}
