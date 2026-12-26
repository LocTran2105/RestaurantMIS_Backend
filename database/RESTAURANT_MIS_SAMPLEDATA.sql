USE restaurant_management_db;
INSERT INTO restaurant_tables (table_name, table_code, capacity, status, zone) VALUES 
('Bàn 3', 'B103', 2, 'EMPTY', 'Lầu 1'),
('Bàn 4', 'B104', 2, 'EMPTY', 'Lầu 1'),
('Bàn 5', 'B105', 4, 'EMPTY', 'Lầu 1'),
('Bàn 6', 'B106', 6, 'EMPTY', 'Lầu 1'),
('Bàn 7', 'B107', 8, 'EMPTY', 'Lầu 1'),
('Bàn 8', 'B201', 4, 'EMPTY', 'Lầu 2'),
('Bàn 9', 'B202', 4, 'EMPTY', 'Lầu 2'),
('Bàn 10', 'B203', 2, 'EMPTY', 'Lầu 2'),
('Bàn 11', 'B204', 6, 'EMPTY', 'Lầu 2'),
('Bàn 12', 'B205', 10, 'EMPTY', 'Lầu 2'),
('Bàn VIP 1', 'VIP1', 4, 'EMPTY', 'Phòng VIP'),
('Bàn VIP 2', 'VIP2', 4, 'EMPTY', 'Phòng VIP'),
('Bàn VIP 3', 'VIP3', 8, 'EMPTY', 'Phòng VIP'),
('Bàn VIP 4', 'VIP4', 12, 'EMPTY', 'Phòng VIP'),
('Bàn G1', 'G001', 4, 'EMPTY', 'Sân vườn'),
('Bàn G2', 'G002', 4, 'EMPTY', 'Sân vườn'),
('Bàn G3', 'G003', 2, 'EMPTY', 'Sân vườn'),
('Bàn G4', 'G004', 6, 'EMPTY', 'Sân vườn'),
('Bàn G5', 'G005', 4, 'EMPTY', 'Sân vườn'),
('Bàn G6', 'G006', 8, 'EMPTY', 'Sân vườn');

-- Tạo tài khoản Admin
INSERT INTO users (username, password, full_name, email, status, role) 
VALUES ('admin01', '123456', 'Ninh Anh Tú', 'ninhanhtu1704@gmail.com', TRUE, 'ADMIN');
INSERT INTO users (username, password, full_name, email, status, role) 
VALUES ('waiter01', '123456', 'Trần Hữu Lộc', 'tranhuuloc05@gmail.com', TRUE, 'WAITER');
INSERT INTO users (username, password, full_name, email, status, role) 
VALUES ('chef01', '123456', 'Nguyễn Khánh', '23110112@student.hcmute.edu.vn', TRUE, 'CHEF');

INSERT INTO categories (name, display_order, is_active) VALUES
('Khai vị', 1, TRUE),
('Món chính', 2, TRUE),
('Tráng miệng', 3, TRUE),
('Đồ uống', 4, TRUE),
('Món chay', 5, TRUE),
('Hải sản tươi sống', 6, TRUE),
('Món Lẩu', 7, TRUE),
('Món Nướng BBQ', 8, TRUE),
('Mì & Cơm', 9, TRUE),
('Đặc sản vùng miền', 10, TRUE),
('Rượu & Bia', 11, TRUE),
('Cà phê & Trà', 12, TRUE),
('Nước ép trái cây', 13, TRUE),
('Món ăn nhẹ', 14, TRUE),
('Combo Khuyến mãi', 15, TRUE);

INSERT INTO menu_items (category_id, name, price, image_url, is_available, description) VALUES
(1, 'Chả giò tôm cua', 55000.00, 'https://images.unsplash.com/photo-1606330942703-01726b66b300?w=400', TRUE, 'Chả giò chiên giòn rụm với nhân tôm cua tươi'),
(1, 'Súp bắp cua', 45000.00, 'https://images.unsplash.com/photo-1547592166-23ac45744acd?w=400', TRUE, 'Súp nóng hổi với thịt cua và bắp ngọt'),
(2, 'Bò kho bánh mì', 85000.00, 'https://images.unsplash.com/photo-1547592166-23ac45744acd?w=400', TRUE, 'Bò hầm mềm với gia vị đặc trưng, ăn kèm bánh mì'),
(2, 'Cơm chiên hải sản', 75000.00, 'https://images.unsplash.com/photo-1603133872878-684f208fb84b?w=400', TRUE, 'Cơm chiên tơi xốp với tôm, mực và trứng'),
(3, 'Rau câu trái cây', 25000.00, 'https://images.unsplash.com/photo-1551024506-0bccd828d307?w=400', TRUE, 'Thạch rau câu thanh mát với trái cây tươi'),
(4, 'Cà phê sữa đá', 29000.00, 'https://images.unsplash.com/photo-1461023058943-07fcbe16d735?w=400', TRUE, 'Cà phê rang xay nguyên chất pha sữa đặc'),
(4, 'Nước suối', 15000.00, 'https://images.unsplash.com/photo-1523362628742-0c26015ebbc5?w=400', TRUE, 'Nước khoáng tinh khiết đóng chai 500ml'),
(5, 'Đậu hũ lướt ván', 40000.00, 'https://images.unsplash.com/photo-1546069901-ba9599a7e63c?w=400', TRUE, 'Đậu hũ chiên giòn tan ngoài vỏ, mềm mịn bên trong'),
(5, 'Nấm rơm kho tộ', 55000.00, 'https://images.unsplash.com/photo-1512621776951-a57141f2eefd?w=400', TRUE, 'Nấm rơm kho mặn ngọt đậm đà ăn kèm cơm trắng'),
(6, 'Tôm nướng muối ớt', 120000.00, 'https://images.unsplash.com/photo-1559742811-822873691df8?w=400', TRUE, 'Tôm sú tươi nướng kèm muối ớt cay nồng'),
(6, 'Mực trứng chiên nước mắm', 110000.00, 'https://images.unsplash.com/photo-1599487488170-d11ec9c172f0?w=400', TRUE, 'Mực trứng giòn dai thấm vị nước mắm thượng hạng'),
(7, 'Lẩu Thái hải sản', 250000.00, 'https://images.unsplash.com/photo-1555126634-323283e090fa?w=400', TRUE, 'Lẩu chua cay đầy đủ tôm, mực, cá viên và rau'),
(8, 'Sườn non nướng BBQ', 150000.00, 'https://images.unsplash.com/photo-1544025162-d76694265947?w=400', TRUE, 'Sườn heo nướng sốt BBQ đậm đà'),
(9, 'Mì xào giòn hải sản', 80000.00, 'https://images.unsplash.com/photo-1585032226651-759b368d7246?w=400', TRUE, 'Mì chiên giòn ăn kèm sốt hải sản và rau củ'),
(9, 'Cơm trắng', 10000.00, 'https://images.unsplash.com/photo-1516684732162-798a0062be99?w=400', TRUE, 'Cơm trắng dẻo thơm'),
(11, 'Bia Heineken', 35000.00, 'https://images.unsplash.com/photo-1618885472179-5e474019f2a9?w=400', TRUE, 'Bia chai/lon 330ml'),
(12, 'Trà Lipton mật ong', 35000.00, 'https://images.unsplash.com/photo-1544787210-2211d44b515b?w=400', TRUE, 'Trà túi lọc pha mật ong và chanh tươi'),
(13, 'Nước ép cam tươi', 45000.00, 'https://images.unsplash.com/photo-1613478223719-2ab302624894?w=400', TRUE, 'Nước cam vắt nguyên chất giàu Vitamin C'),
(14, 'Khoai tây chiên', 35000.00, 'https://images.unsplash.com/photo-1630384066202-187c66178d85?w=400', TRUE, 'Khoai tây cắt thanh chiên giòn'),
(14, 'Cánh gà chiên nước mắm', 65000.00, 'https://images.unsplash.com/photo-1567620832903-9fc6debc209f?w=400', TRUE, 'Cánh gà chiên giòn thấm vị nước mắm');

INSERT INTO discounts (name, discount_percent, start_time, end_time, is_active) VALUES 
('Happy Hour Sáng', 10, '2026-03-01 08:00:00', '2026-12-31 11:00:00', TRUE),
('Giảm giá Khai trương Lầu 2', 20, '2026-03-15 00:00:00', '2026-04-15 23:59:59', TRUE),
('Ưu đãi Hội viên Thân thiết', 15, '2026-01-01 00:00:00', '2026-12-31 23:59:59', TRUE),
('Khuyến mãi Tết Nguyên Đán', 25, '2026-01-20 00:00:00', '2026-02-05 23:59:59', TRUE),
('Valentine Ngọt Ngào', 14, '2026-02-10 00:00:00', '2026-02-15 23:59:59', TRUE),
('Tiệc mừng Quốc tế Phụ nữ', 10, '2026-03-05 00:00:00', '2026-03-10 23:59:59', TRUE),
('Chào mừng Giỗ tổ Hùng Vương', 15, '2026-04-20 00:00:00', '2026-04-26 23:59:59', TRUE),
('Đại lễ 30/4 & 1/5', 30, '2026-04-28 00:00:00', '2026-05-03 23:59:59', TRUE),
('Giảm giá khung giờ khuya', 50, '2026-03-01 22:00:00', '2026-06-01 02:00:00', FALSE),
('Tri ân khách hàng cuối tuần', 12, '2026-03-01 00:00:00', '2026-09-30 23:59:59', TRUE);