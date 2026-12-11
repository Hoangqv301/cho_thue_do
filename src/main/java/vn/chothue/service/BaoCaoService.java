package vn.chothue.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

import org.springframework.stereotype.Service;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;
import vn.chothue.service.DonThueService.DonView;
import vn.chothue.service.KhoService.BanInfo;
import vn.chothue.util.Ngay;

import static vn.chothue.service.TrangThai.*;

/** Báo cáo doanh thu, lợi nhuận, hoàn vốn, sử dụng (mục 7). Mọi số liệu tính từ dòng dữ liệu thực tế. */
@Service
public class BaoCaoService {

    public enum Ky {
        NGAY, TUAN, THANG, NAM
    }

    public record DongKy(String ky, LocalDate tu, long doanhThu, long tienMat, long chuyenKhoan, long thuKhac,
            long chiGiatSua, long chiKhac, long chiNhapHang, long soDonMoi) {
        public long loiNhuanHoatDong() {
            return doanhThu + thuKhac - chiGiatSua - chiKhac;
        }

        public long dongTien() {
            return loiNhuanHoatDong() - chiNhapHang;
        }
    }

    public record HoanVon(BanInfo ban, long soLanThue, long soNgayThue, long doanhThu, long chiGiatSua, long giaNhap,
            LocalDate ngayHoanVon, Long soNgayHoanVon, long soNgayCoThe, double tyLeSuDung) {
        public long conLai() {
            return doanhThu - chiGiatSua - giaNhap;
        }

        public boolean daHoanVon() {
            return conLai() >= 0;
        }
    }

    public record TheoNhom(String nhom, int soBan, long soLanThue, long soNgayThue, long doanhThu, long giaNhap,
            long chiGiatSua, double tyLeSuDung, int soBanDaHoanVon) {
        public long conLai() {
            return doanhThu - chiGiatSua - giaNhap;
        }
    }

    public record TheoKhach(Row khach, int soDon, int soLanTre, long doanhThu, long congNo) {
    }

    public record MatHong(int soBanMat, int soBanHongNang, long giaTriThietHai, long giaNhapThietHai, long daTinhBoiThuong) {
    }

    private final DataStore store;
    private final DonThueService donService;
    private final KhoService kho;
    private final Clock clock;

    public BaoCaoService(DataStore store, DonThueService donService, KhoService kho, Clock clock) {
        this.store = store;
        this.donService = donService;
        this.kho = kho;
        this.clock = clock;
    }

    public static LocalDate dauKy(LocalDate d, Ky ky) {
        return switch (ky) {
            case NGAY -> d;
            case TUAN -> Ngay.dauTuan(d);
            case THANG -> d.withDayOfMonth(1);
            case NAM -> d.withDayOfYear(1);
        };
    }

    public static String tenKy(LocalDate tu, Ky ky) {
        return switch (ky) {
            case NGAY -> Ngay.vn(tu);
            case TUAN -> "Tuần " + Ngay.vn(tu) + "–" + Ngay.vn(tu.plusDays(6));
            case THANG -> String.format("%02d/%d", tu.getMonthValue(), tu.getYear());
            case NAM -> String.valueOf(tu.getYear());
        };
    }

    /** Doanh thu theo ngày thu tiền (mục 4.7) và thu chi, lợi nhuận, dòng tiền theo kỳ (mục 7.2). */
    public List<DongKy> theoKy(Ky ky, LocalDate tu, LocalDate den) {
        Map<LocalDate, long[]> m = new TreeMap<>(Comparator.reverseOrder());
        // [doanhThu, tienMat, chuyenKhoan, thuKhac, chiGiatSua, chiKhac, chiNhap, soDonMoi]
        Function<LocalDate, long[]> slot = d -> m.computeIfAbsent(dauKy(d, ky), k -> new long[8]);
        java.util.function.Predicate<LocalDate> trong = d -> d != null && !d.isBefore(tu) && !d.isAfter(den);

        Map<String, String> trangThaiDon = new HashMap<>();
        store.all(Schema.DON_THUE).forEach(r -> trangThaiDon.put(r.getMa(), r.get("Trang thai")));
        for (Row p : store.all(Schema.THANH_TOAN)) {
            LocalDate d = p.date("Ngay thu");
            int heSo = heSoDoanhThu(p.get("Loai"));
            if (!trong.test(d) || heSo == 0) {
                continue;
            }
            long v = heSo * p.num("So tien");
            long[] s = slot.apply(d);
            s[0] += v;
            if ("Chuyen khoan".equals(p.get("Hinh thuc"))) {
                s[2] += v;
            } else {
                s[1] += v;
            }
        }
        for (Row r : store.all(Schema.THU_CHI)) {
            LocalDate d = r.date("Ngay");
            if (!trong.test(d)) {
                continue;
            }
            if ("thu".equals(r.get("Loai"))) {
                slot.apply(d)[3] += r.num("So tien");
            } else {
                slot.apply(d)[5] += r.num("So tien");
            }
        }
        for (Row gs : store.all(Schema.GIAT_SUA)) {
            LocalDate d = gs.date("Ngay xong") != null ? gs.date("Ngay xong") : gs.date("Ngay bat dau");
            if (trong.test(d) && gs.num("Chi phi") > 0) {
                slot.apply(d)[4] += gs.num("Chi phi");
            }
        }
        for (Row b : store.all(Schema.BAN_SAN_PHAM)) {
            LocalDate d = b.date("Ngay nhap");
            if (trong.test(d)) {
                slot.apply(d)[6] += b.num("Gia nhap");
            }
        }
        for (Row don : store.all(Schema.DON_THUE)) {
            LocalDate d = don.date("Ngay dat");
            if (trong.test(d) && !DON_HUY.equals(don.get("Trang thai"))) {
                slot.apply(d)[7]++;
            }
        }
        List<DongKy> out = new ArrayList<>();
        m.forEach((k, s) -> out.add(new DongKy(tenKy(k, ky), k, s[0], s[1], s[2], s[3], s[4], s[5], s[6], s[7])));
        return out;
    }

    public DongKy tong(List<DongKy> ds) {
        long[] s = new long[8];
        for (DongKy d : ds) {
            s[0] += d.doanhThu();
            s[1] += d.tienMat();
            s[2] += d.chuyenKhoan();
            s[3] += d.thuKhac();
            s[4] += d.chiGiatSua();
            s[5] += d.chiKhac();
            s[6] += d.chiNhapHang();
            s[7] += d.soDonMoi();
        }
        return new DongKy("Tổng", null, s[0], s[1], s[2], s[3], s[4], s[5], s[6], s[7]);
    }

    /**
     * Hoàn vốn và tỷ lệ sử dụng từng bản. Doanh thu của bản = phần tiền thuê của dòng (chia theo tỷ lệ giá trong đơn)
     * + phí hỏng/mất của dòng + phần phí trễ/vệ sinh chia theo tỷ lệ.
     */
    public List<HoanVon> hoanVon() {
        LocalDate hn = LocalDate.now(clock);
        Map<String, List<long[]>> suKien = new HashMap<>(); // maBan -> [epochDay, soTien]
        Map<String, long[]> tk = new HashMap<>(); // maBan -> [soLan, soNgay, doanhThu, chiGiatSua]
        for (DonView v : donService.danhSach()) {
            String st = v.trangThai();
            if (!(DON_DA_NHAN.equals(st) || DON_DA_TRA.equals(st) || DON_HOAN_TAT.equals(st))) {
                continue;
            }
            LocalDate nhan = v.don().date("Ngay nhan");
            LocalDate ket = v.don().date("Ngay tra thuc te") != null ? v.don().date("Ngay tra thuc te")
                    : (v.don().date("Ngay hen tra").isAfter(hn) ? hn : v.don().date("Ngay hen tra"));
            long soNgay = Math.max(1, Ngay.soNgayTinhCaHaiDau(nhan, ket.isBefore(nhan) ? nhan : ket));
            long giaGoc = v.dong().stream().mapToLong(d -> d.ct().num("Gia thue ngay ap dung")).sum();
            for (DonThueService.Dong d : v.dong()) {
                String mb = d.ct().get("Ma ban san pham");
                double tyLe = giaGoc == 0 ? 1.0 / v.dong().size() : (double) d.ct().num("Gia thue ngay ap dung") / giaGoc;
                long dt = Math.round(v.tong().tienThue() * tyLe + (v.tong().phiTre() + v.tong().phiVeSinh()) * tyLe)
                        + d.ct().num("Phi hong mat");
                long[] t = tk.computeIfAbsent(mb, k -> new long[4]);
                t[0]++;
                t[1] += soNgay;
                t[2] += dt;
                suKien.computeIfAbsent(mb, k -> new ArrayList<>()).add(new long[] {ket.toEpochDay(), dt});
            }
        }
        for (Row gs : store.all(Schema.GIAT_SUA)) {
            String mb = gs.get("Ma ban san pham");
            long cp = gs.num("Chi phi");
            if (cp == 0) {
                continue;
            }
            tk.computeIfAbsent(mb, k -> new long[4])[3] += cp;
            LocalDate d = gs.date("Ngay bat dau");
            suKien.computeIfAbsent(mb, k -> new ArrayList<>()).add(new long[] {d == null ? hn.toEpochDay() : d.toEpochDay(), -cp});
        }
        List<HoanVon> out = new ArrayList<>();
        for (BanInfo b : kho.danhSachBan()) {
            long[] t = tk.getOrDefault(b.ma(), new long[4]);
            long giaNhap = b.ban().num("Gia nhap");
            LocalDate ngayNhap = b.ban().date("Ngay nhap");
            LocalDate hv = null;
            long so = -giaNhap;
            List<long[]> ev = new ArrayList<>(suKien.getOrDefault(b.ma(), List.of()));
            ev.sort(Comparator.comparingLong(e -> e[0]));
            if (so >= 0 && ngayNhap != null) {
                hv = ngayNhap;
            }
            for (long[] e : ev) {
                so += e[1];
                if (hv == null && so >= 0) {
                    hv = LocalDate.ofEpochDay(e[0]);
                }
                if (so < 0) {
                    hv = null;
                }
            }
            LocalDate ketThuc = hn;
            String st = b.ban().get("Trang thai");
            if ((BAN_MAT.equals(st) || BAN_NGUNG.equals(st)) && b.ban().date("Ngay cap nhat trang thai") != null) {
                ketThuc = b.ban().date("Ngay cap nhat trang thai");
            }
            long coThe = ngayNhap == null ? 0 : Math.max(1, Ngay.soNgayTinhCaHaiDau(ngayNhap, ketThuc.isBefore(ngayNhap) ? ngayNhap : ketThuc));
            double tyLe = coThe == 0 ? 0 : Math.min(1.0, (double) t[1] / coThe);
            Long soNgayHv = hv != null && ngayNhap != null ? Ngay.between(ngayNhap, hv) : null;
            out.add(new HoanVon(b, t[0], t[1], t[2], t[3], giaNhap, hv, soNgayHv, coThe, tyLe));
        }
        out.sort(Comparator.comparingLong(HoanVon::conLai).reversed());
        return out;
    }

    /** Gộp theo mẫu / size / màu (mục 7.2: cái nào cho thuê nhiều, cái nào nằm kho). */
    public List<TheoNhom> theoNhom(List<HoanVon> hv, Function<HoanVon, String> khoa) {
        Map<String, List<HoanVon>> g = new TreeMap<>();
        hv.forEach(h -> g.computeIfAbsent(khoa.apply(h), k -> new ArrayList<>()).add(h));
        List<TheoNhom> out = new ArrayList<>();
        g.forEach((k, ds) -> {
            long coThe = ds.stream().mapToLong(HoanVon::soNgayCoThe).sum();
            long ngay = ds.stream().mapToLong(HoanVon::soNgayThue).sum();
            out.add(new TheoNhom(k, ds.size(), ds.stream().mapToLong(HoanVon::soLanThue).sum(), ngay,
                    ds.stream().mapToLong(HoanVon::doanhThu).sum(), ds.stream().mapToLong(HoanVon::giaNhap).sum(),
                    ds.stream().mapToLong(HoanVon::chiGiatSua).sum(), coThe == 0 ? 0 : Math.min(1.0, (double) ngay / coThe),
                    (int) ds.stream().filter(HoanVon::daHoanVon).count()));
        });
        out.sort(Comparator.comparingDouble(TheoNhom::tyLeSuDung).reversed());
        return out;
    }

    public List<TheoKhach> theoKhach() {
        Map<String, List<DonView>> g = new HashMap<>();
        for (DonView v : donService.danhSach()) {
            if (!DON_HUY.equals(v.trangThai())) {
                g.computeIfAbsent(v.don().get("Ma khach"), k -> new ArrayList<>()).add(v);
            }
        }
        List<TheoKhach> out = new ArrayList<>();
        g.forEach((ma, ds) -> {
            Row k = store.find(Schema.KHACH_HANG, ma).orElse(null);
            if (k == null) {
                return;
            }
            int tre = (int) ds.stream().filter(v -> v.tong().soNgayTre() > 0).count();
            long dt = ds.stream().mapToLong(v -> v.tong().tienThue() + v.tong().phatSinh()).sum();
            long no = ds.stream().mapToLong(v -> v.tong().congNo()).sum();
            out.add(new TheoKhach(k, ds.size(), tre, dt, no));
        });
        out.sort(Comparator.comparingLong(TheoKhach::doanhThu).reversed());
        return out;
    }

    /** Số đơn theo tháng nhận đồ trong 24 tháng gần nhất – nhận biết mùa cao điểm. */
    public Map<String, long[]> theoThang() {
        LocalDate tu = LocalDate.now(clock).withDayOfMonth(1).minusMonths(23);
        Map<String, long[]> m = new TreeMap<>();
        for (int i = 0; i < 24; i++) {
            LocalDate d = tu.plusMonths(i);
            m.put(String.format("%d-%02d", d.getYear(), d.getMonthValue()), new long[2]);
        }
        for (DonView v : donService.danhSach()) {
            LocalDate n = v.don().date("Ngay nhan");
            if (n == null || DON_HUY.equals(v.trangThai())) {
                continue;
            }
            long[] s = m.get(String.format("%d-%02d", n.getYear(), n.getMonthValue()));
            if (s != null) {
                s[0]++;
                s[1] += v.tong().tienThue();
            }
        }
        return m;
    }

    public MatHong matHong() {
        int mat = 0, hong = 0;
        long gt = 0, gn = 0;
        for (BanInfo b : kho.danhSachBan()) {
            String st = b.ban().get("Trang thai");
            if (BAN_MAT.equals(st) || BAN_HONG_NANG.equals(st)) {
                if (BAN_MAT.equals(st)) {
                    mat++;
                } else {
                    hong++;
                }
                gt += b.sp() == null ? 0 : b.sp().num("Gia tri thay the");
                gn += b.ban().num("Gia nhap");
            }
        }
        long boiThuong = store.all(Schema.CHI_TIET_DON).stream().mapToLong(r -> r.num("Phi hong mat")).sum();
        return new MatHong(mat, hong, gt, gn, boiThuong);
    }

    /** Tổng cọc đảm bảo đang giữ hộ khách (không phải doanh thu). */
    public long cocDangGiu() {
        return donService.danhSach().stream().filter(v -> !DON_HUY.equals(v.trangThai()))
                .mapToLong(v -> Math.max(0, v.tong().cocDangGiu())).sum();
    }
}
