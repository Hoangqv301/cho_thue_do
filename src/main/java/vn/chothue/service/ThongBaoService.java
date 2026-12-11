package vn.chothue.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import vn.chothue.config.AppProperties;
import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;
import vn.chothue.service.DonThueService.DonView;
import vn.chothue.util.Ngay;

import static vn.chothue.service.TrangThai.*;

/** Thông báo cho chủ (Zalo Bot, dự phòng Email) và nhắc khách (Email tự động, Zalo bán tự động) – mục 6. */
@Service
public class ThongBaoService {

    private static final Logger log = LoggerFactory.getLogger(ThongBaoService.class);
    private static final Gson GSON = new Gson();

    public record KetQua(boolean ok, String moTa) {
    }

    public record ChatZalo(String chatId, String ten, String tinNhan) {
    }

    private final AppProperties props;
    private final DataStore store;
    private final CauHinhService cauHinh;
    private final ViecHomNayService viecHomNay;
    private final DonThueService donService;
    private final Clock clock;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public ThongBaoService(AppProperties props, DataStore store, CauHinhService cauHinh, ViecHomNayService viecHomNay,
            DonThueService donService, Clock clock) {
        this.props = props;
        this.store = store;
        this.cauHinh = cauHinh;
        this.viecHomNay = viecHomNay;
        this.donService = donService;
        this.clock = clock;
    }

    public boolean coZalo() {
        return !props.getZalo().getBotToken().isBlank();
    }

    public boolean coEmail() {
        return !props.getEmail().getResendApiKey().isBlank() && !props.getEmail().getFrom().isBlank();
    }

    // ------------------------------------------------------------------ Zalo Bot

    public KetQua guiZalo(String chatId, String text) {
        if (!coZalo()) {
            return new KetQua(false, "Chưa cấu hình ZALO_BOT_TOKEN");
        }
        if (chatId == null || chatId.isBlank()) {
            return new KetQua(false, "Chưa có chat_id của chủ");
        }
        JsonObject body = new JsonObject();
        body.addProperty("chat_id", chatId);
        body.addProperty("text", text.length() > 1900 ? text.substring(0, 1900) + "…" : text);
        try {
            HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(zaloUrl("sendMessage")))
                    .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build(),
                    HttpResponse.BodyHandlers.ofString());
            JsonObject j = parse(res.body());
            boolean ok = res.statusCode() == 200 && (j == null || !j.has("ok") || j.get("ok").getAsBoolean());
            return new KetQua(ok, ok ? "OK" : "Zalo lỗi " + res.statusCode() + ": " + cat(res.body()));
        } catch (Exception e) {
            return new KetQua(false, "Zalo lỗi: " + e.getMessage());
        }
    }

    /** Đọc tin nhắn gần đây gửi tới bot để lấy chat_id của chủ (chủ nhắn cho bot một lần). */
    public List<ChatZalo> layChatGanDay() {
        if (!coZalo()) {
            throw new NghiepVuException("Chưa cấu hình ZALO_BOT_TOKEN");
        }
        try {
            HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(zaloUrl("getUpdates")))
                    .timeout(Duration.ofSeconds(40)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"timeout\":30}")).build(), HttpResponse.BodyHandlers.ofString());
            JsonObject j = parse(res.body());
            if (j == null || !j.has("result")) {
                throw new NghiepVuException("Zalo trả về: " + cat(res.body()));
            }
            List<JsonObject> items = new ArrayList<>();
            JsonElement r = j.get("result");
            if (r.isJsonArray()) {
                r.getAsJsonArray().forEach(e -> items.add(e.getAsJsonObject()));
            } else if (r.isJsonObject()) {
                items.add(r.getAsJsonObject());
            }
            Map<String, ChatZalo> out = new LinkedHashMap<>();
            for (JsonObject u : items) {
                JsonObject msg = u.has("message") ? u.getAsJsonObject("message") : u;
                JsonObject chat = msg.has("chat") ? msg.getAsJsonObject("chat") : null;
                JsonObject from = msg.has("from") ? msg.getAsJsonObject("from") : null;
                String id = chat != null && chat.has("id") ? chat.get("id").getAsString() : null;
                if (id == null) {
                    continue;
                }
                String ten = from != null && from.has("display_name") ? from.get("display_name").getAsString() : "";
                String text = msg.has("text") ? msg.get("text").getAsString() : "";
                out.put(id, new ChatZalo(id, ten, text));
            }
            return new ArrayList<>(out.values());
        } catch (NghiepVuException e) {
            throw e;
        } catch (Exception e) {
            throw new NghiepVuException("Không gọi được Zalo: " + e.getMessage());
        }
    }

    private String zaloUrl(String method) {
        String base = props.getZalo().getApiBase().replaceAll("/+$", "");
        return base + "/bot" + props.getZalo().getBotToken() + "/" + method;
    }

    // ------------------------------------------------------------------ Email (Resend HTTP API)

    public KetQua guiEmail(String to, String subject, String text) {
        if (!coEmail()) {
            return new KetQua(false, "Chưa cấu hình RESEND_API_KEY / EMAIL_FROM");
        }
        if (to == null || to.isBlank()) {
            return new KetQua(false, "Không có địa chỉ email");
        }
        JsonObject body = new JsonObject();
        body.addProperty("from", props.getEmail().getFrom());
        JsonArray arr = new JsonArray();
        arr.add(to.trim());
        body.add("to", arr);
        body.addProperty("subject", subject);
        body.addProperty("text", text);
        try {
            HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create("https://api.resend.com/emails"))
                    .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + props.getEmail().getResendApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build(),
                    HttpResponse.BodyHandlers.ofString());
            boolean ok = res.statusCode() / 100 == 2;
            return new KetQua(ok, ok ? "OK" : "Email lỗi " + res.statusCode() + ": " + cat(res.body()));
        } catch (Exception e) {
            return new KetQua(false, "Email lỗi: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ nhật ký

    public boolean daGui(String khoa) {
        return store.all(Schema.NHAT_KY).stream()
                .anyMatch(r -> khoa.equals(r.get("Khoa chong trung")) && r.get("Ket qua").startsWith("OK"));
    }

    public long demDaGui(String tienTo) {
        return store.all(Schema.NHAT_KY).stream()
                .filter(r -> r.get("Khoa chong trung").startsWith(tienTo) && r.get("Ket qua").startsWith("OK")).count();
    }

    public void ghiNhatKy(String loai, String kenh, String doiTuong, String tomTat, String ketQua, String khoa) {
        try {
            store.writeVoid(tx -> tx.insert(new Row(Schema.NHAT_KY)
                    .set("Ngay gui", LocalDateTime.now(clock).withNano(0).toString().replace('T', ' '))
                    .set("Loai", loai).set("Kenh", kenh).set("Doi tuong", doiTuong)
                    .set("Tom tat", tomTat.length() > 300 ? tomTat.substring(0, 300) + "…" : tomTat)
                    .set("Ket qua", ketQua).set("Khoa chong trung", khoa == null ? "" : khoa)));
        } catch (RuntimeException e) {
            log.error("Không ghi được nhật ký thông báo", e);
        }
    }

    public List<Row> nhatKy(int gioiHan) {
        List<Row> all = new ArrayList<>(store.all(Schema.NHAT_KY));
        java.util.Collections.reverse(all);
        return all.stream().limit(gioiHan).toList();
    }

    // ------------------------------------------------------------------ báo chủ

    /** Gửi cho chủ: Zalo trước, lỗi thì Email chủ. {@code khoa} khác null thì không gửi trùng. */
    public KetQua baoChu(String tieuDe, String text, String khoa) {
        if (khoa != null && daGui(khoa)) {
            return new KetQua(true, "Đã gửi trước đó");
        }
        KetQua z = guiZalo(cauHinh.get(CauHinhService.ZALO_CHAT_ID), text);
        if (coZalo() || !cauHinh.get(CauHinhService.ZALO_CHAT_ID).isBlank()) {
            ghiNhatKy("bao chu", "Zalo", "chu", tieuDe, z.ok() ? "OK" : z.moTa(), khoa);
        }
        if (z.ok()) {
            return z;
        }
        String emailChu = cauHinh.get(CauHinhService.EMAIL_CHU);
        if (!emailChu.isBlank()) {
            KetQua e = guiEmail(emailChu, tieuDe, text);
            ghiNhatKy("bao chu", "Email", emailChu, tieuDe, e.ok() ? "OK" : e.moTa(), khoa);
            if (e.ok()) {
                return e;
            }
            return new KetQua(false, z.moTa() + "; " + e.moTa());
        }
        return z;
    }

    @Async
    @EventListener
    public void khiTraDo(DonThueService.DaTraDoEvent ev) {
        String text = "Đã trả đơn " + ev.maDon() + ":\n- " + String.join("\n- ", ev.moTaDo());
        KetQua k = baoChu("Đã trả " + ev.maDon(), text, null);
        log.info("Báo chủ trả đồ {}: {}", ev.maDon(), k.moTa());
    }

    // ------------------------------------------------------------------ nhắc khách

    public String noiDungNhacKhach(DonView v) {
        String mau = cauHinh.get(CauHinhService.MAU_TIN_NHAC);
        long phiNgay = 0;
        for (DonThueService.Dong d : v.dong()) {
            QuyTac.PhiTreMon q = v.quyTac().choBan(d.ct().get("Ma ban san pham"));
            phiNgay += TinhTien.phiTreMotNgay(q, d.ct().num("Gia thue ngay ap dung"));
        }
        return mau.replace("{ten}", v.khach() == null ? "bạn" : v.khach().get("Ho ten"))
                .replace("{do}", v.tomTatDo())
                .replace("{han}", Ngay.vn(v.don().date("Ngay hen tra")))
                .replace("{phi}", Tien.vnd(phiNgay))
                .replace("{ma}", v.ma());
    }

    /** Email nhắc khách: trước hạn N ngày, đúng ngày, quá hạn (mỗi ngày, tối đa M lần) – mục 6.3. */
    public List<String> nhacKhachEmail() {
        List<String> ketQua = new ArrayList<>();
        if (!coEmail()) {
            ketQua.add("Bỏ qua email khách: chưa cấu hình email");
            return ketQua;
        }
        LocalDate hn = LocalDate.now(clock);
        long truoc = cauHinh.num(CauHinhService.EMAIL_NHAC_TRUOC);
        long toiDa = cauHinh.num(CauHinhService.EMAIL_QUA_HAN_TOI_DA);
        String ten = cauHinh.get(CauHinhService.TEN_CUA_HANG);
        for (DonView v : donService.danhSach()) {
            if (!DON_DA_NHAN.equals(v.trangThai()) || v.khach() == null || v.khach().isBlank("Email")) {
                continue;
            }
            LocalDate hen = v.don().date("Ngay hen tra");
            long conLai = Ngay.between(hn, hen);
            String loai;
            String khoa;
            if (truoc > 0 && conLai == truoc) {
                loai = "truoc han";
                khoa = "email:" + v.ma() + ":truoc:" + hen;
            } else if (conLai == 0) {
                loai = "dung ngay";
                khoa = "email:" + v.ma() + ":dungngay:" + hen;
            } else if (conLai < 0) {
                if (demDaGui("email:" + v.ma() + ":quahan:") >= toiDa) {
                    continue;
                }
                loai = "qua han";
                khoa = "email:" + v.ma() + ":quahan:" + hn;
            } else {
                continue;
            }
            if (daGui(khoa)) {
                continue;
            }
            String tieuDe = ("qua han".equals(loai) ? "[Quá hạn] " : "") + ten + " – nhắc hạn trả đồ " + Ngay.vn(hen);
            KetQua k = guiEmail(v.khach().get("Email"), tieuDe, noiDungNhacKhach(v));
            ghiNhatKy("nhac khach", "Email", v.khach().get("Email"), v.ma() + " " + loai, k.ok() ? "OK" : k.moTa(), khoa);
            ketQua.add(v.ma() + " " + loai + ": " + k.moTa());
        }
        return ketQua;
    }

    /** Đánh dấu đã nhắc khách qua Zalo (bán tự động, chủ tự bấm gửi). */
    public void ghiDaNhacZalo(String maDon) {
        DonView v = donService.xem(maDon);
        ghiNhatKy("nhac khach", "Zalo (ban tu dong)", v.khach() == null ? "" : KhachService.soZalo(v.khach()),
                v.ma() + " nhắc hạn " + Ngay.vn(v.don().date("Ngay hen tra")), "OK", "zalo:" + v.ma() + ":" + LocalDate.now(clock));
    }

    // ------------------------------------------------------------------ hằng ngày

    /** Chạy bởi bộ hẹn giờ ngoài: tổng hợp gửi chủ + email nhắc khách. */
    public List<String> chayHangNgay() {
        List<String> out = new ArrayList<>();
        ViecHomNayService.ViecHomNay v = viecHomNay.tinh();
        String text = viecHomNay.tinTongHop(v);
        KetQua k = baoChu("Việc hôm nay " + Ngay.vn(v.ngay()), text, "tonghop:" + v.ngay());
        out.add("Tổng hợp cho chủ: " + k.moTa());
        out.addAll(nhacKhachEmail());
        return out;
    }

    private static JsonObject parse(String s) {
        try {
            JsonElement e = JsonParser.parseString(s);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String cat(String s) {
        return s == null ? "" : (s.length() > 200 ? s.substring(0, 200) : s);
    }

    static String json(Object o) {
        return GSON.toJson(o);
    }
}
