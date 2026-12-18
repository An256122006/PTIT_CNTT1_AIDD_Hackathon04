# Kế hoạch triển khai theo từng bước – BookNest Library

Mỗi bước dưới đây đều nhỏ gọn, độc lập, có phạm vi tệp rõ ràng và đi kèm cách kiểm chứng cụ thể trước khi chuyển sang bước tiếp theo.

---

## Bước 0: Chuẩn bị kho Git & bộ tài liệu trước khi giao việc

- **Mục tiêu**: Lưu commit nền là `starter-kit` chưa sửa; tạo đầy đủ quy ước dự án (`docs/project-rules.md`), đặc tả (`docs/specification.md` kèm quy tắc tự quyết `MINOR_DAMAGE`, trường hợp biên, phạm vi không làm) và kế hoạch (`docs/implementation-plan.md`).
- **Tệp tác động**: `docs/project-rules.md`, `docs/specification.md`, `docs/implementation-plan.md`.
- **Cách kiểm**:
  - Chạy `git log --oneline` xác nhận commit đầu là `starter-kit` nguyên bản, không chứa `.env` hay `.gradle/`.
  - Kiểm tra đầy đủ 3 tệp tài liệu trong `docs/` và đối chiếu tiêu chí mục 4.5 & mục 4.3 (`MINOR_DAMAGE`).

---

## Bước 1: Triển khai mục 4.1 (Sửa tìm kiếm, lọc theo thành viên, nhận sách)

- **Mục tiêu**:
  - Backend:
    - Sửa `LoanService.listLoans`: tìm `keyword` không phân biệt hoa/thường, bỏ khoảng trắng hai đầu, bỏ qua từ khoá chỉ có khoảng trắng.
    - Bổ sung tham số `memberId` ở `LoanController.listLoans` & `LoanService.listLoans`: kiểm tra số nguyên dương (`400`), tồn tại thành viên (`404`), kết hợp đồng thời với `status` và `keyword`.
    - Bổ sung `POST /api/loans/{id}/pickup` kiểm tra tồn tại (`404`), trạng thái `RESERVED` (`409`), cửa sổ giữ 3 ngày `borrowDate <= TODAY <= borrowDate + 2` (`409`), chuyển sang `BORROWED` và giữ nguyên `borrowDate`, `dueDate`.
    - Bổ sung xử lý `MethodArgumentTypeMismatchException` trong `GlobalExceptionHandler` trả về `400` dạng `{ "error": "..." }`.
  - Frontend:
    - Cập nhật `frontend/src/api/loansApi.js` thêm `memberId` vào `fetchLoans` và hàm `pickUpLoan(id)`.
    - Cập nhật `frontend/src/App.jsx` thêm ô chọn thành viên trong bộ lọc và nút **Nhận sách** cho phiếu `RESERVED`, đọc ngày mặc định từ `/api/health`.
- **Cách kiểm**:
  - Gọi thử `GET /api/loans?keyword=harry`, `GET /api/loans?keyword=%20Clean%20Code%20`, `GET /api/loans?keyword=%20%20%20`.
  - Gọi thử `GET /api/loans?memberId=3&status=BORROWED`, `memberId=0` → `400`, `memberId=abc` → `400`, `memberId=999` → `404`.
  - Gọi thử `POST /api/loans/1/pickup` (ngày hẹn `12-22` → `200`), `#4` (ngày hẹn `12-20` → `200`), `#2` (`12-24` chưa tới ngày → `409`), `#3` (`12-18` hết hạn giữ → `409`), `#5` (đang `BORROWED` → `409`), `#999` → `404`.
  - Thao tác lọc thành viên và bấm **Nhận sách** trên React UI, tải lại trang kiểm tra trạng thái giữ nguyên.

---

## Bước 2: Triển khai mục 4.2 (Gia hạn phiếu mượn có phạt trễ và lịch sử MySQL)

- **Mục tiêu**:
  - Backend:
    - Tạo entity `RenewalLog` (bảng `renewal_logs`) và `RenewalLogRepository`.
    - Bổ sung truy vấn `findByMemberIdAndStatus` trong `LoanRepository`.
    - Viết hàm dùng chung `LoanService.calculateLateFine(dailyFine, bookPrice, lateDays)` (ngày 1–3 mức 1x, từ ngày 4 mức 2x, trần giá sách).
    - Bổ sung `POST /api/loans/{id}/renew` (parse `extraDays` bằng `JsonNode` chặt số nguyên `1..7`), `GET /api/loans/{id}` và `GET /api/loans/{id}/renewals`.
    - Đảm bảo đúng toàn bộ quy tắc: chỉ `BORROWED`, quá hạn tối đa 5 ngày, tối đa 2 lần/phiếu, hạn mức 10 ngày trên các phiếu `BORROWED` của thành viên (đúng 10 vẫn hợp lệ), ghi `oldDueDate` trước khi cập nhật `dueDate`.
  - Frontend:
    - Thêm `renewLoan(id, extraDays)` và `fetchLoanDetail(id)` vào `loansApi.js`.
    - Thêm nút **Gia hạn** (nhập số ngày 1–7) và nút **Lịch sử** xem lịch sử gia hạn từ MySQL trên `App.jsx`.
- **Cách kiểm**:
  - Chạy kiểm thử đơn vị và gọi API thật cho tất cả ca: chưa quá hạn (`#5`), quá hạn 1–3 ngày (`#6`), quá hạn 4–5 ngày (JUnit test công thức & `renewLoan`), quá hạn > 5 ngày (`#7` → `409`), gia hạn lần 2 (`200`) và lần 3 (`#9` → `409`), chạm đúng hạn mức 10 ngày (`#10` + 3 ngày → `200`), vượt hạn mức 10 ngày (`#10` + 4 ngày → `409`), sai trạng thái (`#1`, `#12` → `409`), `extraDays` sai (`0`, `8`, `2.5`, `"3"`, thiếu → `400`), phiếu không tồn tại (`404`).
  - Kiểm tra bảng `renewal_logs` trong MySQL và tải lại trang React để xác nhận lịch sử gia hạn vẫn còn đầy đủ.

---

## Bước 3: Triển khai mục 4.3 (Trả sách, điểm thưởng, `MINOR_DAMAGE` và báo cáo thành viên)

- **Mục tiêu**:
  - Backend:
    - Bổ sung `POST /api/loans/{id}/return` trong `LoanController` và `LoanService.returnLoan` (`@Transactional`): kiểm tra `condition` (`GOOD` mặc định / `MINOR_DAMAGE`, sai → `400`), tồn tại (`404`), trạng thái `BORROWED` (`409`); tính `lateFine` (trần giá sách), `damageFee` (`20% price` nếu `MINOR_DAMAGE`), tính `pointsChange` với sàn 0 điểm theo đặc tả; cập nhật `loan` và `member.points`.
    - Tạo DTO `MemberReportItem` và `ReportController` với `GET /api/reports/members?from=...&to=...`: kiểm tra chặt `from`/`to` (`400` khi thiếu, sai định dạng, ngày không tồn tại, `from > to`), lọc phiếu `RETURNED` trong `[from, to]`, gom theo thành viên có >= 1 phiếu trả, tính `returnedCount`, `lateCount` (`returnedDate > dueDate`), `totalFine` (`renewalFine + lateFine`, không cộng `damageFee`), sắp xếp theo `memberId` tăng dần.
  - Frontend:
    - Thêm `returnLoan(id, condition)` và `fetchMemberReport(from, to)` vào `loansApi.js`.
    - Thêm nút **Trả sách** (chọn tình trạng `GOOD` / `MINOR_DAMAGE`) trên phiếu `BORROWED` và thẻ **Báo cáo theo thành viên** (chọn `from`, `to` và hiện bảng kết quả) trong `App.jsx`.
- **Cách kiểm**:
  - Gọi API trả đúng hạn (`#5` hoặc `#20` → `+10` điểm), trễ 1–3 ngày (`#6` → phạt `15000`, `0` điểm), trễ >= 4 ngày & sàn 0 điểm (`#7` của TV 5 có 8 điểm → điểm còn `0`, `pointsChange = -8`), phạt chạm trần giá sách (`#8` trễ 22 ngày → phạt `79000`), `MINOR_DAMAGE` (`#11` → `damageFee = 48000`, `pointsChange = -5`), `condition` sai (`400`), trả phiếu `RESERVED` (`409`), gọi `renew`/`pickup` sau khi `RETURNED` (`409`).
  - Gọi API báo cáo `from=2026-12-01&to=2026-12-21` kiểm tra đúng TV 3 (`returnedCount=1, lateCount=1, totalFine=56000`), kiểm tra `damageFee` không bị cộng vào `totalFine`, kiểm tra các tham số sai (`from > to`, `2026-02-30`, thiếu `to` → `400`).
  - Thực hiện trọn quy trình trên giao diện React, tải lại trang kiểm tra điểm thành viên, trạng thái phiếu và báo cáo vẫn chính xác.

---

## Bước 4: Kiểm thử tự động, phản biện `sample-agent.diff`, chạy thật & hoàn thiện `submission.md`

- **Mục tiêu**:
  - Viết bộ JUnit test bao phủ toàn bộ quy tắc 4.1–4.3 và các trường hợp biên (bao gồm gia hạn quá hạn 4–5 ngày, `MINOR_DAMAGE`, trần giá sách, sàn 0 điểm, báo cáo).
  - Chạy `.\gradlew.bat test` và `npm run build` đảm bảo không lỗi.
  - Đọc kỹ `sample-agent.diff` (không sửa tệp) và hoàn thiện bảng phân tích 3 lỗi trong mục 5 của `submission.md`.
  - Nạp lại `database/init.sql`, chạy Backend + Frontend thật, thực thi các ca thành công & lỗi của 4.1–4.3 và ghi bằng chứng chạy thật + `git log --oneline`, `git diff --stat`, `git status` vào `submission.md`.
- **Cách kiểm**:
  - `.\gradlew.bat test` xanh 100%.
  - `npm run build` trong `frontend/` thành công, mở giao diện không lỗi đỏ trên Console.
  - `git status` sạch, không có `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`.
