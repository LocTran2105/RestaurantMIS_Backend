-- Nâng cấp cấu trúc cho trợ lý AI. Chạy MỘT lần, sau restaurant_mis_script.sql.
-- Chỉ thêm / nới rộng cột, không xóa hay sửa dữ liệu đang có.
USE restaurant_management_db;

-- 1. Món ăn: thông tin để AI gợi ý và giải đáp.
--    NULL = nhà hàng chưa khai báo, KHÔNG có nghĩa là "không có".
ALTER TABLE menu_items
    ADD COLUMN ingredients VARCHAR(500) NULL COMMENT 'Thành phần chính',
    ADD COLUMN allergens VARCHAR(255) NULL COMMENT 'Chất gây dị ứng, cách nhau bằng dấu phẩy',
    ADD COLUMN spice_level TINYINT NULL COMMENT '0 không cay, 1 cay nhẹ, 2 cay vừa, 3 rất cay',
    ADD COLUMN is_vegetarian BOOLEAN NULL COMMENT 'Món chay',
    ADD COLUMN serving_size TINYINT NULL COMMENT 'Một phần cho mấy người ăn',
    ADD CONSTRAINT chk_menu_items_spice_level CHECK (spice_level BETWEEN 0 AND 3),
    ADD CONSTRAINT chk_menu_items_serving_size CHECK (serving_size > 0);

-- 2. Đặt bàn: ghi chú dài hơn và biết đơn đến từ đâu (NULL = đơn cũ)
ALTER TABLE reservations
    MODIFY COLUMN note VARCHAR(255) NULL,
    ADD COLUMN source ENUM('WEB', 'AI', 'STAFF') NULL COMMENT 'Nguồn tạo đơn' AFTER status;

-- 3. Khuyến mãi: điều kiện áp dụng (khung giờ, đối tượng...)
ALTER TABLE discounts
    ADD COLUMN description VARCHAR(255) NULL COMMENT 'Điều kiện áp dụng';
