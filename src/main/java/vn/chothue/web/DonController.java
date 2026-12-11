package vn.chothue.web;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import vn.chothue.service.AnhService;
import vn.chothue.service.CauHinhService;
import vn.chothue.service.DonThueService;
import vn.chothue.service.DonThueService.DonView;
import vn.chothue.service.KhachService;
import vn.chothue.service.KhoService;
import vn.chothue.service.ThongBaoService;
import vn.chothue.service.TinhTien;
import vn.chothue.service.TrangThai;
import vn.chothue.sheet.Row;
import vn.chothue.util.Ngay;

/** Đơn thuê: tạo, giao đồ, trả đồ + đối soát, thu tiền, hủy, phiếu thuê (mục 8.3, 8.4). */
@Controller
public class DonController {

    private final DonThueService donService;
    private final KhachService khach;
    private final KhoService kho;
    private final AnhService anh;
    private final CauHinhService cauHinh;
    private final ThongBaoService thongBao;
    private final Clock clock;

    public DonController(DonThueService donService, KhachService khach, KhoService kho, AnhService anh,
            CauHinhService cauHinh, ThongBaoService thongBao, Clock clock) {
        this.donService = donService;
        this.khach = khach;
        this.kho = kho;
        this.anh = anh;
        this.cauHinh = cauHinh;
        this.thongBao = thongBao;
        this.clock = clock;
    }

    @GetMapping("/don")
    public String danhSach(@RequestParam(required = false) String tt, @RequestParam(required = false) String q, Model model) {
        String k = q == null ? "" : KhachService.khongDau(q.trim());
        List<DonView> ds = donService.danhSach().stream()
                .filter(v -> tt == null || tt.isBlank() || ("qua-han".equals(tt) ? v.tong().quaHan() : v.trangThai().equals(tt)))
                .filter(v -> k.isEmpty() || KhachService.khongDau(v.ma() + " " + v.tenKhach() + " " + v.tomTatDo()
                        + " " + (v.khach() == null ? "" : v.khach().get("So dien thoai"))).contains(k))
                .toList();
        model.addAttribute("ds", ds);
        model.addAttribute("tt", tt);
        model.addAttribute("q", q);
        model.addAttribute("trangThais", List.of(TrangThai.DON_DAT_CHO, TrangThai.DON_DA_NHAN, TrangThai.DON_DA_TRA,
                TrangThai.DON_HOAN_TAT, TrangThai.DON_HUY));
        return "don/danh-sach";
    }

    // ------------------------------------------------------------------ tạo đơn

    @GetMapping("/don/moi")
    public String moi(@RequestParam(required = false) String khach, @RequestParam(required = false) String nhan,
            @RequestParam(required = false) String henTra, @RequestParam(required = false) String sp,
            @RequestParam(required = false) String size, @RequestParam(required = false) String mau,
            @RequestParam(required = false) List<String> ban, @RequestParam(required = false) String giamGia,
            @RequestParam(required = false) String phuThu, @RequestParam(required = false) String cocGiuCho,
            @RequestParam(required = false) String ghiChu, Model model) {
        LocalDate n = Ngay.parse(nhan);
        LocalDate h = Ngay.parse(henTra);
        if (n == null) {
            n = LocalDate.now(clock);
        }
        if (h == null || h.isBefore(n)) {
            h = n.plusDays(2);
        }
        List<String> chon = ban == null ? List.of() : ban;
        List<DonThueService.BanTrong> ketQua = donService.timBan(sp, size, mau, n, h);
        // giữ các bản đã chọn ở lần tìm trước dù không thuộc bộ lọc hiện tại
        List<DonThueService.BanTrong> daChon = new ArrayList<>();
        if (!chon.isEmpty()) {
            for (DonThueService.BanTrong b : donService.timBan(null, null, null, n, h)) {
                if (chon.contains(b.info().ma()) && ketQua.stream().noneMatch(x -> x.info().ma().equals(b.info().ma()))) {
                    daChon.add(b);
                }
            }
        }
        model.addAttribute("khachs", this.khach.danhSach(""));
        model.addAttribute("khach", khach);
        model.addAttribute("nhan", n);
        model.addAttribute("henTra", h);
        model.addAttribute("soNgay", TinhTien.soNgayThue(n, h));
        model.addAttribute("sp", sp);
        model.addAttribute("size", size);
        model.addAttribute("mau", mau);
        model.addAttribute("mauList", kho.danhSachMau(false));
        model.addAttribute("ketQua", ketQua);
        model.addAttribute("daChon", daChon);
        model.addAttribute("chon", chon);
        model.addAttribute("giamGia", giamGia);
        model.addAttribute("phuThu", phuThu);
        model.addAttribute("cocGiuCho", cocGiuCho);
        model.addAttribute("ghiChu", ghiChu);
        model.addAttribute("anhDaiDien", anh.store().anhDaiDien());
        model.addAttribute("cocGiuChoPt", cauHinh.num(CauHinhService.COC_GIU_CHO_PT));
        return "don/moi";
    }

    @PostMapping("/don/moi")
    public String tao(@RequestParam(required = false) String khach, @RequestParam String nhan, @RequestParam String henTra,
            @RequestParam(required = false) List<String> ban, @RequestParam(required = false) String giamGia,
            @RequestParam(required = false) String phuThu, @RequestParam(required = false) String cocGiuCho,
            @RequestParam(required = false) String hinhThuc, @RequestParam(required = false) String ghiChu,
            @RequestParam(required = false) String boQuaDanhSachDen, RedirectAttributes ra) {
        String ma = donService.taoDon(new DonThueService.YeuCauTaoDon(khach, Ngay.parse(nhan), Ngay.parse(henTra),
                ban == null ? List.of() : ban, Row.parseLong(giamGia), Row.parseLong(phuThu), ghiChu,
                Row.parseLong(cocGiuCho), hinhThuc, "on".equals(boQuaDanhSachDen)));
        ra.addFlashAttribute("ok", "Đã tạo đơn " + ma);
        return "redirect:/don/" + ma;
    }

    // ------------------------------------------------------------------ xem / sửa / hủy

    @GetMapping("/don/{ma}")
    public String xem(@PathVariable String ma, Model model) {
        DonView v = donService.xem(ma);
        model.addAttribute("v", v);
        model.addAttribute("hinhThucs", TrangThai.HINH_THUC);
        model.addAttribute("loaiThu", DonThueService.LOAI_THU_TAY);
        if (v.khach() != null) {
            model.addAttribute("tinNhac", thongBao.noiDungNhacKhach(v));
            model.addAttribute("soZalo", KhachService.soZalo(v.khach()));
        }
        return "don/xem";
    }

    @GetMapping("/don/{ma}/in")
    public String in(@PathVariable String ma, Model model) {
        model.addAttribute("v", donService.xem(ma));
        model.addAttribute("tenCuaHang", cauHinh.get(CauHinhService.TEN_CUA_HANG));
        return "don/in";
    }

    @PostMapping("/don/{ma}/sua")
    public String sua(@PathVariable String ma, @RequestParam(required = false) String nhan, @RequestParam String henTra,
            @RequestParam(required = false) String giamGia, @RequestParam(required = false) String phuThu,
            @RequestParam(required = false) String ghiChu, RedirectAttributes ra) {
        donService.suaDon(ma, Ngay.parse(nhan), Ngay.parse(henTra), Row.parseLong(giamGia), Row.parseLong(phuThu), ghiChu);
        ra.addFlashAttribute("ok", "Đã sửa đơn");
        return "redirect:/don/" + ma;
    }

    @PostMapping("/don/{ma}/huy")
    public String huy(@PathVariable String ma, @RequestParam(required = false) String hoan,
            @RequestParam(required = false) String hinhThuc, @RequestParam(required = false) String lyDo, RedirectAttributes ra) {
        donService.huyDon(ma, Row.parseLong(hoan), hinhThuc, lyDo);
        ra.addFlashAttribute("ok", "Đã hủy đơn " + ma);
        return "redirect:/don/" + ma;
    }

    @PostMapping("/don/{ma}/thanh-toan")
    public String thanhToan(@PathVariable String ma, @RequestParam String loai, @RequestParam String soTien,
            @RequestParam(required = false) String hinhThuc, @RequestParam(required = false) String ghiChu,
            @RequestParam(required = false) String ngay, RedirectAttributes ra) {
        donService.ghiThanhToan(ma, loai, Row.parseLong(soTien), hinhThuc, ghiChu, Ngay.parse(ngay));
        ra.addFlashAttribute("ok", "Đã ghi " + TrangThai.nhan(loai).toLowerCase());
        return "redirect:/don/" + ma;
    }

    @PostMapping("/don/{ma}/hoan-tat")
    public String hoanTat(@PathVariable String ma, RedirectAttributes ra) {
        donService.hoanTat(ma);
        ra.addFlashAttribute("ok", "Đơn đã hoàn tất");
        return "redirect:/don/" + ma;
    }

    @PostMapping("/don/{ma}/da-nhac-zalo")
    public String daNhacZalo(@PathVariable String ma, RedirectAttributes ra) {
        thongBao.ghiDaNhacZalo(ma);
        ra.addFlashAttribute("ok", "Đã ghi nhật ký nhắc khách");
        return "redirect:/don/" + ma;
    }

    // ------------------------------------------------------------------ giao đồ

    @GetMapping("/don/{ma}/nhan")
    public String nhanForm(@PathVariable String ma, Model model) {
        DonView v = donService.xem(ma);
        Map<String, Long> cocGoiY = new HashMap<>();
        for (DonThueService.Dong d : v.dong()) {
            long c = d.ct().num("Coc dam bao");
            cocGoiY.put(d.ct().getMa(), c > 0 ? c : TinhTien.phanTram(d.giaTriThayThe(), v.quyTac().cocDamBaoPhanTram));
        }
        model.addAttribute("v", v);
        model.addAttribute("cocGoiY", cocGoiY);
        model.addAttribute("hinhThucs", TrangThai.HINH_THUC);
        return "don/nhan";
    }

    @PostMapping("/don/{ma}/nhan")
    public String nhan(@PathVariable String ma, @RequestParam MultiValueMap<String, String> f, RedirectAttributes ra) {
        Map<String, Long> coc = new HashMap<>();
        long tong = 0;
        for (String key : f.keySet()) {
            if (key.startsWith("coc_")) {
                long c = Row.parseLong(f.getFirst(key));
                coc.put(key.substring(4), c);
                tong += c;
            }
        }
        donService.nhanDo(ma, coc, Row.parseLong(f.getFirst("thuTienThue")), f.getFirst("hinhThucThue"),
                "on".equals(f.getFirst("daThuCoc")) ? tong : 0, f.getFirst("hinhThucCoc"));
        ra.addFlashAttribute("ok", "Đã giao đồ đơn " + ma);
        return "redirect:/don/" + ma;
    }

    // ------------------------------------------------------------------ trả đồ + đối soát

    @GetMapping("/don/{ma}/tra")
    public String traForm(@PathVariable String ma, @RequestParam(required = false) String ngay, Model model) {
        DonView v = donService.xem(ma);
        LocalDate ngayTra = Ngay.parse(ngay);
        if (ngayTra == null) {
            ngayTra = LocalDate.now(clock);
        }
        long tre = TinhTien.soNgayTre(v.don().date("Ngay hen tra"), ngayTra);
        boolean coiNhuMat = v.quyTac().quaNgayCoiNhuMat > 0 && tre > v.quyTac().quaNgayCoiNhuMat;
        model.addAttribute("v", v);
        model.addAttribute("ngayTra", ngayTra);
        model.addAttribute("soNgayTre", tre);
        model.addAttribute("phiTreGoiY", donService.goiYPhiTre(v, ngayTra));
        model.addAttribute("coiNhuMat", coiNhuMat);
        model.addAttribute("phiVeSinhGoiY", cauHinh.num(CauHinhService.PHI_VE_SINH));
        model.addAttribute("tinhTrangs", TrangThai.TINH_TRANG_TRA);
        model.addAttribute("hinhThucs", TrangThai.HINH_THUC);
        // tiền còn phải thu trước phát sinh (tiền thuê còn thiếu)
        model.addAttribute("thueConThieu", Math.max(0, v.tong().conPhaiThu() - v.tong().phatSinh()));
        return "don/tra";
    }

    @PostMapping("/don/{ma}/tra")
    public String tra(@PathVariable String ma, @RequestParam MultiValueMap<String, String> f, RedirectAttributes ra) {
        List<DonThueService.DongTra> dong = new ArrayList<>();
        for (String key : f.keySet()) {
            if (key.startsWith("tt_")) {
                String ct = key.substring(3);
                dong.add(new DonThueService.DongTra(ct, f.getFirst(key), Row.parseLong(f.getFirst("phi_" + ct)),
                        f.getFirst("gc_" + ct)));
            }
        }
        DonThueService.KetQuaTra kq = donService.traDo(ma, new DonThueService.YeuCauTra(Ngay.parse(f.getFirst("ngayTra")),
                dong, Row.parseLong(f.getFirst("phiTre")), Row.parseLong(f.getFirst("phiVeSinh")),
                Row.parseLong(f.getFirst("thuThem")), f.getFirst("hinhThuc"), "on".equals(f.getFirst("hoanCoc")),
                f.getFirst("ghiChu")));
        StringBuilder sb = new StringBuilder("Đã trả đồ. ");
        if (kq.daTruCoc() > 0) {
            sb.append("Trừ cọc ").append(vn.chothue.service.Tien.vnd(kq.daTruCoc())).append(". ");
        }
        if (kq.hoanCoc() > 0) {
            sb.append("Hoàn khách ").append(vn.chothue.service.Tien.vnd(kq.hoanCoc())).append(". ");
        }
        if (kq.thuThem() > 0) {
            sb.append("Thu thêm ").append(vn.chothue.service.Tien.vnd(kq.thuThem())).append(". ");
        }
        if (kq.congNo() > 0) {
            sb.append("Khách còn nợ ").append(vn.chothue.service.Tien.vnd(kq.congNo())).append(".");
        }
        ra.addFlashAttribute("ok", sb.toString().trim());
        return "redirect:/don/" + ma;
    }
}
