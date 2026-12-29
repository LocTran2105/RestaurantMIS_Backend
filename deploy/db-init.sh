#!/bin/bash
# Chạy một lần sau database.sql khi tạo database trên máy chủ: cấp quyền cho backend và thay mật khẩu mẫu
# (mật khẩu mẫu nằm công khai trên GitHub). Backend tự băm mật khẩu này khi khởi động.
staff_password=${INITIAL_STAFF_PASSWORD//\\/\\\\}
staff_password=${staff_password//\'/\'\'}
MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4 restaurant_management_db <<SQL
GRANT ALL PRIVILEGES ON restaurant_management_db.* TO '$MYSQL_USER'@'%';
UPDATE users SET password = '$staff_password' WHERE user_id > 0;
SQL
