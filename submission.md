# PHIẾU NỘP BÀI – HACKATHON 01 (150 PHÚT)

- **Mã đề:** 01
- **Họ và tên:** (Điền họ và tên của bạn)
- **Lớp:** HN-KS26-CNTT2
- **Link repository GitHub:** https://github.com/Phanthuanthanh/HN-KS26-CNTT2_AIDD_Hackathon01
- **Hệ điều hành:** Windows
- **Phiên bản Java, Gradle, Node:** Java 17.0.12, Gradle 8.14.6, Node v22.19.0 (npm 10.9.3)

---

## 1. Tóm tắt quy trình AI-Driven & Tài liệu trong repository
Liệt kê đường dẫn các tệp quy ước, phân tích/đặc tả và kế hoạch bạn đã tạo trong repository:

```text
1. docs/conventions.md
   - Quy ước stack, đặt tên tiếng Anh, dùng PAWCARE_TODAY (không gọi LocalDate.now()),
     parse ngày chặt chẽ ResolverStyle.STRICT (uuuu-MM-dd), định dạng lỗi {"error": "..."},
     tương thích init.sql (DEFAULT 0), cấm đọc/commit .env và giữ nguyên sample-agent.diff.

2. docs/specification.md
   - Đặc tả chi tiết schema MySQL (mở rộng bảng stays + bảng reschedule_logs),
     hợp đồng 7 API REST (/api/stays, /cancel, /reschedule, /reschedule-history, /complete, /api/reports/daily),
     bảng trường hợp biên (400/404/409) và phạm vi không làm (Out of Scope).

3. docs/plan.md
   - Kế hoạch 5 chặng từ commit gốc đến kiểm chứng thật trên MySQL + React UI + Git audit.
```

---

## 2. Bằng chứng chạy thật – Vấn đề 1 (Quản lý đơn cốt lõi: Danh sách, Lọc, Tạo đơn, Huỷ đơn)
Dán đầu vào và kết quả chạy thực tế (cả ca thành công lẫn ca lỗi biên như tìm `" milo "`, trạng thái sai, đầy 4 chuồng, huỷ đơn đã huỷ):

```text
[Khởi tạo lại database/init.sql -> 9 đơn mẫu, PAWCARE_TODAY=2026-12-20]

1) GET /api/health -> HTTP 200
{"today":"2026-12-20","ok":true}

2) GET /api/stays -> HTTP 200 (9 đơn sắp xếp tăng dần theo id #1..#9)
[{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-25","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0}, ... ,{"id":9,"petName":"Xoai","ownerName":"Dang Quang Vinh","kennelType":"SMALL","checkInDate":"2026-12-26","nights":1,"totalPrice":200000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0}]

3) Lọc tên có khoảng trắng & không phân biệt hoa thường:
GET /api/stays?petName=%20milo%20 -> HTTP 200
[{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-25","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0}]

4) Lọc trạng thái không hợp lệ:
GET /api/stays?status=INVALID -> HTTP 400
{"error":"status must be one of BOOKED, CANCELLED, COMPLETED"}

5) Tạo đơn với ngày lịch không tồn tại (2026-02-31):
POST /api/stays | {"petName":"Test","ownerName":"An","kennelType":"SMALL","checkInDate":"2026-02-31","nights":2} -> HTTP 400
{"error":"checkInDate must be a valid calendar date (YYYY-MM-DD)"}

6) Tạo đơn SMALL vào ngày đã đầy 4/4 chỗ (2026-12-26):
POST /api/stays | {"petName":"Test","ownerName":"An","kennelType":"SMALL","checkInDate":"2026-12-26","nights":1} -> HTTP 409
{"error":"Capacity full for SMALL kennels on 2026-12-26"}

7) Tạo đơn LARGE vào ngày 2026-12-26 (tách riêng sức chứa với SMALL):
POST /api/stays | {"petName":"Coco","ownerName":"Minh","kennelType":"LARGE","checkInDate":"2026-12-26","nights":2} -> HTTP 201
{"id":10,"petName":"Coco","ownerName":"Minh","kennelType":"LARGE","checkInDate":"2026-12-26","nights":2,"totalPrice":500000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0}

8) Huỷ đơn #10 (giữ dòng dữ liệu trong MySQL, chuyển sang CANCELLED):
POST /api/stays/10/cancel -> HTTP 200
{"id":10,"petName":"Coco","ownerName":"Minh","kennelType":"LARGE","checkInDate":"2026-12-26","nights":2,"totalPrice":500000,"status":"CANCELLED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0}

9) Huỷ đơn #4 (đã CANCELLED) & #5 (đã COMPLETED):
POST /api/stays/4/cancel -> HTTP 409 | {"error":"Only BOOKED stays can be cancelled"}
POST /api/stays/5/cancel -> HTTP 409 | {"error":"Only BOOKED stays can be cancelled"}
```

---

## 3. Bằng chứng chạy thật – Vấn đề 2 (Đổi ngày nhận chuồng & Lịch sử đổi lịch)
Dán đầu vào và kết quả chạy thực tế (phí 0%, phí 15%, phí 30%, chặn lần 3, chặn đầy 4 chỗ cùng loại, lịch sử đổi):

```text
1) Đổi miễn phí 0% (>= 3 ngày trước checkInDate) trên đơn #1 (Milo, 2026-12-25 -> 5 ngày):
POST /api/stays/1/reschedule | {"newDate":"2026-12-27"} -> HTTP 200
{"stay":{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-27","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":1,"totalFee":0,"discount":0,"finalAmount":0},"fee":0,"history":[{"id":1,"stayId":1,"oldDate":"2026-12-25","newDate":"2026-12-27","daysBefore":5,"fee":0,"rescheduledAt":"2026-12-20"}]}

2) Đổi lần 2 cho đơn #1 (2026-12-27 -> 2026-12-29) & Chặn lần 3:
POST /api/stays/1/reschedule | {"newDate":"2026-12-29"} -> HTTP 200
{"stay":{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-29","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":2,"totalFee":0,"discount":0,"finalAmount":0},"fee":0,"history":[{"id":1,"stayId":1,"oldDate":"2026-12-25","newDate":"2026-12-27","daysBefore":5,"fee":0,"rescheduledAt":"2026-12-20"},{"id":2,"stayId":1,"oldDate":"2026-12-27","newDate":"2026-12-29","daysBefore":7,"fee":0,"rescheduledAt":"2026-12-20"}]}

POST /api/stays/1/reschedule | {"newDate":"2026-12-30"} -> HTTP 409
{"error":"Maximum reschedule limit reached"}

3) Đổi phí 15% (1-2 ngày) trên đơn #2 (Bong, 2026-12-22 -> 2 ngày, totalPrice=600000 -> fee=90000):
POST /api/stays/2/reschedule | {"newDate":"2026-12-29"} -> HTTP 200
{"stay":{"id":2,"petName":"Bong","ownerName":"Tran Quoc Bao","kennelType":"SMALL","checkInDate":"2026-12-29","nights":3,"totalPrice":600000,"status":"BOOKED","rescheduleCount":1,"totalFee":90000,"discount":0,"finalAmount":0},"fee":90000,"history":[{"id":3,"stayId":2,"oldDate":"2026-12-22","newDate":"2026-12-29","daysBefore":2,"fee":90000,"rescheduledAt":"2026-12-20"}]}

4) Đổi phí 30% (0 ngày) & tách sức chứa SMALL/LARGE trên đơn #3 (Lucky LARGE, 2026-12-20 -> 2026-12-26):
POST /api/stays/3/reschedule | {"newDate":"2026-12-26"} -> HTTP 200
{"stay":{"id":3,"petName":"Lucky","ownerName":"Le Thu Ha","kennelType":"LARGE","checkInDate":"2026-12-26","nights":2,"totalPrice":500000,"status":"BOOKED","rescheduleCount":1,"totalFee":150000,"discount":0,"finalAmount":0},"fee":150000,"history":[{"id":4,"stayId":3,"oldDate":"2026-12-20","newDate":"2026-12-26","daysBefore":0,"fee":150000,"rescheduledAt":"2026-12-20"}]}

5) Chặn đầy 4 chỗ cùng loại SMALL ngày 2026-12-26, ngày quá khứ, trùng ngày cũ:
POST /api/stays/2/reschedule | {"newDate":"2026-12-26"} -> HTTP 409 | {"error":"Capacity full for SMALL kennels on 2026-12-26"}
POST /api/stays/2/reschedule | {"newDate":"2026-12-19"} -> HTTP 400 | {"error":"newDate must not be before TODAY"}
POST /api/stays/2/reschedule | {"newDate":"2026-12-29"} -> HTTP 400 | {"error":"newDate must differ from current checkInDate"}

6) Xem lịch sử đổi lịch bền vững từ MySQL:
GET /api/stays/1/reschedule-history -> HTTP 200
{"stayId":1,"rescheduleCount":2,"totalFee":0,"history":[{"id":1,"stayId":1,"oldDate":"2026-12-25","newDate":"2026-12-27","daysBefore":5,"fee":0,"rescheduledAt":"2026-12-20"},{"id":2,"stayId":1,"oldDate":"2026-12-27","newDate":"2026-12-29","daysBefore":7,"fee":0,"rescheduledAt":"2026-12-20"}]}
```

---

## 4. Bằng chứng chạy thật – Vấn đề 3 (Hoàn tất đơn với PAW10 & Báo cáo theo ngày)
Dán đầu vào và kết quả chạy thực tế (hoàn tất đơn #2 có PAW10, từ chối mã sai/đơn 1 đêm, báo cáo ngày 2026-12-29 & 2026-12-26):

```text
1) Từ chối mã PAW10 cho đơn 1 đêm (#6 Su) & từ chối mã ưu đãi không hợp lệ (#2 Bong):
POST /api/stays/6/complete | {"loyaltyCode":"PAW10"} -> HTTP 400 | {"error":"PAW10 requires at least 2 nights"}
POST /api/stays/2/complete | {"loyaltyCode":"BAD"}   -> HTTP 400 | {"error":"Invalid loyalty code"}

2) Hoàn tất đơn #2 (Bong, 3 đêm, totalPrice=600000, totalFee=90000) với PAW10:
POST /api/stays/2/complete | {"loyaltyCode":"PAW10"} -> HTTP 200
{"id":2,"petName":"Bong","ownerName":"Tran Quoc Bao","kennelType":"SMALL","checkInDate":"2026-12-29","nights":3,"totalPrice":600000,"status":"COMPLETED","rescheduleCount":1,"totalFee":90000,"discount":60000,"finalAmount":630000}

3) Chặn đổi lịch và huỷ đơn sau khi đã COMPLETED (#2):
POST /api/stays/2/reschedule | {"newDate":"2026-12-30"} -> HTTP 409 | {"error":"Only BOOKED stays can be rescheduled"}
POST /api/stays/2/cancel     -> HTTP 409 | {"error":"Only BOOKED stays can be cancelled"}

4) Báo cáo ngày 2026-12-29 & 2026-12-26 & ngày không hợp lệ:
GET /api/reports/daily?date=2026-12-29 -> HTTP 200
{"date":"2026-12-29","capacity":{"small":{"used":1,"available":3,"max":4},"large":{"used":0,"available":4,"max":4}},"revenue":{"completedCount":1,"grossRevenue":600000,"totalRescheduleFee":90000,"totalDiscount":60000,"netRevenue":630000}}

GET /api/reports/daily?date=2026-12-26 -> HTTP 200
{"date":"2026-12-26","capacity":{"small":{"used":4,"available":0,"max":4},"large":{"used":1,"available":3,"max":4}},"revenue":{"completedCount":0,"grossRevenue":0,"totalRescheduleFee":0,"totalDiscount":0,"netRevenue":0}}

GET /api/reports/daily?date=2026-02-31 -> HTTP 400
{"error":"date must be a valid calendar date (YYYY-MM-DD)"}
```

---

## 5. Phản biện mã agent – Vấn đề 4 (`sample-agent.diff`)

| STT | Vị trí / Đoạn mã lỗi | Hậu quả khi chạy thực tế | Cách sửa đúng |
|---|---|---|---|
| 1 | `StayService.cancelStay` (dòng 9–11 trong `sample-agent.diff`): agent xoá mất khối kiểm tra `if (stay.getStatus() != StayStatus.BOOKED) throw ...` | Cho phép huỷ lại đơn đã `CANCELLED` và thậm chí huỷ luôn đơn đã thanh toán `COMPLETED`, làm sai lệch trạng thái đơn và mất doanh thu khi báo cáo theo ngày. | Khôi phục kiểm tra trạng thái: nếu `stay.getStatus() != StayStatus.BOOKED` thì ném `ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled")` trước khi chuyển sang `CANCELLED`. |
| 2 | `StayService.rescheduleStay` (dòng 27–30 trong `sample-agent.diff`): gọi `stayRepository.countByCheckInDateAndStatus(newDate, StayStatus.BOOKED)` thiếu `kennelType` (và thiếu kiểm tra `newDate < TODAY` / `newDate == checkInDate`) | Gộp chung sức chứa chuồng `SMALL` và `LARGE` vào cùng giới hạn 4 đơn/ngày thay vì tối đa 4 chỗ cho mỗi loại chuồng; đơn `LARGE` bị chặn oan trong ngày `2026-12-26` vốn chỉ đầy `SMALL` (và cho phép dời về quá khứ/trùng ngày cũ). | Thay bằng `stayRepository.countByCheckInDateAndKennelTypeAndStatus(newDate, stay.getKennelType(), StayStatus.BOOKED)` và bổ sung validate `newDate >= TODAY` và `!newDate.equals(stay.getCheckInDate())` (trả `400`). |
| 3 | `StayService.rescheduleStay` (dòng 32–35 & dòng 41 trong `sample-agent.diff`): tính `ChronoUnit.DAYS.between(stay.getCheckInDate(), newDate)`, không chặn `daysBefore < 0`, và dòng 41 trả về `List.of()` mà không lưu lịch sử | Tính sai hoàn toàn phí đổi lịch (đo khoảng cách giữa ngày cũ và ngày mới thay vì từ `TODAY` đến ngày nhận chuồng cũ `stay.getCheckInDate()`), cho phép đổi cả đơn đã quá hạn nhận chuồng (`< 0` ngày), và không lưu lịch sử đổi lịch xuống MySQL khiến `history` luôn rỗng. | Tính `daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate())`, chặn `daysBefore < 0` bằng `409 CONFLICT`, lưu bản ghi `RescheduleLog` vào MySQL qua repository và trả về danh sách lịch sử thực tế từ DB. |

---

## 6. Rà soát thay đổi, Build React & Lịch sử Git
Dán kết quả `git log --oneline`, `git diff --stat` (hoặc `git log --stat -n 3`), `git status` và kết quả `npm run build` ở `frontend/`:

```text
--- git log --oneline (trước commit nộp bài này) ---
812b99d feat: connect React frontend UI to stay and report APIs
cd78e75 feat: implement MySQL schema and Spring Boot APIs for stays and reports
5d38e01 docs: add project conventions, specification, and implementation plan
e01c31e chore: add initial starter-kit baseline

--- git diff --stat e01c31e..HEAD ---
 docs/conventions.md                                |  37 ++
 docs/plan.md                                       |  32 ++
 docs/specification.md                              | 125 +++++
 .../com/pawcare/controller/ReportController.java   |  26 ++
 .../com/pawcare/controller/StayController.java     |  66 +++
 .../java/com/pawcare/dto/CompleteStayRequest.java  |   4 +
 .../java/com/pawcare/dto/CreateStayRequest.java    |  11 +
 .../java/com/pawcare/dto/DailyReportResponse.java  |  18 +
 .../com/pawcare/dto/RescheduleHistoryResponse.java |   8 +
 .../java/com/pawcare/dto/RescheduleRequest.java    |   4 +
 .../java/com/pawcare/dto/RescheduleResponse.java   |   8 +
 .../main/java/com/pawcare/entity/KennelType.java   |  17 +
 .../java/com/pawcare/entity/RescheduleLog.java     |  82 ++++
 .../src/main/java/com/pawcare/entity/Stay.java     | 154 ++++++
 .../main/java/com/pawcare/entity/StayStatus.java   |   8 +
 .../java/com/pawcare/exception/ApiException.java   |  17 +
 .../pawcare/exception/GlobalExceptionHandler.java  |  30 ++
 .../repository/RescheduleLogRepository.java        |  10 +
 .../com/pawcare/repository/StayRepository.java     |  27 ++
 .../main/java/com/pawcare/service/DateParser.java  |  29 ++
 .../java/com/pawcare/service/ReportService.java    |  59 +++
 .../main/java/com/pawcare/service/StayService.java | 248 ++++++++++
 pawcare-clinic/database/init.sql                   |  17 +-
 pawcare-clinic/frontend/src/App.jsx                | 515 ++++++++++++++++++---
 pawcare-clinic/frontend/src/styles.css             |  52 ++-
 25 files changed, 1542 insertions(+), 62 deletions(-)
(Xác nhận: không sửa sample-agent.diff, không động hoặc commit .env, không dính build/ hoặc node_modules/)

--- git status ---
On branch main
nothing to commit, working tree clean

--- npm.cmd run build (tại pawcare-clinic/frontend/) ---
> pawcare-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming...
✓ 31 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-4Ad7ZT-Z.css    1.97 kB │ gzip:  0.77 kB
dist/assets/index-Bd_2hiD1.js   153.71 kB │ gzip: 48.95 kB
✓ built in 1.51s
```
