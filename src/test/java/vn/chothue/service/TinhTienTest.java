package vn.chothue.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/** Các ví dụ trong mục 4.1 và 4.2 của plan. */
class TinhTienTest {

    @Test
    void soNgayTinhCaNgayNhanVaNgayTra() {
        assertEquals(3, TinhTien.soNgayThue(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 12)));
        assertEquals(1, TinhTien.soNgayThue(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 10)));
    }

    @Test
    void soNgayTre() {
        assertEquals(2, TinhTien.soNgayTre(LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 14)));
        assertEquals(0, TinhTien.soNgayTre(LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 11)));
    }

    @Test
    void phiTreTheoNgay() {
        var q = new QuyTac.PhiTreMon("NGAY", 50_000, "KHONG", 1_000_000);
        assertEquals(150_000, TinhTien.phiTre(q, 200_000, 3));
    }

    @Test
    void phiTreTheoPhanTram() {
        var q = new QuyTac.PhiTreMon("PHAN_TRAM", 25, "KHONG", 1_000_000);
        assertEquals(150_000, TinhTien.phiTre(q, 200_000, 3));
    }

    @Test
    void tranPhiTre() {
        // 50.000đ/ngày, trần 500.000đ, trễ 20 ngày -> 500.000đ
        var q = new QuyTac.PhiTreMon("NGAY", 50_000, "500000", 2_000_000);
        assertEquals(500_000, TinhTien.phiTre(q, 200_000, 20));
        // không trần: tăng mãi
        var khong = new QuyTac.PhiTreMon("NGAY", 50_000, "KHONG", 2_000_000);
        assertEquals(1_000_000, TinhTien.phiTre(khong, 200_000, 20));
        // mặc định: 100% giá thuê, trần = giá trị thay thế
        var macDinh = new QuyTac.PhiTreMon("PHAN_TRAM", 100, "THAY_THE", 1_000_000);
        assertEquals(1_000_000, TinhTien.phiTre(macDinh, 200_000, 30));
        assertEquals(600_000, TinhTien.phiTre(macDinh, 200_000, 3));
    }

    @Test
    void docSoTien() {
        assertEquals(200_000, vn.chothue.sheet.Row.parseLong("200.000"));
        assertEquals(200_000, vn.chothue.sheet.Row.parseLong("200000.0"));
        assertEquals(200_000, vn.chothue.sheet.Row.parseLong("200,000đ"));
        assertEquals(0, vn.chothue.sheet.Row.parseLong(""));
        assertEquals(1_500_000, vn.chothue.sheet.Row.parseLong("1.500.000"));
        assertEquals(-50_000, vn.chothue.sheet.Row.parseLong("-50.000"));
        assertEquals(3, vn.chothue.sheet.Row.parseLong("2.5"));
    }
}
