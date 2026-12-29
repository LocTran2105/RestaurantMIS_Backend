-- DỮ LIỆU MẪU ĐỂ DEMO trợ lý AI. Chạy sau restaurant_mis_ai_upgrade.sql.
-- Thành phần / dị ứng chỉ suy ra từ tên và mô tả món, CHƯA được bếp xác nhận và có thể thiếu.
-- Khẩu phần, độ cay là số giả định. Nhà hàng cần rà lại trước khi dùng thật.
USE restaurant_management_db;

-- Chỉ điền món chưa khai báo, nên không ghi đè dữ liệu admin đã nhập
UPDATE menu_items m
JOIN (
    SELECT 'Chả giò tôm cua' AS name, 'Tôm, cua' AS ingredients, 'Giáp xác' AS allergens, 0 AS spice_level, FALSE AS is_vegetarian, 2 AS serving_size
    UNION ALL SELECT 'Súp bắp cua', 'Thịt cua, bắp ngọt', 'Giáp xác', 0, FALSE, 1
    UNION ALL SELECT 'Bò kho bánh mì', 'Thịt bò, bánh mì', 'Gluten', 0, FALSE, 1
    UNION ALL SELECT 'Cơm chiên hải sản', 'Cơm, tôm, mực, trứng', 'Giáp xác, Nhuyễn thể, Trứng', 0, FALSE, 1
    UNION ALL SELECT 'Rau câu trái cây', 'Rau câu, trái cây', NULL, 0, TRUE, 1
    UNION ALL SELECT 'Cà phê sữa đá', 'Cà phê, sữa đặc', 'Sữa', 0, NULL, 1
    UNION ALL SELECT 'Nước suối', 'Nước khoáng', NULL, 0, TRUE, 1
    UNION ALL SELECT 'Đậu hũ lướt ván', 'Đậu hũ', 'Đậu nành', 0, TRUE, 2
    UNION ALL SELECT 'Nấm rơm kho tộ', 'Nấm rơm', NULL, 0, TRUE, 2
    UNION ALL SELECT 'Tôm nướng muối ớt', 'Tôm sú, muối ớt', 'Giáp xác', 2, FALSE, 2
    UNION ALL SELECT 'Mực trứng chiên nước mắm', 'Mực trứng, nước mắm', 'Nhuyễn thể, Cá', 0, FALSE, 2
    UNION ALL SELECT 'Lẩu Thái hải sản', 'Tôm, mực, cá viên, rau', 'Giáp xác, Nhuyễn thể, Cá', 2, FALSE, 4
    UNION ALL SELECT 'Sườn non nướng BBQ', 'Sườn heo, sốt BBQ', NULL, 0, FALSE, 2
    UNION ALL SELECT 'Mì xào giòn hải sản', 'Mì, hải sản, rau củ', 'Gluten, Hải sản', 0, FALSE, 1
    UNION ALL SELECT 'Cơm trắng', 'Gạo', NULL, 0, TRUE, 1
    UNION ALL SELECT 'Bia Heineken', 'Bia', 'Gluten', 0, NULL, 1
    UNION ALL SELECT 'Trà Lipton mật ong', 'Trà, mật ong, chanh', NULL, 0, NULL, 1
    UNION ALL SELECT 'Nước ép cam tươi', 'Cam', NULL, 0, TRUE, 1
    UNION ALL SELECT 'Khoai tây chiên', 'Khoai tây', NULL, 0, TRUE, 2
    UNION ALL SELECT 'Cánh gà chiên nước mắm', 'Cánh gà, nước mắm', 'Cá', 0, FALSE, 2
) s ON s.name = m.name
SET m.ingredients = s.ingredients,
    m.allergens = s.allergens,
    m.spice_level = s.spice_level,
    m.is_vegetarian = s.is_vegetarian,
    m.serving_size = s.serving_size
WHERE m.item_id > 0
  AND m.ingredients IS NULL AND m.allergens IS NULL AND m.spice_level IS NULL
  AND m.is_vegetarian IS NULL AND m.serving_size IS NULL;

UPDATE discounts SET description = 'Chỉ áp dụng trong khung giờ 08:00 - 11:00'
WHERE discount_id > 0 AND name = 'Happy Hour Sáng' AND description IS NULL;
UPDATE discounts SET description = 'Dành cho hội viên thân thiết của nhà hàng'
WHERE discount_id > 0 AND name = 'Ưu đãi Hội viên Thân thiết' AND description IS NULL;

-- Các khuyến mãi mẫu cũ hết hạn muộn nhất ngày 31/12/2026, thêm một chương trình để demo năm 2027
INSERT INTO discounts (name, discount_percent, start_time, end_time, is_active, description)
SELECT 'Ưu đãi mẫu 2027', 10, '2027-01-01 00:00:00', '2027-12-31 23:59:59', TRUE, 'Áp dụng cho mọi hóa đơn (dữ liệu demo)'
WHERE NOT EXISTS (SELECT 1 FROM discounts WHERE name = 'Ưu đãi mẫu 2027');
