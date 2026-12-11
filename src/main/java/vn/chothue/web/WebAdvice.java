package vn.chothue.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.support.RequestContextUtils;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import vn.chothue.config.AppProperties;
import vn.chothue.service.CauHinhService;
import vn.chothue.service.NghiepVuException;
import vn.chothue.sheet.NotFoundException;
import vn.chothue.sheet.SheetException;

@ControllerAdvice
public class WebAdvice {

    private static final Logger log = LoggerFactory.getLogger(WebAdvice.class);

    private final AppProperties props;
    private final CauHinhService cauHinh;

    public WebAdvice(AppProperties props, CauHinhService cauHinh) {
        this.props = props;
        this.cauHinh = cauHinh;
    }

    @ModelAttribute
    public void chung(Model model, HttpServletRequest req) {
        model.addAttribute("cheDoCucBo", !props.getSheets().isGoogle());
        model.addAttribute("duongDan", req.getRequestURI());
        try {
            model.addAttribute("tenCuaHang", cauHinh.get(CauHinhService.TEN_CUA_HANG));
        } catch (RuntimeException e) {
            model.addAttribute("tenCuaHang", "Cho thuê đồ");
        }
    }

    /** Lỗi nghiệp vụ khi gửi form: quay lại trang trước và hiện thông báo. */
    @ExceptionHandler(NghiepVuException.class)
    public String nghiepVu(NghiepVuException e, HttpServletRequest req) {
        RequestContextUtils.getOutputFlashMap(req).put("loi", e.getMessage());
        String ref = req.getHeader("Referer");
        return "redirect:" + (ref != null && laCungTrang(ref, req) ? ref : "/");
    }

    private static boolean laCungTrang(String ref, HttpServletRequest req) {
        try {
            java.net.URI u = java.net.URI.create(ref);
            return u.getHost() == null || u.getHost().equalsIgnoreCase(req.getServerName());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @ExceptionHandler(NotFoundException.class)
    public String khongThay(NotFoundException e, Model model, HttpServletResponse res) {
        res.setStatus(404);
        model.addAttribute("thongBao", e.getMessage());
        return "loi";
    }

    @ExceptionHandler(SheetException.class)
    public String sheet(SheetException e, Model model, HttpServletResponse res) {
        log.error("Lỗi Google Sheets", e);
        res.setStatus(503);
        model.addAttribute("thongBao", e.getMessage() + ". Thử lại sau ít phút.");
        return "loi";
    }
}
