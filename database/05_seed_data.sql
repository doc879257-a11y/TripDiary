-- ============================================================================
-- MyTrip Database - SQL Server (T-SQL)
-- File: 05_seed_data.sql
-- Mô tả: Khởi tạo dữ liệu mẫu khớp 100% với app MyTrip:
--   - 10 địa điểm du lịch (Places)
--   - Mẫu vật dụng mặc định (PackingTemplates)
--   - Tài khoản demo: demo@mytrip.vn / 123456 (bcrypt hash)
--   - 3 chuyến đi mẫu đầy đủ lịch trình, chi phí, vật dụng, ghi chú, kỷ niệm
-- ============================================================================

USE MyTripDB;
GO

-- ============================================================================
-- 1. SEED 10 ĐỊA ĐIỂM DU LỊCH
-- ============================================================================
INSERT INTO dbo.Places (place_id, name, city, category, image_key, rating, x_ratio, y_ratio, latitude, longitude, description)
VALUES
    ('bana',    N'Bà Nà Hills',       N'Đà Nẵng',   N'Thăm quan', 'img_banahills', 4.8, 0.1800, 0.2000, 15.997700, 107.988000, N'Cầu Vàng nổi tiếng giữa rừng núi, khí hậu mát mẻ quanh năm.'),
    ('mykhe',   N'Biển Mỹ Khê',       N'Đà Nẵng',   N'Biển',      'img_mykhe',     4.9, 0.5200, 0.4000, 16.059800, 108.247800, N'Bãi biển cát trắng dài, nước trong, hợp tắm biển và ngắm bình minh.'),
    ('rong',    N'Cầu Rồng',          N'Đà Nẵng',   N'Thăm quan', 'img_danang',    4.7, 0.4000, 0.4600, 16.061100, 108.227700, N'Cầu phun lửa và nước vào tối cuối tuần.'),
    ('sontra',  N'Bán đảo Sơn Trà',   N'Đà Nẵng',   N'Thăm quan', 'img_sontra',    4.8, 0.7000, 0.2400, 16.120000, 108.278000, N'Rừng nguyên sinh, đường ven biển và vách đá nhìn ra khơi.'),
    ('linhung', N'Chùa Linh Ứng',     N'Đà Nẵng',   N'Thăm quan', 'img_sontra',    4.7, 0.6600, 0.1300, 16.100300, 108.277900, N'Tượng Quan Âm cao nhất Việt Nam nhìn ra biển.'),
    ('hoian',   N'Phố cổ Hội An',     N'Quảng Nam', N'Thăm quan', 'img_hoian',     4.9, 0.4400, 0.8000, 15.880100, 108.338000, N'Đèn lồng, nhà cổ và những con hẻm nhỏ bên sông Hoài.'),
    ('buncha',  N'Bún chả cá Bà Lan', N'Đà Nẵng',   N'Ăn uống',   'img_danang',    4.6, 0.4200, 0.5800, 16.067800, 108.220800, N'Quán bún chả cá lâu năm, nước dùng ngọt thanh.'),
    ('halong',  N'Vịnh Hạ Long',      N'Quảng Ninh',N'Thăm quan', 'img_halong',    4.9, 0.0000, 0.0000, 20.910100, 107.183900, N'Hàng nghìn đảo đá vôi giữa làn nước xanh ngọc, đi du thuyền rất đáng.'),
    ('phuquoc', N'Bãi Sao',           N'Phú Quốc',  N'Biển',      'img_phuquoc',   4.8, 0.0000, 0.0000, 10.055800, 104.035500, N'Bãi cát mịn, nước trong như ngọc, hợp nghỉ dưỡng.'),
    ('resort',  N'Resort Vịnh Xanh',  N'Khánh Hòa', N'Lưu trú',   'img_phuquoc',   4.5, 0.0000, 0.0000, 12.238800, 109.196700, N'Khu nghỉ dưỡng bên vịnh, có hồ bơi và bãi biển riêng.');
GO

-- ============================================================================
-- 2. SEED MẪU VẬT DỤNG MẶC ĐỊNH (PACKING TEMPLATES)
-- ============================================================================
INSERT INTO dbo.PackingTemplates (trip_kind, category, title)
VALUES
    -- Nhóm Chung (luôn có với mọi chuyến đi)
    (N'Chung',     N'Giấy tờ',    N'CCCD / hộ chiếu'),
    (N'Chung',     N'Giấy tờ',    N'Vé xe / máy bay'),
    (N'Chung',     N'Giấy tờ',    N'Xác nhận khách sạn'),
    (N'Chung',     N'Đồ cá nhân', N'Thuốc cá nhân'),
    (N'Chung',     N'Đồ cá nhân', N'Kem chống nắng'),
    (N'Chung',     N'Điện tử',    N'Sạc dự phòng'),
    (N'Chung',     N'Điện tử',    N'Cáp sạc'),

    -- Nhóm Biển
    (N'Biển',      N'Quần áo',    N'Đồ bơi'),
    (N'Biển',      N'Quần áo',    N'Áo chống nắng'),
    (N'Biển',      N'Quần áo',    N'Dép đi biển'),
    (N'Biển',      N'Đồ cá nhân', N'Khăn tắm'),

    -- Nhóm Núi
    (N'Núi',       N'Quần áo',    N'Áo khoác'),
    (N'Núi',       N'Quần áo',    N'Giày leo núi'),
    (N'Núi',       N'Đồ cá nhân', N'Đèn pin'),

    -- Nhóm Thành phố
    (N'Thành phố', N'Quần áo',    N'Giày êm'),
    (N'Thành phố', N'Quần áo',    N'Áo mưa gấp'),
    (N'Thành phố', N'Đồ cá nhân', N'Ví nhỏ');
GO

-- ============================================================================
-- 3. SEED TÀI KHOẢN DEMO & 3 CHUYẾN ĐI MẪU
--    Email: demo@mytrip.vn | Mật khẩu gốc: 123456
--    (Hash bcrypt 10 rounds cho '123456')
-- ============================================================================
DECLARE @demo_user_id INT;

INSERT INTO dbo.Users (full_name, email, password_hash, is_dark_mode)
VALUES (
    N'Minh Anh',
    N'demo@mytrip.vn',
    N'$2a$10$8VXFu/jy3ModPKiqH/g0YejXxKCl9nIKx0OT.Xg4CoTnEeCz1FCja',
    0
);
SET @demo_user_id = SCOPE_IDENTITY();

-- Gọi thủ tục chuẩn để tạo 3 chuyến đi mẫu + 3 yêu thích + trigger tự đồng bộ total_spent
EXEC dbo.sp_ResetUserSampleData @user_id = @demo_user_id;
GO

-- Kiểm tra nhanh dữ liệu sau khi seed
SELECT * FROM dbo.fn_GetUserStats(1);
SELECT trip_id, name, trip_status, budget, total_spent, spent_percent, stop_count, packing_checked_count, packing_total_count
FROM dbo.vw_TripSummary;
GO

PRINT N'✅ Seed dữ liệu mẫu thành công!';
GO
