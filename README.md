# Foodie – Backend

REST API và WebSocket cho hệ thống quản lý nhà hàng Foodie: Java 17, Spring Boot 3.4, JPA, Spring Session JDBC, STOMP, MySQL 8.

Giao diện React nằm ở repo [RestaurantMIS_Frontend](https://github.com/LocTran2105/RestaurantMIS_Frontend). Giao diện Thymeleaf cũ vẫn còn trong repo này và chạy ở cổng 8080; tài liệu cũ xem tại [README.legacy.md](README.legacy.md).

## Cài đặt lần đầu

Cần có JDK 17 và MySQL 8.

**1. Database.** Chỉ làm bước này khi chưa có database. Chạy lần lượt hai file, script tự tạo database `restaurant_management_db`:

1. `database/restaurant_mis_script.sql`
2. `database/RESTAURANT_MIS_SAMPLEDATA.sql` (có sẵn tài khoản mẫu)

**2. Cấu hình.** Chọn một trong hai cách:

- Đặt biến môi trường `DB_USERNAME`, `DB_PASSWORD`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`.
- Chép `application-local.properties.example` thành `application-local.properties` rồi điền giá trị. File này không được đưa lên Git và **đè lên** biến môi trường, nên hãy xóa những dòng không dùng.

`MAIL_PASSWORD` là mật khẩu ứng dụng Gmail, cần cho email đặt bàn và quên mật khẩu.

Ảnh món ăn được tải lên Cloudinary (thư mục `foodie/menu-items`). Lấy ba giá trị `CLOUDINARY_*` ở **Settings → API Keys** trên cloudinary.com. Thiếu cấu hình này backend vẫn chạy, chỉ không tải được ảnh mới.

## Chạy

Phải đứng trong thư mục gốc của repo để đọc được cấu hình và thư mục `uploads`.

```bash
./mvnw spring-boot:run          # Windows: .\mvnw.cmd spring-boot:run
```

API chạy tại http://localhost:8080. Kiểm tra nhanh: http://localhost:8080/api/categories

## Cấu hình thêm

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Các origin được gọi API và WebSocket, cách nhau bằng dấu phẩy |
| `FRONTEND_URL` | `http://localhost:5173` | Dùng để tạo link đặt lại mật khẩu trong email |

Đăng nhập dùng session cookie (`SameSite=Lax`), nên khi triển khai, frontend và backend phải cùng một tên miền gốc, ví dụ `app.example.com` và `api.example.com`.

## API

Quyền được kiểm tra ở `AuthInterceptor`: `/admin/**` cần ADMIN, `/waiter/**` cần WAITER, `/chef/**` cần CHEF. Request có `Accept: application/json` nhận 401/403 dạng JSON; request thường được chuyển về trang đăng nhập.

| Nhóm | Endpoint |
|---|---|
| Xác thực `/auth/api` | `POST login`, `POST logout`, `GET me`, `GET ping`, `POST forgot-password`, `GET reset-password/validate`, `POST reset-password` |
| Công khai | `GET /api/menu-items`, `GET /api/categories`, `POST /reservation/submit` |
| Quản trị `/admin/api` | `categories`, `dishes`, `tables`, `discounts`, `staff`: `GET` danh sách, `GET edit/{id}`, `POST save`, `DELETE delete/{id}` |
| | `GET tables/all`, `GET tables/reservation/{tableId}`, `GET dashboard`, `GET audit-logs` |
| | `orders`: `GET` danh sách, `GET details/{id}`, `GET menu-items`, `GET active-discounts`, `POST create`, `add-item`, `remove-item`, `pay`, `cancel` |
| | `reservations`: `GET` danh sách, `GET count-pending`, `POST accept`, `POST reject` |
| Phục vụ `/waiter/api` | `GET tables`, `menu-items`, `categories/list`, `discounts/active`, `orders/active-by-table/{id}`, `orders/get/{id}`, `orders/details/{id}`, `reservations/by-table/{id}` |
| | `POST orders/create-from-table`, `add-item`, `remove-item`, `apply-discount`, `pay`, `cancel`; `POST reservations/quick-reserve`, `cancel` |
| Bếp `/chef/api` | `GET items`, `POST update-status/{detailId}` |
| Khách tại bàn `/table/api` | `POST login`, `POST logout`, `GET session`, `GET cart`, `POST cart/update`, `cart/note`, `cart/submit`, `GET bill`, `POST checkout` |

Danh sách phân trang trả `{ content, page, size, totalElements, totalPages }`. Các API ghi có sẵn từ bản cũ trả chuỗi `success` hoặc thông báo lỗi.

WebSocket: `/ws-resto` (SockJS) hoặc `/ws-resto/websocket` (WebSocket thuần, React dùng cổng này). Topic: `/topic/admin`, `/topic/tables`, `/topic/kitchen`, `/topic/menu`, `/topic/order/{orderId}`.

## Bỏ giao diện Thymeleaf

Khi giao diện React đã chạy ổn định, có thể xóa `src/main/resources/templates`, các endpoint `/content`, các hàm trả về view và dependency `spring-boot-starter-thymeleaf`. Giữ lại toàn bộ endpoint trong bảng API ở trên.
