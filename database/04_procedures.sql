-- ============================================================================
-- MyTrip Database - SQL Server (T-SQL)
-- File: 04_procedures.sql
-- Mô tả: Bộ Stored Procedures đầy đủ cho mọi chức năng của ứng dụng MyTrip:
--   - Auth & Profile: sp_RegisterUser, sp_GetUserByEmail, sp_UpdateUserPreferences, sp_GetUserProfile
--   - Home & Places: sp_SearchHome, sp_GetPlacesForUser, sp_ToggleFavoritePlace, sp_GetMapPlacesForTrip
--   - Trips CRUD: sp_GetTripsByUser, sp_CreateTrip, sp_UpdateTrip, sp_DeleteTrip, sp_GetTripDetail
--   - Stops: sp_AddTripStop, sp_RemoveTripStop
--   - Expenses: sp_AddExpense, sp_RemoveExpense
--   - Packing: sp_AddPackingItem, sp_TogglePackingItem, sp_DeletePackingItem
--   - Notes: sp_AddTripNote, sp_RemoveTripNote
--   - Memories: sp_AddTripMemory, sp_RemoveTripMemory
--   - Utility: sp_ResetUserSampleData
-- ============================================================================

USE MyTripDB;
GO

-- ============================================================================
-- A. AUTH & PROFILE
-- ============================================================================

CREATE OR ALTER PROCEDURE dbo.sp_RegisterUser
    @full_name     NVARCHAR(120),
    @email         NVARCHAR(150),
    @password_hash NVARCHAR(255)
AS
BEGIN
    SET NOCOUNT ON;
    SET @email = LOWER(LTRIM(RTRIM(@email)));
    SET @full_name = LTRIM(RTRIM(@full_name));

    IF EXISTS (SELECT 1 FROM dbo.Users WHERE email = @email)
    BEGIN
        THROW 50101, N'Email đã được sử dụng bởi tài khoản khác.', 1;
    END

    INSERT INTO dbo.Users (full_name, email, password_hash)
    VALUES (@full_name, @email, @password_hash);

    DECLARE @new_user_id INT = SCOPE_IDENTITY();

    SELECT user_id, full_name, email, avatar_url, is_dark_mode, created_at
    FROM dbo.Users
    WHERE user_id = @new_user_id;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_GetUserByEmail
    @email NVARCHAR(150)
AS
BEGIN
    SET NOCOUNT ON;
    SET @email = LOWER(LTRIM(RTRIM(@email)));

    SELECT user_id, full_name, email, password_hash, avatar_url, is_dark_mode, is_active
    FROM dbo.Users
    WHERE email = @email AND is_active = 1;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_GetUserProfile
    @user_id INT
AS
BEGIN
    SET NOCOUNT ON;
    SELECT * FROM dbo.fn_GetUserStats(@user_id);
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_UpdateUserPreferences
    @user_id      INT,
    @full_name    NVARCHAR(120) = NULL,
    @is_dark_mode BIT           = NULL
AS
BEGIN
    SET NOCOUNT ON;

    UPDATE dbo.Users
    SET
        full_name    = COALESCE(NULLIF(LTRIM(RTRIM(@full_name)), N''), full_name),
        is_dark_mode = COALESCE(@is_dark_mode, is_dark_mode)
    WHERE user_id = @user_id;

    SELECT * FROM dbo.fn_GetUserStats(@user_id);
END;
GO

-- ============================================================================
-- B. HOME, PLACES, FAVORITES & MAP
-- ============================================================================

CREATE OR ALTER PROCEDURE dbo.sp_GetPlacesForUser
    @user_id        INT,
    @category       NVARCHAR(50)  = NULL,
    @search         NVARCHAR(150) = NULL,
    @only_favorites BIT           = 0
AS
BEGIN
    SET NOCOUNT ON;
    DECLARE @q NVARCHAR(160) = CASE
        WHEN @search IS NULL OR LTRIM(RTRIM(@search)) = N'' THEN NULL
        ELSE N'%' + LTRIM(RTRIM(@search)) + N'%'
    END;

    SELECT
        p.place_id,
        p.name,
        p.city,
        p.category,
        p.image_key,
        p.image_url,
        p.rating,
        p.x_ratio,
        p.y_ratio,
        p.latitude,
        p.longitude,
        p.description,
        CAST(CASE WHEN f.user_id IS NOT NULL THEN 1 ELSE 0 END AS BIT) AS is_favorite
    FROM dbo.Places p
    LEFT JOIN dbo.UserFavoritePlaces f
        ON f.place_id = p.place_id AND f.user_id = @user_id
    WHERE (@only_favorites = 0 OR f.user_id IS NOT NULL)
      AND (@category IS NULL OR @category = N'Tất cả' OR p.category = @category)
      AND (@q IS NULL OR p.name LIKE @q OR p.city LIKE @q OR p.category LIKE @q)
    ORDER BY p.rating DESC, p.name ASC;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_ToggleFavoritePlace
    @user_id  INT,
    @place_id VARCHAR(50)
AS
BEGIN
    SET NOCOUNT ON;

    IF NOT EXISTS (SELECT 1 FROM dbo.Places WHERE place_id = @place_id)
    BEGIN
        THROW 50201, N'Không tìm thấy địa điểm.', 1;
    END

    DECLARE @is_favorite BIT;

    IF EXISTS (SELECT 1 FROM dbo.UserFavoritePlaces WHERE user_id = @user_id AND place_id = @place_id)
    BEGIN
        DELETE FROM dbo.UserFavoritePlaces
        WHERE user_id = @user_id AND place_id = @place_id;
        SET @is_favorite = 0;
    END
    ELSE
    BEGIN
        INSERT INTO dbo.UserFavoritePlaces (user_id, place_id)
        VALUES (@user_id, @place_id);
        SET @is_favorite = 1;
    END

    SELECT @place_id AS place_id, @is_favorite AS is_favorite;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_SearchHome
    @user_id INT,
    @query   NVARCHAR(150) = NULL
AS
BEGIN
    SET NOCOUNT ON;
    DECLARE @q NVARCHAR(160) = CASE
        WHEN @query IS NULL OR LTRIM(RTRIM(@query)) = N'' THEN NULL
        ELSE N'%' + LTRIM(RTRIM(@query)) + N'%'
    END;

    -- ResultSet 1: Danh sách chuyến đi khớp từ khóa
    SELECT *
    FROM dbo.vw_TripSummary
    WHERE user_id = @user_id
      AND (@q IS NULL OR name LIKE @q)
    ORDER BY trip_id DESC;

    -- ResultSet 2: Danh sách địa điểm khớp từ khóa
    EXEC dbo.sp_GetPlacesForUser @user_id = @user_id, @search = @query;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_GetMapPlacesForTrip
    @user_id INT,
    @trip_id INT = NULL
AS
BEGIN
    SET NOCOUNT ON;

    IF @trip_id IS NULL
    BEGIN
        SELECT
            m.*,
            CAST(CASE WHEN f.user_id IS NOT NULL THEN 1 ELSE 0 END AS BIT) AS is_favorite
        FROM dbo.vw_MapPlaces m
        LEFT JOIN dbo.UserFavoritePlaces f
            ON f.place_id = m.place_id AND f.user_id = @user_id
        ORDER BY m.name;
    END
    ELSE
    BEGIN
        SELECT DISTINCT
            m.*,
            CAST(CASE WHEN f.user_id IS NOT NULL THEN 1 ELSE 0 END AS BIT) AS is_favorite
        FROM dbo.vw_MapPlaces m
        INNER JOIN dbo.TripStops s ON s.place_id = m.place_id
        INNER JOIN dbo.Trips t ON t.trip_id = s.trip_id
        LEFT JOIN dbo.UserFavoritePlaces f
            ON f.place_id = m.place_id AND f.user_id = @user_id
        WHERE t.trip_id = @trip_id AND t.user_id = @user_id
        ORDER BY m.name;
    END
END;
GO

-- ============================================================================
-- C. TRIPS CRUD & CHI TIẾT CHUYẾN ĐI
-- ============================================================================

CREATE OR ALTER PROCEDURE dbo.sp_GetTripsByUser
    @user_id INT,
    @status  NVARCHAR(20) = N'Tất cả'
AS
BEGIN
    SET NOCOUNT ON;

    SELECT *
    FROM dbo.vw_TripSummary
    WHERE user_id = @user_id
      AND (@status IS NULL OR @status = N'Tất cả' OR trip_status = @status)
    ORDER BY trip_id DESC;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_CreateTrip
    @user_id                 INT,
    @name                    NVARCHAR(200),
    @cover_image_key         VARCHAR(100)  = 'img_danang',
    @cover_image_url         NVARCHAR(500) = NULL,
    @start_date              DATE,
    @days                    INT,
    @budget                  BIGINT,
    @companion               NVARCHAR(50)  = N'Cặp đôi',
    @trip_kind               NVARCHAR(50)  = N'Biển',
    @auto_generate_checklist BIT           = 1
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    BEGIN TRANSACTION;
        INSERT INTO dbo.Trips (
            user_id, name, cover_image_key, cover_image_url,
            start_date, days, budget, companion, trip_kind
        )
        VALUES (
            @user_id, LTRIM(RTRIM(@name)), @cover_image_key, @cover_image_url,
            @start_date, @days, @budget, @companion, @trip_kind
        );

        DECLARE @new_trip_id INT = SCOPE_IDENTITY();

        -- Tự động sinh checklist từ bảng PackingTemplates (Chung + theo trip_kind)
        IF @auto_generate_checklist = 1
        BEGIN
            INSERT INTO dbo.TripPackingItems (trip_id, category, title, is_checked)
            SELECT @new_trip_id, category, title, 0
            FROM dbo.PackingTemplates
            WHERE trip_kind IN (N'Chung', @trip_kind);
        END
    COMMIT TRANSACTION;

    SELECT * FROM dbo.vw_TripSummary WHERE trip_id = @new_trip_id;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_UpdateTrip
    @trip_id         INT,
    @user_id         INT,
    @name            NVARCHAR(200),
    @cover_image_key VARCHAR(100),
    @cover_image_url NVARCHAR(500) = NULL,
    @start_date      DATE,
    @days            INT,
    @budget          BIGINT,
    @companion       NVARCHAR(50),
    @trip_kind       NVARCHAR(50)
AS
BEGIN
    SET NOCOUNT ON;

    IF NOT EXISTS (SELECT 1 FROM dbo.Trips WHERE trip_id = @trip_id AND user_id = @user_id)
    BEGIN
        THROW 50301, N'Không tìm thấy chuyến đi hoặc bạn không có quyền chỉnh sửa.', 1;
    END

    UPDATE dbo.Trips
    SET
        name            = LTRIM(RTRIM(@name)),
        cover_image_key = @cover_image_key,
        cover_image_url = @cover_image_url,
        start_date      = @start_date,
        days            = @days,
        budget          = @budget,
        companion       = @companion,
        trip_kind       = @trip_kind
    WHERE trip_id = @trip_id AND user_id = @user_id;

    SELECT * FROM dbo.vw_TripSummary WHERE trip_id = @trip_id;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_DeleteTrip
    @trip_id INT,
    @user_id INT
AS
BEGIN
    SET NOCOUNT ON;

    DELETE FROM dbo.Trips
    WHERE trip_id = @trip_id AND user_id = @user_id;

    SELECT @@ROWCOUNT AS deleted_rows;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_GetTripDetail
    @trip_id INT,
    @user_id INT
AS
BEGIN
    SET NOCOUNT ON;

    IF NOT EXISTS (SELECT 1 FROM dbo.Trips WHERE trip_id = @trip_id AND user_id = @user_id)
    BEGIN
        THROW 50301, N'Không tìm thấy thông tin chuyến đi.', 1;
    END

    -- ResultSet 1: Tổng quan chuyến đi
    SELECT * FROM dbo.vw_TripSummary WHERE trip_id = @trip_id;

    -- ResultSet 2: Lịch trình điểm dừng theo ngày (JOIN sẵn thông tin Place)
    SELECT
        s.stop_id,
        s.trip_id,
        s.day_number,
        s.sort_order,
        s.note,
        p.place_id,
        p.name AS place_name,
        p.city,
        p.category,
        p.image_key,
        p.image_url,
        p.rating
    FROM dbo.TripStops s
    INNER JOIN dbo.Places p ON p.place_id = s.place_id
    WHERE s.trip_id = @trip_id
    ORDER BY s.day_number ASC, s.sort_order ASC, s.stop_id ASC;

    -- ResultSet 3: Danh sách khoản chi
    SELECT expense_id, trip_id, name, amount, category, expense_date, created_at
    FROM dbo.TripExpenses
    WHERE trip_id = @trip_id
    ORDER BY expense_id ASC;

    -- ResultSet 4: Phân tích chi phí theo 5 danh mục
    SELECT category, total_amount, percent_of_spent
    FROM dbo.fn_GetExpenseBreakdown(@trip_id)
    ORDER BY sort_idx ASC;

    -- ResultSet 5: Danh sách vật dụng (checklist)
    SELECT packing_id, trip_id, category, title, is_checked, created_at
    FROM dbo.TripPackingItems
    WHERE trip_id = @trip_id
    ORDER BY packing_id ASC;

    -- ResultSet 6: Ghi chú / nhật ký
    SELECT note_id, trip_id, content, note_date, created_at
    FROM dbo.TripNotes
    WHERE trip_id = @trip_id
    ORDER BY note_id DESC;

    -- ResultSet 7: Ảnh kỷ niệm
    SELECT memory_id, trip_id, source_type, image_key, image_uri, caption, created_at
    FROM dbo.TripMemories
    WHERE trip_id = @trip_id
    ORDER BY memory_id DESC;
END;
GO

-- ============================================================================
-- D. LỊCH TRÌNH (STOPS)
-- ============================================================================

CREATE OR ALTER PROCEDURE dbo.sp_AddTripStop
    @trip_id    INT,
    @user_id    INT,
    @day_number INT,
    @place_id   VARCHAR(50),
    @note       NVARCHAR(300) = NULL
AS
BEGIN
    SET NOCOUNT ON;

    IF NOT EXISTS (SELECT 1 FROM dbo.Trips WHERE trip_id = @trip_id AND user_id = @user_id)
        THROW 50301, N'Không tìm thấy chuyến đi.', 1;

    IF EXISTS (
        SELECT 1 FROM dbo.TripStops
        WHERE trip_id = @trip_id AND day_number = @day_number AND place_id = @place_id
    )
    BEGIN
        SELECT CAST(0 AS BIT) AS added, NULL AS stop_id, N'Địa điểm đã có trong ngày này.' AS message;
        RETURN;
    END

    DECLARE @next_order INT;
    SELECT @next_order = ISNULL(MAX(sort_order), 0) + 1
    FROM dbo.TripStops
    WHERE trip_id = @trip_id AND day_number = @day_number;

    INSERT INTO dbo.TripStops (trip_id, day_number, place_id, sort_order, note)
    VALUES (@trip_id, @day_number, @place_id, @next_order, @note);

    SELECT CAST(1 AS BIT) AS added, SCOPE_IDENTITY() AS stop_id, N'Đã thêm điểm dừng thành công.' AS message;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_RemoveTripStop
    @stop_id INT,
    @user_id INT
AS
BEGIN
    SET NOCOUNT ON;

    DELETE s
    FROM dbo.TripStops s
    INNER JOIN dbo.Trips t ON t.trip_id = s.trip_id
    WHERE s.stop_id = @stop_id AND t.user_id = @user_id;

    SELECT @@ROWCOUNT AS deleted_rows;
END;
GO

-- ============================================================================
-- E. CHI PHÍ (EXPENSES)
-- ============================================================================

CREATE OR ALTER PROCEDURE dbo.sp_AddExpense
    @trip_id      INT,
    @user_id      INT,
    @name         NVARCHAR(200),
    @amount       BIGINT,
    @category     NVARCHAR(50),
    @expense_date DATE = NULL
AS
BEGIN
    SET NOCOUNT ON;

    IF NOT EXISTS (SELECT 1 FROM dbo.Trips WHERE trip_id = @trip_id AND user_id = @user_id)
        THROW 50301, N'Không tìm thấy chuyến đi.', 1;

    INSERT INTO dbo.TripExpenses (trip_id, name, amount, category, expense_date)
    VALUES (@trip_id, LTRIM(RTRIM(@name)), @amount, @category, ISNULL(@expense_date, CAST(GETDATE() AS DATE)));

    DECLARE @new_id INT = SCOPE_IDENTITY();

    SELECT expense_id, trip_id, name, amount, category, expense_date, created_at
    FROM dbo.TripExpenses
    WHERE expense_id = @new_id;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_RemoveExpense
    @expense_id INT,
    @user_id    INT
AS
BEGIN
    SET NOCOUNT ON;

    DELETE e
    FROM dbo.TripExpenses e
    INNER JOIN dbo.Trips t ON t.trip_id = e.trip_id
    WHERE e.expense_id = @expense_id AND t.user_id = @user_id;

    SELECT @@ROWCOUNT AS deleted_rows;
END;
GO

-- ============================================================================
-- F. VẬT DỤNG (PACKING LIST)
-- ============================================================================

CREATE OR ALTER PROCEDURE dbo.sp_AddPackingItem
    @trip_id  INT,
    @user_id  INT,
    @title    NVARCHAR(200),
    @category NVARCHAR(50) = N'Đồ cá nhân'
AS
BEGIN
    SET NOCOUNT ON;

    IF NOT EXISTS (SELECT 1 FROM dbo.Trips WHERE trip_id = @trip_id AND user_id = @user_id)
        THROW 50301, N'Không tìm thấy chuyến đi.', 1;

    INSERT INTO dbo.TripPackingItems (trip_id, category, title, is_checked)
    VALUES (@trip_id, @category, LTRIM(RTRIM(@title)), 0);

    DECLARE @new_id INT = SCOPE_IDENTITY();
    SELECT packing_id, trip_id, category, title, is_checked, created_at
    FROM dbo.TripPackingItems
    WHERE packing_id = @new_id;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_TogglePackingItem
    @packing_id INT,
    @user_id    INT
AS
BEGIN
    SET NOCOUNT ON;

    UPDATE p
    SET p.is_checked = CASE WHEN p.is_checked = 1 THEN 0 ELSE 1 END
    FROM dbo.TripPackingItems p
    INNER JOIN dbo.Trips t ON t.trip_id = p.trip_id
    WHERE p.packing_id = @packing_id AND t.user_id = @user_id;

    SELECT packing_id, trip_id, category, title, is_checked
    FROM dbo.TripPackingItems
    WHERE packing_id = @packing_id;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_DeletePackingItem
    @packing_id INT,
    @user_id    INT
AS
BEGIN
    SET NOCOUNT ON;

    DELETE p
    FROM dbo.TripPackingItems p
    INNER JOIN dbo.Trips t ON t.trip_id = p.trip_id
    WHERE p.packing_id = @packing_id AND t.user_id = @user_id;

    SELECT @@ROWCOUNT AS deleted_rows;
END;
GO

-- ============================================================================
-- G. NHẬT KÝ & KỶ NIỆM (NOTES & MEMORIES)
-- ============================================================================

CREATE OR ALTER PROCEDURE dbo.sp_AddTripNote
    @trip_id   INT,
    @user_id   INT,
    @content   NVARCHAR(MAX),
    @note_date DATE = NULL
AS
BEGIN
    SET NOCOUNT ON;

    IF NOT EXISTS (SELECT 1 FROM dbo.Trips WHERE trip_id = @trip_id AND user_id = @user_id)
        THROW 50301, N'Không tìm thấy chuyến đi.', 1;

    INSERT INTO dbo.TripNotes (trip_id, content, note_date)
    VALUES (@trip_id, LTRIM(RTRIM(@content)), ISNULL(@note_date, CAST(GETDATE() AS DATE)));

    DECLARE @new_id INT = SCOPE_IDENTITY();
    SELECT note_id, trip_id, content, note_date, created_at
    FROM dbo.TripNotes
    WHERE note_id = @new_id;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_RemoveTripNote
    @note_id INT,
    @user_id INT
AS
BEGIN
    SET NOCOUNT ON;

    DELETE n
    FROM dbo.TripNotes n
    INNER JOIN dbo.Trips t ON t.trip_id = n.trip_id
    WHERE n.note_id = @note_id AND t.user_id = @user_id;

    SELECT @@ROWCOUNT AS deleted_rows;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_AddTripMemory
    @trip_id     INT,
    @user_id     INT,
    @source_type VARCHAR(20),
    @image_key   VARCHAR(100)   = NULL,
    @image_uri   NVARCHAR(1000) = NULL,
    @caption     NVARCHAR(300)  = NULL
AS
BEGIN
    SET NOCOUNT ON;

    IF NOT EXISTS (SELECT 1 FROM dbo.Trips WHERE trip_id = @trip_id AND user_id = @user_id)
        THROW 50301, N'Không tìm thấy chuyến đi.', 1;

    INSERT INTO dbo.TripMemories (trip_id, source_type, image_key, image_uri, caption)
    VALUES (@trip_id, @source_type, @image_key, @image_uri, @caption);

    DECLARE @new_id INT = SCOPE_IDENTITY();
    SELECT memory_id, trip_id, source_type, image_key, image_uri, caption, created_at
    FROM dbo.TripMemories
    WHERE memory_id = @new_id;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_RemoveTripMemory
    @memory_id INT,
    @user_id   INT
AS
BEGIN
    SET NOCOUNT ON;

    DELETE m
    FROM dbo.TripMemories m
    INNER JOIN dbo.Trips t ON t.trip_id = m.trip_id
    WHERE m.memory_id = @memory_id AND t.user_id = @user_id;

    SELECT @@ROWCOUNT AS deleted_rows;
END;
GO

CREATE OR ALTER PROCEDURE dbo.sp_UpsertPlace
    @place_id    VARCHAR(50),
    @name        NVARCHAR(150),
    @city        NVARCHAR(100),
    @category    NVARCHAR(50)   = N'Thăm quan',
    @image_key   VARCHAR(100)   = 'img_danang',
    @image_url   NVARCHAR(500)  = NULL,
    @rating      DECIMAL(2,1)   = 4.5,
    @latitude    DECIMAL(9,6)   = NULL,
    @longitude   DECIMAL(9,6)   = NULL,
    @description NVARCHAR(1000) = N''
AS
BEGIN
    SET NOCOUNT ON;

    IF @category NOT IN (N'Thăm quan', N'Biển', N'Ăn uống', N'Lưu trú')
        SET @category = N'Thăm quan';

    IF EXISTS (SELECT 1 FROM dbo.Places WHERE place_id = @place_id)
    BEGIN
        UPDATE dbo.Places
        SET
            name        = @name,
            city        = @city,
            category    = @category,
            image_url   = COALESCE(@image_url, image_url),
            rating      = @rating,
            latitude    = COALESCE(@latitude, latitude),
            longitude   = COALESCE(@longitude, longitude),
            description = CASE WHEN LEN(@description) > 0 THEN @description ELSE description END
        WHERE place_id = @place_id;
    END
    ELSE
    BEGIN
        INSERT INTO dbo.Places (
            place_id, name, city, category, image_key, image_url,
            rating, x_ratio, y_ratio, latitude, longitude, description
        )
        VALUES (
            @place_id, @name, @city, @category, @image_key, @image_url,
            @rating, 0.0, 0.0, @latitude, @longitude, @description
        );
    END

    SELECT * FROM dbo.Places WHERE place_id = @place_id;
END;
GO

-- ============================================================================
-- H. KHÔI PHỤC DỮ LIỆU MẪU CHO USER (Profile -> Đặt lại dữ liệu mẫu)
-- ============================================================================

CREATE OR ALTER PROCEDURE dbo.sp_ResetUserSampleData
    @user_id INT
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    BEGIN TRANSACTION;
        -- Xóa toàn bộ chuyến đi & yêu thích hiện tại của user
        DELETE FROM dbo.Trips WHERE user_id = @user_id;
        DELETE FROM dbo.UserFavoritePlaces WHERE user_id = @user_id;

        -- Khôi phục 3 địa điểm yêu thích mẫu
        INSERT INTO dbo.UserFavoritePlaces (user_id, place_id)
        SELECT @user_id, place_id
        FROM dbo.Places
        WHERE place_id IN ('bana', 'mykhe', 'hoian');

        -- Chuyến đi mẫu 1: Hè Đà Nẵng - Hội An
        DECLARE @t1 INT, @t2 INT, @t3 INT;

        INSERT INTO dbo.Trips (user_id, name, cover_image_key, start_date, days, budget, companion, trip_kind)
        VALUES (@user_id, N'Hè Đà Nẵng – Hội An', 'img_danang', '2026-12-20', 3, 3000000, N'Cặp đôi', N'Biển');
        SET @t1 = SCOPE_IDENTITY();

        INSERT INTO dbo.TripStops (trip_id, day_number, place_id, sort_order) VALUES
            (@t1, 1, 'bana', 1), (@t1, 1, 'buncha', 2),
            (@t1, 2, 'mykhe', 1), (@t1, 2, 'rong', 2),
            (@t1, 3, 'linhung', 1), (@t1, 3, 'hoian', 2);

        INSERT INTO dbo.TripExpenses (trip_id, name, amount, category) VALUES
            (@t1, N'Vé Bà Nà Hills', 900000, N'Vé & tham quan'),
            (@t1, N'Bún chả cá', 200000, N'Ăn uống'),
            (@t1, N'Đặt cọc khách sạn', 150000, N'Lưu trú');

        INSERT INTO dbo.TripPackingItems (trip_id, category, title, is_checked)
        SELECT @t1, category, title,
               CASE WHEN title IN (N'CCCD / hộ chiếu', N'Vé xe / máy bay') THEN 1 ELSE 0 END
        FROM dbo.PackingTemplates WHERE trip_kind IN (N'Chung', N'Biển');

        INSERT INTO dbo.TripNotes (trip_id, content, note_date)
        VALUES (@t1, N'Nhớ đặt vé Bà Nà trước 1 tuần.', '2026-11-01');

        INSERT INTO dbo.TripMemories (trip_id, source_type, image_key) VALUES
            (@t1, 'SAMPLE', 'img_danang'),
            (@t1, 'SAMPLE', 'img_mykhe'),
            (@t1, 'SAMPLE', 'img_hoian');

        -- Chuyến đi mẫu 2: Du thuyền Vịnh Hạ Long
        INSERT INTO dbo.Trips (user_id, name, cover_image_key, start_date, days, budget, companion, trip_kind)
        VALUES (@user_id, N'Du thuyền Vịnh Hạ Long', 'img_halong', '2026-11-18', 2, 4000000, N'Bạn bè', N'Biển');
        SET @t2 = SCOPE_IDENTITY();

        INSERT INTO dbo.TripStops (trip_id, day_number, place_id, sort_order) VALUES
            (@t2, 1, 'halong', 1),
            (@t2, 2, 'halong', 1);

        INSERT INTO dbo.TripExpenses (trip_id, name, amount, category) VALUES
            (@t2, N'Vé du thuyền', 2400000, N'Vé & tham quan'),
            (@t2, N'Hải sản', 800000, N'Ăn uống');

        INSERT INTO dbo.TripPackingItems (trip_id, category, title, is_checked)
        SELECT @t2, category, title, 0
        FROM dbo.PackingTemplates WHERE trip_kind IN (N'Chung', N'Biển');

        INSERT INTO dbo.TripNotes (trip_id, content, note_date)
        VALUES (@t2, N'Hoàng hôn trên vịnh đẹp nhất.', '2026-08-11');

        INSERT INTO dbo.TripMemories (trip_id, source_type, image_key) VALUES
            (@t2, 'SAMPLE', 'img_halong'),
            (@t2, 'SAMPLE', 'img_sontra');

        -- Chuyến đi mẫu 3: Nghỉ dưỡng Phú Quốc
        INSERT INTO dbo.Trips (user_id, name, cover_image_key, start_date, days, budget, companion, trip_kind)
        VALUES (@user_id, N'Nghỉ dưỡng Phú Quốc', 'img_phuquoc', '2026-05-01', 4, 8000000, N'Gia đình', N'Biển');
        SET @t3 = SCOPE_IDENTITY();

        INSERT INTO dbo.TripStops (trip_id, day_number, place_id, sort_order) VALUES
            (@t3, 1, 'phuquoc', 1),
            (@t3, 2, 'phuquoc', 1),
            (@t3, 3, 'resort', 1),
            (@t3, 4, 'phuquoc', 1);

        INSERT INTO dbo.TripExpenses (trip_id, name, amount, category) VALUES
            (@t3, N'Resort 3 đêm', 5400000, N'Lưu trú'),
            (@t3, N'Vé máy bay', 1800000, N'Di chuyển');

        INSERT INTO dbo.TripPackingItems (trip_id, category, title, is_checked)
        SELECT @t3, category, title, 0
        FROM dbo.PackingTemplates WHERE trip_kind IN (N'Chung', N'Biển');

        INSERT INTO dbo.TripMemories (trip_id, source_type, image_key) VALUES
            (@t3, 'SAMPLE', 'img_phuquoc'),
            (@t3, 'SAMPLE', 'img_mykhe');
    COMMIT TRANSACTION;

    SELECT N'Đã khôi phục dữ liệu mẫu thành công.' AS message;
END;
GO

PRINT N'✅ Khởi tạo thành công 23 Stored Procedures.';
GO
