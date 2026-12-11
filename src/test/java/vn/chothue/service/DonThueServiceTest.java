package vn.chothue.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.LocalJsonBackend;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;

import static vn.chothue.service.TrangThai.*;

/** Luồng đơn thuê đầy đủ trên dữ liệu trong bộ nhớ. */
class DonThueServiceTest {

    static final LocalDate HOM_NAY = LocalDate.of(2026, 12, 10);

    DataStore store;
    CauHinhService cauHinh;
    KhoService kho;
    KhachService khach;
    DonThueService don;
    List<Object> events = new ArrayList<>();
    String khachMa;
    List<String> ban; // 2 bản của váy: giá 200.000/ngày, thay thế 1.000.000

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(HOM_NAY.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant(), ZoneId.of("Asia/Ho_Chi_Minh"));
        store = new DataStore(new LocalJsonBackend(null), Schema.MAIN, Duration.ZERO, clock);
        store.init();
        cauHinh = new CauHinhService(store, clock);
        cauHinh.khoiTao();
        kho = new KhoService(store, clock);
        khach = new KhachService(store);
        don = new DonThueService(store, cauHinh, clock, events::add);
        String sp = kho.luuMau(null, Map.of("ten", "Váy", "giaThue", "200000", "giaTriThayThe", "1000000"));
        ban = kho.themBan(sp, "M", "Đỏ", 2, HOM_NAY.minusMonths(1), 600_000, "", "");
        khachMa = khach.luu(null, Map.of("hoTen", "Lan", "sdt", "0901234567"));
    }

    String tao(LocalDate nhan, LocalDate tra, String maBan, long coc) {
        return don.taoDon(new DonThueService.YeuCauTaoDon(khachMa, nhan, tra, List.of(maBan), 0, 0, "", coc, "Tien mat", false));
    }

    @Test
    void maTuSinhVaTienThue() {
        String ma = tao(HOM_NAY, HOM_NAY.plusDays(2), ban.get(0), 300_000);
        assertEquals("DT-000001", ma);
        var v = don.xem(ma);
        assertEquals(3, v.tong().soNgay());
        assertEquals(600_000, v.tong().tienThue());
        assertEquals(300_000, v.tong().daThuThue());
        assertEquals(300_000, v.tong().conPhaiThu());
        assertEquals(DON_DAT_CHO, v.trangThai());
        // quy tắc được chụp vào đơn
        assertEquals(1_000_000, v.quyTac().choBan(ban.get(0)).giaTriThayThe);
    }

    @Test
    void trungLichVaQuyTacDPlus1() {
        tao(HOM_NAY, HOM_NAY.plusDays(2), ban.get(0), 0); // chiếm 10–12
        assertThrows(NghiepVuException.class, () -> tao(HOM_NAY.plusDays(2), HOM_NAY.plusDays(4), ban.get(0), 0));
        // trả ngày D thì nhận sớm nhất D+1
        tao(HOM_NAY.plusDays(3), HOM_NAY.plusDays(4), ban.get(0), 0);
        // bản khác vẫn trống
        tao(HOM_NAY, HOM_NAY.plusDays(2), ban.get(1), 0);
        var tim = don.timBan(null, "M", "do", HOM_NAY.plusDays(1), HOM_NAY.plusDays(1));
        assertTrue(tim.stream().noneMatch(DonThueService.BanTrong::trong));
    }

    @Test
    void ngayDemChanThem() {
        cauHinh.luu(Map.of(CauHinhService.NGAY_DEM, "1"));
        tao(HOM_NAY, HOM_NAY.plusDays(2), ban.get(0), 0);
        assertThrows(NghiepVuException.class, () -> tao(HOM_NAY.plusDays(3), HOM_NAY.plusDays(4), ban.get(0), 0));
        tao(HOM_NAY.plusDays(4), HOM_NAY.plusDays(5), ban.get(0), 0);
    }

    @Test
    void chiGiaoKhiSanSang() {
        String ma = tao(HOM_NAY, HOM_NAY.plusDays(2), ban.get(0), 0);
        kho.doiTrangThai(ban.get(0), BAN_DANG_GIAT, HOM_NAY, 30_000L, "Tiệm A", "");
        assertThrows(NghiepVuException.class, () -> don.nhanDo(ma, null, 0, "Tien mat", 0, "Tien mat"));
        kho.doiTrangThai(ban.get(0), BAN_SAN_SANG, null, null, null, null);
        don.nhanDo(ma, null, 600_000, "Tien mat", 500_000, "Tien mat");
        assertEquals(BAN_DANG_THUE, store.get(Schema.BAN_SAN_PHAM, ban.get(0)).get("Trang thai"));
        var gs = kho.lichSuGiatSua(ban.get(0));
        assertEquals(1, gs.size());
        assertEquals(GS_XONG, gs.get(0).get("Trang thai"));
        assertEquals(30_000, gs.get(0).num("Chi phi"));
    }

    @Test
    void banHongNangChanDatLich() {
        kho.doiTrangThai(ban.get(0), BAN_HONG_NANG, null, null, null, null);
        assertThrows(NghiepVuException.class, () -> tao(HOM_NAY.plusDays(5), HOM_NAY.plusDays(6), ban.get(0), 0));
        // đang xử lý vẫn đặt được cho ngày tương lai
        kho.doiTrangThai(ban.get(1), BAN_CHO_XU_LY, null, null, null, null);
        tao(HOM_NAY.plusDays(5), HOM_NAY.plusDays(6), ban.get(1), 0);
    }

    /** Ví dụ 1 mục 4.4: cọc 500.000, trễ 3 ngày × 50.000, không hỏng -> hoàn 350.000. */
    @Test
    void doiSoatHoanCocDu() {
        String ma = tao(HOM_NAY, HOM_NAY.plusDays(2), ban.get(0), 0);
        don.nhanDo(ma, null, 600_000, "Tien mat", 500_000, "Tien mat");
        var kq = don.traDo(ma, new DonThueService.YeuCauTra(HOM_NAY.plusDays(5), List.of(), 150_000, 0, 0, "Tien mat", true, ""));
        assertEquals(150_000, kq.daTruCoc());
        assertEquals(350_000, kq.hoanCoc());
        assertEquals(0, kq.congNo());
        assertEquals(DON_HOAN_TAT, kq.trangThai());
        var v = don.xem(ma);
        assertEquals(0, v.tong().cocDangGiu());
        assertEquals(0, v.tong().conPhaiThu());
        assertEquals(3, v.tong().soNgayTre());
        assertEquals(BAN_CHO_XU_LY, store.get(Schema.BAN_SAN_PHAM, ban.get(0)).get("Trang thai"));
        assertEquals(1, events.size());
    }

    /** Ví dụ 2 mục 4.4: trễ 5 × 50.000 + hỏng nặng 400.000 = 650.000 > cọc 500.000 -> thiếu 150.000. */
    @Test
    void doiSoatThieuCocGhiCongNoRoiThuNo() {
        String ma = tao(HOM_NAY, HOM_NAY.plusDays(2), ban.get(0), 0);
        don.nhanDo(ma, null, 600_000, "Tien mat", 500_000, "Tien mat");
        String ct = store.all(Schema.CHI_TIET_DON).get(0).getMa();
        var kq = don.traDo(ma, new DonThueService.YeuCauTra(HOM_NAY.plusDays(7),
                List.of(new DonThueService.DongTra(ct, TT_HONG_NANG, 400_000, "rách thân")), 250_000, 0, 0, "Tien mat", true, ""));
        assertEquals(650_000, kq.tongPhaiThu());
        assertEquals(500_000, kq.daTruCoc());
        assertEquals(0, kq.hoanCoc());
        assertEquals(150_000, kq.congNo());
        assertEquals(DON_DA_TRA, kq.trangThai());
        assertEquals(BAN_HONG_NANG, store.get(Schema.BAN_SAN_PHAM, ban.get(0)).get("Trang thai"));

        don.ghiThanhToan(ma, TT_THU_THEM, 150_000, "Chuyen khoan", "", null);
        var v = don.xem(ma);
        assertEquals(DON_HOAN_TAT, v.trangThai());
        assertEquals(0, v.tong().congNo());
        // trừ cọc: phí trễ trước, rồi hỏng/mất
        long truTre = v.thanhToan().stream().filter(p -> p.get("Loai").equals(TT_TRU_COC_PHI_TRE)).mapToLong(p -> p.num("So tien")).sum();
        long truHong = v.thanhToan().stream().filter(p -> p.get("Loai").equals(TT_TRU_COC_HONG_MAT)).mapToLong(p -> p.num("So tien")).sum();
        assertEquals(250_000, truTre);
        assertEquals(250_000, truHong);
    }

    @Test
    void goiYPhiTreTheoQuyTacChup() {
        String ma = tao(HOM_NAY, HOM_NAY.plusDays(2), ban.get(0), 0);
        // đổi quy tắc sau khi tạo đơn: đơn cũ không bị ảnh hưởng
        cauHinh.luu(Map.of(CauHinhService.PHI_TRE_GIA_TRI, "50"));
        var v = don.xem(ma);
        assertEquals(600_000, don.goiYPhiTre(v, HOM_NAY.plusDays(5))); // 100% × 200.000 × 3
        assertEquals(1_000_000, don.goiYPhiTre(v, HOM_NAY.plusDays(30))); // trần = giá trị thay thế
    }

    @Test
    void huyDonHoanCocGiuCho() {
        String ma = tao(HOM_NAY.plusDays(3), HOM_NAY.plusDays(4), ban.get(0), 200_000);
        don.huyDon(ma, 200_000, "Tien mat", "khách đổi ý");
        var v = don.xem(ma);
        assertEquals(DON_HUY, v.trangThai());
        assertEquals(0, v.tong().daThuThue());
        // bản được giải phóng
        tao(HOM_NAY.plusDays(3), HOM_NAY.plusDays(4), ban.get(0), 0);
    }

    @Test
    void doanhThuTheoNgayThu() {
        String ma = tao(HOM_NAY, HOM_NAY.plusDays(2), ban.get(0), 300_000);
        don.nhanDo(ma, null, 300_000, "Chuyen khoan", 500_000, "Tien mat");
        don.traDo(ma, new DonThueService.YeuCauTra(HOM_NAY.plusDays(3), List.of(), 200_000, 0, 0, "Tien mat", true, ""));
        Clock clock = Clock.fixed(HOM_NAY.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant(), ZoneId.of("Asia/Ho_Chi_Minh"));
        var bc = new BaoCaoService(store, don, kho, clock);
        var ngay = bc.theoKy(BaoCaoService.Ky.NGAY, HOM_NAY.minusDays(1), HOM_NAY.plusDays(10));
        // ngày 10: cọc giữ chỗ 300k + thu tiền thuê 300k (cọc đảm bảo không tính)
        var d10 = ngay.stream().filter(d -> d.tu().equals(HOM_NAY)).findFirst().orElseThrow();
        assertEquals(600_000, d10.doanhThu());
        assertEquals(300_000, d10.chuyenKhoan());
        // ngày 13: trừ cọc phí trễ 200k (hoàn 300k không tính)
        var d13 = ngay.stream().filter(d -> d.tu().equals(HOM_NAY.plusDays(3))).findFirst().orElseThrow();
        assertEquals(200_000, d13.doanhThu());
        // chi nhập hàng 2 bản × 600k nằm ở dòng tiền, không ở lợi nhuận hoạt động
        var thang = bc.tong(bc.theoKy(BaoCaoService.Ky.THANG, HOM_NAY.minusMonths(2), HOM_NAY.plusDays(10)));
        assertEquals(800_000, thang.loiNhuanHoatDong());
        assertEquals(800_000 - 1_200_000, thang.dongTien());
        // hoàn vốn bản 0: doanh thu 600k thuê + 200k phí trễ = 800k > giá nhập 600k
        var hv = bc.hoanVon().stream().filter(h -> h.ban().ma().equals(ban.get(0))).findFirst().orElseThrow();
        assertEquals(800_000, hv.doanhThu());
        assertTrue(hv.daHoanVon());
        assertFalse(bc.hoanVon().stream().filter(h -> h.ban().ma().equals(ban.get(1))).findFirst().orElseThrow().daHoanVon());
    }

    @Test
    void khachDanhSachDen() {
        String k = khach.luu(null, Map.of("hoTen", "Xấu", "sdt", "0911111111", "danhSachDen", "on"));
        assertThrows(NghiepVuException.class, () -> don.taoDon(new DonThueService.YeuCauTaoDon(k, HOM_NAY,
                HOM_NAY.plusDays(1), List.of(ban.get(0)), 0, 0, "", 0, "Tien mat", false)));
        don.taoDon(new DonThueService.YeuCauTaoDon(k, HOM_NAY, HOM_NAY.plusDays(1), List.of(ban.get(0)), 0, 0, "", 0, "Tien mat", true));
    }

    @Test
    void trungSoDienThoai() {
        assertThrows(NghiepVuException.class, () -> khach.luu(null, Map.of("hoTen", "B", "sdt", "090 123 4567")));
    }

    @Test
    void xoaThuChiGiuThuTuDong() {
        var tc = new ThuChiService(store);
        String a = tc.them(HOM_NAY, "chi", "Mat bang", 1_000_000, "", "");
        String b = tc.them(HOM_NAY, "chi", "Dien nuoc", 200_000, "", "");
        tc.xoa(a);
        List<Row> ds = tc.danhSach(null, null);
        assertEquals(1, ds.size());
        assertEquals(b, ds.get(0).getMa());
        // mã mới không trùng
        assertEquals("TC-000003", tc.them(HOM_NAY, "thu", "Khac", 1, "", ""));
    }
}
