package vn.chothue.sheet;

import java.util.List;
import java.util.Set;

/** Cấu trúc các tab (tên và cột tiếng Việt không dấu, theo mục 3 của plan). */
public final class Schema {

    private Schema() {
    }

    public static final TabDef SAN_PHAM = new TabDef("SanPham", "Ma", "SP",
            List.of("Ma", "Ten san pham", "Danh muc", "Mo ta", "Gia thue ngay", "Gia tri thay the",
                    "Che do phi tre", "Gia tri phi tre", "Tran phi tre", "Dang dung"),
            Set.of("Gia thue ngay", "Gia tri thay the", "Gia tri phi tre"));

    public static final TabDef BAN_SAN_PHAM = new TabDef("BanSanPham", "Ma", "BSP",
            List.of("Ma", "Ma san pham", "Size", "Mau", "Ngay nhap", "Gia nhap", "Nha cung cap", "Trang thai",
                    "Ngay cap nhat trang thai", "Ghi chu"),
            Set.of("Gia nhap"));

    public static final TabDef KHACH_HANG = new TabDef("KhachHang", "Ma", "KH",
            List.of("Ma", "Ho ten", "So dien thoai", "Zalo", "Email", "Ghi chu", "Danh sach den", "Dang dung"),
            Set.of());

    public static final TabDef DON_THUE = new TabDef("DonThue", "Ma", "DT",
            List.of("Ma", "Ma khach", "Ngay dat", "Ngay nhan", "Ngay hen tra", "Ngay tra thuc te", "Trang thai",
                    "Giam gia", "Phu thu", "Phi tre", "Phi ve sinh", "Quy tac ap dung", "Ghi chu"),
            Set.of("Giam gia", "Phu thu", "Phi tre", "Phi ve sinh"));

    public static final TabDef CHI_TIET_DON = new TabDef("ChiTietDonThue", "Ma", "CT",
            List.of("Ma", "Ma don", "Ma ban san pham", "Gia thue ngay ap dung", "Coc dam bao", "Tinh trang khi tra",
                    "Phi hong mat", "Ghi chu"),
            Set.of("Gia thue ngay ap dung", "Coc dam bao", "Phi hong mat"));

    public static final TabDef THANH_TOAN = new TabDef("ThanhToan", "Ma", "TT",
            List.of("Ma", "Ma don", "Ngay thu", "Loai", "So tien", "Hinh thuc", "Ghi chu"),
            Set.of("So tien"));

    public static final TabDef GIAT_SUA = new TabDef("LichSuGiatSua", "Ma", "GS",
            List.of("Ma", "Ma ban san pham", "Viec", "Ngay bat dau", "Ngay du kien xong", "Ngay xong", "Chi phi",
                    "Noi thuc hien", "Trang thai", "Ghi chu"),
            Set.of("Chi phi"));

    public static final TabDef THU_CHI = new TabDef("ThuChi", "Ma", "TC",
            List.of("Ma", "Ngay", "Loai", "Nhom", "So tien", "Ma ban san pham", "Ghi chu"),
            Set.of("So tien"));

    public static final TabDef NHAT_KY = new TabDef("NhatKyThongBao", "Ma", "TB",
            List.of("Ma", "Ngay gui", "Loai", "Kenh", "Doi tuong", "Tom tat", "Ket qua", "Khoa chong trung"),
            Set.of());

    public static final TabDef CAU_HINH = new TabDef("CauHinh", "Khoa", null,
            List.of("Khoa", "Gia tri", "Ngay doi", "Ghi chu"),
            Set.of());

    /** Các tab của file Sheet dữ liệu chính. */
    public static final List<TabDef> MAIN = List.of(SAN_PHAM, BAN_SAN_PHAM, KHACH_HANG, DON_THUE, CHI_TIET_DON,
            THANH_TOAN, GIAT_SUA, THU_CHI, NHAT_KY, CAU_HINH);

    /** Tab ảnh, nằm trong file Sheet "Anh" riêng (mục 5). */
    public static final TabDef ANH = new TabDef("AnhSanPham", "Ma", "ANH",
            List.of("Ma", "Ma san pham", "Mau", "Thu tu", "Anh nho", "Anh lon 1", "Anh lon 2", "Anh lon 3",
                    "Kich thuoc KB", "Ngay tao"),
            Set.of("Thu tu", "Kich thuoc KB"));

    public static TabDef byName(String name) {
        for (TabDef t : MAIN) {
            if (t.name().equals(name)) {
                return t;
            }
        }
        if (ANH.name().equals(name)) {
            return ANH;
        }
        throw new IllegalArgumentException("Không có tab " + name);
    }
}
