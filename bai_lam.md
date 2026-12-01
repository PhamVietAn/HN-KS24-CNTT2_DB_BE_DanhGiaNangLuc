# Bài làm CinemaBox – Database + Backend

Họ tên: Phạm Việt An
Mã sinh viên: PTIT-HN-144
Lớp: HN-KS24-CNTT2

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [ ] I1  - [ ] I2  - [ ] I3  - [ ] Endpoint GET /api/bookings/{id}
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):
- Các ô trên để trống: chưa có xác nhận của người làm bài rằng phần nào được tự làm không dùng AI trước phút 90.
- Thực tế: toàn bộ I1-I3, endpoint GET /api/bookings/{id}, F1-F3 và API khách hàng được sinh bằng Claude Code (một công cụ AI) trong phiên làm việc, không phải tự làm AI-0. Phần này nên được tính như làm có AI (mức 2), người làm bài tự khai báo.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

(2–5 câu: chọn cách nào, vì sao, đã kiểm chứng bằng gì)

Dùng một câu UPDATE có điều kiện, nguyên tử, ngay trong DB: `UPDATE showtimes SET available_seats = available_seats - :q WHERE id = :id AND available_seats >= :q` (ShowtimeRepository.reserveSeats). Trả 0 dòng nghĩa là không đủ ghế và ném NOT_ENOUGH_SEATS. Câu UPDATE giữ khoá dòng của suất chiếu đến hết transaction, nên các request cùng suất được xếp hàng và không thể cùng đọc một số ghế cũ rồi cùng trừ (lost update). Request hợp lệ vẫn đặt được khi còn đủ ghế, vì chỉ bị từ chối khi điều kiện `>= :q` sai thật. Có thêm CHECK (available_seats >= 0) trong schema.sql làm lớp bảo vệ cuối. Kiểm chứng bằng test `datDongThoi_khongBanVuotGhe` (30 request cùng đặt 1 vé cho suất 10 ghế: đúng 10 thành công, 20 trả 409, ghế còn lại là 0, tổng vé CONFIRMED là 10) và `datDongThoi_luanCoDonThanhToanLoi_dungSoGhe`. Đã nâng LOCK_TIMEOUT của H2 lên 60000 ms trong application.properties vì các request cùng suất xếp hàng chờ khoá (mỗi lần thanh toán mất khoảng 80 ms).

### Cách bạn hoàn tác khi thanh toán lỗi

BookingService.create chạy trong một @Transactional duy nhất, theo thứ tự: trừ ghế, gọi PaymentGateway.charge, lưu vé CONFIRMED. PaymentFailedException là RuntimeException nên transaction rollback, và việc trừ ghế bị huỷ cùng lúc. Không có vé nào được lưu. GlobalExceptionHandler chuyển lỗi thành 402 PAYMENT_FAILED. Trừ ghế trước khi thanh toán là có chủ đích: nếu thanh toán trước rồi mới phát hiện hết ghế thì khách đã bị trừ tiền mà không có cách hoàn tiền, vì PaymentGateway không có hàm refund. Kiểm chứng bằng test `thanhToanBiTuChoi_402_vaHoanTacSoGhe`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

BookingApiTest:
- `datVeHopLe_traGheVaLuuPaymentRef`: đặt hợp lệ trả 201, tổng tiền đúng, có paymentRef bắt đầu bằng PAY-, ghế giảm đúng.
- `khachGoldDuocGiam15PhanTram`: khách GOLD được giảm 15%, làm tròn xuống (225000 thành 191250).
- `duLieuSai_400_vaKhongTonTai_404`: quantity 0 hoặc 9, thiếu trường trả 400; khách hoặc suất không tồn tại trả 404; ghế không đổi.
- `khongDuGhe_409_vaDuLieuKhongDoi`: không đủ ghế trả 409 NOT_ENOUGH_SEATS, ghế và vé không đổi.
- `thanhToanBiTuChoi_402_vaHoanTacSoGhe`: thanh toán bị từ chối trả 402, ghế giữ nguyên, không có vé nào được lưu (kiểm tra hoàn tác).
- `huyVe_traGhe_vaHuyLanHai409`: huỷ vé trả ghế và đổi trạng thái sang CANCELLED; huỷ lần hai trả 409 INVALID_STATE; vé không tồn tại trả 404.
- `datDongThoi_khongBanVuotGhe`: 30 request đồng thời vào suất 10 ghế, đúng 10 trả 201, 20 trả 409, ghế bằng 0.
- `datDongThoi_luanCoDonThanhToanLoi_dungSoGhe`: trộn request thành công và request bị thanh toán từ chối, ghế còn lại cộng vé CONFIRMED luôn bằng số ghế ban đầu.
- `chiTietVe_vaVe404`: GET chi tiết vé đúng định dạng startTime; id không tồn tại trả 404 NOT_FOUND.

CustomerApiTest:
- `taoKhachHopLe_201_macDinhStandard_vaTrungEmail409`
- `duLieuSai_400_neuTungTruong`
- `jsonHong_400_khongPhai500`
- `xemChiTiet_vaKhongTonTai404`
- `phanTrang_macDinh_vuotQua_vaThamSoSai`

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Đọc đề PDF và kiểm tra các phần còn thiếu/sai rồi sửa lại ở mục 4.1 (I1-I3 và GET /api/bookings/{id}). | Claude Code đọc đề, kiểm tra 3 câu SQL và kiểm tra controller, service, DTO theo mẫu movie. | Giữ nguyên. Bước kiểm chứng: biên dịch bằng `./gradlew compileJava` và đọc lại điều kiện sắp xếp trong đề.|
| 2 | Làm tiếp 4.2: F1-F3 và API khách hàng. | Claude Code viết CREATE TABLE promotions với CHECK, UNIQUE, FK; F2 dùng LEFT JOIN với điều kiện CONFIRMED đặt trong ON; F3 dùng HAVING; API khách hàng dùng Bean Validation và handler lỗi chung. | Giữ. Sửa: regex số điện thoại `\d` bị mất một dấu gạch chéo khi sinh file nên lỗi biên dịch, đã đổi sang `[0-9]`. Cũng có lỗi khác: lúc đầu AI ghi đè mất dòng comment gốc trong các file SQL, đã khôi phục từ git. |
| 3 | Làm 4.3: API đặt vé an toàn khi đồng thời. | Claude Code đề xuất UPDATE có điều kiện nguyên tử, đặt thanh toán trong cùng transaction để rollback khi lỗi, kèm CHECK >= 0 và API huỷ vé. | Giữ. Bỏ phương án "thanh toán trước rồi mới trừ ghế" vì không có hàm hoàn tiền, và bỏ phương án trừ ghế rồi cộng lại khi lỗi vì request hợp lệ có thể bị từ chối nhầm. Kiểm chứng bằng test đồng thời 30 luồng và test hoàn tác, cả hai đều xanh. Cần chỉnh: nâng LOCK_TIMEOUT H2 lên 60000 để các request xếp hàng không hết hạn khoá. |
