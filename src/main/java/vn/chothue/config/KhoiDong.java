package vn.chothue.config;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import vn.chothue.service.CauHinhService;
import vn.chothue.service.DonThueService;
import vn.chothue.service.KhachService;
import vn.chothue.service.KhoService;
import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Schema;

/** Khi khởi động: thêm các khóa CauHinh còn thiếu; tùy chọn tạo dữ liệu mẫu (SEED_DEMO=true, Sheet trống). */
@Component
public class KhoiDong implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KhoiDong.class);

    private final CauHinhService cauHinh;
    private final AppProperties props;
    private final DataStore store;
    private final KhoService kho;
    private final KhachService khach;
    private final DonThueService don;
    private final Clock clock;

    public KhoiDong(CauHinhService cauHinh, AppProperties props, DataStore store, KhoService kho, KhachService khach,
            DonThueService don, Clock clock) {
        this.cauHinh = cauHinh;
        this.props = props;
        this.store = store;
        this.kho = kho;
        this.khach = khach;
        this.don = don;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        cauHinh.khoiTao();
        log.info("Dữ liệu: {}", store.describe());
        if (props.isSeedDemo() && store.all(Schema.SAN_PHAM).isEmpty()) {
            taoDuLieuMau();
        }
    }

    private void taoDuLieuMau() {
        log.info("Tạo dữ liệu mẫu");
        LocalDate hn = LocalDate.now(clock);
        String vay = kho.luuMau(null, Map.of("ten", "Váy dạ hội đuôi cá", "danhMuc", "Váy dạ hội", "giaThue", "200000",
                "giaTriThayThe", "1500000", "moTa", "Váy kim sa, có lót"));
        String aoDai = kho.luuMau(null, Map.of("ten", "Áo dài cách tân", "danhMuc", "Áo dài", "giaThue", "150000",
                "giaTriThayThe", "1000000"));
        String vest = kho.luuMau(null, Map.of("ten", "Vest nam slim", "danhMuc", "Vest", "giaThue", "250000",
                "giaTriThayThe", "2000000", "cheDoPhiTre", "NGAY", "giaTriPhiTre", "50000", "tranPhiTre", "500000"));
        List<String> bVay = kho.themBan(vay, "S, M", "Đỏ, Đen", 1, hn.minusMonths(3), 900000, "Xưởng A", "");
        kho.themBan(aoDai, "M, L", "Trắng", 2, hn.minusMonths(2), 600000, "Xưởng B", "");
        kho.themBan(vest, "M, L", "Đen", 1, hn.minusMonths(1), 1200000, "Xưởng A", "");
        String k1 = khach.luu(null, Map.of("hoTen", "Nguyễn Thị Lan", "sdt", "0901234567", "email", ""));
        khach.luu(null, Map.of("hoTen", "Trần Văn Minh", "sdt", "0912345678"));
        String d1 = don.taoDon(new DonThueService.YeuCauTaoDon(k1, hn.minusDays(2), hn, List.of(bVay.get(0)), 0, 0,
                "Đơn mẫu", 300000, "Tien mat", false));
        don.nhanDo(d1, null, 300000, "Tien mat", 750000, "Tien mat");
        don.taoDon(new DonThueService.YeuCauTaoDon(k1, hn.plusDays(1), hn.plusDays(3), List.of(bVay.get(1)), 0, 0, "",
                0, "Tien mat", false));
    }
}
