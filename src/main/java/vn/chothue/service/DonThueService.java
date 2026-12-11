package vn.chothue.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;
import vn.chothue.util.Ngay;

import static vn.chothue.service.TrangThai.*;

/** Đơn thuê: tạo, giao đồ, trả đồ + đối soát, thu tiền, hủy (mục 4). */
@Service
public class DonThueService {

    // ------------------------------------------------------------------ kiểu dữ liệu xem

    /** Một dòng đơn kèm bản và mẫu. */
    public record Dong(Row ct, Row ban, Row sp) {
        public String moTa() {
            String ten = sp == null ? "?" : sp.get("Ten san pham");
            return ban == null ? ten : ten + " · " + ban.get("Size") + " · " + ban.get("Mau");
        }

        public long giaTriThayThe() {
            return sp == null ? 0 : sp.num("Gia tri thay the");
        }
    }

    /** Các con số của một đơn, tính từ dòng đơn và các dòng thanh toán thực tế. */
    public record Tong(long soNgay, long tienThueGoc, long tienThue, long daThuThue, long phiTre, long phiHongMat,
            long phiVeSinh, long phatSinh, long truCoc, long thuThem, long cocDaThu, long cocDaHoan, long cocDangGiu,
            long conPhaiThu, long congNo, long soNgayTre, boolean quaHan) {
    }

    public record DonView(Row don, Row khach, List<Dong> dong, List<Row> thanhToan, Tong tong, QuyTac quyTac) {
        public String ma() {
            return don.getMa();
        }

        public String trangThai() {
            return don.get("Trang thai");
        }

        public String tenKhach() {
            return khach == null ? don.get("Ma khach") : khach.get("Ho ten");
        }

        public String tomTatDo() {
            return String.join("; ", dong.stream().map(Dong::moTa).toList());
        }
    }

    public record BanTrong(KhoService.BanInfo info, boolean trong, String lyDo, boolean canhBao) {
    }

    public record YeuCauTaoDon(String maKhach, LocalDate nhan, LocalDate henTra, List<String> maBan, long giamGia,
            long phuThu, String ghiChu, long cocGiuCho, String hinhThuc, boolean boQuaDanhSachDen) {
    }

    public record DongTra(String maCt, String tinhTrang, long phi, String ghiChu) {
    }

    public record YeuCauTra(LocalDate ngayTra, List<DongTra> dong, long phiTre, long phiVeSinh, long thuThem,
            String hinhThuc, boolean hoanCocNgay, String ghiChu) {
    }

    public record KetQuaTra(long tongPhaiThu, long daTruCoc, long hoanCoc, long thuThem, long congNo, String trangThai) {
    }

    /** Sự kiện để gửi thông báo cho chủ sau khi trả đồ (mục 6.1). */
    public record DaTraDoEvent(String maDon, List<String> moTaDo) {
    }

    private final DataStore store;
    private final CauHinhService cauHinh;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public DonThueService(DataStore store, CauHinhService cauHinh, Clock clock, ApplicationEventPublisher events) {
        this.store = store;
        this.cauHinh = cauHinh;
        this.clock = clock;
        this.events = events;
    }

    private LocalDate homNay() {
        return LocalDate.now(clock);
    }

    // ------------------------------------------------------------------ xem

    public DonView xem(String ma) {
        DuLieu d = DuLieu.of(store);
        Row don = d.don.get(ma);
        if (don == null) {
            throw new vn.chothue.sheet.NotFoundException("Không có đơn " + ma);
        }
        return view(d, don);
    }

    public List<DonView> danhSach() {
        DuLieu d = DuLieu.of(store);
        return d.don.values().stream().map(r -> view(d, r))
                .sorted(Comparator.comparing((DonView v) -> v.don().get("Ngay nhan")).reversed()
                        .thenComparing(DonView::ma, Comparator.reverseOrder()))
                .toList();
    }

    public List<DonView> cuaKhach(String maKhach) {
        return danhSach().stream().filter(v -> v.don().get("Ma khach").equals(maKhach)).toList();
    }

    public List<DonView> cuaBan(String maBan) {
        DuLieu d = DuLieu.of(store);
        Set<String> maDon = new HashSet<>();
        d.ctTheoBan(maBan).forEach(ct -> maDon.add(ct.get("Ma don")));
        return maDon.stream().map(d.don::get).filter(java.util.Objects::nonNull).map(r -> view(d, r))
                .sorted(Comparator.comparing((DonView v) -> v.don().get("Ngay nhan")).reversed()).toList();
    }

    DonView view(DuLieu d, Row don) {
        List<Dong> dong = new ArrayList<>();
        for (Row ct : d.ct(don.getMa())) {
            Row b = d.ban.get(ct.get("Ma ban san pham"));
            dong.add(new Dong(ct, b, d.spCuaBan(b)));
        }
        List<Row> tt = d.tt(don.getMa()).stream().sorted(Comparator.comparing((Row r) -> r.get("Ngay thu"))
                .thenComparing(Row::getMa)).toList();
        QuyTac q = QuyTac.fromJson(don.get("Quy tac ap dung"), cauHinh.quyTacHienHanh());
        return new DonView(don, d.khach.get(don.get("Ma khach")), dong, tt, tinh(don, d.ct(don.getMa()), tt, homNay()), q);
    }

    /** Tính các khoản của đơn (mục 4.3). */
    public static Tong tinh(Row don, List<Row> cts, List<Row> tts, LocalDate homNay) {
        LocalDate nhan = don.date("Ngay nhan");
        LocalDate henTra = don.date("Ngay hen tra");
        LocalDate tra = don.date("Ngay tra thuc te");
        String tt = don.get("Trang thai");
        long soNgay = TinhTien.soNgayThue(nhan, henTra);
        long giaNgay = cts.stream().mapToLong(c -> c.num("Gia thue ngay ap dung")).sum();
        long tienThueGoc = giaNgay * soNgay;
        long tienThue = Math.max(0, tienThueGoc + don.num("Phu thu") - don.num("Giam gia"));
        long daThuThue = 0, truCoc = 0, thuThem = 0, cocThu = 0, cocHoan = 0;
        for (Row p : tts) {
            long v = p.num("So tien");
            switch (p.get("Loai")) {
                case TT_COC_GIU_CHO, TT_THU_TIEN_THUE -> daThuThue += v;
                case TT_HOAN_COC_GIU_CHO -> daThuThue -= v;
                case TT_THU_THEM -> thuThem += v;
                case TT_COC_DAM_BAO -> cocThu += v;
                case TT_HOAN_COC_DAM_BAO -> cocHoan += v;
                default -> {
                    if (TRU_COC.contains(p.get("Loai"))) {
                        truCoc += v;
                    }
                }
            }
        }
        long phiTre = don.num("Phi tre");
        long phiHongMat = cts.stream().mapToLong(c -> c.num("Phi hong mat")).sum();
        long phiVeSinh = don.num("Phi ve sinh");
        long phatSinh = phiTre + phiHongMat + phiVeSinh;
        long cocDangGiu = cocThu - cocHoan - truCoc;
        long conPhaiThu = DON_HUY.equals(tt) ? 0 : tienThue + phatSinh - daThuThue - truCoc - thuThem;
        long congNo = (DON_DA_TRA.equals(tt) || DON_HOAN_TAT.equals(tt)) ? Math.max(0, conPhaiThu) : 0;
        long soNgayTre = 0;
        boolean quaHan = false;
        if (tra != null) {
            soNgayTre = TinhTien.soNgayTre(henTra, tra);
        } else if (DON_DA_NHAN.equals(tt) && henTra != null) {
            soNgayTre = TinhTien.soNgayTre(henTra, homNay);
            quaHan = homNay.isAfter(henTra);
        }
        return new Tong(soNgay, tienThueGoc, tienThue, daThuThue, phiTre, phiHongMat, phiVeSinh, phatSinh, truCoc,
                thuThem, cocThu, cocHoan, cocDangGiu, conPhaiThu, congNo, soNgayTre, quaHan);
    }

    // ------------------------------------------------------------------ lịch / trùng lịch

    /** Khoảng ngày một đơn chiếm bản: từ ngày nhận đến ngày trả (thực tế nếu đã trả, kéo dài nếu quá hạn). */
    public static LocalDate[] chiemCho(Row don, LocalDate homNay) {
        LocalDate s = don.date("Ngay nhan");
        LocalDate e = don.date("Ngay hen tra");
        LocalDate tra = don.date("Ngay tra thuc te");
        if (tra != null) {
            e = tra;
        } else if (DON_DA_NHAN.equals(don.get("Trang thai")) && homNay.isAfter(e)) {
            e = homNay;
        }
        return new LocalDate[] {s, e};
    }

    /** Các đơn đang chiếm bản trong khoảng [from, to] (có tính ngày đệm). */
    List<String> xungDot(DuLieu d, String maBan, LocalDate from, LocalDate to, String boQuaDon, long ngayDem) {
        List<String> out = new ArrayList<>();
        for (Row ct : d.ctTheoBan(maBan)) {
            Row don = d.don.get(ct.get("Ma don"));
            if (don == null || DON_HUY.equals(don.get("Trang thai")) || don.getMa().equals(boQuaDon)) {
                continue;
            }
            if (DON_HOAN_TAT.equals(don.get("Trang thai")) && don.date("Ngay tra thuc te") == null) {
                continue;
            }
            LocalDate[] k = chiemCho(don, homNay());
            if (k[0] == null || k[1] == null) {
                continue;
            }
            if (Ngay.overlap(from, to.plusDays(ngayDem), k[0], k[1].plusDays(ngayDem))) {
                out.add(don.getMa() + " (" + Ngay.vn(k[0]) + "–" + Ngay.vn(k[1]) + ")");
            }
        }
        return out;
    }

    /** Liệt kê các bản của mẫu (lọc size, màu) và cho biết còn trống trong khoảng ngày không. */
    public List<BanTrong> timBan(String maSp, String size, String mau, LocalDate from, LocalDate to) {
        DuLieu d = DuLieu.of(store);
        long dem = cauHinh.quyTacHienHanh().ngayDem;
        List<BanTrong> out = new ArrayList<>();
        for (Row b : d.ban.values()) {
            if (maSp != null && !maSp.isBlank() && !b.get("Ma san pham").equals(maSp)) {
                continue;
            }
            if (size != null && !size.isBlank() && !b.get("Size").equalsIgnoreCase(size.trim())) {
                continue;
            }
            if (mau != null && !mau.isBlank() && !KhachService.khongDau(b.get("Mau")).contains(KhachService.khongDau(mau.trim()))) {
                continue;
            }
            Row sp = d.spCuaBan(b);
            if (sp == null || "Khong".equalsIgnoreCase(sp.get("Dang dung"))) {
                continue;
            }
            KhoService.BanInfo info = new KhoService.BanInfo(b, sp);
            String st = b.get("Trang thai");
            if (BAN_CHAN_LICH.contains(st)) {
                out.add(new BanTrong(info, false, nhan(st), false));
                continue;
            }
            if (from == null || to == null) {
                out.add(new BanTrong(info, true, "", false));
                continue;
            }
            List<String> xd = xungDot(d, b.getMa(), from, to, null, dem);
            if (!xd.isEmpty()) {
                out.add(new BanTrong(info, false, "Trùng " + String.join(", ", xd), false));
            } else {
                boolean canhBao = !BAN_SAN_SANG.equals(st);
                out.add(new BanTrong(info, true, canhBao ? "Hiện đang " + nhan(st).toLowerCase() : "", canhBao));
            }
        }
        out.sort(Comparator.comparing((BanTrong x) -> !x.trong()).thenComparing(x -> x.info().ten())
                .thenComparing(x -> x.info().ban().get("Size")).thenComparing(x -> x.info().ban().get("Mau")));
        return out;
    }

    /** Một ô trên lịch thuê. */
    public record OLich(String maDon, String trangThai, boolean batDau, boolean ketThuc, boolean quaHan) {
    }

    /** Lịch thuê: mã bản -> ngày -> ô (mục 8.2). */
    public Map<String, Map<LocalDate, OLich>> lich(LocalDate tu, LocalDate den) {
        DuLieu d = DuLieu.of(store);
        LocalDate hn = homNay();
        Map<String, Map<LocalDate, OLich>> out = new java.util.HashMap<>();
        for (Row ct : d.ctTheoDon.values().stream().flatMap(List::stream).toList()) {
            Row don = d.don.get(ct.get("Ma don"));
            if (don == null || DON_HUY.equals(don.get("Trang thai"))) {
                continue;
            }
            LocalDate[] k = chiemCho(don, hn);
            if (k[0] == null || k[1] == null || k[1].isBefore(tu) || k[0].isAfter(den)) {
                continue;
            }
            LocalDate henTra = don.date("Ngay hen tra");
            Map<LocalDate, OLich> m = out.computeIfAbsent(ct.get("Ma ban san pham"), x -> new java.util.HashMap<>());
            for (LocalDate x = k[0].isBefore(tu) ? tu : k[0]; !x.isAfter(k[1]) && !x.isAfter(den); x = x.plusDays(1)) {
                m.put(x, new OLich(don.getMa(), don.get("Trang thai"), x.equals(k[0]), x.equals(k[1]),
                        henTra != null && x.isAfter(henTra)));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ tạo đơn

    public String taoDon(YeuCauTaoDon y) {
        if (y.nhan() == null || y.henTra() == null) {
            throw new NghiepVuException("Chọn ngày nhận và ngày hẹn trả");
        }
        if (y.henTra().isBefore(y.nhan())) {
            throw new NghiepVuException("Ngày hẹn trả phải từ ngày nhận trở đi");
        }
        List<String> maBan = y.maBan() == null ? List.of() : y.maBan().stream().filter(s -> !s.isBlank()).distinct().toList();
        if (maBan.isEmpty()) {
            throw new NghiepVuException("Chọn ít nhất một món đồ");
        }
        if (y.giamGia() < 0 || y.phuThu() < 0 || y.cocGiuCho() < 0) {
            throw new NghiepVuException("Số tiền không được âm");
        }
        QuyTac q = cauHinh.quyTacHienHanh();
        LocalDate homNay = homNay();
        return store.write(tx -> {
            DuLieu d = DuLieu.of(tx);
            Row khach = d.khach.get(y.maKhach());
            if (khach == null) {
                throw new NghiepVuException("Chọn khách hàng");
            }
            if (KhachService.laDanhSachDen(khach) && !y.boQuaDanhSachDen()) {
                throw new NghiepVuException("Khách " + khach.get("Ho ten") + " nằm trong danh sách đen. Tích \"Vẫn cho thuê\" nếu muốn tiếp tục.");
            }
            List<Row> cts = new ArrayList<>();
            for (String mb : maBan) {
                Row b = d.ban.get(mb);
                if (b == null) {
                    throw new NghiepVuException("Không có bản " + mb);
                }
                Row sp = d.spCuaBan(b);
                if (BAN_CHAN_LICH.contains(b.get("Trang thai"))) {
                    throw new NghiepVuException(mb + " đang " + nhan(b.get("Trang thai")).toLowerCase() + ", không cho thuê được");
                }
                List<String> xd = xungDot(d, mb, y.nhan(), y.henTra(), null, q.ngayDem);
                if (!xd.isEmpty()) {
                    throw new NghiepVuException(mb + " đã có lịch: " + String.join(", ", xd));
                }
                long gtThayThe = sp == null ? 0 : sp.num("Gia tri thay the");
                q.mon.put(mb, q.tinhChoMon(sp == null ? "" : sp.get("Che do phi tre"),
                        sp == null ? "" : sp.get("Gia tri phi tre"), sp == null ? "" : sp.get("Tran phi tre"), gtThayThe));
                cts.add(new Row(Schema.CHI_TIET_DON).set("Ma ban san pham", mb)
                        .set("Gia thue ngay ap dung", sp == null ? 0 : sp.num("Gia thue ngay"))
                        .set("Coc dam bao", TinhTien.phanTram(gtThayThe, q.cocDamBaoPhanTram)));
            }
            Row don = new Row(Schema.DON_THUE).set("Ma khach", khach.getMa()).set("Ngay dat", homNay)
                    .set("Ngay nhan", y.nhan()).set("Ngay hen tra", y.henTra()).set("Trang thai", DON_DAT_CHO)
                    .set("Giam gia", y.giamGia()).set("Phu thu", y.phuThu()).set("Phi tre", 0).set("Phi ve sinh", 0)
                    .set("Quy tac ap dung", q.toJson()).set("Ghi chu", y.ghiChu());
            tx.insert(don);
            for (Row ct : cts) {
                ct.set("Ma don", don.getMa());
                tx.insert(ct);
            }
            if (y.cocGiuCho() > 0) {
                tx.insert(thanhToan(don.getMa(), homNay, TT_COC_GIU_CHO, y.cocGiuCho(), y.hinhThuc(), ""));
            }
            return don.getMa();
        });
    }

    private static Row thanhToan(String maDon, LocalDate ngay, String loai, long soTien, String hinhThuc, String ghiChu) {
        return new Row(Schema.THANH_TOAN).set("Ma don", maDon).set("Ngay thu", ngay).set("Loai", loai)
                .set("So tien", soTien).set("Hinh thuc", hinhThuc == null || hinhThuc.isBlank() ? "Tien mat" : hinhThuc)
                .set("Ghi chu", ghiChu);
    }

    // ------------------------------------------------------------------ sửa / hủy

    public void suaDon(String maDon, LocalDate nhan, LocalDate henTra, long giamGia, long phuThu, String ghiChu) {
        store.writeVoid(tx -> {
            DuLieu d = DuLieu.of(tx);
            Row don = tx.get(Schema.DON_THUE, maDon);
            String st = don.get("Trang thai");
            if (!DON_DAT_CHO.equals(st) && !DON_DA_NHAN.equals(st)) {
                throw new NghiepVuException("Chỉ sửa được đơn đang đặt chỗ hoặc đang thuê");
            }
            LocalDate n = DON_DA_NHAN.equals(st) ? don.date("Ngay nhan") : nhan;
            if (n == null || henTra == null || henTra.isBefore(n)) {
                throw new NghiepVuException("Ngày hẹn trả phải từ ngày nhận trở đi");
            }
            long dem = cauHinh.quyTacHienHanh().ngayDem;
            for (Row ct : d.ct(maDon)) {
                List<String> xd = xungDot(d, ct.get("Ma ban san pham"), n, henTra, maDon, dem);
                if (!xd.isEmpty()) {
                    throw new NghiepVuException(ct.get("Ma ban san pham") + " đã có lịch: " + String.join(", ", xd));
                }
            }
            don.set("Ngay nhan", n).set("Ngay hen tra", henTra).set("Giam gia", Math.max(0, giamGia))
                    .set("Phu thu", Math.max(0, phuThu)).set("Ghi chu", ghiChu);
            tx.update(don);
        });
    }

    public void huyDon(String maDon, long hoanCocGiuCho, String hinhThuc, String lyDo) {
        store.writeVoid(tx -> {
            DuLieu d = DuLieu.of(tx);
            Row don = tx.get(Schema.DON_THUE, maDon);
            if (!DON_DAT_CHO.equals(don.get("Trang thai"))) {
                throw new NghiepVuException("Chỉ hủy được đơn đang đặt chỗ (chưa giao đồ)");
            }
            Tong t = tinh(don, d.ct(maDon), d.tt(maDon), homNay());
            if (hoanCocGiuCho < 0 || hoanCocGiuCho > t.daThuThue()) {
                throw new NghiepVuException("Số tiền hoàn phải từ 0 đến " + t.daThuThue());
            }
            if (hoanCocGiuCho > 0) {
                tx.insert(thanhToan(maDon, homNay(), TT_HOAN_COC_GIU_CHO, hoanCocGiuCho, hinhThuc, lyDo));
            }
            if (t.cocDangGiu() > 0) {
                tx.insert(thanhToan(maDon, homNay(), TT_HOAN_COC_DAM_BAO, t.cocDangGiu(), hinhThuc, "Hủy đơn"));
            }
            don.set("Trang thai", DON_HUY).set("Ghi chu", (don.get("Ghi chu") + " | Hủy: " + (lyDo == null ? "" : lyDo)).trim());
            tx.update(don);
        });
    }

    // ------------------------------------------------------------------ giao đồ (nhận)

    public void nhanDo(String maDon, Map<String, Long> cocTheoCt, long thuTienThue, String hinhThucThue,
            long cocThu, String hinhThucCoc) {
        if (thuTienThue < 0 || cocThu < 0) {
            throw new NghiepVuException("Số tiền không được âm");
        }
        store.writeVoid(tx -> {
            DuLieu d = DuLieu.of(tx);
            Row don = tx.get(Schema.DON_THUE, maDon);
            if (!DON_DAT_CHO.equals(don.get("Trang thai"))) {
                throw new NghiepVuException("Đơn không ở trạng thái đặt chỗ");
            }
            List<String> chuaSan = new ArrayList<>();
            for (Row ct : d.ct(maDon)) {
                Row b = d.ban.get(ct.get("Ma ban san pham"));
                if (b == null || !BAN_SAN_SANG.equals(b.get("Trang thai"))) {
                    chuaSan.add(ct.get("Ma ban san pham") + " (" + (b == null ? "không có" : nhan(b.get("Trang thai"))) + ")");
                }
            }
            if (!chuaSan.isEmpty()) {
                throw new NghiepVuException("Chưa sẵn sàng: " + String.join(", ", chuaSan)
                        + ". Cập nhật trạng thái đồ thành Sẵn sàng trước khi giao.");
            }
            for (Row ct : d.ct(maDon)) {
                if (cocTheoCt != null && cocTheoCt.containsKey(ct.getMa())) {
                    ct.set("Coc dam bao", Math.max(0, cocTheoCt.get(ct.getMa())));
                    tx.update(ct);
                }
                Row b = d.ban.get(ct.get("Ma ban san pham"));
                b.set("Trang thai", BAN_DANG_THUE).set("Ngay cap nhat trang thai", homNay());
                tx.update(b);
            }
            if (thuTienThue > 0) {
                tx.insert(thanhToan(maDon, homNay(), TT_THU_TIEN_THUE, thuTienThue, hinhThucThue, "Thu khi giao đồ"));
            }
            if (cocThu > 0) {
                tx.insert(thanhToan(maDon, homNay(), TT_COC_DAM_BAO, cocThu, hinhThucCoc, ""));
            }
            don.set("Trang thai", DON_DA_NHAN);
            tx.update(don);
        });
    }

    // ------------------------------------------------------------------ trả đồ + đối soát

    /** Gợi ý phí trễ theo quy tắc đã chụp vào đơn (mục 4.2). */
    public long goiYPhiTre(DonView v, LocalDate ngayTra) {
        long tre = TinhTien.soNgayTre(v.don().date("Ngay hen tra"), ngayTra);
        long sum = 0;
        for (Dong dg : v.dong()) {
            QuyTac.PhiTreMon q = v.quyTac().choBan(dg.ct().get("Ma ban san pham"));
            if (q.giaTriThayThe == 0) {
                q.giaTriThayThe = dg.giaTriThayThe();
            }
            sum += TinhTien.phiTre(q, dg.ct().num("Gia thue ngay ap dung"), tre);
        }
        return sum;
    }

    /** Gợi ý tiền phải bù theo tình trạng (mục 4.5): hỏng nặng / mất = giá trị thay thế. */
    public static long goiYPhiHong(String tinhTrang, long giaTriThayThe) {
        return switch (tinhTrang) {
            case TT_HONG_NANG, TT_MAT -> giaTriThayThe;
            default -> 0;
        };
    }

    public KetQuaTra traDo(String maDon, YeuCauTra y) {
        if (y.ngayTra() == null) {
            throw new NghiepVuException("Chọn ngày trả");
        }
        if (y.phiTre() < 0 || y.phiVeSinh() < 0 || y.thuThem() < 0) {
            throw new NghiepVuException("Số tiền không được âm");
        }
        LocalDate homNay = homNay();
        List<String> moTa = new ArrayList<>();
        KetQuaTra kq = store.write(tx -> {
            DuLieu d = DuLieu.of(tx);
            Row don = tx.get(Schema.DON_THUE, maDon);
            if (!DON_DA_NHAN.equals(don.get("Trang thai"))) {
                throw new NghiepVuException("Đơn không ở trạng thái đang thuê");
            }
            if (y.ngayTra().isBefore(don.date("Ngay nhan"))) {
                throw new NghiepVuException("Ngày trả trước ngày nhận");
            }
            Map<String, DongTra> theoCt = new LinkedHashMap<>();
            if (y.dong() != null) {
                y.dong().forEach(x -> theoCt.put(x.maCt(), x));
            }
            for (Row ct : d.ct(maDon)) {
                DongTra x = theoCt.getOrDefault(ct.getMa(), new DongTra(ct.getMa(), TT_BINH_THUONG, 0, ""));
                if (!TINH_TRANG_TRA.contains(x.tinhTrang())) {
                    throw new NghiepVuException("Tình trạng không hợp lệ: " + x.tinhTrang());
                }
                if (x.phi() < 0) {
                    throw new NghiepVuException("Phí hỏng/mất không được âm");
                }
                ct.set("Tinh trang khi tra", x.tinhTrang()).set("Phi hong mat", x.phi());
                if (x.ghiChu() != null && !x.ghiChu().isBlank()) {
                    ct.set("Ghi chu", x.ghiChu());
                }
                tx.update(ct);
                Row b = d.ban.get(ct.get("Ma ban san pham"));
                if (b != null) {
                    String moi = switch (x.tinhTrang()) {
                        case TT_HONG_NANG -> BAN_HONG_NANG;
                        case TT_MAT -> BAN_MAT;
                        default -> BAN_CHO_XU_LY;
                    };
                    b.set("Trang thai", moi).set("Ngay cap nhat trang thai", homNay);
                    tx.update(b);
                    Row sp = d.spCuaBan(b);
                    moTa.add(b.getMa() + " " + (sp == null ? "" : sp.get("Ten san pham")) + " " + b.get("Size") + " "
                            + b.get("Mau") + " – " + nhan(moi).toLowerCase());
                }
            }
            don.set("Ngay tra thuc te", y.ngayTra()).set("Phi tre", y.phiTre()).set("Phi ve sinh", y.phiVeSinh());
            if (y.ghiChu() != null && !y.ghiChu().isBlank()) {
                don.set("Ghi chu", (don.get("Ghi chu") + " | Trả: " + y.ghiChu()).trim());
            }
            don.set("Trang thai", DON_DA_TRA);

            Tong t = tinh(don, d.ct(maDon), d.tt(maDon), homNay);
            long conGiu = Math.max(0, t.cocDangGiu());
            long phaiThu = Math.max(0, t.conPhaiThu());
            // trừ cọc lần lượt: phí trễ → hỏng/mất → vệ sinh → tiền thuê còn thiếu
            long phatSinh = t.phiTre() + t.phiHongMat() + t.phiVeSinh();
            long[] khoan = {t.phiTre(), t.phiHongMat(), t.phiVeSinh(), Math.max(0, phaiThu - phatSinh)};
            String[] loai = {TT_TRU_COC_PHI_TRE, TT_TRU_COC_HONG_MAT, TT_TRU_COC_VE_SINH, TT_TRU_COC_TIEN_THUE};
            long coTheTru = Math.min(conGiu, phaiThu);
            long daTru = 0;
            for (int i = 0; i < loai.length && daTru < coTheTru; i++) {
                long tru = Math.min(khoan[i], coTheTru - daTru);
                if (tru > 0) {
                    tx.insert(thanhToan(maDon, y.ngayTra(), loai[i], tru, "Tien mat", "Trừ từ cọc đảm bảo"));
                    daTru += tru;
                }
            }
            long du = conGiu - daTru;
            long hoan = 0;
            if (du > 0 && y.hoanCocNgay()) {
                tx.insert(thanhToan(maDon, y.ngayTra(), TT_HOAN_COC_DAM_BAO, du, y.hinhThuc(), "Hoàn phần cọc dư"));
                hoan = du;
            }
            long thieu = phaiThu - daTru;
            long thu = Math.min(y.thuThem(), thieu);
            if (thu > 0) {
                tx.insert(thanhToan(maDon, y.ngayTra(), TT_THU_THEM, thu, y.hinhThuc(), "Thu thêm khi trả"));
            }
            long no = thieu - thu;
            String st = (no == 0 && du - hoan == 0) ? DON_HOAN_TAT : DON_DA_TRA;
            don.set("Trang thai", st);
            tx.update(don);
            return new KetQuaTra(phaiThu, daTru, hoan, thu, no, st);
        });
        events.publishEvent(new DaTraDoEvent(maDon, moTa));
        return kq;
    }

    // ------------------------------------------------------------------ thu tiền sau

    public static final List<String> LOAI_THU_TAY = List.of(TT_THU_TIEN_THUE, TT_THU_THEM, TT_COC_GIU_CHO,
            TT_COC_DAM_BAO, TT_HOAN_COC_DAM_BAO);

    public void ghiThanhToan(String maDon, String loai, long soTien, String hinhThuc, String ghiChu, LocalDate ngay) {
        if (!LOAI_THU_TAY.contains(loai)) {
            throw new NghiepVuException("Loại thanh toán không hợp lệ");
        }
        if (soTien <= 0) {
            throw new NghiepVuException("Nhập số tiền lớn hơn 0");
        }
        store.writeVoid(tx -> {
            DuLieu d = DuLieu.of(tx);
            Row don = tx.get(Schema.DON_THUE, maDon);
            if (DON_HUY.equals(don.get("Trang thai"))) {
                throw new NghiepVuException("Đơn đã hủy");
            }
            Tong t = tinh(don, d.ct(maDon), d.tt(maDon), homNay());
            if (TT_HOAN_COC_DAM_BAO.equals(loai) && soTien > t.cocDangGiu()) {
                throw new NghiepVuException("Chỉ còn giữ " + t.cocDangGiu() + "đ cọc đảm bảo");
            }
            Row p = thanhToan(maDon, ngay == null ? homNay() : ngay, loai, soTien, hinhThuc, ghiChu);
            tx.insert(p);
            List<Row> tts = new ArrayList<>(d.tt(maDon));
            tts.add(p);
            Tong sau = tinh(don, d.ct(maDon), tts, homNay());
            if (DON_DA_TRA.equals(don.get("Trang thai")) && sau.conPhaiThu() <= 0 && sau.cocDangGiu() <= 0) {
                don.set("Trang thai", DON_HOAN_TAT);
                tx.update(don);
            }
        });
    }

    /** Đánh dấu hoàn tất thủ công (ví dụ xóa nợ). */
    public void hoanTat(String maDon) {
        store.writeVoid(tx -> {
            Row don = tx.get(Schema.DON_THUE, maDon);
            if (!DON_DA_TRA.equals(don.get("Trang thai"))) {
                throw new NghiepVuException("Chỉ hoàn tất được đơn đã trả");
            }
            don.set("Trang thai", DON_HOAN_TAT);
            tx.update(don);
        });
    }
}
