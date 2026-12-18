# PHIẾU NỘP BÀI – HACKATHON 04

- **Mã đề:** 04
- **Họ và tên:** ĐINH TRỌNG AN
- **Lớp:** CNTT1
- **Link repository GitHub:** https://github.com/An256122006/PTIT_CNTT1_AIDD_Hackathon04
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

Chạy thật trên MySQL đã nạp `database/init.sql` gốc, Backend `.\gradlew.bat bootRun` (`TODAY = 2026-12-22`).

```shell
# Kiểm tra hệ thống và giới hạn 3 phiếu có sẵn
curl.exe -s -w "\nHTTP %{http_code}\n" http://localhost:8080/api/health
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans -H "Content-Type: application/json" -d "{\"memberId\":1,\"bookId\":2,\"borrowDate\":\"2026-12-23\"}"

# Tìm kiếm (không phân biệt hoa/thường, trim khoảng trắng, chuỗi trắng)
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/loans?keyword=harry"
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/loans?keyword=%20Clean%20Code%20"
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/loans?keyword=%20%20%20"

# Lọc thành viên kết hợp trạng thái & từ khoá, và các ca lỗi memberId
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/loans?status=BORROWED&memberId=3"
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/loans?status=BORROWED&memberId=3&keyword=harry"
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/loans?memberId=0"
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/loans?memberId=abc"
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/loans?memberId=999"

# Nhận sách (ca thành công ngày đầu/ngày cuối giữ sách và các ca lỗi)
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/1/pickup
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/4/pickup
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/2/pickup
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/3/pickup
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/5/pickup
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/999/pickup
```

```text
[Health] HTTP 200 -> {"today":"2026-12-22","ok":true}
[Giới hạn 3 phiếu TV #1] HTTP 409 -> {"error":"A member holds at most 3 loans (RESERVED or BORROWED)"}

[keyword=harry] HTTP 200 -> trả về 6 phiếu Harry Potter (#1, #6, #10, #13, #14, #20)
[keyword=" Clean Code "] HTTP 200 -> trả về 3 phiếu Clean Code (#2, #9, #15)
[keyword="   "] HTTP 200 -> coi như không tìm, trả về đủ 20 phiếu (#1..#20)

[status=BORROWED&memberId=3] HTTP 200 -> trả về 2 phiếu (#9, #10) của Pham Bao Ngoc
[status=BORROWED&memberId=3&keyword=harry] HTTP 200 -> trả về 1 phiếu (#10: Harry Potter and the Chamber of Secrets)
[memberId=0] HTTP 400 -> {"error":"memberId must be a positive whole number"}
[memberId=abc] HTTP 400 -> {"error":"memberId must be a positive whole number"}
[memberId=999] HTTP 404 -> {"error":"Member not found"}

[Pickup #1, borrowDate=2026-12-22 == TODAY] HTTP 200 ->
  {"loan":{"id":1,...,"borrowDate":"2026-12-22","dueDate":"2027-01-05","status":"BORROWED",...}}
[Pickup #4, borrowDate=2026-12-20, ngày thứ 3 giữ sách] HTTP 200 ->
  {"loan":{"id":4,...,"borrowDate":"2026-12-20","dueDate":"2027-01-03","status":"BORROWED",...}}
[Pickup #2, borrowDate=2026-12-24 > TODAY (chưa tới ngày)] HTTP 409 ->
  {"error":"Pick-up is only allowed from borrowDate to borrowDate + 2 days"}
[Pickup #3, borrowDate=2026-12-18 (hết hạn giữ 12-20)] HTTP 409 ->
  {"error":"Pick-up is only allowed from borrowDate to borrowDate + 2 days"}
[Pickup #5, đang BORROWED (sai trạng thái)] HTTP 409 ->
  {"error":"Only RESERVED loans can be picked up"}
[Pickup #999 (không tồn tại)] HTTP 404 ->
  {"error":"Loan not found"}

[Giao diện React http://localhost:5173/] Lọc từ khoá "harry", chọn thành viên #1 + trạng thái "Đã đặt",
bấm "Nhận sách" phiếu #1 hiện banner thành công và chuyển sang "Đang mượn" (hạn trả giữ nguyên 2027-01-05).
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Tiếp nối trên cùng phiên Backend chạy `init.sql` gốc, cộng kiểm chứng truy vấn MySQL `renewal_logs` và JUnit cho ca quá hạn 4–5 ngày (do trong 20 phiếu của `init.sql` gốc với `TODAY=2026-12-22` không có phiếu `BORROWED` nào đang quá hạn 4–5 ngày).

```shell
# Gia hạn chưa quá hạn (lần 1, lần 2 -> 200; lần 3 -> 409)
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/5/renew -H "Content-Type: application/json" -d "{\"extraDays\":3}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/5/renew -H "Content-Type: application/json" -d "{\"extraDays\":2}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/5/renew -H "Content-Type: application/json" -d "{\"extraDays\":1}"

# Quá hạn 1-3 ngày (#6 quá hạn 3 ngày, dailyFine 5000) & quá hạn > 5 ngày (#7 quá hạn 7 ngày)
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/6/renew -H "Content-Type: application/json" -d "{\"extraDays\":7}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/7/renew -H "Content-Type: application/json" -d "{\"extraDays\":2}"

# Đã gia hạn 2 lần (#9) & hạn mức 10 ngày của TV #3 (#9 có 7 ngày; #17 RETURNED không tính)
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/9/renew -H "Content-Type: application/json" -d "{\"extraDays\":1}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/10/renew -H "Content-Type: application/json" -d "{\"extraDays\":4}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/10/renew -H "Content-Type: application/json" -d "{\"extraDays\":3}"

# Sai trạng thái (#2 RESERVED, #12 CANCELLED), không tồn tại (#999), extraDays sai
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/2/renew -H "Content-Type: application/json" -d "{\"extraDays\":2}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/12/renew -H "Content-Type: application/json" -d "{\"extraDays\":2}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/999/renew -H "Content-Type: application/json" -d "{\"extraDays\":2}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/11/renew -H "Content-Type: application/json" -d "{\"extraDays\":2.5}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/11/renew -H "Content-Type: application/json" -d "{\"extraDays\":\"3\"}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/11/renew -H "Content-Type: application/json" -d "{\"extraDays\":0}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/11/renew -H "Content-Type: application/json" -d "{\"extraDays\":8}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/11/renew -H "Content-Type: application/json" -d "{}"

# Xem lịch sử qua API và kiểm tra bảng MySQL renewal_logs
curl.exe -s -w "\nHTTP %{http_code}\n" http://localhost:8080/api/loans/5
curl.exe -s -w "\nHTTP %{http_code}\n" http://localhost:8080/api/loans/6
mysql -u root -p -D booknest_db -e "SELECT id, loan_id, old_due_date, new_due_date, extra_days, fine, created_at FROM renewal_logs ORDER BY id;"

# Ca quá hạn 4-5 ngày (chạy kiểm thử JUnit thật)
.\gradlew.bat test --no-daemon
```

```text
[Renew #5 lần 1 (+3 ngày, chưa quá hạn)] HTTP 200 ->
  fine=0, dueDate="2026-12-27", renewalCount=1, renewedDays=3,
  history=[{"id":1,"loanId":5,"oldDueDate":"2026-12-24","newDueDate":"2026-12-27","extraDays":3,"fine":0,"createdAt":"2026-12-22"}]
[Renew #5 lần 2 (+2 ngày)] HTTP 200 ->
  fine=0, dueDate="2026-12-29", renewalCount=2, renewedDays=5, history có 2 bản ghi (12-24->12-27, 12-27->12-29)
[Renew #5 lần 3 (+1 ngày)] HTTP 409 -> {"error":"Maximum renewal limit (2) reached"}

[Renew #6 quá hạn 3 ngày (+7 ngày, dailyFine 5000)] HTTP 200 ->
  fine=15000, dueDate="2026-12-29" (TODAY + 7), renewalCount=1, renewedDays=7, renewalFine=15000,
  history=[{"id":3,"loanId":6,"oldDueDate":"2026-12-19","newDueDate":"2026-12-29","extraDays":7,"fine":15000,"createdAt":"2026-12-22"}]
[Renew #7 quá hạn 7 ngày (> 5 ngày)] HTTP 409 ->
  {"error":"Loan is more than 5 days overdue; return the book instead"}

[Renew #9 (đã gia hạn 2 lần)] HTTP 409 -> {"error":"Maximum renewal limit (2) reached"}
[Renew #10 (+4 ngày, TV #3: 7 + 4 = 11 > 10)] HTTP 409 ->
  {"error":"Member renewal quota (10 days on BORROWED loans) exceeded"}
[Renew #10 (+3 ngày, TV #3: 7 + 3 = 10 == 10, không tính #17 RETURNED)] HTTP 200 ->
  fine=0, dueDate="2026-12-29", renewalCount=1, renewedDays=3,
  history=[{"id":4,"loanId":10,"oldDueDate":"2026-12-26","newDueDate":"2026-12-29","extraDays":3,"fine":0,"createdAt":"2026-12-22"}]

[Renew #2 RESERVED] HTTP 409 -> {"error":"Only BORROWED loans can be renewed"}
[Renew #12 CANCELLED] HTTP 409 -> {"error":"Only BORROWED loans can be renewed"}
[Renew #999] HTTP 404 -> {"error":"Loan not found"}
[Renew #11 với extraDays = 2.5 / "3" / 0 / 8 / {}] tất cả trả HTTP 400 ->
  {"error":"extraDays must be a whole number from 1 to 7"}

[MySQL SELECT * FROM renewal_logs]
id  loan_id  old_due_date  new_due_date  extra_days  fine   created_at
1   5        2026-12-24    2026-12-27    3           0      2026-12-22
2   5        2026-12-27    2026-12-29    2           0      2026-12-22
3   6        2026-12-19    2026-12-29    7           15000  2026-12-22
4   10       2026-12-26    2026-12-29    3           0      2026-12-22

[Quá hạn 4-5 ngày – JUnit thật LoanServiceTest PASS (12/12) & LoanControllerWebTest PASS (4/4)]
- calculateLateFine(4000, 100000, 4) == 20000; calculateLateFine(4000, 100000, 5) == 28000
- renewLoan quá hạn 5 ngày (dueDate=2026-12-17, TODAY=2026-12-22, dailyFine=5000, extraDays=2):
  fine = 3*5000 + 2*10000 = 35000, newDueDate = 2026-12-24 -> PASS.

[Giao diện React] Gia hạn phiếu #10 thêm 3 ngày -> tải lại trang (F5) -> bấm "Lịch sử" phiếu #10
vẫn hiển thị đủ bản ghi 2026-12-26 -> 2026-12-29 (+3 ngày, 0 VND, 2026-12-22) đọc từ MySQL.
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả sách và báo cáo)

Dừng Backend, nạp lại `database/init.sql` gốc rồi bật lại Backend để kiểm thử sạch toàn bộ ca mục 4.3 (`TODAY = 2026-12-22`).

```shell
# Báo cáo trên dữ liệu init.sql gốc & các ca tham số sai
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-12-01&to=2026-12-21"
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-12-22&to=2026-12-01"
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-02-30&to=2026-12-21"
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-12-01"

# Trả sách: đúng hạn (#5 mặc định GOOD), trễ 3 ngày (#6), trễ 7 ngày sàn 0 điểm (#7),
# trễ 22 ngày chạm trần giá sách (#8), đúng ngày hạn trả (#20), hỏng nhẹ MINOR_DAMAGE (#11)
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/5/return
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/6/return -H "Content-Type: application/json" -d "{\"condition\":\"GOOD\"}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/7/return -H "Content-Type: application/json" -d "{\"condition\":\"GOOD\"}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/8/return -H "Content-Type: application/json" -d "{\"condition\":\"GOOD\"}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/20/return -H "Content-Type: application/json" -d "{}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/11/return -H "Content-Type: application/json" -d "{\"condition\":\"MINOR_DAMAGE\"}"

# Ca lỗi condition, sai trạng thái, không tồn tại, và chặn gia hạn/nhận sách sau RETURNED
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/10/return -H "Content-Type: application/json" -d "{\"condition\":\"BROKEN\"}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/2/return -H "Content-Type: application/json" -d "{}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/999/return -H "Content-Type: application/json" -d "{}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/5/renew -H "Content-Type: application/json" -d "{\"extraDays\":2}"
curl.exe -s -w "\nHTTP %{http_code}\n" -X POST http://localhost:8080/api/loans/5/pickup

# Báo cáo ngày 2026-12-22 kiểm chứng damageFee (48.000) KHÔNG cộng vào totalFine của TV #5
curl.exe -s -w "\nHTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-12-22&to=2026-12-22"
```

```text
[Báo cáo 2026-12-01..2026-12-21] HTTP 200 ->
  {"from":"2026-12-01","to":"2026-12-21","members":[
    {"memberId":1,"memberName":"Nguyen Thu Trang","returnedCount":1,"lateCount":0,"totalFine":0},
    {"memberId":2,"memberName":"Le Minh Khoa","returnedCount":1,"lateCount":1,"totalFine":70000},
    {"memberId":3,"memberName":"Pham Bao Ngoc","returnedCount":1,"lateCount":1,"totalFine":56000},
    {"memberId":4,"memberName":"Tran Duc Huy","returnedCount":1,"lateCount":1,"totalFine":10000}
  ]}
[Báo cáo from > to] HTTP 400 -> {"error":"from must be on or before to"}
[Báo cáo ngày 2026-02-30] HTTP 400 -> {"error":"from is not a valid calendar date"}
[Báo cáo thiếu to] HTTP 400 -> {"error":"to must be a valid YYYY-MM-DD date"}

[Return #5 (trước hạn, mặc định GOOD, TV #1: 40 -> 50 điểm)] HTTP 200 ->
  status="RETURNED", returnCondition="GOOD", returnedDate="2026-12-22", lateFine=0, damageFee=0, pointsChange=10, member.points=50
[Return #6 (trễ 3 ngày, GOOD, TV #2: 15 -> 15 điểm)] HTTP 200 ->
  status="RETURNED", lateFine=15000, pointsChange=0, member.points=15
[Return #7 (trễ 7 ngày, GOOD, TV #5: 8 -> 0 điểm, sàn 0)] HTTP 200 ->
  status="RETURNED", lateFine=33000, pointsChange=-8, member.points=0
[Return #8 (trễ 22 ngày, GOOD, giá 79000 -> chạm trần, TV #4: 25 -> 15 điểm)] HTTP 200 ->
  status="RETURNED", lateFine=79000, pointsChange=-10, member.points=15
[Return #20 (đúng ngày hạn trả 2026-12-22, GOOD, TV #5: 0 -> 10 điểm)] HTTP 200 ->
  status="RETURNED", lateFine=0, pointsChange=10, member.points=10
[Return #11 (hỏng nhẹ MINOR_DAMAGE, Sapiens 240000, TV #5: 10 -> 5 điểm)] HTTP 200 ->
  status="RETURNED", returnCondition="MINOR_DAMAGE", lateFine=0, damageFee=48000, pointsChange=-5, member.points=5

[Return #10 condition="BROKEN"] HTTP 400 -> {"error":"condition must be GOOD or MINOR_DAMAGE"}
[Return #2 RESERVED (chưa nhận sách)] HTTP 409 -> {"error":"Only BORROWED loans can be returned"}
[Return #999] HTTP 404 -> {"error":"Loan not found"}
[Renew #5 sau RETURNED] HTTP 409 -> {"error":"Only BORROWED loans can be renewed"}
[Pickup #5 sau RETURNED] HTTP 409 -> {"error":"Only RESERVED loans can be picked up"}

[Báo cáo 2026-12-22..2026-12-22 (kiểm chứng không cộng damageFee=48000)] HTTP 200 ->
  {"from":"2026-12-22","to":"2026-12-22","members":[
    {"memberId":1,"memberName":"Nguyen Thu Trang","returnedCount":1,"lateCount":0,"totalFine":0},
    {"memberId":2,"memberName":"Le Minh Khoa","returnedCount":1,"lateCount":1,"totalFine":15000},
    {"memberId":4,"memberName":"Tran Duc Huy","returnedCount":1,"lateCount":1,"totalFine":79000},
    {"memberId":5,"memberName":"Vo Thanh Tam","returnedCount":3,"lateCount":1,"totalFine":33000}
  ]}

[Giao diện React & Browser Console] Trả sách phiếu #1 trên UI cập nhật trạng thái "Đã trả" + điểm TV #1,
xem bảng báo cáo 2026-12-01..2026-12-21 hiện đúng 4 thành viên (TV #3: 1 phiếu trả, 1 phiếu trễ, 56.000 VND);
tải lại trang (F5) dữ liệu giữ nguyên; Console ghi nhận 0 lỗi đỏ và 0 uncaught page error.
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
689be3b docs: add real run evidence for 4.1-4.3 and finalize submission
e36e7e7 fix(frontend): ignore stale filter responses during rapid filter updates
8cf4932 docs: fill submission diff critique, git history, diff stat, and frontend build
b1cdac6 test: add unit and MockMvc tests for 4.1-4.3 business rules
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
 booknest-library/frontend/src/App.jsx              | 377 +++++++++++++++++-
 booknest-library/frontend/src/api/loansApi.js      |  42 ++-
 booknest-library/frontend/src/styles.css           |  55 +++
 docs/implementation-plan.md                        |  80 ++++
 docs/project-rules.md                              |  54 +++
 docs/specification.md                              | 254 +++++++++++++
 submission.md                                      |  86 ++++-
 17 files changed, 1832 insertions(+), 38 deletions(-)

=== git status ===
On branch main
nothing to commit, working tree clean

=== npm run build (trong booknest-library/frontend/) ===
> booknest-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DRbqlqAk.css    1.69 kB │ gzip:  0.69 kB
dist/assets/index-CGKCvgum.js   153.96 kB │ gzip: 49.34 kB
✓ built in 641ms

=== .\gradlew.bat test (trong booknest-library/backend/) ===
LoanControllerWebTest: 4 tests, 0 failures, 0 errors
LoanServiceTest: 12 tests, 0 failures, 0 errors
BUILD SUCCESSFUL
```

**Nhận xét phạm vi sửa:** Không có tệp nào bị sửa ngoài phạm vi yêu cầu. Toàn bộ thay đổi chỉ nằm trong tài liệu chuẩn bị (`docs/`), mã nguồn & kiểm thử Backend (`booknest-library/backend/src/`), giao diện React (`booknest-library/frontend/src/`) và phiếu nộp bài (`submission.md`); các tệp cấm sửa hoặc cấm commit như `sample-agent.diff`, `booknest-library/database/init.sql`, `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/` đều giữ nguyên và không có trong Git.
