package vn.chothue.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Giá trị lưu trong Sheet (không dấu) và nhãn hiển thị (có dấu). */
public final class TrangThai {

    private TrangThai() {
    }

    // ---- đơn (mục 4.6)
    public static final String DON_DAT_CHO = "Dat cho";
    public static final String DON_DA_NHAN = "Da nhan";
    public static final String DON_DA_TRA = "Da tra";
    public static final String DON_HOAN_TAT = "Hoan tat";
    public static final String DON_HUY = "Huy";

    // ---- bản vật lý
    public static final String BAN_SAN_SANG = "San sang";
    public static final String BAN_DANG_THUE = "Dang thue";
    public static final String BAN_CHO_XU_LY = "Cho xu ly";
    public static final String BAN_DA_KIEM_TRA = "Da kiem tra";
    public static final String BAN_DANG_GIAT = "Dang giat";
    public static final String BAN_DANG_UI = "Dang ui";
    public static final String BAN_DANG_SUA = "Dang sua";
    public static final String BAN_HONG_NANG = "Hong nang";
    public static final String BAN_MAT = "Mat";
    public static final String BAN_NGUNG = "Ngung cho thue";

    /** Trạng thái chặn hoàn toàn việc đặt lịch. */
    public static final Set<String> BAN_CHAN_LICH = Set.of(BAN_HONG_NANG, BAN_MAT, BAN_NGUNG);
    /** Đang xử lý sau khi trả (vẫn đặt được cho ngày tương lai). */
    public static final Set<String> BAN_DANG_XU_LY = Set.of(BAN_CHO_XU_LY, BAN_DA_KIEM_TRA, BAN_DANG_GIAT, BAN_DANG_UI, BAN_DANG_SUA);
    public static final Set<String> BAN_GIAT_SUA = Set.of(BAN_DANG_GIAT, BAN_DANG_UI, BAN_DANG_SUA);
    /** Trạng thái chủ được đặt tay (Dang thue chỉ đổi qua đơn). */
    public static final List<String> BAN_DAT_TAY = List.of(BAN_SAN_SANG, BAN_CHO_XU_LY, BAN_DA_KIEM_TRA, BAN_DANG_GIAT,
            BAN_DANG_UI, BAN_DANG_SUA, BAN_HONG_NANG, BAN_NGUNG, BAN_MAT);

    // ---- tình trạng khi trả
    public static final String TT_BINH_THUONG = "Binh thuong";
    public static final String TT_HONG_NHE = "Hong nhe";
    public static final String TT_HONG_NANG = "Hong nang";
    public static final String TT_MAT = "Mat";
    public static final List<String> TINH_TRANG_TRA = List.of(TT_BINH_THUONG, TT_HONG_NHE, TT_HONG_NANG, TT_MAT);

    // ---- loại thanh toán (bảng mục 4.3)
    public static final String TT_COC_GIU_CHO = "Coc giu cho";
    public static final String TT_THU_TIEN_THUE = "Thu tien thue";
    public static final String TT_COC_DAM_BAO = "Coc dam bao";
    public static final String TT_TRU_COC_PHI_TRE = "Tru coc - phi tre";
    public static final String TT_TRU_COC_HONG_MAT = "Tru coc - hong mat";
    public static final String TT_TRU_COC_VE_SINH = "Tru coc - ve sinh";
    public static final String TT_TRU_COC_TIEN_THUE = "Tru coc - tien thue";
    public static final String TT_THU_THEM = "Thu them";
    public static final String TT_HOAN_COC_DAM_BAO = "Hoan coc dam bao";
    public static final String TT_HOAN_COC_GIU_CHO = "Hoan coc giu cho";

    public static final Set<String> TRU_COC = Set.of(TT_TRU_COC_PHI_TRE, TT_TRU_COC_HONG_MAT, TT_TRU_COC_VE_SINH,
            TT_TRU_COC_TIEN_THUE);

    /** Hệ số tính doanh thu theo ngày thu: +1 cộng, -1 trừ, 0 không tính (tiền giữ hộ). */
    public static int heSoDoanhThu(String loai) {
        return switch (loai) {
            case TT_COC_GIU_CHO, TT_THU_TIEN_THUE, TT_THU_THEM, TT_TRU_COC_PHI_TRE, TT_TRU_COC_HONG_MAT,
                    TT_TRU_COC_VE_SINH, TT_TRU_COC_TIEN_THUE -> 1;
            case TT_HOAN_COC_GIU_CHO -> -1;
            default -> 0;
        };
    }

    public static final List<String> HINH_THUC = List.of("Tien mat", "Chuyen khoan");

    // ---- giặt/sửa
    public static final String GS_DANG_LAM = "Dang lam";
    public static final String GS_XONG = "Xong";

    private static final Map<String, String> NHAN = new LinkedHashMap<>();

    static {
        NHAN.put(DON_DAT_CHO, "Đặt chỗ");
        NHAN.put(DON_DA_NHAN, "Đang thuê");
        NHAN.put(DON_DA_TRA, "Đã trả");
        NHAN.put(DON_HOAN_TAT, "Hoàn tất");
        NHAN.put(DON_HUY, "Hủy");
        NHAN.put(BAN_SAN_SANG, "Sẵn sàng");
        NHAN.put(BAN_DANG_THUE, "Đang thuê");
        NHAN.put(BAN_CHO_XU_LY, "Chờ xử lý");
        NHAN.put(BAN_DA_KIEM_TRA, "Đã kiểm tra");
        NHAN.put(BAN_DANG_GIAT, "Đang giặt");
        NHAN.put(BAN_DANG_UI, "Đang ủi");
        NHAN.put(BAN_DANG_SUA, "Đang sửa");
        NHAN.put(BAN_HONG_NANG, "Hỏng nặng");
        NHAN.put(BAN_MAT, "Mất");
        NHAN.put(BAN_NGUNG, "Ngừng cho thuê");
        NHAN.put(TT_BINH_THUONG, "Bình thường");
        NHAN.put(TT_HONG_NHE, "Hỏng nhẹ");
        NHAN.put(TT_COC_GIU_CHO, "Cọc giữ chỗ (trả trước)");
        NHAN.put(TT_THU_TIEN_THUE, "Thu tiền thuê");
        NHAN.put(TT_COC_DAM_BAO, "Cọc đảm bảo");
        NHAN.put(TT_TRU_COC_PHI_TRE, "Trừ cọc – phí trễ");
        NHAN.put(TT_TRU_COC_HONG_MAT, "Trừ cọc – hỏng/mất");
        NHAN.put(TT_TRU_COC_VE_SINH, "Trừ cọc – vệ sinh");
        NHAN.put(TT_TRU_COC_TIEN_THUE, "Trừ cọc – tiền thuê");
        NHAN.put(TT_THU_THEM, "Thu thêm");
        NHAN.put(TT_HOAN_COC_DAM_BAO, "Hoàn cọc đảm bảo");
        NHAN.put(TT_HOAN_COC_GIU_CHO, "Hoàn cọc giữ chỗ");
        NHAN.put("Tien mat", "Tiền mặt");
        NHAN.put("Chuyen khoan", "Chuyển khoản");
        NHAN.put(GS_DANG_LAM, "Đang làm");
        NHAN.put(GS_XONG, "Xong");
        NHAN.put("kiem tra", "Kiểm tra");
        NHAN.put("giat", "Giặt");
        NHAN.put("ui", "Ủi");
        NHAN.put("sua", "Sửa");
        NHAN.put("ve sinh", "Vệ sinh");
        NHAN.put("thu", "Thu");
        NHAN.put("chi", "Chi");
        NHAN.put("NGAY", "Số tiền mỗi ngày");
        NHAN.put("PHAN_TRAM", "% giá thuê mỗi ngày");
    }

    public static String nhan(String v) {
        if (v == null) {
            return "";
        }
        return NHAN.getOrDefault(v, v);
    }
}
