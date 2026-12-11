package vn.chothue.web;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import vn.chothue.service.BaoCaoService;
import vn.chothue.service.BaoCaoService.HoanVon;
import vn.chothue.service.ThuChiService;
import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.NotFoundException;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;
import vn.chothue.sheet.TabDef;
import vn.chothue.util.Ngay;

/** Thu chi, báo cáo và xuất CSV (mục 7, 8.8). */
@Controller
public class ThuChiBaoCaoController {

    private final ThuChiService thuChi;
    private final BaoCaoService baoCao;
    private final DataStore store;
    private final Clock clock;

    public ThuChiBaoCaoController(ThuChiService thuChi, BaoCaoService baoCao, DataStore store, Clock clock) {
        this.thuChi = thuChi;
        this.baoCao = baoCao;
        this.store = store;
        this.clock = clock;
    }

    @GetMapping("/thu-chi")
    public String thuChi(@RequestParam(required = false) String tu, @RequestParam(required = false) String den, Model model) {
        LocalDate hn = LocalDate.now(clock);
        LocalDate from = Ngay.parse(tu) == null ? hn.withDayOfMonth(1) : Ngay.parse(tu);
        LocalDate to = Ngay.parse(den) == null ? hn : Ngay.parse(den);
        List<Row> ds = thuChi.danhSach(from, to);
        model.addAttribute("ds", ds);
        model.addAttribute("tongThu", ds.stream().filter(r -> "thu".equals(r.get("Loai"))).mapToLong(r -> r.num("So tien")).sum());
        model.addAttribute("tongChi", ds.stream().filter(r -> "chi".equals(r.get("Loai"))).mapToLong(r -> r.num("So tien")).sum());
        model.addAttribute("tu", from);
        model.addAttribute("den", to);
        model.addAttribute("nhoms", ThuChiService.NHOM_GOI_Y);
        return "thu-chi";
    }

    @PostMapping("/thu-chi")
    public String them(@RequestParam String ngay, @RequestParam String loai, @RequestParam(required = false) String nhom,
            @RequestParam String soTien, @RequestParam(required = false) String maBan,
            @RequestParam(required = false) String ghiChu, RedirectAttributes ra) {
        String ma = thuChi.them(Ngay.parse(ngay), loai, nhom, Row.parseLong(soTien), maBan, ghiChu);
        ra.addFlashAttribute("ok", "Đã ghi " + ma);
        return "redirect:/thu-chi";
    }

    @PostMapping("/thu-chi/{ma}/xoa")
    public String xoa(@PathVariable String ma, RedirectAttributes ra) {
        thuChi.xoa(ma);
        ra.addFlashAttribute("ok", "Đã xóa " + ma);
        return "redirect:/thu-chi";
    }

    @GetMapping("/bao-cao")
    public String baoCao(@RequestParam(defaultValue = "THANG") String ky, @RequestParam(required = false) String tu,
            @RequestParam(required = false) String den, Model model) {
        LocalDate hn = LocalDate.now(clock);
        BaoCaoService.Ky k = BaoCaoService.Ky.valueOf(ky);
        LocalDate from = Ngay.parse(tu);
        if (from == null) {
            from = switch (k) {
                case NGAY -> hn.minusDays(13);
                case TUAN -> Ngay.dauTuan(hn).minusWeeks(7);
                case THANG -> hn.withDayOfMonth(1).minusMonths(11);
                case NAM -> hn.withDayOfYear(1).minusYears(4);
            };
        }
        LocalDate to = Ngay.parse(den) == null ? hn : Ngay.parse(den);
        List<BaoCaoService.DongKy> ds = baoCao.theoKy(k, from, to);
        List<HoanVon> hv = baoCao.hoanVon();
        model.addAttribute("ky", k);
        model.addAttribute("tu", from);
        model.addAttribute("den", to);
        model.addAttribute("ds", ds);
        model.addAttribute("tong", baoCao.tong(ds));
        model.addAttribute("hv", hv);
        model.addAttribute("theoMau", baoCao.theoNhom(hv, h -> h.ban().ten()));
        model.addAttribute("theoSize", baoCao.theoNhom(hv, h -> h.ban().ban().get("Size")));
        model.addAttribute("theoMauSac", baoCao.theoNhom(hv, h -> h.ban().ban().get("Mau")));
        model.addAttribute("theoKhach", baoCao.theoKhach());
        model.addAttribute("theoThang", baoCao.theoThang());
        model.addAttribute("matHong", baoCao.matHong());
        model.addAttribute("cocDangGiu", baoCao.cocDangGiu());
        return "bao-cao";
    }

    // ------------------------------------------------------------------ xuất CSV (mở được bằng Excel)

    @GetMapping("/xuat/{tab}.csv")
    public void xuatTab(@PathVariable String tab, HttpServletResponse res) throws IOException {
        TabDef t;
        try {
            t = Schema.byName(tab);
        } catch (IllegalArgumentException e) {
            throw new NotFoundException("Không có tab " + tab);
        }
        if (t == Schema.ANH) {
            throw new NotFoundException("Không xuất tab ảnh");
        }
        try (PrintWriter w = csv(res, tab)) {
            dong(w, t.columns());
            for (Row r : store.all(t)) {
                dong(w, t.columns().stream().map(r::get).toList());
            }
        }
    }

    @GetMapping("/xuat/bao-cao-{ky}.csv")
    public void xuatBaoCao(@PathVariable String ky, @RequestParam(required = false) String tu,
            @RequestParam(required = false) String den, HttpServletResponse res) throws IOException {
        LocalDate hn = LocalDate.now(clock);
        BaoCaoService.Ky k = BaoCaoService.Ky.valueOf(ky.toUpperCase());
        LocalDate from = Ngay.parse(tu) == null ? hn.minusYears(1) : Ngay.parse(tu);
        LocalDate to = Ngay.parse(den) == null ? hn : Ngay.parse(den);
        try (PrintWriter w = csv(res, "bao-cao-" + ky)) {
            dong(w, List.of("Ky", "Doanh thu", "Tien mat", "Chuyen khoan", "Thu khac", "Chi giat sua", "Chi khac",
                    "Loi nhuan hoat dong", "Chi nhap hang", "Dong tien", "So don moi"));
            for (BaoCaoService.DongKy d : baoCao.theoKy(k, from, to)) {
                dong(w, List.of(d.ky(), "" + d.doanhThu(), "" + d.tienMat(), "" + d.chuyenKhoan(), "" + d.thuKhac(),
                        "" + d.chiGiatSua(), "" + d.chiKhac(), "" + d.loiNhuanHoatDong(), "" + d.chiNhapHang(),
                        "" + d.dongTien(), "" + d.soDonMoi()));
            }
        }
    }

    @GetMapping("/xuat/hoan-von.csv")
    public void xuatHoanVon(HttpServletResponse res) throws IOException {
        Function<Object, String> s = String::valueOf;
        try (PrintWriter w = csv(res, "hoan-von")) {
            dong(w, List.of("Ma ban", "San pham", "Size", "Mau", "Trang thai", "So lan thue", "So ngay thue",
                    "Ty le su dung", "Doanh thu", "Chi giat sua", "Gia nhap", "Con lai", "Da hoan von", "Ngay hoan von",
                    "So ngay hoan von"));
            for (HoanVon h : baoCao.hoanVon()) {
                dong(w, List.of(h.ban().ma(), h.ban().ten(), h.ban().ban().get("Size"), h.ban().ban().get("Mau"),
                        h.ban().ban().get("Trang thai"), s.apply(h.soLanThue()), s.apply(h.soNgayThue()),
                        String.format("%.1f%%", h.tyLeSuDung() * 100), s.apply(h.doanhThu()), s.apply(h.chiGiatSua()),
                        s.apply(h.giaNhap()), s.apply(h.conLai()), h.daHoanVon() ? "Co" : "Chua",
                        h.ngayHoanVon() == null ? "" : h.ngayHoanVon().toString(),
                        h.soNgayHoanVon() == null ? "" : s.apply(h.soNgayHoanVon())));
            }
        }
    }

    private static PrintWriter csv(HttpServletResponse res, String ten) throws IOException {
        res.setContentType("text/csv; charset=UTF-8");
        res.setHeader("Content-Disposition", "attachment; filename=\"" + ten.replaceAll("[^A-Za-z0-9_-]", "") + ".csv\"");
        PrintWriter w = new PrintWriter(new java.io.OutputStreamWriter(res.getOutputStream(), StandardCharsets.UTF_8));
        w.write('﻿'); // BOM để Excel đọc đúng tiếng Việt
        return w;
    }

    private static void dong(PrintWriter w, List<String> cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            String c = cells.get(i) == null ? "" : cells.get(i);
            // chặn công thức khi mở bằng Excel
            if (!c.isEmpty() && "=+-@".indexOf(c.charAt(0)) >= 0 && !c.matches("-?\\d+(\\.\\d+)?")) {
                c = "'" + c;
            }
            sb.append('"').append(c.replace("\"", "\"\"")).append('"');
        }
        w.print(sb.append("\r\n"));
    }
}
