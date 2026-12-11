package vn.chothue.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import vn.chothue.sheet.DataStore;
import vn.chothue.sheet.Row;
import vn.chothue.sheet.Schema;

/** Đọc/ghi tab CauHinh. Bộ mặc định khởi đầu theo mục 4.8 của plan. */
@Service
public class CauHinhService {

    public record Muc(String khoa, String macDinh, String moTa) {
    }

    public static final String COC_GIU_CHO_PT = "coc_giu_cho_goi_y_phan_tram";
    public static final String COC_DAM_BAO_PT = "coc_dam_bao_goi_y_phan_tram";
    public static final String PHI_TRE_CHE_DO = "phi_tre_che_do";
    public static final String PHI_TRE_GIA_TRI = "phi_tre_gia_tri";
    public static final String PHI_TRE_TRAN = "phi_tre_tran";
    public static final String QUA_NGAY_COI_NHU_MAT = "qua_ngay_coi_nhu_mat";
    public static final String PHI_VE_SINH = "phi_ve_sinh_mac_dinh";
    public static final String NGAY_DEM = "ngay_dem_giua_hai_don";
    public static final String CANH_BAO_TRUOC = "canh_bao_chua_san_sang_truoc_ngay";
    public static final String EMAIL_NHAC_TRUOC = "email_nhac_truoc_han_ngay";
    public static final String EMAIL_QUA_HAN_TOI_DA = "email_qua_han_toi_da_lan";
    public static final String SO_ANH_TOI_DA = "so_anh_toi_da_moi_mau";
    public static final String ZALO_CHAT_ID = "zalo_chat_id_chu";
    public static final String EMAIL_CHU = "email_chu";
    public static final String TEN_CUA_HANG = "ten_cua_hang";
    public static final String MAU_TIN_NHAC = "mau_tin_nhac_khach";

    public static final Map<String, Muc> MUC = new LinkedHashMap<>();

    private static void muc(String k, String v, String m) {
        MUC.put(k, new Muc(k, v, m));
    }

    static {
        muc(TEN_CUA_HANG, "Tiệm cho thuê đồ", "Tên hiển thị trong tin nhắn, phiếu thuê");
        muc(COC_GIU_CHO_PT, "50", "Gợi ý cọc giữ chỗ = % tiền thuê (tính là doanh thu ngày thu)");
        muc(COC_DAM_BAO_PT, "50", "Gợi ý cọc đảm bảo = % giá trị thay thế (tiền giữ hộ)");
        muc(PHI_TRE_CHE_DO, "PHAN_TRAM", "Cách tính phí trễ: PHAN_TRAM (% giá thuê/ngày) hoặc NGAY (số tiền/ngày)");
        muc(PHI_TRE_GIA_TRI, "100", "Giá trị phí trễ: % hoặc số tiền mỗi ngày trễ");
        muc(PHI_TRE_TRAN, "THAY_THE", "Trần phí trễ: THAY_THE (= giá trị thay thế), KHONG (không trần) hoặc số tiền");
        muc(QUA_NGAY_COI_NHU_MAT, "14", "Trễ quá số ngày này thì gợi ý xử lý như mất đồ");
        muc(PHI_VE_SINH, "0", "Phí vệ sinh gợi ý khi trả bẩn (0 = tắt)");
        muc(NGAY_DEM, "0", "Số ngày đệm giữa hai đơn của cùng một bản");
        muc(CANH_BAO_TRUOC, "2", "Cảnh báo đồ chưa sẵn sàng nếu có đơn nhận trong N ngày tới");
        muc(EMAIL_NHAC_TRUOC, "1", "Gửi email nhắc khách trước hạn trả N ngày");
        muc(EMAIL_QUA_HAN_TOI_DA, "3", "Số lần email nhắc quá hạn tối đa");
        muc(SO_ANH_TOI_DA, "5", "Số ảnh tối đa mỗi mẫu");
        muc(ZALO_CHAT_ID, "", "chat_id Zalo của chủ (lấy ở mục Thông báo)");
        muc(EMAIL_CHU, "", "Email của chủ (dự phòng khi Zalo lỗi)");
        muc(MAU_TIN_NHAC, "Chào {ten}, đơn thuê {do} hạn trả ngày {han}. Quá hạn phí {phi}/ngày. Cảm ơn bạn!",
                "Mẫu tin nhắc khách. Biến: {ten} {do} {han} {phi} {ma}");
    }

    private final DataStore store;
    private final Clock clock;

    public CauHinhService(DataStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    /** Thêm các khóa còn thiếu vào tab CauHinh (giữ nguyên giá trị bạn đã sửa). */
    public void khoiTao() {
        store.writeVoid(tx -> {
            for (Muc m : MUC.values()) {
                if (tx.find(Schema.CAU_HINH, m.khoa()).isEmpty()) {
                    tx.insert(new Row(Schema.CAU_HINH).set("Khoa", m.khoa()).set("Gia tri", m.macDinh())
                            .set("Ngay doi", LocalDate.now(clock)).set("Ghi chu", m.moTa()));
                }
            }
        });
    }

    public String get(String khoa) {
        Optional<Row> r = store.find(Schema.CAU_HINH, khoa);
        String v = r.map(x -> x.get("Gia tri")).orElse("");
        if (v.isBlank() && r.isEmpty() && MUC.containsKey(khoa)) {
            return MUC.get(khoa).macDinh();
        }
        return v;
    }

    public long num(String khoa) {
        return Row.parseLong(get(khoa));
    }

    public Map<String, String> tatCa() {
        Map<String, String> m = new LinkedHashMap<>();
        for (String k : MUC.keySet()) {
            m.put(k, get(k));
        }
        return m;
    }

    public Map<String, Row> dong() {
        Map<String, Row> m = new LinkedHashMap<>();
        store.all(Schema.CAU_HINH).forEach(r -> m.put(r.getMa(), r));
        return m;
    }

    public void luu(Map<String, String> giaTri) {
        store.writeVoid(tx -> {
            for (Map.Entry<String, String> e : giaTri.entrySet()) {
                if (!MUC.containsKey(e.getKey())) {
                    continue;
                }
                String v = e.getValue() == null ? "" : e.getValue().trim();
                Optional<Row> r = tx.find(Schema.CAU_HINH, e.getKey());
                if (r.isPresent()) {
                    if (!r.get().get("Gia tri").equals(v)) {
                        r.get().set("Gia tri", v).set("Ngay doi", LocalDate.now(clock));
                        tx.update(r.get());
                    }
                } else {
                    tx.insert(new Row(Schema.CAU_HINH).set("Khoa", e.getKey()).set("Gia tri", v)
                            .set("Ngay doi", LocalDate.now(clock)).set("Ghi chu", MUC.get(e.getKey()).moTa()));
                }
            }
        });
    }

    /** Bộ quy tắc hiện hành (để chụp vào đơn khi tạo). */
    public QuyTac quyTacHienHanh() {
        QuyTac q = new QuyTac();
        q.phiTreCheDo = get(PHI_TRE_CHE_DO).isBlank() ? "PHAN_TRAM" : get(PHI_TRE_CHE_DO).trim().toUpperCase();
        q.phiTreGiaTri = num(PHI_TRE_GIA_TRI);
        q.phiTreTran = get(PHI_TRE_TRAN).isBlank() ? "THAY_THE" : get(PHI_TRE_TRAN).trim().toUpperCase();
        q.quaNgayCoiNhuMat = num(QUA_NGAY_COI_NHU_MAT);
        q.cocDamBaoPhanTram = num(COC_DAM_BAO_PT);
        q.cocGiuChoPhanTram = num(COC_GIU_CHO_PT);
        q.ngayDem = num(NGAY_DEM);
        return q;
    }
}
