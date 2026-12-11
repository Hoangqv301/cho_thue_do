package vn.chothue.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

/** Kiểm tra và lưu ảnh; tải ảnh từ link (mục 5.3). */
@Service
public class AnhService {

    /** Ảnh nhỏ (~240px) phải vừa một ô. */
    public static final int NHO_TOI_DA = AnhStore.O_TOI_DA;
    /** Ảnh lớn (~900px) chia tối đa 3 ô. */
    public static final int LON_TOI_DA = AnhStore.O_TOI_DA * AnhStore.SO_O_ANH_LON;
    private static final int TAI_VE_TOI_DA = 8 * 1024 * 1024;

    private final AnhStore store;
    private final CauHinhService cauHinh;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(8)).build();

    public AnhService(AnhStore store, CauHinhService cauHinh) {
        this.store = store;
        this.cauHinh = cauHinh;
    }

    public AnhStore store() {
        return store;
    }

    public String luu(String maSp, String mau, String nhoDataUrl, String lonDataUrl) {
        String nho = base64(nhoDataUrl);
        String lon = base64(lonDataUrl);
        if (nho.length() > NHO_TOI_DA) {
            throw new NghiepVuException("Ảnh nhỏ quá lớn (" + nho.length() / 1024 + "K ký tự), tối đa " + NHO_TOI_DA / 1024 + "K");
        }
        if (lon.length() > LON_TOI_DA) {
            throw new NghiepVuException("Ảnh lớn quá lớn, hãy chọn ảnh khác hoặc giảm chất lượng");
        }
        kiemTraLaAnh(Base64.getDecoder().decode(nho));
        byte[] lonBytes = Base64.getDecoder().decode(lon);
        kiemTraLaAnh(lonBytes);
        long toiDa = Math.max(1, cauHinh.num(CauHinhService.SO_ANH_TOI_DA));
        if (store.cuaMau(maSp).size() >= toiDa) {
            throw new NghiepVuException("Mỗi mẫu tối đa " + toiDa + " ảnh (đổi trong Cấu hình). Xóa bớt ảnh cũ trước.");
        }
        long kb = Math.round((nho.length() + lon.length()) * 3 / 4.0 / 1024);
        return store.them(maSp, mau, nho, lon, kb);
    }

    private static String base64(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            throw new NghiepVuException("Thiếu dữ liệu ảnh");
        }
        String s = dataUrl.trim();
        int comma = s.indexOf(',');
        if (s.startsWith("data:")) {
            s = s.substring(comma + 1);
        }
        s = s.replaceAll("\\s", "");
        try {
            Base64.getDecoder().decode(s);
        } catch (IllegalArgumentException e) {
            throw new NghiepVuException("Dữ liệu ảnh không hợp lệ");
        }
        return s;
    }

    /** Chỉ nhận JPEG, PNG, WebP, GIF (kiểm tra chữ ký file). */
    public static String kiemTraLaAnh(byte[] b) {
        String mime = mime(b);
        if (mime == null) {
            throw new NghiepVuException("File không phải ảnh JPEG/PNG/WebP/GIF");
        }
        return mime;
    }

    public static String mime(byte[] b) {
        if (b == null || b.length < 12) {
            return null;
        }
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8) {
            return "image/jpeg";
        }
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        if (b[0] == 'G' && b[1] == 'I' && b[2] == 'F') {
            return "image/gif";
        }
        return null;
    }

    /**
     * Tải ảnh từ link để trình duyệt nén lại. Chỉ http/https, chặn địa chỉ nội bộ (kể cả sau chuyển hướng), giới hạn
     * dung lượng.
     */
    public String taiTuLink(String url) {
        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (IllegalArgumentException e) {
            throw new NghiepVuException("Link không hợp lệ");
        }
        for (int redirect = 0; redirect < 4; redirect++) {
            kiemTraDiaChi(uri);
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
                    .header("User-Agent", "Mozilla/5.0 (cho-thue-do)").header("Accept", "image/*").GET().build();
            HttpResponse<InputStream> res;
            try {
                res = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
            } catch (IOException e) {
                throw new NghiepVuException("Không tải được ảnh: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new NghiepVuException("Bị ngắt");
            }
            int code = res.statusCode();
            if (code >= 300 && code < 400) {
                String loc = res.headers().firstValue("Location").orElseThrow(() -> new NghiepVuException("Chuyển hướng lỗi"));
                uri = uri.resolve(loc);
                closeQuietly(res.body());
                continue;
            }
            if (code != 200) {
                closeQuietly(res.body());
                throw new NghiepVuException("Máy chủ ảnh trả lỗi " + code);
            }
            try (InputStream in = res.body()) {
                byte[] b = in.readNBytes(TAI_VE_TOI_DA + 1);
                if (b.length > TAI_VE_TOI_DA) {
                    throw new NghiepVuException("Ảnh lớn hơn 8 MB");
                }
                String mime = kiemTraLaAnh(b);
                return "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(b);
            } catch (IOException e) {
                throw new NghiepVuException("Không đọc được ảnh: " + e.getMessage());
            }
        }
        throw new NghiepVuException("Chuyển hướng quá nhiều lần");
    }

    private static void closeQuietly(InputStream in) {
        try {
            in.close();
        } catch (IOException ignored) {
            // bỏ qua
        }
    }

    static void kiemTraDiaChi(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!List.of("http", "https").contains(scheme) || uri.getHost() == null) {
            throw new NghiepVuException("Chỉ nhận link http/https");
        }
        InetAddress[] addrs;
        try {
            addrs = InetAddress.getAllByName(uri.getHost());
        } catch (UnknownHostException e) {
            throw new NghiepVuException("Không tìm thấy máy chủ " + uri.getHost());
        }
        for (InetAddress a : addrs) {
            if (laDiaChiNoiBo(a)) {
                throw new NghiepVuException("Không cho phép tải từ địa chỉ nội bộ");
            }
        }
    }

    static boolean laDiaChiNoiBo(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) {
            int b0 = b[0] & 0xFF, b1 = b[1] & 0xFF;
            return b0 == 0 || (b0 == 100 && b1 >= 64 && b1 <= 127) || (b0 == 192 && b1 == 0 && (b[2] & 0xFF) == 0)
                    || b0 >= 224 || (b0 == 198 && (b1 == 18 || b1 == 19));
        }
        if (a instanceof Inet6Address) {
            int b0 = b[0] & 0xFF;
            if ((b0 & 0xFE) == 0xFC) {
                return true; // fc00::/7
            }
            // IPv4-mapped ::ffff:a.b.c.d
            boolean mapped = true;
            for (int i = 0; i < 10; i++) {
                mapped &= b[i] == 0;
            }
            if (mapped && (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF) {
                try {
                    return laDiaChiNoiBo(InetAddress.getByAddress(new byte[] {b[12], b[13], b[14], b[15]}));
                } catch (UnknownHostException e) {
                    return true;
                }
            }
        }
        return false;
    }
}
