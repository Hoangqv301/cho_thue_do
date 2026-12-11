package vn.chothue.web;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import vn.chothue.service.AnhService;
import vn.chothue.service.BaoCaoService;
import vn.chothue.service.DonThueService;
import vn.chothue.service.KhoService;
import vn.chothue.service.KhoService.BanInfo;
import vn.chothue.service.TrangThai;
import vn.chothue.sheet.Row;
import vn.chothue.util.Ngay;

/** Kho đồ: mẫu, bản vật lý, trạng thái, ảnh (mục 8.5, 8.6). */
@Controller
public class KhoController {

    private final KhoService kho;
    private final AnhService anh;
    private final DonThueService donService;
    private final BaoCaoService baoCao;

    public KhoController(KhoService kho, AnhService anh, DonThueService donService, BaoCaoService baoCao) {
        this.kho = kho;
        this.anh = anh;
        this.donService = donService;
        this.baoCao = baoCao;
    }

    @GetMapping("/kho")
    public String danhSach(@RequestParam(required = false) String q, @RequestParam(required = false) String size,
            @RequestParam(required = false) String mau, @RequestParam(required = false) String tt,
            @RequestParam(defaultValue = "mau") String xem, Model model) {
        List<Row> maus = kho.danhSachMau(true);
        List<BanInfo> bans = kho.danhSachBan();
        Map<String, Map<String, Integer>> demTheoMau = new LinkedHashMap<>();
        for (BanInfo b : bans) {
            demTheoMau.computeIfAbsent(b.ban().get("Ma san pham"), k -> new TreeMap<>())
                    .merge(b.ban().get("Trang thai"), 1, Integer::sum);
        }
        String k = q == null ? "" : vn.chothue.service.KhachService.khongDau(q.trim());
        model.addAttribute("maus", maus.stream().filter(r -> k.isEmpty()
                || vn.chothue.service.KhachService.khongDau(r.get("Ten san pham") + " " + r.get("Danh muc")).contains(k)).toList());
        model.addAttribute("bans", bans.stream()
                .filter(b -> k.isEmpty() || vn.chothue.service.KhachService.khongDau(b.moTaNgan() + " " + b.ma()).contains(k))
                .filter(b -> size == null || size.isBlank() || b.ban().get("Size").equalsIgnoreCase(size))
                .filter(b -> mau == null || mau.isBlank() || b.ban().get("Mau").equalsIgnoreCase(mau))
                .filter(b -> tt == null || tt.isBlank() || b.ban().get("Trang thai").equals(tt)).toList());
        model.addAttribute("demTheoMau", demTheoMau);
        model.addAttribute("anhDaiDien", anh.store().anhDaiDien());
        model.addAttribute("sizes", bans.stream().map(b -> b.ban().get("Size")).distinct().sorted().toList());
        model.addAttribute("mauSacs", bans.stream().map(b -> b.ban().get("Mau")).distinct().sorted().toList());
        model.addAttribute("trangThais", TrangThai.BAN_DAT_TAY);
        model.addAttribute("q", q);
        model.addAttribute("size", size);
        model.addAttribute("mau", mau);
        model.addAttribute("tt", tt);
        model.addAttribute("xem", xem);
        return "kho/danh-sach";
    }

    @GetMapping("/kho/mau/moi")
    public String mauMoi(Model model) {
        model.addAttribute("sp", null);
        model.addAttribute("bans", List.of());
        model.addAttribute("anhs", List.of());
        return "kho/mau";
    }

    @GetMapping("/kho/mau/{ma}")
    public String mau(@PathVariable String ma, Model model) {
        model.addAttribute("sp", kho.mau(ma));
        model.addAttribute("bans", kho.banCuaMau(ma).stream()
                .sorted(Comparator.comparing((Row r) -> r.get("Size")).thenComparing(r -> r.get("Mau"))).toList());
        model.addAttribute("anhs", anh.store().cuaMau(ma));
        return "kho/mau";
    }

    @PostMapping("/kho/mau")
    public String luuMau(@RequestParam(required = false) String ma, @RequestParam Map<String, String> f, RedirectAttributes ra) {
        String m = kho.luuMau(ma, f);
        ra.addFlashAttribute("ok", "Đã lưu mẫu " + m);
        return "redirect:/kho/mau/" + m;
    }

    @PostMapping("/kho/mau/{ma}/ban")
    public String themBan(@PathVariable String ma, @RequestParam String sizes, @RequestParam String maus,
            @RequestParam(defaultValue = "1") int soLuong, @RequestParam(required = false) String ngayNhap,
            @RequestParam(required = false) String giaNhap, @RequestParam(required = false) String ncc,
            @RequestParam(required = false) String ghiChu, RedirectAttributes ra) {
        List<String> ds = kho.themBan(ma, sizes, maus, soLuong, Ngay.parse(ngayNhap), Row.parseLong(giaNhap), ncc, ghiChu);
        ra.addFlashAttribute("ok", "Đã thêm " + ds.size() + " bản: " + String.join(", ", ds));
        return "redirect:/kho/mau/" + ma;
    }

    @GetMapping("/kho/ban/{ma}")
    public String ban(@PathVariable String ma, Model model) {
        BanInfo b = kho.ban(ma);
        model.addAttribute("b", b);
        model.addAttribute("giatSua", kho.lichSuGiatSua(ma));
        model.addAttribute("dons", donService.cuaBan(ma));
        model.addAttribute("hv", baoCao.hoanVon().stream().filter(h -> h.ban().ma().equals(ma)).findFirst().orElse(null));
        model.addAttribute("trangThais", TrangThai.BAN_DAT_TAY);
        return "kho/ban";
    }

    @PostMapping("/kho/ban/{ma}")
    public String suaBan(@PathVariable String ma, @RequestParam Map<String, String> f, RedirectAttributes ra) {
        kho.suaBan(ma, f);
        ra.addFlashAttribute("ok", "Đã lưu");
        return "redirect:/kho/ban/" + ma;
    }

    @PostMapping("/kho/ban/{ma}/trang-thai")
    public String doiTrangThai(@PathVariable String ma, @RequestParam String trangThai,
            @RequestParam(required = false) String duKien, @RequestParam(required = false) String chiPhi,
            @RequestParam(required = false) String noi, @RequestParam(required = false) String ghiChu,
            @RequestParam(required = false) String quayVe, RedirectAttributes ra) {
        long cp = Row.parseLong(chiPhi);
        kho.doiTrangThai(ma, trangThai, Ngay.parse(duKien), cp > 0 ? cp : null, noi, ghiChu);
        ra.addFlashAttribute("ok", ma + " → " + TrangThai.nhan(trangThai));
        return "redirect:" + ("trang-chu".equals(quayVe) ? "/" : "/kho/ban/" + ma);
    }
}
