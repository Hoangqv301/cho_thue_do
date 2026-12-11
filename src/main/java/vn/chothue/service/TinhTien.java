package vn.chothue.service;

import java.time.LocalDate;

import vn.chothue.util.Ngay;

/** Các công thức tính tiền (mục 4.1, 4.2). Không phụ thuộc dữ liệu để dễ kiểm thử. */
public final class TinhTien {

    private TinhTien() {
    }

    /** Số ngày thuê = ngày hẹn trả − ngày nhận + 1 (tính cả hai đầu). */
    public static long soNgayThue(LocalDate nhan, LocalDate henTra) {
        if (nhan == null || henTra == null) {
            return 0;
        }
        return Math.max(1, Ngay.soNgayTinhCaHaiDau(nhan, henTra));
    }

    /** Số ngày trễ = ngày trả thực tế − ngày hẹn trả (không âm). */
    public static long soNgayTre(LocalDate henTra, LocalDate traThucTe) {
        if (henTra == null || traThucTe == null) {
            return 0;
        }
        return Math.max(0, Ngay.between(henTra, traThucTe));
    }

    /** Phí trễ một ngày của một món. */
    public static long phiTreMotNgay(QuyTac.PhiTreMon q, long giaThueNgay) {
        if ("NGAY".equals(q.cheDo)) {
            return q.giaTri;
        }
        return Math.round(giaThueNgay * q.giaTri / 100.0);
    }

    /** Trần phí trễ; -1 = không trần. */
    public static long tran(QuyTac.PhiTreMon q) {
        if (q.tran == null || q.tran.isBlank() || "THAY_THE".equals(q.tran)) {
            return q.giaTriThayThe > 0 ? q.giaTriThayThe : -1;
        }
        if ("KHONG".equals(q.tran)) {
            return -1;
        }
        long t = vn.chothue.sheet.Row.parseLong(q.tran);
        return t > 0 ? t : -1;
    }

    /** Phí trễ của một món sau khi áp trần. */
    public static long phiTre(QuyTac.PhiTreMon q, long giaThueNgay, long soNgayTre) {
        if (soNgayTre <= 0) {
            return 0;
        }
        long phi = phiTreMotNgay(q, giaThueNgay) * soNgayTre;
        long tran = tran(q);
        return tran >= 0 ? Math.min(phi, tran) : phi;
    }

    public static long phanTram(long goc, long phanTram) {
        return Math.round(goc * phanTram / 100.0);
    }
}
