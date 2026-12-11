package vn.chothue.web;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import vn.chothue.service.DonThueService;
import vn.chothue.service.KhoService;
import vn.chothue.service.ViecHomNayService;
import vn.chothue.util.Ngay;

@Controller
public class TrangChuController {

    private final ViecHomNayService viecHomNay;
    private final KhoService kho;
    private final DonThueService donService;
    private final Clock clock;

    public TrangChuController(ViecHomNayService viecHomNay, KhoService kho, DonThueService donService, Clock clock) {
        this.viecHomNay = viecHomNay;
        this.kho = kho;
        this.donService = donService;
        this.clock = clock;
    }

    @GetMapping("/dang-nhap")
    public String dangNhap() {
        return "dang-nhap";
    }

    /** Việc cần làm hôm nay (mục 8.1). */
    @GetMapping("/")
    public String trangChu(Model model) {
        model.addAttribute("v", viecHomNay.tinh());
        return "trang-chu";
    }

    /** Lịch thuê theo mẫu/size/màu, xem từng bản (mục 8.2). */
    @GetMapping("/lich")
    public String lich(@RequestParam(required = false) String tu, @RequestParam(defaultValue = "21") int soNgay,
            @RequestParam(required = false) String sp, @RequestParam(required = false) String size,
            @RequestParam(required = false) String mau, Model model) {
        LocalDate from = Ngay.parse(tu);
        if (from == null) {
            from = LocalDate.now(clock).minusDays(3);
        }
        soNgay = Math.max(7, Math.min(62, soNgay));
        LocalDate to = from.plusDays(soNgay - 1);
        List<LocalDate> ngay = from.datesUntil(to.plusDays(1)).toList();
        List<KhoService.BanInfo> bans = kho.danhSachBan().stream()
                .filter(b -> sp == null || sp.isBlank() || b.ban().get("Ma san pham").equals(sp))
                .filter(b -> size == null || size.isBlank() || b.ban().get("Size").equalsIgnoreCase(size.trim()))
                .filter(b -> mau == null || mau.isBlank() || b.ban().get("Mau").toLowerCase().contains(mau.trim().toLowerCase()))
                .toList();
        model.addAttribute("ngay", ngay);
        model.addAttribute("bans", bans);
        model.addAttribute("lich", donService.lich(from, to));
        model.addAttribute("tu", from);
        model.addAttribute("soNgay", soNgay);
        model.addAttribute("truoc", from.minusDays(soNgay));
        model.addAttribute("sau", from.plusDays(soNgay));
        model.addAttribute("mauList", kho.danhSachMau(false));
        model.addAttribute("sp", sp);
        model.addAttribute("size", size);
        model.addAttribute("mau", mau);
        return "lich";
    }
}
