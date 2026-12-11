package vn.chothue.web;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import vn.chothue.config.AppProperties;
import vn.chothue.service.AnhStore;
import vn.chothue.service.CauHinhService;
import vn.chothue.service.ThongBaoService;
import vn.chothue.sheet.DataStore;

/** Cấu hình quy tắc (mục 4.8), thông báo (mục 6), endpoint hẹn giờ. */
@Controller
public class CauHinhController {

    private final CauHinhService cauHinh;
    private final ThongBaoService thongBao;
    private final DataStore store;
    private final AnhStore anhStore;
    private final AppProperties props;

    public CauHinhController(CauHinhService cauHinh, ThongBaoService thongBao, DataStore store, AnhStore anhStore,
            AppProperties props) {
        this.cauHinh = cauHinh;
        this.thongBao = thongBao;
        this.store = store;
        this.anhStore = anhStore;
        this.props = props;
    }

    @GetMapping("/cau-hinh")
    public String xem(Model model) {
        model.addAttribute("muc", CauHinhService.MUC.values());
        model.addAttribute("giaTri", cauHinh.tatCa());
        model.addAttribute("dong", cauHinh.dong());
        model.addAttribute("coZalo", thongBao.coZalo());
        model.addAttribute("coEmail", thongBao.coEmail());
        model.addAttribute("coCron", !props.getCronSecret().isBlank());
        model.addAttribute("nguonDuLieu", store.describe());
        model.addAttribute("nhatKy", thongBao.nhatKy(30));
        return "cau-hinh";
    }

    @PostMapping("/cau-hinh")
    public String luu(@RequestParam Map<String, String> f, RedirectAttributes ra) {
        cauHinh.luu(f);
        ra.addFlashAttribute("ok", "Đã lưu cấu hình. Đơn cũ vẫn giữ quy tắc lúc tạo.");
        return "redirect:/cau-hinh";
    }

    @PostMapping("/cau-hinh/tai-lai")
    public String taiLai(RedirectAttributes ra) {
        store.invalidate();
        anhStore.invalidate();
        ra.addFlashAttribute("ok", "Đã đọc lại dữ liệu từ Google Sheet");
        return "redirect:/cau-hinh";
    }

    @PostMapping("/cau-hinh/zalo/chat")
    public String layChat(Model model, RedirectAttributes ra) {
        List<ThongBaoService.ChatZalo> ds = thongBao.layChatGanDay();
        if (ds.isEmpty()) {
            ra.addFlashAttribute("loi", "Chưa thấy tin nhắn nào. Hãy nhắn một tin bất kỳ cho bot trên Zalo rồi bấm lại.");
        } else {
            ra.addFlashAttribute("chats", ds);
        }
        return "redirect:/cau-hinh#thong-bao";
    }

    @PostMapping("/cau-hinh/zalo/chon")
    public String chonChat(@RequestParam String chatId, RedirectAttributes ra) {
        cauHinh.luu(Map.of(CauHinhService.ZALO_CHAT_ID, chatId));
        ra.addFlashAttribute("ok", "Đã lưu chat_id của chủ");
        return "redirect:/cau-hinh#thong-bao";
    }

    @PostMapping("/cau-hinh/thu-thong-bao")
    public String thu(RedirectAttributes ra) {
        ThongBaoService.KetQua k = thongBao.baoChu("Thử thông báo", "Tin thử từ app quản lý cho thuê đồ.", null);
        ra.addFlashAttribute(k.ok() ? "ok" : "loi", "Gửi thử: " + k.moTa());
        return "redirect:/cau-hinh#thong-bao";
    }

    @PostMapping("/cau-hinh/chay-hang-ngay")
    public String chayNgay(RedirectAttributes ra) {
        ra.addFlashAttribute("ok", String.join(" · ", thongBao.chayHangNgay()));
        return "redirect:/cau-hinh#thong-bao";
    }

    // ------------------------------------------------------------------ hẹn giờ ngoài (không cần đăng nhập)

    /** Bộ hẹn giờ ngoài gọi mỗi sáng: tổng hợp cho chủ + email nhắc khách. Cũng đánh thức service đang ngủ. */
    @RequestMapping(value = "/cron/hang-ngay", method = {RequestMethod.GET, RequestMethod.POST})
    @ResponseBody
    public ResponseEntity<String> cron(@RequestParam(required = false) String key,
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Cron-Key", required = false) String header) {
        String secret = props.getCronSecret();
        String given = header != null ? header : key;
        if (secret.isBlank() || given == null || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8),
                given.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(403).body("forbidden");
        }
        return ResponseEntity.ok(String.join("\n", thongBao.chayHangNgay()));
    }

    @GetMapping("/cron/ping")
    @ResponseBody
    public String ping() {
        return "ok";
    }
}
