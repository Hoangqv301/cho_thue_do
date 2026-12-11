package vn.chothue.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.hamcrest.Matchers;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Schema;

/** Khởi động app với dữ liệu mẫu (file cục bộ tạm) và mở từng trang. */
@SpringBootTest(properties = {"app.seed-demo=true", "app.admin.password=test", "app.cron-secret=bimat"})
@AutoConfigureMockMvc
class WebSmokeTest {

    @TempDir
    static Path tmp;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("app.local-data-file", () -> tmp.resolve("db.json").toString());
        r.add("app.local-image-file", () -> tmp.resolve("anh.json").toString());
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    DataStore store;

    @Test
    void canDangNhap() throws Exception {
        mvc.perform(get("/")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/dang-nhap")).andExpect(status().isOk());
    }

    @Test
    void moTatCaTrang() throws Exception {
        String don = store.all(Schema.DON_THUE).get(0).getMa();
        String ban = store.all(Schema.BAN_SAN_PHAM).get(0).getMa();
        String sp = store.all(Schema.SAN_PHAM).get(0).getMa();
        String kh = store.all(Schema.KHACH_HANG).get(0).getMa();
        for (String url : new String[] {"/", "/don", "/don?tt=qua-han", "/don/moi", "/don/moi?sp=" + sp + "&size=M",
                "/don/" + don, "/don/" + don + "/tra", "/don/" + don + "/in", "/lich", "/kho", "/kho?xem=ban",
                "/kho/mau/" + sp, "/kho/mau/moi", "/kho/ban/" + ban, "/khach", "/khach/" + kh, "/khach/moi",
                "/thu-chi", "/bao-cao", "/bao-cao?ky=NGAY", "/bao-cao?ky=TUAN", "/bao-cao?ky=NAM", "/cau-hinh",
                "/xuat/DonThue.csv", "/xuat/hoan-von.csv", "/xuat/bao-cao-thang.csv"}) {
            mvc.perform(get(url).with(user("admin"))).andExpect(status().isOk());
        }
        String donDatCho = store.all(Schema.DON_THUE).stream().filter(r -> r.get("Trang thai").equals("Dat cho")).findFirst().orElseThrow().getMa();
        mvc.perform(get("/don/" + donDatCho + "/nhan").with(user("admin"))).andExpect(status().isOk());
    }

    @Test
    void loiNghiepVuQuayLaiKemThongBao() throws Exception {
        mvc.perform(post("/khach").with(user("admin")).with(csrf()).header("Referer", "http://localhost/khach/moi")
                .param("hoTen", "")).andExpect(redirectedUrl("http://localhost/khach/moi"))
                .andExpect(flash().attribute("loi", "Nhập họ tên khách"));
    }

    @Test
    void taoDonQuaForm() throws Exception {
        String kh = store.all(Schema.KHACH_HANG).get(1).getMa();
        String ban = store.all(Schema.BAN_SAN_PHAM).stream().filter(r -> r.get("Trang thai").equals("San sang")).reduce((a, b) -> b).orElseThrow().getMa();
        mvc.perform(post("/don/moi").with(user("admin")).with(csrf()).param("khach", kh).param("nhan", "2030-01-01")
                .param("henTra", "2030-01-03").param("ban", ban).param("cocGiuCho", "100.000"))
                .andExpect(redirectedUrlPattern("/don/DT-*"));
    }

    @Test
    void cronCanMaBiMat() throws Exception {
        mvc.perform(get("/cron/hang-ngay")).andExpect(status().isForbidden());
        mvc.perform(get("/cron/hang-ngay").header("X-Cron-Key", "sai")).andExpect(status().isForbidden());
        mvc.perform(get("/cron/hang-ngay").header("X-Cron-Key", "bimat")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Tổng hợp")));
    }

    @Test
    void anhTaiLenVaDoc() throws Exception {
        String sp = store.all(Schema.SAN_PHAM).get(0).getMa();
        // JPEG 1x1 hợp lệ
        String jpg = "/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA=";
        String body = "{\"maSp\":\"" + sp + "\",\"mau\":\"\",\"nho\":\"data:image/jpeg;base64," + jpg + "\",\"lon\":\"data:image/jpeg;base64," + jpg + "\"}";
        mvc.perform(post("/anh").with(user("admin")).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isOk());
        mvc.perform(get("/anh/ANH-000001/nho").with(user("admin"))).andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"));
        mvc.perform(get("/anh/ANH-000001/lon").with(user("admin"))).andExpect(status().isOk());
        // không phải ảnh -> 400
        mvc.perform(post("/anh").with(user("admin")).with(csrf()).contentType("application/json")
                .content("{\"maSp\":\"" + sp + "\",\"nho\":\"aGVsbG8gd29ybGQgaGVsbG8=\",\"lon\":\"aGVsbG8gd29ybGQgaGVsbG8=\"}"))
                .andExpect(status().isBadRequest());
        // link nội bộ bị chặn
        mvc.perform(post("/anh/tu-link").with(user("admin")).with(csrf()).contentType("application/json")
                .content("{\"url\":\"http://127.0.0.1:8080/actuator/health\"}")).andExpect(status().isBadRequest());
    }
}
