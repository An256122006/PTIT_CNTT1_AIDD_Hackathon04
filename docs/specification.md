# Đặc tả nghiệp vụ & API – BookNest Library (Đề 04)

## 1. Quy ước nền dùng chung

- **Ngày hiện tại hệ thống**: `TODAY` đọc từ `BOOKNEST_TODAY` trong `.env` (mặc định `2026-12-22`), truy xuất qua `LoanService.getToday()`.
- **Hạn trả gốc**: `dueDate = borrowDate + 14 ngày`.
- **Trạng thái phiếu (`LoanStatus`)**:
  - `RESERVED`: đã đặt giữ, chưa lấy sách.
  - `BORROWED`: đang mượn.
  - `RETURNED`: đã trả.
  - `CANCELLED`: đã huỷ.
  - Phiếu đang giữ gồm `RESERVED` và `BORROWED` (tối đa 3 phiếu/thành viên).
- **Số ngày trễ (`lateDays`)**:
  - `lateDays = max(0, TODAY - dueDate)` (tính theo ngày dương lịch `ChronoUnit.DAYS.between(dueDate, today)`).
  - Trả đúng ngày `dueDate` hoặc trước hạn thì `lateDays = 0`.
- **Công thức phạt trễ (`calculateLateFine`)** (dùng chung cho mục 4.2 và 4.3):
  - `lateDays <= 0`: `0`.
  - Ngày trễ thứ 1, 2, 3: mỗi ngày `1 × book.dailyFine`.
  - Từ ngày trễ thứ 4 trở đi: mỗi ngày `2 × book.dailyFine`.
  - **Trần phạt mỗi lần tính**: `min(phạt tính được, book.price)`.
  - Phép tính thực hiện bằng `long` trước khi ép về `int` để tránh tràn số.
- **Định dạng lỗi**: `{ "error": "..." }` với mã HTTP `400`, `404`, `409`.

---

## 2. Chức năng 4.1 – Tìm sách, lọc theo thành viên và nhận sách

### 2.1. Danh sách phiếu mượn (`GET /api/loans`)

- **Query parameters** (tất cả tuỳ chọn, kết hợp đồng thời bằng phép AND):
  - `status`: một trong `RESERVED`, `BORROWED`, `RETURNED`, `CANCELLED`. Rỗng thì bỏ qua; giá trị khác → `400`.
  - `keyword`: tìm kiếm chuỗi con trong `book.title`, **không phân biệt chữ hoa/thường** (`Locale.ROOT`) và **loại bỏ khoảng trắng hai đầu** (`trim()`). Chuỗi chỉ gồm khoảng trắng sau khi `trim()` thành rỗng thì coi như không lọc theo từ khoá.
  - `memberId`: lọc theo mã thành viên.
    - Bỏ trống hoặc `""` → không lọc.
    - Không phải số nguyên dương (VD: `0`, `-1`, `1.5`, `abc`, `" 1 "`, `"   "`, số tràn `Long`) → `400`.
    - Là số nguyên dương hợp lệ nhưng không tồn tại trong bảng `members` → `404`.
- **Kết quả (`200 OK`)**: `{ "loans": [...] }` sắp xếp tăng dần theo `id`.

### 2.2. Nhận sách (`POST /api/loans/{id}/pickup`)

- **Quy tắc**:
  - `{id}` không phải số nguyên hợp lệ → `400`.
  - Phiếu `{id}` không tồn tại → `404`.
  - Chỉ nhận được phiếu có trạng thái `RESERVED`; các trạng thái `BORROWED`, `RETURNED`, `CANCELLED` → `409`.
  - Cửa sổ giữ sách 3 ngày: chỉ hợp lệ khi `borrowDate <= TODAY <= borrowDate + 2 ngày`. Nếu `TODAY < borrowDate` (chưa tới ngày hẹn lấy) hoặc `TODAY > borrowDate + 2 ngày` (hết hạn giữ sách) → `409`.
  - Khi thành công: đổi `status` thành `BORROWED`; giữ nguyên `borrowDate` và `dueDate`.
- **Kết quả (`200 OK`)**: `{ "loan": { ... } }`.

### 2.3. Giao diện mục 4.1

- Thêm ô `<select>` chọn thành viên trong thanh bộ lọc, kết hợp mượt với ô chọn trạng thái và ô tìm tên sách.
- Thêm nút **Nhận sách** cho các phiếu `RESERVED`; hiển thị thông báo thành công hoặc lỗi trả về từ API.

---

## 3. Chức năng 4.2 – Gia hạn phiếu mượn có phạt trễ và lưu lịch sử

### 3.1. Bảng MySQL lưu lịch sử gia hạn (`renewal_logs`)

Tự động tạo qua JPA `@Entity` (`RenewalLog`) với `spring.jpa.hibernate.ddl-auto=update`:

| Cột | Kiểu MySQL | Ràng buộc | Mô tả |
|---|---|---|---|
| `id` | `BIGINT` | PK, `AUTO_INCREMENT` | Mã bản ghi lịch sử |
| `loan_id` | `BIGINT` | `NOT NULL` | Mã phiếu mượn (`loans.id`) |
| `old_due_date` | `DATE` | `NOT NULL` | Hạn trả trước khi gia hạn |
| `new_due_date` | `DATE` | `NOT NULL` | Hạn trả mới sau khi gia hạn |
| `extra_days` | `INT` | `NOT NULL` | Số ngày gia hạn thêm (1–7) |
| `fine` | `INT` | `NOT NULL` | Tiền phạt trễ nộp ở lần gia hạn này |
| `created_at` | `DATE` | `NOT NULL` | Ngày thực hiện gia hạn (`TODAY`) |

### 3.2. API Gia hạn (`POST /api/loans/{id}/renew`)

- **Body JSON**: `{ "extraDays": 3 }`.
- **Kiểm tra đầu vào và quy tắc (theo thứ tự)**:
  1. `body` phải là JSON object có trường `extraDays` là **số nguyên JSON thực sự** (`isIntegralNumber() && canConvertToInt()`) nằm trong `[1, 7]`. Thiếu body, thiếu `extraDays`, `null`, số thập phân (`2.5`, `3.0`), chuỗi (`"3"`, `"abc"`), boolean, `< 1`, `> 7` → `400`.
  2. Phiếu `{id}` không tồn tại → `404`.
  3. Trạng thái phiếu phải là `BORROWED`; `RESERVED`, `RETURNED`, `CANCELLED` → `409`.
  4. Tính `overdueDays = max(0, TODAY - oldDueDate)`. Nếu `overdueDays > 5` (từ 6 ngày trở lên) → `409`. (Quá hạn 1 đến 5 ngày vẫn được gia hạn.)
  5. Số lần gia hạn: nếu `loan.renewalCount >= 2` → `409`. (Lần 1 và lần 2 được phép.)
  6. Hạn mức thành viên: tính `usedDays` = tổng `renewedDays` của mọi phiếu có trạng thái `BORROWED` thuộc thành viên đó (không tính `RETURNED`, `CANCELLED`, `RESERVED`). Nếu `usedDays + extraDays > 10` → `409`. (Đúng bằng `10` vẫn được phép.)
- **Tính toán & cập nhật (`@Transactional`)**:
  - `fine = overdueDays > 0 ? calculateLateFine(book.dailyFine, book.price, overdueDays) : 0`.
  - `newDueDate = overdueDays > 0 ? TODAY.plusDays(extraDays) : oldDueDate.plusDays(extraDays)`.
  - Cập nhật trên `loan`:
    - `dueDate = newDueDate`
    - `renewalCount = renewalCount + 1`
    - `renewedDays = renewedDays + extraDays`
    - `renewalFine = renewalFine + fine`
  - Chèn bản ghi `RenewalLog` với `oldDueDate` là hạn trả **trước khi cập nhật**, `newDueDate`, `extraDays`, `fine`, `createdAt = TODAY`.
- **Kết quả (`200 OK`)**:
  ```json
  {
    "loan": { "...": "..." },
    "fine": 15000,
    "history": [
      {
        "id": 1,
        "loanId": 6,
        "oldDueDate": "2026-12-19",
        "newDueDate": "2026-12-29",
        "extraDays": 7,
        "fine": 15000,
        "createdAt": "2026-12-22"
      }
    ]
  }
  ```

### 3.3. API Xem chi tiết & lịch sử gia hạn

- `GET /api/loans/{id}` → `200 OK`: `{ "loan": { ... }, "history": [ ... ] }` (phiếu không tồn tại → `404`).
- `GET /api/loans/{id}/renewals` → `200 OK`: `{ "history": [ ... ] }` (phiếu không tồn tại → `404`).
- Danh sách `history` sắp xếp tăng dần theo `id`.

### 3.4. Giao diện mục 4.2

- Nút **Gia hạn** trên phiếu `BORROWED`, cho nhập số ngày gia hạn (1–7) và gửi yêu cầu gia hạn.
- Nút **Lịch sử** trên từng phiếu để mở bảng lịch sử gia hạn lấy từ MySQL (giữ nguyên dữ liệu sau khi tải lại trang).

---

## 4. Chức năng 4.3 – Trả sách, điểm thưởng, quy tắc tự quyết `MINOR_DAMAGE` và báo cáo

### 4.1. API Trả sách (`POST /api/loans/{id}/return`)

- **Body JSON** (tuỳ chọn): `{ "condition": "GOOD" }` hoặc `{ "condition": "MINOR_DAMAGE" }`.
  - Nếu bỏ trống body, không gửi trường `condition`, hoặc `condition` là `null` → mặc định `"GOOD"`.
  - Nếu `condition` không phải chuỗi hoặc khác `"GOOD"` và `"MINOR_DAMAGE"` (VD: `""`, `"LOST"`, `"good"`, `123`) → `400`.
- **Kiểm tra phiếu**:
  - Phiếu không tồn tại → `404`.
  - Chỉ trả được phiếu `BORROWED`; `RESERVED`, `RETURNED`, `CANCELLED` → `409`.
- **Phạt trễ (`lateFine`)**:
  - `lateDays = max(0, TODAY - dueDate)`.
  - `lateFine = calculateLateFine(book.dailyFine, book.price, lateDays)` (trần bằng `book.price`).
- **Điểm thưởng khi `condition == "GOOD"`**:
  - `lateDays == 0` (đúng hạn hoặc trước hạn): `+10` điểm.
  - `1 <= lateDays <= 3`: `0` điểm.
  - `lateDays >= 4`: `-10` điểm, điểm mới của thành viên không xuống dưới `0`:
    - `newPoints = max(0, currentPoints + rawDelta)`
    - `pointsChange = newPoints - currentPoints`
- **Cập nhật (`@Transactional`)**:
  - Lưu `lateFine`, `damageFee`, `pointsChange`, `returnCondition = condition`, `status = RETURNED`, `returnedDate = TODAY`.
  - Cập nhật `member.points = newPoints`.
- **Kết quả (`200 OK`)**: `{ "loan": { ... } }` (chứa đầy đủ `status`, `lateFine`, `damageFee`, `pointsChange`, `returnCondition`, `returnedDate`, và thông tin `member` đã cập nhật `points`).
- Sau khi `RETURNED`, mọi yêu cầu nhận sách (`pickup`), gia hạn (`renew`) hoặc trả lại (`return`) trên phiếu đó đều trả về `409`.

### 4.2. Quy tắc tự quyết cho sách hỏng nhẹ (`MINOR_DAMAGE`)

- **Câu hỏi nghiệp vụ cần quyết định**:
  Khi thành viên trả sách ở tình trạng hỏng nhẹ (`condition = "MINOR_DAMAGE"`), hệ thống có thu phí sách hỏng (`damageFee`) hay không, thu theo mức nào, và tình trạng hỏng nhẹ ảnh hưởng ra sao đến điểm thưởng của thành viên (ở các mốc không trễ, trễ 1–3 ngày, trễ từ 4 ngày)?
- **Quyết định áp dụng**:
  1. **Phí sách hỏng (`damageFee`)**: Có thu phí, bằng **20% giá sách** (`(int) ((long) book.price * 20 / 100)` VND, làm tròn xuống số nguyên VND), lưu vào cột `loans.damage_fee`. Phí sách hỏng độc lập với `lateFine` và **không** được cộng vào tổng phạt của báo cáo theo thành viên (tuân thủ yêu cầu mục 4.3).
  2. **Phạt trễ (`lateFine`)**: Vẫn áp dụng nguyên vẹn theo công thức phạt trễ ở mục 1.
  3. **Điểm thưởng (`pointsChange`)**:
     - Không được cộng `+10` điểm ngay cả khi trả đúng hạn/trước hạn.
     - Trừ thêm **5 điểm** do làm hỏng sách, cộng dồn với mức phạt điểm do trễ hạn (nếu có):
       - Không trễ (`lateDays == 0`) hoặc trễ 1–3 ngày (`1 <= lateDays <= 3`): `rawDelta = -5`.
       - Trễ từ 4 ngày (`lateDays >= 4`): `rawDelta = -15` (`-10` do trễ từ 4 ngày + `-5` do hỏng nhẹ).
     - Điểm thành viên vẫn giữ nguyên quy tắc sàn không âm: `newPoints = max(0, currentPoints + rawDelta)`, `pointsChange = newPoints - currentPoints`.
- **Lý do**:
  - Mức 20% giá sách tương xứng với chi phí phục chế/bọc lại sách hỏng nhẹ (nhẹ hơn nhiều so với bồi thường mất/hỏng hoàn toàn 100% giá sách) và tự động tỉ lệ theo giá từng đầu sách trên bất kỳ bộ dữ liệu nào mà không viết cứng số tiền.
  - Việc không thưởng điểm đúng hạn và trừ 5 điểm tạo động lực giữ gìn tài sản thư viện, đồng thời đảm bảo tính nhất quán với quy tắc điểm thưởng không âm.
- **Ca kiểm minh hoạ (trên dữ liệu `init.sql`, `TODAY = 2026-12-22`)**:
  - **Đầu vào**: `POST /api/loans/11/return` với body `{"condition":"MINOR_DAMAGE"}`.
    - Phiếu `#11`: sách `#4` (*Sapiens*, `price = 240000`, `dailyFine = 8000`), thành viên `#5` (*Vo Thanh Tam*, `points = 8`), `dueDate = 2026-12-28` (`lateDays = 0`), `status = BORROWED`.
  - **Kết quả kỳ vọng (`200 OK`)**:
    - `status = "RETURNED"`, `returnCondition = "MINOR_DAMAGE"`, `returnedDate = "2026-12-22"`.
    - `lateFine = 0`.
    - `damageFee = 240000 * 20 / 100 = 48000`.
    - `pointsChange = -5`, điểm mới của thành viên `#5` = `8 - 5 = 3`.
    - Khi gọi báo cáo có chứa ngày `2026-12-22`, tổng phạt của thành viên `#5` chỉ tính `renewalFine + lateFine = 0` (không cộng `damageFee = 48000`).

### 4.3. API Báo cáo theo thành viên (`GET /api/reports/members`)

- **Query parameters**: `from` và `to` dạng `YYYY-MM-DD`.
- **Kiểm tra đầu vào (tất cả vi phạm → `400`)**:
  - Thiếu `from` hoặc thiếu `to` (null hoặc rỗng).
  - Sai định dạng `YYYY-MM-DD` (VD: `2026/12/01`, `2026-1-1`, `abc`).
  - Ngày không có thật trên lịch (VD: `2026-02-30`, `2026-04-31`, `2026-13-01`).
  - `from > to`.
- **Quy tắc tổng hợp**:
  - Chỉ lấy các phiếu có `status == RETURNED` và `returnedDate != null` thoả mãn `from <= returnedDate <= to` (tính cả 2 mốc `from` và `to`).
  - Gom theo từng thành viên; chỉ xuất hiện thành viên có ít nhất 1 phiếu trả trong khoảng.
  - Với mỗi thành viên:
    - `memberId`: mã thành viên.
    - `memberName`: tên đầy đủ thành viên.
    - `returnedCount`: số phiếu đã trả trong khoảng.
    - `lateCount`: số phiếu trả trễ trong các phiếu đó (`returnedDate > dueDate`; trả đúng ngày `dueDate` không tính trễ).
    - `totalFine`: tổng `renewalFine + lateFine` của các phiếu đó (**không cộng `damageFee`**).
  - Sắp xếp tăng dần theo `memberId`. Không xếp hạng.
- **Kết quả (`200 OK`)**:
  ```json
  {
    "from": "2026-12-01",
    "to": "2026-12-21",
    "members": [
      {
        "memberId": 1,
        "memberName": "Nguyen Thu Trang",
        "returnedCount": 1,
        "lateCount": 0,
        "totalFine": 0
      }
    ]
  }
  ```

---

## 5. Danh sách trường hợp biên (Edge Cases)

| Nhóm | Trường hợp biên | Hành vi chuẩn |
|---|---|---|
| 4.1 Tìm kiếm | `keyword="harry"`, `keyword="  Clean Code  "` | Tìm khớp không phân biệt hoa/thường sau khi `trim()` |
| 4.1 Tìm kiếm | `keyword="   "` (chỉ khoảng trắng) | Coi như không lọc theo từ khoá, trả về toàn bộ danh sách phù hợp bộ lọc khác |
| 4.1 Lọc TV | `memberId=0`, `-1`, `1.5`, `abc`, `" 1 "` | `400 Bad Request` |
| 4.1 Lọc TV | `memberId=999` (không tồn tại) | `404 Not Found` |
| 4.1 Lọc kết hợp | `status=BORROWED&memberId=3&keyword=harry` | Áp dụng đồng thời cả 3 điều kiện lọc |
| 4.1 Nhận sách | `TODAY == borrowDate` (ngày đầu) & `TODAY == borrowDate + 2` (ngày thứ 3) | `200 OK`, chuyển sang `BORROWED`, giữ nguyên `borrowDate`, `dueDate` |
| 4.1 Nhận sách | `TODAY == borrowDate - 1` (chưa tới ngày) hoặc `TODAY == borrowDate + 3` (hết hạn giữ) | `409 Conflict` |
| 4.1 Nhận sách | Trạng thái `BORROWED` / `RETURNED` / `CANCELLED` | `409 Conflict` |
| 4.2 Gia hạn | `extraDays` thiếu, `null`, `0`, `8`, `-1`, `2.5`, `"3"`, `"abc"` | `400 Bad Request` |
| 4.2 Gia hạn | Gia hạn phiếu `RESERVED` / `RETURNED` / `CANCELLED` | `409 Conflict` |
| 4.2 Gia hạn | Quá hạn đúng `0` ngày (đến hạn hôm nay) | Phạt `0`, `newDueDate = oldDueDate + extraDays` |
| 4.2 Gia hạn | Quá hạn `1–3` ngày | Phạt `overdueDays × dailyFine`, `newDueDate = TODAY + extraDays` |
| 4.2 Gia hạn | Quá hạn `4–5` ngày | Phạt `3 × dailyFine + (overdueDays - 3) × 2 × dailyFine` (trần `price`), `newDueDate = TODAY + extraDays` |
| 4.2 Gia hạn | Quá hạn `6` ngày trở lên | `409 Conflict` |
| 4.2 Gia hạn | Gia hạn lần 2 (`renewalCount == 1`) vs lần 3 (`renewalCount == 2`) | Lần 2 → `200 OK`; lần 3 → `409 Conflict` |
| 4.2 Gia hạn | Tổng ngày gia hạn `BORROWED` của thành viên đúng `10` ngày vs `11` ngày | Tổng `== 10` → `200 OK`; tổng `> 10` → `409 Conflict`; phiếu `RETURNED`/`CANCELLED` không tính vào tổng |
| 4.2 Lịch sử | `old_due_date` trong `renewal_logs` | Phải ghi hạn trả **trước khi cập nhật**, không ghi nhầm hạn trả mới |
| 4.3 Trả sách | `condition` bỏ trống / `{}` / `{"condition": null}` | Mặc định `"GOOD"` |
| 4.3 Trả sách | `condition = "LOST"` / `""` / `"good"` / `123` | `400 Bad Request` |
| 4.3 Trả sách | Trả đúng ngày `dueDate` (`lateDays == 0`, `GOOD`) | `lateFine = 0`, `pointsChange = +10` |
| 4.3 Trả sách | Trễ `1–3` ngày (`GOOD`) | Có `lateFine`, `pointsChange = 0` |
| 4.3 Trả sách | Trễ `>= 4` ngày (`GOOD`), điểm hiện tại `< 10` (VD: `8` điểm) | `newPoints = 0`, `pointsChange = -8` (không âm) |
| 4.3 Trả sách | Phạt tính ra vượt `book.price` (VD: trễ 22 ngày) | `lateFine = book.price` |
| 4.3 Trả sách | Trả sách `MINOR_DAMAGE` (đúng hạn, trễ 1–3 ngày, trễ >= 4 ngày) | `damageFee = 20% price`, điểm `-5` (trễ 0–3 ngày) hoặc `-15` (trễ >= 4 ngày), sàn 0 điểm |
| 4.3 Sau trả | Gọi `renew`, `pickup`, hoặc `return` trên phiếu `RETURNED` | `409 Conflict` |
| 4.3 Báo cáo | `from == to` | Hợp lệ, lọc phiếu trả đúng ngày đó |
| 4.3 Báo cáo | Thiếu `from`/`to`, ngày không có thật (`2026-02-30`), `from > to` | `400 Bad Request` |
| 4.3 Báo cáo | Phiếu `RETURNED` có `damageFee > 0` | `totalFine` chỉ cộng `renewalFine + lateFine`, **không** cộng `damageFee` |
| 4.3 Báo cáo | Thành viên không có phiếu trả trong khoảng | Không xuất hiện trong danh sách `members` |

---

## 6. Phạm vi không làm (Out of Scope)

- Không quản lý số lượng bản sao sách tồn kho (mỗi đầu sách coi như có nhiều bản).
- Không xây dựng đăng nhập, phân quyền, xác thực người dùng (ứng dụng nội bộ cho thủ thư).
- Không thêm CRUD sách, CRUD thành viên hay chức năng huỷ phiếu (`CANCELLED`).
- Không xếp hạng thành viên hoặc thêm bộ lọc/sắp xếp ngoài yêu cầu ở báo cáo theo thành viên.
- Không sửa `booknest-library/database/init.sql`, `sample-agent.diff`, hay giá trị `BOOKNEST_TODAY` trong `.env`.
- Không đổi các endpoint và hợp đồng phản hồi có sẵn (`GET /api/health`, `GET /api/books`, `GET /api/members`, `POST /api/loans`).
