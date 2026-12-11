package vn.chothue.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.Gson;

/**
 * Bản chụp quy tắc lúc tạo đơn (cột "Quy tac ap dung"), để đổi CauHinh sau này không làm đổi đơn cũ (mục 4.8).
 */
public class QuyTac {

    private static final Gson GSON = new Gson();

    public String phiTreCheDo = "PHAN_TRAM";
    public long phiTreGiaTri = 100;
    public String phiTreTran = "THAY_THE";
    public long quaNgayCoiNhuMat = 14;
    public long cocDamBaoPhanTram = 50;
    public long cocGiuChoPhanTram = 50;
    public long ngayDem = 0;
    /** Quy tắc phí trễ riêng cho từng bản trong đơn (theo mã bản). */
    public Map<String, PhiTreMon> mon = new LinkedHashMap<>();

    public static class PhiTreMon {
        public String cheDo;
        public long giaTri;
        public String tran;
        public long giaTriThayThe;

        public PhiTreMon() {
        }

        public PhiTreMon(String cheDo, long giaTri, String tran, long giaTriThayThe) {
            this.cheDo = cheDo;
            this.giaTri = giaTri;
            this.tran = tran;
            this.giaTriThayThe = giaTriThayThe;
        }
    }

    /** Quy tắc phí trễ cho một bản: ghi đè theo sản phẩm nếu có, không thì dùng mặc định chung. */
    public PhiTreMon tinhChoMon(String cheDoSp, String giaTriSp, String tranSp, long giaTriThayThe) {
        String cd = cheDoSp == null || cheDoSp.isBlank() ? phiTreCheDo : cheDoSp.trim().toUpperCase();
        long gt = giaTriSp == null || giaTriSp.isBlank() ? phiTreGiaTri : vn.chothue.sheet.Row.parseLong(giaTriSp);
        String tr = tranSp == null || tranSp.isBlank() ? phiTreTran : tranSp.trim().toUpperCase();
        return new PhiTreMon(cd, gt, tr, giaTriThayThe);
    }

    public PhiTreMon choBan(String maBan) {
        PhiTreMon m = mon.get(maBan);
        return m != null ? m : new PhiTreMon(phiTreCheDo, phiTreGiaTri, phiTreTran, 0);
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public static QuyTac fromJson(String json, QuyTac fallback) {
        if (json == null || json.isBlank()) {
            return fallback;
        }
        try {
            QuyTac q = GSON.fromJson(json, QuyTac.class);
            if (q.mon == null) {
                q.mon = new LinkedHashMap<>();
            }
            return q;
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
