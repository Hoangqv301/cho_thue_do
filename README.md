# Quản lý cho thuê đồ (Render + Google Sheets)

Web app cá nhân theo plan v4: Spring Boot 4 + Thymeleaf, dữ liệu nằm trong Google Sheet của bạn, chạy trên Render gói Free.

## Đã làm

| Plan | Nội dung |
|---|---|
| 2, 10 | Lớp truy cập Sheets: đọc cả file trong 1 request, cache RAM (mặc định 60 giây), mỗi thao tác ghi = 1 `batchUpdate` (nguyên tử), thử lại khi gặp lỗi 429/5xx, tự tạo tab và cột còn thiếu, khóa dòng tiêu đề (chỉ cảnh báo) |
| 3 | 10 tab dữ liệu + file Sheet ảnh riêng; Mẫu → Bản vật lý (size, màu) → Dòng đơn; mã tự sinh `DT-000123` |
| 4.1–4.3 | Tính ngày tính cả hai đầu, bản trả ngày D thì nhận sớm nhất D+1 (+ số ngày đệm), cọc giữ chỗ (tính doanh thu) và cọc đảm bảo (tiền giữ hộ) |
| 4.2 | Phí trễ theo ngày hoặc theo %, trần (số tiền / `THAY_THE` / `KHONG`), ghi đè riêng cho từng mẫu, "quá X ngày coi như mất" |
| 4.4–4.5 | Màn hình trả đồ: tình trạng từng món, gợi ý phí, trừ cọc theo thứ tự (phí trễ → hỏng/mất → vệ sinh → tiền thuê thiếu), hoàn phần dư hoặc thu thêm, phần thiếu thành công nợ, thu nợ sau |
| 4.6 | Trạng thái đơn và vòng đời bản (Chờ xử lý → Đã kiểm tra → Giặt/Ủi/Sửa → Sẵn sàng; Hỏng nặng/Mất/Ngừng chặn lịch); chỉ giao được bản Sẵn sàng; lịch sử giặt/sửa có chi phí |
| 4.7, 7 | Doanh thu theo ngày thu tiền (ngày/tuần T2–CN/tháng/năm); lợi nhuận hoạt động tách khỏi dòng tiền; hoàn vốn và tỷ lệ sử dụng từng bản; theo mẫu/size/màu/khách/tháng; mất-hỏng; xuất CSV |
| 4.8 | Trang Cấu hình chỉnh quy tắc; mỗi đơn lưu bản chụp quy tắc lúc tạo (`Quy tac ap dung`) |
| 5 | Ảnh lưu base64 trong Sheet ảnh riêng: ảnh nhỏ 1 ô, ảnh lớn chia ≤ 3 ô; nén ở trình duyệt; chọn file / chụp ảnh / Ctrl+V / kéo thả / dán link (chặn địa chỉ nội bộ); phục vụ ảnh có `Cache-Control` |
| 6 | Báo chủ qua Zalo Bot (dự phòng Email), tin tổng hợp mỗi sáng, báo ngay khi trả đồ; email nhắc khách (trước hạn, đúng hạn, quá hạn tối đa M lần) có nhật ký chống gửi trùng; nhắc khách qua Zalo bán tự động (soạn sẵn → Copy → Mở Zalo) |
| 8 | Các màn hình: Việc hôm nay, Lịch thuê, Tạo đơn, Giao/Trả đồ, Kho đồ, Chi tiết bản, Khách hàng (danh sách đen, công nợ), Thu chi, Báo cáo, Cấu hình, phiếu thuê in được, cài lên màn hình chính (PWA) |

**Chưa làm (ưu tiên 2–3 ở mục 9 của plan):** ảnh tình trạng khi giao/trả, combo phụ kiện, giá theo mùa/bậc thang, gói bảo hiểm hỏng nhẹ, Google Calendar, trang xem mẫu công khai, ghi nhận "khách hỏi nhưng hết size".

**Mặc định đã chọn cho các câu hỏi còn mở ở mục 12 của plan** (đổi được):
- Dùng bộ quy tắc mặc định ở mục 4.8 (trang Cấu hình).
- Bản trả ngày D thì nhận sớm nhất D+1 (`ngay_dem_giua_hai_don = 0`).
- Ảnh: hỗ trợ cả ảnh chung của mẫu lẫn ảnh riêng từng màu (ô "Màu" khi thêm ảnh).
- Email khách là tùy chọn; không có email thì dùng cách nhắc Zalo bán tự động.

## Chạy thử trên máy (không cần Google)

Cần Java 17+.

```bash
SEED_DEMO=true ADMIN_PASSWORD=demo123 ./mvnw spring-boot:run
# mở http://localhost:8080 – đăng nhập admin / demo123
```

Khi chưa có `SHEET_ID`, dữ liệu được lưu vào `data/local-db.json` và `data/local-anh.json`. `SEED_DEMO=true` tạo vài mẫu, bản, khách và đơn nếu dữ liệu còn trống.

Chạy test: `./mvnw test`.

## Kết nối Google Sheets

1. Tạo 2 file Google Sheet trống: **Du lieu** và **Anh**. Lấy ID trong URL (`https://docs.google.com/spreadsheets/d/<ID>/edit`).
2. Vào Google Cloud Console → tạo project → bật **Google Sheets API**.
3. IAM & Admin → Service Accounts → tạo service account → Keys → Add key → JSON, rồi tải file về.
4. Chia sẻ **cả hai** file Sheet cho email của service account (`...@...iam.gserviceaccount.com`) với quyền **Editor**.
5. Đặt biến môi trường:
   - `SHEET_ID` = ID file Du lieu
   - `IMAGE_SHEET_ID` = ID file Anh
   - `GOOGLE_SERVICE_ACCOUNT_JSON` = toàn bộ nội dung file JSON (hoặc chuỗi base64 của nó)

Lần chạy đầu, app tự tạo các tab và dòng tiêu đề. **Không đổi tên tiêu đề cột** (app ánh xạ theo tên). Thêm cột riêng của bạn hoặc đổi thứ tự cột thì không sao.

Sửa trực tiếp trong Sheet được. App cache khoảng 60 giây; muốn thấy ngay thì bấm "Đọc lại dữ liệu từ Sheet" trong Cấu hình. Quy ước: ngày dạng `yyyy-MM-dd` (cũng đọc được `dd/MM/yyyy`), tiền là số nguyên VND. Xóa khoản thu chi chỉ làm trống dòng đó, các dòng khác giữ nguyên vị trí.

## Triển khai lên Render (gói Free)

1. Đưa thư mục này lên một repo GitHub/GitLab.
2. Trên Render: **New → Blueprint** → chọn repo (dùng `render.yaml`), hoặc **New → Web Service → Docker**.
3. Điền các biến môi trường:

| Biến | Bắt buộc | Ghi chú |
|---|---|---|
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | Có | Tài khoản đăng nhập duy nhất |
| `SHEET_ID`, `IMAGE_SHEET_ID`, `GOOGLE_SERVICE_ACCOUNT_JSON` | Có | Như trên |
| `REMEMBER_ME_KEY` | Nên có | Chuỗi ngẫu nhiên, để "ghi nhớ đăng nhập" còn hiệu lực sau khi service khởi động lại |
| `CRON_SECRET` | Nên có | Mã bí mật cho endpoint hẹn giờ |
| `ZALO_BOT_TOKEN` | Không | Token Zalo Bot (báo chủ) |
| `ZALO_BOT_API_BASE` | Không | Mặc định `https://bot-api.zaloplatforms.com` |
| `RESEND_API_KEY`, `EMAIL_FROM` | Không | Gửi email qua API của Resend (Render Free chặn cổng SMTP) |
| `SHEET_CACHE_SECONDS` | Không | Mặc định 60 |

Image dùng khoảng 130 MB RAM khi chạy (giới hạn của gói Free là 512 MB). Service ngủ sau 15 phút không có request; lần mở đầu tiên sau đó mất khoảng 1 phút.

## Bộ hẹn giờ hằng ngày

Render Free tự tắt service khi không dùng, nên app không tự hẹn giờ được. Dùng một dịch vụ cron miễn phí bên ngoài (ví dụ cron-job.org) gọi mỗi sáng, khoảng 7:00 giờ Việt Nam:

```
GET https://<ten-app>.onrender.com/cron/hang-ngay
Header: X-Cron-Key: <CRON_SECRET>
```

(Nếu dịch vụ cron không cho đặt header thì dùng `?key=<CRON_SECRET>`.) Cron nên chờ phản hồi tới 2 phút, vì lần gọi này cũng đánh thức service. Mỗi lần chạy sẽ gửi tin tổng hợp cho chủ (mỗi ngày tối đa 1 lần) và gửi email nhắc khách. Có thể bấm chạy tay trong Cấu hình → Thông báo.

## Zalo Bot (báo chủ)

Làm bước thử nghiệm ở mục 6.1 của plan trước:

1. Tạo bot trên nền tảng Zalo Bot, lấy token, đặt `ZALO_BOT_TOKEN`.
2. Từ Zalo của bạn, nhắn một tin bất kỳ cho bot.
3. Vào Cấu hình → Thông báo → **Lấy chat_id** → bấm **Dùng** ở dòng của bạn.
4. Bấm **Gửi thử cho chủ**. Kết quả được ghi vào bảng nhật ký bên dưới và vào tab `NhatKyThongBao`.

App gọi `{ZALO_BOT_API_BASE}/bot{token}/sendMessage` và `/getUpdates`. Nếu Zalo đổi địa chỉ API thì sửa `ZALO_BOT_API_BASE`. Nếu Zalo Bot không dùng được, hãy điền `email_chu` trong Cấu hình: app sẽ gửi email thay thế, và trang "Hôm nay" vẫn liệt kê đủ việc cần làm.

## Email (Resend)

Tạo tài khoản Resend, xác minh domain gửi, đặt `RESEND_API_KEY` và `EMAIL_FROM` (ví dụ `Tiệm ABC <no-reply@ten-mien.vn>`). Khi chưa xác minh domain, Resend thường chỉ cho gửi tới email của chính chủ tài khoản.

## Lưu ý

- Ảnh trong Sheet: plan đề nghị thử với 50–100 ảnh thật trước khi dùng lâu dài (mục 5.4). Mỗi ảnh khoảng 100–130 KB chữ. Giới hạn số ảnh mỗi mẫu bằng `so_anh_toi_da_moi_mau`.
- Sao lưu: dùng lịch sử phiên bản của Google Drive và thỉnh thoảng tạo bản sao file Sheet. Có thể tải CSV từng tab ở trang Báo cáo.
- Cấu trúc mã: `sheet/` (truy cập Sheets, cache, giao dịch ghi), `service/` (nghiệp vụ), `web/` (controller), `templates/` (giao diện).
