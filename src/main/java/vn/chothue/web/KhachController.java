package vn.chothue.web;

import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import vn.chothue.service.DonThueService;
import vn.chothue.service.KhachService;

@Controller
public class KhachController {

    private final KhachService khach;
    private final DonThueService donService;

    public KhachController(KhachService khach, DonThueService donService) {
        this.khach = khach;
        this.donService = donService;
    }

    @GetMapping("/khach")
    public String danhSach(@RequestParam(required = false) String q, Model model) {
        model.addAttribute("ds", khach.danhSach(q));
        model.addAttribute("q", q);
        return "khach/danh-sach";
    }

    @GetMapping("/khach/moi")
    public String moi(@RequestParam(required = false) String quayVe, Model model) {
        model.addAttribute("k", null);
        model.addAttribute("dons", java.util.List.of());
        model.addAttribute("quayVe", quayVe);
        return "khach/xem";
    }

    @GetMapping("/khach/{ma}")
    public String xem(@PathVariable String ma, Model model) {
        model.addAttribute("k", khach.get(ma));
        var dons = donService.cuaKhach(ma);
        model.addAttribute("dons", dons);
        model.addAttribute("congNo", dons.stream().mapToLong(d -> d.tong().congNo()).sum());
        model.addAttribute("quayVe", null);
        return "khach/xem";
    }

    @PostMapping("/khach")
    public String luu(@RequestParam(required = false) String ma, @RequestParam(required = false) String quayVe,
            @RequestParam Map<String, String> f, RedirectAttributes ra) {
        String m = khach.luu(ma, f);
        ra.addFlashAttribute("ok", "Đã lưu khách " + m);
        if ("don".equals(quayVe)) {
            return "redirect:/don/moi?khach=" + m;
        }
        return "redirect:/khach/" + m;
    }
}
