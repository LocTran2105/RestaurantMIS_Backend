# CI/CD và deploy lên VPS

Mỗi lần push, GitHub Actions chạy ở cả hai repo:

| Nhánh | Backend | Frontend |
| --- | --- | --- |
| Mọi nhánh | test với MySQL, build image, chạy thử cả database lẫn backend | lint, build image, chạy thử |
| `main` | thêm: đẩy image lên GHCR, cập nhật máy chủ | thêm: đẩy image lên GHCR, cập nhật máy chủ |

Một bước lỗi thì các bước sau không chạy, máy chủ giữ nguyên bản cũ. Bước cập nhật máy chủ được bỏ qua cho đến khi làm xong phần dưới.

## Thiết lập lần đầu

Cần một VPS Ubuntu (nên từ 2 GB RAM), mở cổng 22, 80, 443, và một tên miền có bản ghi A trỏ về IP của VPS.

**1. Trên VPS**, bằng tài khoản root: cài Docker và tạo tài khoản `deploy`.

```bash
curl -fsSL https://get.docker.com | sh
adduser --disabled-password --gecos "" deploy
usermod -aG docker deploy
```

**2. Trên máy bạn**, tạo khóa SSH riêng cho GitHub Actions (không đặt mật khẩu cho khóa):

```bash
ssh-keygen -t ed25519 -N "" -f foodie_deploy
```

**3. Trên VPS**, vẫn bằng root: thêm nội dung file `foodie_deploy.pub` cho tài khoản `deploy`, rồi tạo file `.env`.

```bash
su - deploy
mkdir -p ~/.ssh ~/foodie/deploy && chmod 700 ~/.ssh
echo "<nội dung foodie_deploy.pub>" >> ~/.ssh/authorized_keys && chmod 600 ~/.ssh/authorized_keys
nano ~/foodie/deploy/.env      # điền theo mẫu .env.example cùng thư mục với file này
chmod 600 ~/foodie/deploy/.env
```

`INITIAL_STAFF_PASSWORD` thay cho mật khẩu mẫu của mọi tài khoản nhân viên khi tạo database lần đầu. Đăng nhập xong hãy đổi riêng cho từng người.

**4. Trên GitHub**, làm ở **cả hai repo**: Settings → Secrets and variables → Actions.

| Loại | Tên | Giá trị |
| --- | --- | --- |
| Secret | `DEPLOY_SSH_KEY` | toàn bộ nội dung file `foodie_deploy` (khóa riêng) |
| Variable | `DEPLOY_HOST` | IP của VPS |
| Variable | `DEPLOY_USER` | `deploy` |
| Variable | `DEPLOY_KNOWN_HOSTS` | kết quả lệnh `ssh-keyscan -t ed25519 <IP của VPS>` |

**5. Chạy lần đầu:** tab Actions → CI/CD → Run workflow trên nhánh `main`. Chạy ở repo **backend trước**, xong mới chạy ở frontend. Từ đó về sau chỉ cần push lên `main`.

## Vận hành

Chạy trên VPS bằng tài khoản `deploy`, trong thư mục `~/foodie/deploy`.

| Việc | Lệnh |
| --- | --- |
| Xem trạng thái | `docker compose ps` |
| Xem log backend | `docker compose logs -f --tail 100 backend` |
| Áp dụng `.env` vừa sửa | `docker compose up -d` |
| Sao lưu database | `docker compose exec -T db sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --databases restaurant_management_db' > backup-$(date +%F).sql` |

- **Quay về bản cũ:** điền `BACKEND_TAG` hoặc `FRONTEND_TAG` trong `.env` bằng mã commit đầy đủ rồi chạy `docker compose up -d`. Xóa dòng đó đi để nhận bản mới trở lại.
- **Đổi cấu trúc database:** `database.sql` chỉ chạy khi tạo database lần đầu. Về sau thêm bảng hoặc cột thì phải sao lưu rồi tự chạy câu lệnh `ALTER` trên VPS trước khi push code cần đến nó.
- **Đổi `DB_PASSWORD` hoặc `DB_ROOT_PASSWORD`** trong `.env` sau khi database đã tạo không làm đổi mật khẩu trong MySQL, backend sẽ không kết nối được.
- **Không gửi được email:** một số nhà cung cấp VPS chặn cổng 587, cần yêu cầu họ mở.
- `docker compose down -v` xóa luôn toàn bộ dữ liệu. Muốn dừng tạm thì dùng `docker compose stop`.
