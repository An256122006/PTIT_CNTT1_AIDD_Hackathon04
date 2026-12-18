# Project Rules & Coding Conventions – BookNest Library

Tài liệu này định nghĩa các quy ước bắt buộc trước khi triển khai mã nguồn cho dự án `booknest-library`. Mọi quy tắc đều có thể kiểm chứng trực tiếp bằng trình biên dịch, kiểm thử tự động hoặc kiểm tra tĩnh.

---

## 1. Kiến trúc & Phân tầng (Architecture Boundaries)

- **Backend (`booknest-library/backend`)**: Java 17, Spring Boot 3.3.5, Spring Data JPA, MySQL.
  - `controller/`: Chỉ nhận request HTTP, đọc path/query/body, parse kiểu dữ liệu thô khi cần kiểm soát strict JSON (VD: `JsonNode` cho số nguyên chặt), rồi gọi `service`. Không viết logic nghiệp vụ hay truy vấn repository trực tiếp trong controller.
  - `service/`: Chứa toàn bộ quy tắc nghiệp vụ, kiểm tra dữ liệu đầu vào, kiểm tra trạng thái, tính phạt/điểm thưởng và quản lý transaction (`@Transactional` cho các thao tác ghi nhiều bảng như gia hạn và trả sách).
  - `repository/`: Chỉ chứa interface kế thừa `JpaRepository` và phương thức truy vấn theo tên chuẩn Spring Data.
  - `model/`: Entity JPA ánh xạ bảng MySQL (`books`, `members`, `loans`, `renewal_logs`).
  - `dto/`: Chỉ chứa request/response DTO thuần dữ liệu, không chứa logic nghiệp vụ.
  - `exception/`: Sử dụng `ApiException(HttpStatus, message)` và `GlobalExceptionHandler` để chuẩn hoá mọi phản hồi lỗi.
- **Frontend (`booknest-library/frontend`)**: React 18 + Vite 5.
  - Mọi lời gọi `fetch` tới `/api/...` phải tập trung trong `frontend/src/api/loansApi.js`. Không gọi `fetch` rải rác trong component.
  - Giao diện đặt trong `frontend/src/App.jsx` và `frontend/src/styles.css`, không dùng dữ liệu mẫu viết cứng (ngày mặc định đọc từ `/api/health`, danh sách sách/thành viên đọc từ `/api/books`, `/api/members`).

## 2. Quy ước đặt tên (Naming Conventions)

- Toàn bộ tệp, lớp, trường, biến, hàm, bảng và cột mới phải đặt bằng **tiếng Anh có nghĩa**:
  - Java classes / enums / records: `PascalCase` (VD: `RenewalLog`, `MemberReportItem`, `ReportController`).
  - Java methods / variables / JSON fields: `camelCase` (VD: `extraDays`, `lateFine`, `damageFee`, `pointsChange`, `returnedCount`).
  - Database tables / columns: `snake_case` (VD: bảng `renewal_logs`, cột `loan_id`, `old_due_date`, `new_due_date`, `extra_days`, `created_at`).
  - Constants: `UPPER_SNAKE_CASE` (VD: `HOLD_DAYS`, `MAX_RENEWAL_COUNT`, `MEMBER_RENEWAL_DAY_QUOTA`, `MINOR_DAMAGE_FEE_PERCENT`).

## 3. Quy ước dữ liệu & Hệ thống (Domain & Data Rules)

- **Ngày hệ thống (`TODAY`)**:
  - Luôn lấy qua `loanService.getToday()` (đọc từ `booknest.today` ← `BOOKNEST_TODAY` trong `.env`).
  - **Cấm** dùng `LocalDate.now()` cho bất kỳ phép tính nghiệp vụ nào.
  - **Cấm** sửa giá trị `BOOKNEST_TODAY=2026-12-22` trong `.env` và **cấm** viết cứng ID, ngày, giá sách, mức phạt hoặc điểm thưởng của `init.sql` trong mã nguồn.
- **Kiểu số học**:
  - Tiền là số nguyên VND (`int`), tính toán trung gian bằng `long` trước khi áp trần giá sách để tránh tràn số.
  - Điểm thưởng là số nguyên không âm (`>= 0`).
- **Định dạng lỗi thống nhất**:
  - Mọi lỗi trả về JSON dạng `{ "error": "<thông báo rõ ràng>" }`:
    - `400 Bad Request`: Dữ liệu đầu vào thiếu, sai kiểu, sai định dạng ngày, ngoài biên hợp lệ.
    - `404 Not Found`: Không tìm thấy phiếu mượn, sách hoặc thành viên.
    - `409 Conflict`: Vi phạm trạng thái phiếu hoặc quy tắc nghiệp vụ (hết hạn giữ, quá hạn > 5 ngày, quá 2 lần gia hạn, vượt hạn mức 10 ngày, vượt 3 phiếu đang giữ).
- **Cơ sở dữ liệu**:
  - **Không sửa** `booknest-library/database/init.sql` để đảm bảo tương thích hoàn toàn khi chạy với `init.sql` gốc hoặc bộ dữ liệu chấm khác.
  - Bảng lịch sử gia hạn (`renewal_logs`) được khai báo bằng JPA `@Entity` để Hibernate (`spring.jpa.hibernate.ddl-auto=update`) tự động khởi tạo khi Backend chạy.

## 4. Phạm vi thay đổi & An toàn Git (Scope & Git Hygiene)

- **Không sửa** `sample-agent.diff` và `booknest-library/database/init.sql`.
- **Không commit** các tệp bí mật hoặc tệp sinh tự động: `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`.
- Commit đầu tiên là mã nguồn `starter-kit` nguyên bản; mỗi nhóm chức năng hoặc mốc hoàn thiện tạo một commit riêng, rõ ràng theo tiến độ.
- Trước khi hoàn tất mỗi bước:
  - Backend: `.\gradlew.bat test` vượt qua không lỗi.
  - Frontend: `npm run build` vượt qua không lỗi, không có lỗi đỏ trên Browser Console.
  - Kho mã: `git status` sạch và `git diff --stat` chỉ nằm trong phạm vi yêu cầu.
