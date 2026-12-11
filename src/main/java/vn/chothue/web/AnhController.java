package vn.chothue.web;

import java.time.Duration;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import vn.chothue.service.AnhService;
import vn.chothue.service.NghiepVuException;

/** Ảnh lưu trong Sheet: phục vụ có Cache-Control, tải lên (đã nén ở trình duyệt), tải từ link (mục 5). */
@Controller
public class AnhController {

    private final AnhService anh;

    public AnhController(AnhService anh) {
        this.anh = anh;
    }

    @GetMapping("/anh/{ma}/nho")
    public ResponseEntity<byte[]> nho(@PathVariable String ma) {
        return tra(anh.store().nho(ma));
    }

    @GetMapping("/anh/{ma}/lon")
    public ResponseEntity<byte[]> lon(@PathVariable String ma) {
        return tra(anh.store().lon(ma));
    }

    private static ResponseEntity<byte[]> tra(byte[] b) {
        if (b == null) {
            return ResponseEntity.notFound().build();
        }
        String mime = AnhService.mime(b);
        // mã ảnh không bao giờ dùng lại cho ảnh khác nên cache lâu được
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate().immutable())
                .contentType(MediaType.parseMediaType(mime == null ? "application/octet-stream" : mime)).body(b);
    }

    /** Nhận JSON {maSp, mau, nho, lon} với ảnh là data URL đã nén. */
    @PostMapping(value = "/anh", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, String>> taiLen(@RequestBody Map<String, String> body) {
        try {
            String ma = anh.luu(body.get("maSp"), body.get("mau"), body.get("nho"), body.get("lon"));
            return ResponseEntity.ok(Map.of("ma", ma));
        } catch (NghiepVuException e) {
            return ResponseEntity.badRequest().body(Map.of("loi", e.getMessage()));
        }
    }

    @PostMapping(value = "/anh/tu-link", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, String>> tuLink(@RequestBody Map<String, String> body) {
        try {
            return ResponseEntity.ok(Map.of("dataUrl", anh.taiTuLink(body.getOrDefault("url", ""))));
        } catch (NghiepVuException e) {
            return ResponseEntity.badRequest().body(Map.of("loi", e.getMessage()));
        }
    }

    @PostMapping("/anh/{ma}/xoa")
    public String xoa(@PathVariable String ma, @org.springframework.web.bind.annotation.RequestParam String maSp, RedirectAttributes ra) {
        anh.store().xoa(ma);
        ra.addFlashAttribute("ok", "Đã xóa ảnh");
        return "redirect:/kho/mau/" + maSp;
    }
}
