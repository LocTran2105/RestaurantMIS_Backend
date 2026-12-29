# Foodie – Backend

REST API và WebSocket cho hệ thống quản lý nhà hàng Foodie: Java 17, Spring Boot 3.4, JPA, Spring Session JDBC, STOMP, MySQL 8.

Giao diện React nằm ở repo [RestaurantMIS_Frontend](https://github.com/LocTran2105/RestaurantMIS_Frontend). Giao diện Thymeleaf cũ vẫn còn trong repo này và chạy ở cổng 8080; tài liệu cũ xem tại [README.legacy.md](README.legacy.md).

## Cài đặt lần đầu

Cần có JDK 17 và MySQL 8.

**1. Database.** Chạy file `database/database.sql` bằng MySQL Workbench, hoặc bằng lệnh `mysql -u root -p -e "source database/database.sql"`. File này tạo database `restaurant_management_db`, toàn bộ bảng và dữ liệu mẫu (thời gian tính theo ngày chạy file).

Đã có database cùng tên thì file dừng ngay và không thay đổi gì. Muốn tạo lại từ đầu: sao lưu, dừng backend, chạy `DROP DATABASE restaurant_management_db;` rồi chạy lại file.

Tài khoản mẫu, mật khẩu đều là `Foodie@123` (**phải đổi trước khi đưa lên mạng**):

| Vai trò | Tên đăng nhập |
| --- | --- |
| Quản lý | `admin01`, `admin02` |
| Phục vụ | `waiter01`, `waiter02`, `waiter03`, `waiter04` (đang bị khóa) |
| Bếp | `chef01`, `chef02` |

**2. Cấu hình.** Chép `.env.example` thành `.env` trong thư mục gốc rồi điền giá trị (PowerShell: `Copy-Item .env.example .env`). File `.env` không được đưa lên Git. Khi triển khai có thể đặt biến môi trường cùng tên, biến môi trường được ưu tiên hơn `.env`.

Mật khẩu tài khoản được băm bằng BCrypt. Tài khoản nhập bằng SQL với mật khẩu dạng chữ thường được băm tự động khi backend khởi động, nên nhập SQL xong phải khởi động lại backend mới đăng nhập được.

`MAIL_PASSWORD` là mật khẩu ứng dụng Gmail, cần cho email đặt bàn và quên mật khẩu.

Ảnh món ăn được tải lên Cloudinary (thư mục `foodie/menu-items`). Lấy ba giá trị `CLOUDINARY_*` ở **Settings → API Keys** trên cloudinary.com. Thiếu cấu hình này backend vẫn chạy, chỉ không tải được ảnh mới.

Trợ lý AI cần Gemini API key, lấy tại https://aistudio.google.com/apikey. Thiếu key thì backend vẫn chạy, trợ lý báo "chưa được cấu hình".

## Chạy

Phải đứng trong thư mục gốc của repo để đọc được cấu hình và thư mục `uploads`.

```bash
./mvnw spring-boot:run          # Windows: .\mvnw.cmd spring-boot:run
```

API chạy tại http://localhost:8080. Kiểm tra nhanh: http://localhost:8080/api/categories

## CI/CD và deploy

Push lên GitHub là tự test và build; push lên `main` thì cập nhật luôn máy chủ. Cách thiết lập VPS và vận hành: [deploy/README.md](deploy/README.md).

## Cấu hình thêm

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Các origin được gọi API và WebSocket, cách nhau bằng dấu phẩy |
| `FRONTEND_URL` | `http://localhost:5173` | Dùng để tạo link đặt lại mật khẩu trong email |
| `GEMINI_MODEL` | `gemini-3.5-flash-lite` | Model cho trợ lý AI, phải hỗ trợ function calling |
| `AI_DAILY_REQUEST_LIMIT` | `450` | Số lượt gọi Gemini tối đa mỗi ngày của cả hệ thống |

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
| | `POST staff/status/{id}?active=`; `profile`: `GET`, `POST`, `POST profile/password` (admin tự sửa thông tin và đổi mật khẩu) |
| | `reservations`: `GET` danh sách, `GET count-pending`, `POST accept`, `POST reject` |
| Phục vụ `/waiter/api` | `GET tables`, `menu-items`, `categories/list`, `discounts/active`, `orders/active-by-table/{id}`, `orders/get/{id}`, `orders/details/{id}`, `reservations/by-table/{id}` |
| | `POST orders/create-from-table`, `add-item`, `remove-item`, `apply-discount`, `pay`, `cancel`; `POST reservations/quick-reserve`, `cancel` |
| Bếp `/chef/api` | `GET items`, `POST update-status/{detailId}` |
| Trợ lý AI `/api/ai` | `POST chat` (`{context: "WEB" \| "TABLE", message}`), `POST reset` |
| Khách tại bàn `/table/api` | `POST login`, `POST logout`, `GET session`, `GET cart`, `POST cart/update`, `cart/note`, `cart/apply`, `cart/submit`, `GET bill`, `POST checkout` |

Danh sách phân trang trả `{ content, page, size, totalElements, totalPages }`. Các API ghi có sẵn từ bản cũ trả chuỗi `success` hoặc thông báo lỗi.

WebSocket: `/ws-resto` (SockJS) hoặc `/ws-resto/websocket` (WebSocket thuần, React dùng cổng này). Topic: `/topic/admin`, `/topic/tables`, `/topic/kitchen`, `/topic/menu`, `/topic/order/{orderId}`.

## Trợ lý AI

`AiAssistantService` dựng ngữ cảnh (thực đơn, khuyến mãi, hóa đơn và giỏ hàng của bàn), gọi Gemini qua `GeminiClient` và chạy các công cụ trong `AiToolService`.

- AI không ghi database. Đặt bàn và giỏ hàng chỉ là đề xuất, khách tự bấm gửi.
- Giá và tổng tiền do backend tính. Bàn của khách lấy từ session, không nhận từ client hay AI.
- Giới hạn lượt gọi nằm trong `AiRateLimiter`: theo phiên, theo IP và theo ngày.
- Giờ mở cửa, địa chỉ khai báo trong `RestaurantInfo`, phải khớp với chân trang của frontend.
- Gói miễn phí của Gemini cho phép Google dùng nội dung chat để cải thiện sản phẩm. Khi khách đặt bàn qua chat, họ tên, số điện thoại và email cũng đi qua Gemini; khách không muốn thì dùng form "Đặt bàn". Bản dùng thật nên chuyển sang gói trả phí.

## Bỏ giao diện Thymeleaf

Khi giao diện React đã chạy ổn định, có thể xóa `src/main/resources/templates`, các endpoint `/content`, các hàm trả về view và dependency `spring-boot-starter-thymeleaf`. Giữ lại toàn bộ endpoint trong bảng API ở trên.
