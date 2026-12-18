# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 04
- **Họ và tên:** ĐINH TRỌNG AN
- **Lớp:** CNTT1
- **Link repository GitHub:** (Điền link repo GitHub của bạn)
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** OpenJDK 17.0.20.1 LTS, Node.js v22.18.0 (npm 10.9.3)

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp trả sách bị hỏng nhẹ (mục 4.3):

```text
- Quy ước dự án (cụ thể, kiểm chứng được): docs/project-rules.md
- Đặc tả nghiệp vụ, trường hợp biên, phạm vi không làm: docs/specification.md
- Kế hoạch triển khai theo từng bước có cách kiểm: docs/implementation-plan.md
- Quyết định quy tắc trả sách bị hỏng nhẹ (MINOR_DAMAGE - mục 4.3):
  Tệp docs/specification.md, mục "4.2. Quy tắc tự quyết cho sách hỏng nhẹ (MINOR_DAMAGE)"
  (gồm đầy đủ: câu hỏi, quyết định thu phí 20% giá sách vào damage_fee, không cộng vào tổng phạt báo cáo,
  không cộng điểm đúng hạn và trừ thêm 5 điểm có sàn 0 điểm, lý do và ca kiểm cụ thể trên phiếu #11).
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Tìm sách, lọc theo thành viên, nhận sách)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: tìm `harry`, tìm có khoảng trắng ở đầu, lọc thành viên kết hợp trạng thái, `memberId` sai, nhận sách chưa tới ngày, nhận sách hết hạn giữ, phiếu không tồn tại).

```shell
(Chờ cấu hình mật khẩu MySQL trong booknest-library/.env để chạy thật và ghi kết quả)
```

```text
(Chờ kết quả chạy thật)
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Ghi các ca: gia hạn phiếu chưa quá hạn, phiếu quá hạn 1–3 ngày, quá hạn 4–5 ngày, quá hạn trên 5 ngày, vượt hạn mức 10 ngày của thành viên, gia hạn lần 3, `extraDays` sai, xem lịch sử.

```shell
(Chờ cấu hình mật khẩu MySQL trong booknest-library/.env để chạy thật và ghi kết quả)
```

```text
(Chờ kết quả chạy thật)
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả sách và báo cáo)

Ghi các ca: trả đúng hạn (cộng điểm), trả trễ 1–3 ngày, trả trễ từ 4 ngày, phạt chạm trần giá sách, điểm về 0, `condition` sai, trả phiếu chưa nhận sách, trả sách hỏng nhẹ (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
(Chờ cấu hình mật khẩu MySQL trong booknest-library/.env để chạy thật và ghi kết quả)
```

```text
(Chờ kết quả chạy thật)
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `LoanService.renewLoan` (`sample-agent.diff`, dòng 282–292): sau `Loan loan = findLoan(loanId);` **thiếu hoàn toàn bước kiểm tra trạng thái** `loan.getStatus() != LoanStatus.BORROWED`. | Phiếu ở trạng thái `RESERVED`, `RETURNED` hoặc `CANCELLED` vẫn gia hạn được thay vì bị chặn `409 Conflict`. Ví dụ trên `init.sql`: gọi `POST /api/loans/1/renew` với `{"extraDays":3}` cho phiếu `#1` (`RESERVED`, `dueDate = 2027-01-05`) hoặc phiếu `#12` (`CANCELLED`, `dueDate = 2026-12-29`) đều trả `200 OK`, tăng sai `dueDate` (`2027-01-08` / `2027-01-01`), tăng `renewalCount`/`renewedDays` và ghi bản ghi sai vào `renewal_logs`. | Ngay sau `Loan loan = findLoan(loanId);`, thêm kiểm tra: `if (loan.getStatus() != LoanStatus.BORROWED) { throw new ApiException(HttpStatus.CONFLICT, "Only BORROWED loans can be renewed"); }`. |
| 2 | `LoanService.renewLoan` (`sample-agent.diff`, dòng 299): `if (usedDays + extraDays >= MEMBER_RENEWAL_DAY_QUOTA)` (dùng toán tử `>=` thay vì `>`). | Chặn nhầm khi tổng số ngày gia hạn của các phiếu `BORROWED` đạt **đúng 10 ngày** (quy tắc mục 4.2 là tổng không vượt quá 10 ngày, tức `<= 10` vẫn được phép). Ví dụ trên `init.sql`: thành viên `#3` (*Pham Bao Ngoc*) có phiếu `BORROWED` `#9` với `renewed_days = 7` (phiếu `#17` là `RETURNED` nên không tính). Khi gọi `POST /api/loans/10/renew` với `{"extraDays":3}`, tổng là `7 + 3 = 10` (phải thành công), nhưng `10 >= 10` là `true` nên bị trả sai `409 Conflict`. | Sửa dòng 299 thành `if (usedDays + extraDays > MEMBER_RENEWAL_DAY_QUOTA)` để cho phép tổng đạt tối đa đúng 10 ngày và chỉ trả `409` khi tổng từ 11 ngày trở lên. |
| 3 | `LoanService.renewLoan` (`sample-agent.diff`, dòng 306 và dòng 314): sau khi cập nhật `loan.setDueDate(newDueDate);` (dòng 306), dòng 314 lại ghi `log.setOldDueDate(loan.getDueDate());` thay vì dùng biến `oldDueDate` đã lưu ở dòng 288. | Mọi bản ghi lịch sử trong bảng `renewal_logs` và trường `history` trả về đều ghi sai `oldDueDate` thành `newDueDate`, làm mất hạn trả cũ. Ví dụ trên `init.sql`: gọi `POST /api/loans/5/renew` với `{"extraDays":3}` (phiếu `#5` có hạn cũ `2026-12-24`, hạn mới `2026-12-27`), hệ thống lưu sai `old_due_date = 2026-12-27` và `new_due_date = 2026-12-27` thay vì `2026-12-24` → `2026-12-27`. | Sửa dòng 314 thành `log.setOldDueDate(oldDueDate);` để lưu đúng hạn trả trước khi gia hạn. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
=== git log --oneline ===
b1cdac6 (HEAD -> main) test: add unit and MockMvc tests for 4.1-4.3 business rules
c24db93 feat(4.3): add book return, points, minor damage rule, and member report
d6879e7 feat(4.2): add loan renewal with late fine and MySQL history
24a198f feat(4.1): fix keyword search, add member filter and loan pickup
cff2ac4 docs: add project rules, specification, and implementation plan
e6acd3d chore: initial unmodified starter-kit

=== git diff --stat e6acd3d HEAD ===
 .../com/booknest/controller/LoanController.java    |  57 ++-
 .../com/booknest/controller/ReportController.java  |  25 ++
 .../java/com/booknest/dto/MemberReportItem.java    |  28 ++
 .../booknest/exception/GlobalExceptionHandler.java |   7 +
 .../main/java/com/booknest/model/RenewalLog.java   |  51 +++
 .../com/booknest/repository/LoanRepository.java    |   6 +
 .../booknest/repository/RenewalLogRepository.java  |   9 +
 .../java/com/booknest/service/LoanService.java     | 235 +++++++++++-
 .../booknest/controller/LoanControllerWebTest.java |  84 +++++
 .../java/com/booknest/service/LoanServiceTest.java | 420 +++++++++++++++++++++
 booknest-library/frontend/src/App.jsx              | 371 +++++++++++++++++-
 booknest-library/frontend/src/api/loansApi.js      |  42 ++-
 booknest-library/frontend/src/styles.css           |  55 +++
 docs/implementation-plan.md                        |  80 ++++
 docs/project-rules.md                              |  54 +++
 docs/specification.md                              | 254 +++++++++++++
 16 files changed, 1757 insertions(+), 21 deletions(-)

=== git status ===
On branch main
Changes not staged for commit:
  (use "git add <file>..." to update what will be committed)
  (use "git restore <file>..." to discard changes in working directory)
	modified:   submission.md

no changes added to commit (use "git add" and/or "git commit -a")
(Sau khi commit submission.md này, working tree sạch hoàn toàn: nothing to commit, working tree clean.)

=== npm run build (trong booknest-library/frontend/) ===
> booknest-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DRbqlqAk.css    1.69 kB │ gzip:  0.69 kB
dist/assets/index-BleiKUnR.js   153.87 kB │ gzip: 49.31 kB
✓ built in 569ms
```

**Nhận xét phạm vi sửa:** Không có tệp nào bị sửa ngoài phạm vi yêu cầu. Toàn bộ thay đổi chỉ tập trung trong tài liệu chuẩn bị (`docs/`), mã nguồn & kiểm thử Backend (`booknest-library/backend/src/`), giao diện React (`booknest-library/frontend/src/`) và phiếu nộp bài (`submission.md`); các tệp cấm sửa/cấm commit như `sample-agent.diff`, `booknest-library/database/init.sql`, `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/` đều được giữ nguyên và không đưa vào Git.
