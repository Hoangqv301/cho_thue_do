package vn.chothue.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import vn.chothue.sheet.Row;
import vn.chothue.service.DonThueService.DonView;
import vn.chothue.service.KhoService.BanInfo;

import static vn.chothue.service.TrangThai.*;

/** Màn hình "Việc cần làm hôm nay" và nội dung tổng hợp gửi chủ mỗi sáng (mục 6.1, 8). */
@Service
public class ViecHomNayService {

    public record GiatSuaTre(Row gs, BanInfo ban) {
    }

    public record CanhBao(DonView don, BanInfo ban) {
    }

    public record ViecHomNay(LocalDate ngay, List<DonView> nhanHomNay, List<DonView> nhanQuaNgay,
            List<DonView> traHomNay, List<DonView> quaHan, List<BanInfo> choXuLy, List<BanInfo> dangXuLy,
            List<GiatSuaTre> giatSuaQuaHan, List<CanhBao> chuaSanSang, List<DonView> congNo,
            List<DonView> cocChuaHoan, long cocDangGiu, long tongCongNo) {

        public int tongViec() {
            return nhanHomNay.size() + nhanQuaNgay.size() + traHomNay.size() + quaHan.size() + choXuLy.size()
                    + giatSuaQuaHan.size() + chuaSanSang.size() + congNo.size() + cocChuaHoan.size();
        }
    }

    private final DonThueService donService;
    private final KhoService kho;
    private final CauHinhService cauHinh;
    private final Clock clock;

    public ViecHomNayService(DonThueService donService, KhoService kho, CauHinhService cauHinh, Clock clock) {
        this.donService = donService;
        this.kho = kho;
        this.cauHinh = cauHinh;
        this.clock = clock;
    }

    public ViecHomNay tinh() {
        LocalDate hn = LocalDate.now(clock);
        List<DonView> dons = donService.danhSach();
        List<BanInfo> bans = kho.danhSachBan();
        Map<String, BanInfo> banMap = bans.stream().collect(Collectors.toMap(BanInfo::ma, b -> b));
        long truoc = Math.max(0, cauHinh.num(CauHinhService.CANH_BAO_TRUOC));

        List<DonView> nhanHomNay = new ArrayList<>(), nhanQuaNgay = new ArrayList<>(), traHomNay = new ArrayList<>(),
                quaHan = new ArrayList<>(), congNo = new ArrayList<>(), cocChuaHoan = new ArrayList<>();
        List<CanhBao> chuaSanSang = new ArrayList<>();
        long cocGiu = 0, tongNo = 0;
        for (DonView v : dons) {
            String st = v.trangThai();
            LocalDate nhan = v.don().date("Ngay nhan");
            LocalDate hen = v.don().date("Ngay hen tra");
            if (DON_DAT_CHO.equals(st) && nhan != null) {
                if (nhan.equals(hn)) {
                    nhanHomNay.add(v);
                } else if (nhan.isBefore(hn)) {
                    nhanQuaNgay.add(v);
                }
                if (!nhan.isBefore(hn) && !nhan.isAfter(hn.plusDays(truoc))) {
                    for (DonThueService.Dong d : v.dong()) {
                        if (d.ban() != null && !BAN_SAN_SANG.equals(d.ban().get("Trang thai"))) {
                            chuaSanSang.add(new CanhBao(v, banMap.get(d.ban().getMa())));
                        }
                    }
                }
            }
            if (DON_DA_NHAN.equals(st) && hen != null) {
                if (hen.equals(hn)) {
                    traHomNay.add(v);
                } else if (hen.isBefore(hn)) {
                    quaHan.add(v);
                }
            }
            if (v.tong().congNo() > 0) {
                congNo.add(v);
                tongNo += v.tong().congNo();
            }
            if (DON_DA_TRA.equals(st) && v.tong().cocDangGiu() > 0) {
                cocChuaHoan.add(v);
            }
            if (!DON_HUY.equals(st)) {
                cocGiu += Math.max(0, v.tong().cocDangGiu());
            }
        }
        quaHan.sort(Comparator.comparing((DonView v) -> v.don().get("Ngay hen tra")));
        List<BanInfo> choXuLy = bans.stream().filter(b -> BAN_CHO_XU_LY.equals(b.ban().get("Trang thai"))).toList();
        List<BanInfo> dangXuLy = bans.stream().filter(b -> BAN_DANG_XU_LY.contains(b.ban().get("Trang thai"))
                && !BAN_CHO_XU_LY.equals(b.ban().get("Trang thai"))).toList();
        List<GiatSuaTre> gsTre = new ArrayList<>();
        for (Row gs : kho.giatSuaDangLam()) {
            LocalDate dk = gs.date("Ngay du kien xong");
            if (dk != null && dk.isBefore(hn)) {
                gsTre.add(new GiatSuaTre(gs, banMap.get(gs.get("Ma ban san pham"))));
            }
        }
        return new ViecHomNay(hn, nhanHomNay, nhanQuaNgay, traHomNay, quaHan, choXuLy, dangXuLy, gsTre, chuaSanSang,
                congNo, cocChuaHoan, cocGiu, tongNo);
    }

    /** Nội dung tin tổng hợp gửi chủ mỗi sáng. */
    public String tinTongHop(ViecHomNay v) {
        StringBuilder sb = new StringBuilder();
        sb.append("Việc hôm nay ").append(vn.chothue.util.Ngay.vn(v.ngay())).append('\n');
        dongDon(sb, "Giao đồ hôm nay", v.nhanHomNay());
        dongDon(sb, "Hẹn giao nhưng chưa giao", v.nhanQuaNgay());
        dongDon(sb, "Trả hôm nay", v.traHomNay());
        if (!v.quaHan().isEmpty()) {
            sb.append("\n• Quá hạn (").append(v.quaHan().size()).append("):\n");
            v.quaHan().forEach(d -> sb.append("  - ").append(d.ma()).append(' ').append(d.tenKhach()).append(" trễ ")
                    .append(d.tong().soNgayTre()).append(" ngày\n"));
        }
        if (!v.chuaSanSang().isEmpty()) {
            sb.append("\n• Có đơn sắp giao nhưng đồ chưa sẵn sàng:\n");
            v.chuaSanSang().forEach(c -> sb.append("  - ").append(c.ban() == null ? "?" : c.ban().ma() + " " + c.ban().moTaNgan())
                    .append(" (").append(nhan(c.ban() == null ? "" : c.ban().ban().get("Trang thai"))).append(") – đơn ")
                    .append(c.don().ma()).append(" giao ").append(vn.chothue.util.Ngay.vn(c.don().don().date("Ngay nhan"))).append('\n'));
        }
        if (!v.choXuLy().isEmpty()) {
            sb.append("\n• Chờ xử lý (").append(v.choXuLy().size()).append("):\n");
            v.choXuLy().forEach(b -> sb.append("  - ").append(b.ma()).append(' ').append(b.moTaNgan()).append('\n'));
        }
        if (!v.giatSuaQuaHan().isEmpty()) {
            sb.append("\n• Giặt/sửa quá ngày dự kiến:\n");
            v.giatSuaQuaHan().forEach(g -> sb.append("  - ").append(g.ban() == null ? g.gs().get("Ma ban san pham") : g.ban().ma() + " " + g.ban().moTaNgan())
                    .append(" – ").append(nhan(g.gs().get("Viec"))).append(" dự kiến ")
                    .append(vn.chothue.util.Ngay.vn(g.gs().date("Ngay du kien xong"))).append('\n'));
        }
        if (v.tongCongNo() > 0) {
            sb.append("\n• Công nợ: ").append(Tien.vnd(v.tongCongNo())).append(" (").append(v.congNo().size()).append(" đơn)\n");
        }
        if (v.tongViec() == 0) {
            sb.append("\nKhông có việc gì cần làm.");
        }
        return sb.toString().trim();
    }

    private static void dongDon(StringBuilder sb, String tieuDe, List<DonView> ds) {
        if (ds.isEmpty()) {
            return;
        }
        sb.append("\n• ").append(tieuDe).append(" (").append(ds.size()).append("):\n");
        ds.forEach(d -> sb.append("  - ").append(d.ma()).append(' ').append(d.tenKhach()).append(": ").append(d.tomTatDo()).append('\n'));
    }
}
