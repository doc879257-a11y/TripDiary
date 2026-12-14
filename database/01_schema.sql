-- ============================================================================
-- MyTrip Database - SQL Server (T-SQL)
-- File: 01_schema.sql
-- Mô tả: Khởi tạo CSDL MyTripDB, các bảng chuẩn hóa (3NF), khóa ngoại,
--        ràng buộc CHECK/UNIQUE và các chỉ mục (Indexes) tối ưu truy vấn.
-- ============================================================================

IF DB_ID(N'MyTripDB') IS NULL
BEGIN
    CREATE DATABASE MyTripDB;
END
GO

USE MyTripDB;
GO

-- Dọn dẹp bảng cũ theo đúng thứ tự phụ thuộc khóa ngoại (nếu chạy lại script)
IF OBJECT_ID(N'dbo.TripAuditLogs', N'U') IS NOT NULL DROP TABLE dbo.TripAuditLogs;
IF OBJECT_ID(N'dbo.TripMemories', N'U') IS NOT NULL DROP TABLE dbo.TripMemories;
IF OBJECT_ID(N'dbo.TripNotes', N'U') IS NOT NULL DROP TABLE dbo.TripNotes;
IF OBJECT_ID(N'dbo.TripPackingItems', N'U') IS NOT NULL DROP TABLE dbo.TripPackingItems;
IF OBJECT_ID(N'dbo.TripExpenses', N'U') IS NOT NULL DROP TABLE dbo.TripExpenses;
IF OBJECT_ID(N'dbo.TripStops', N'U') IS NOT NULL DROP TABLE dbo.TripStops;
IF OBJECT_ID(N'dbo.Trips', N'U') IS NOT NULL DROP TABLE dbo.Trips;
IF OBJECT_ID(N'dbo.UserFavoritePlaces', N'U') IS NOT NULL DROP TABLE dbo.UserFavoritePlaces;
IF OBJECT_ID(N'dbo.PackingTemplates', N'U') IS NOT NULL DROP TABLE dbo.PackingTemplates;
IF OBJECT_ID(N'dbo.Places', N'U') IS NOT NULL DROP TABLE dbo.Places;
IF OBJECT_ID(N'dbo.Users', N'U') IS NOT NULL DROP TABLE dbo.Users;
GO

-- ============================================================================
-- 1. BẢNG USERS (Tài khoản người dùng & cài đặt cá nhân)
-- ============================================================================
CREATE TABLE dbo.Users (
    user_id       INT IDENTITY(1,1) NOT NULL,
    full_name     NVARCHAR(120)     NOT NULL,
    email         NVARCHAR(150)     NOT NULL,
    password_hash NVARCHAR(255)     NOT NULL,
    avatar_url    NVARCHAR(500)     NULL,
    is_dark_mode  BIT               NOT NULL CONSTRAINT DF_Users_DarkMode DEFAULT (0),
    is_active     BIT               NOT NULL CONSTRAINT DF_Users_Active DEFAULT (1),
    created_at    DATETIME2(0)      NOT NULL CONSTRAINT DF_Users_CreatedAt DEFAULT (SYSUTCDATETIME()),
    updated_at    DATETIME2(0)      NOT NULL CONSTRAINT DF_Users_UpdatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_Users PRIMARY KEY CLUSTERED (user_id),
    CONSTRAINT UQ_Users_Email UNIQUE (email)
);
GO

-- ============================================================================
-- 2. BẢNG PLACES (Danh mục địa điểm du lịch)
--    Lưu image_key dạng chuỗi (vd: 'img_banahills') thay vì Int R.drawable
-- ============================================================================
CREATE TABLE dbo.Places (
    place_id      VARCHAR(50)       NOT NULL,
    name          NVARCHAR(150)     NOT NULL,
    city          NVARCHAR(100)     NOT NULL,
    category      NVARCHAR(50)      NOT NULL,
    image_key     VARCHAR(100)      NOT NULL CONSTRAINT DF_Places_ImageKey DEFAULT ('img_danang'),
    image_url     NVARCHAR(500)     NULL,
    rating        DECIMAL(2,1)      NOT NULL CONSTRAINT DF_Places_Rating DEFAULT (4.5),
    x_ratio       DECIMAL(5,4)      NOT NULL CONSTRAINT DF_Places_XRatio DEFAULT (0.0000),
    y_ratio       DECIMAL(5,4)      NOT NULL CONSTRAINT DF_Places_YRatio DEFAULT (0.0000),
    latitude      DECIMAL(9,6)      NULL,
    longitude     DECIMAL(9,6)      NULL,
    description   NVARCHAR(1000)    NOT NULL,
    created_at    DATETIME2(0)      NOT NULL CONSTRAINT DF_Places_CreatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_Places PRIMARY KEY CLUSTERED (place_id),
    CONSTRAINT CK_Places_Category CHECK (category IN (N'Thăm quan', N'Biển', N'Ăn uống', N'Lưu trú')),
    CONSTRAINT CK_Places_Rating CHECK (rating >= 0.0 AND rating <= 5.0),
    CONSTRAINT CK_Places_XRatio CHECK (x_ratio >= 0.0 AND x_ratio <= 1.0),
    CONSTRAINT CK_Places_YRatio CHECK (y_ratio >= 0.0 AND y_ratio <= 1.0)
);
GO

-- ============================================================================
-- 3. BẢNG USER_FAVORITE_PLACES (Địa điểm yêu thích theo từng người dùng - N:N)
-- ============================================================================
CREATE TABLE dbo.UserFavoritePlaces (
    user_id       INT               NOT NULL,
    place_id      VARCHAR(50)       NOT NULL,
    created_at    DATETIME2(0)      NOT NULL CONSTRAINT DF_UserFav_CreatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_UserFavoritePlaces PRIMARY KEY CLUSTERED (user_id, place_id),
    CONSTRAINT FK_UserFav_Users FOREIGN KEY (user_id)
        REFERENCES dbo.Users(user_id) ON DELETE CASCADE,
    CONSTRAINT FK_UserFav_Places FOREIGN KEY (place_id)
        REFERENCES dbo.Places(place_id) ON DELETE CASCADE
);
GO

-- ============================================================================
-- 4. BẢNG PACKING_TEMPLATES (Mẫu vật dụng mặc định theo loại hình chuyến đi)
-- ============================================================================
CREATE TABLE dbo.PackingTemplates (
    template_id   INT IDENTITY(1,1) NOT NULL,
    trip_kind     NVARCHAR(50)      NOT NULL, -- N'Chung', N'Biển', N'Núi', N'Thành phố'
    category      NVARCHAR(50)      NOT NULL,
    title         NVARCHAR(200)     NOT NULL,

    CONSTRAINT PK_PackingTemplates PRIMARY KEY CLUSTERED (template_id),
    CONSTRAINT CK_PackingTemplates_Kind CHECK (trip_kind IN (N'Chung', N'Biển', N'Núi', N'Thành phố')),
    CONSTRAINT CK_PackingTemplates_Category CHECK (category IN (N'Giấy tờ', N'Quần áo', N'Đồ cá nhân', N'Điện tử'))
);
GO

-- ============================================================================
-- 5. BẢNG TRIPS (Chuyến đi)
--    total_spent được Trigger tự động đồng bộ từ TripExpenses
-- ============================================================================
CREATE TABLE dbo.Trips (
    trip_id         INT IDENTITY(1,1) NOT NULL,
    user_id         INT               NOT NULL,
    name            NVARCHAR(200)     NOT NULL,
    cover_image_key VARCHAR(100)      NOT NULL CONSTRAINT DF_Trips_CoverKey DEFAULT ('img_danang'),
    cover_image_url NVARCHAR(500)     NULL,
    start_date      DATE              NOT NULL,
    days            INT               NOT NULL,
    budget          BIGINT            NOT NULL,
    total_spent     BIGINT            NOT NULL CONSTRAINT DF_Trips_TotalSpent DEFAULT (0),
    companion       NVARCHAR(50)      NOT NULL CONSTRAINT DF_Trips_Companion DEFAULT (N'Cặp đôi'),
    trip_kind       NVARCHAR(50)      NOT NULL CONSTRAINT DF_Trips_Kind DEFAULT (N'Biển'),
    created_at      DATETIME2(0)      NOT NULL CONSTRAINT DF_Trips_CreatedAt DEFAULT (SYSUTCDATETIME()),
    updated_at      DATETIME2(0)      NOT NULL CONSTRAINT DF_Trips_UpdatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_Trips PRIMARY KEY CLUSTERED (trip_id),
    CONSTRAINT FK_Trips_Users FOREIGN KEY (user_id)
        REFERENCES dbo.Users(user_id) ON DELETE CASCADE,
    CONSTRAINT CK_Trips_Days CHECK (days BETWEEN 1 AND 14),
    CONSTRAINT CK_Trips_Budget CHECK (budget >= 0),
    CONSTRAINT CK_Trips_TotalSpent CHECK (total_spent >= 0),
    CONSTRAINT CK_Trips_Companion CHECK (companion IN (N'Một mình', N'Cặp đôi', N'Gia đình', N'Bạn bè')),
    CONSTRAINT CK_Trips_Kind CHECK (trip_kind IN (N'Biển', N'Núi', N'Thành phố'))
);
GO

-- ============================================================================
-- 6. BẢNG TRIP_STOPS (Lịch trình điểm dừng theo từng ngày)
-- ============================================================================
CREATE TABLE dbo.TripStops (
    stop_id       INT IDENTITY(1,1) NOT NULL,
    trip_id       INT               NOT NULL,
    day_number    INT               NOT NULL, -- 1..Trips.days
    place_id      VARCHAR(50)       NOT NULL,
    sort_order    INT               NOT NULL CONSTRAINT DF_TripStops_Order DEFAULT (1),
    note          NVARCHAR(300)     NULL,
    created_at    DATETIME2(0)      NOT NULL CONSTRAINT DF_TripStops_CreatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_TripStops PRIMARY KEY CLUSTERED (stop_id),
    CONSTRAINT FK_TripStops_Trips FOREIGN KEY (trip_id)
        REFERENCES dbo.Trips(trip_id) ON DELETE CASCADE,
    CONSTRAINT FK_TripStops_Places FOREIGN KEY (place_id)
        REFERENCES dbo.Places(place_id) ON DELETE CASCADE,
    CONSTRAINT CK_TripStops_DayNumber CHECK (day_number >= 1),
    CONSTRAINT UQ_TripStops_TripDayPlace UNIQUE (trip_id, day_number, place_id)
);
GO

-- ============================================================================
-- 7. BẢNG TRIP_EXPENSES (Chi phí chuyến đi)
-- ============================================================================
CREATE TABLE dbo.TripExpenses (
    expense_id    INT IDENTITY(1,1) NOT NULL,
    trip_id       INT               NOT NULL,
    name          NVARCHAR(200)     NOT NULL,
    amount        BIGINT            NOT NULL,
    category      NVARCHAR(50)      NOT NULL,
    expense_date  DATE              NOT NULL CONSTRAINT DF_TripExpenses_Date DEFAULT (CAST(GETDATE() AS DATE)),
    created_at    DATETIME2(0)      NOT NULL CONSTRAINT DF_TripExpenses_CreatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_TripExpenses PRIMARY KEY CLUSTERED (expense_id),
    CONSTRAINT FK_TripExpenses_Trips FOREIGN KEY (trip_id)
        REFERENCES dbo.Trips(trip_id) ON DELETE CASCADE,
    CONSTRAINT CK_TripExpenses_Amount CHECK (amount > 0),
    CONSTRAINT CK_TripExpenses_Category CHECK (
        category IN (N'Ăn uống', N'Di chuyển', N'Lưu trú', N'Vé & tham quan', N'Khác')
    )
);
GO

-- ============================================================================
-- 8. BẢNG TRIP_PACKING_ITEMS (Checklist vật dụng chuyến đi)
-- ============================================================================
CREATE TABLE dbo.TripPackingItems (
    packing_id    INT IDENTITY(1,1) NOT NULL,
    trip_id       INT               NOT NULL,
    category      NVARCHAR(50)      NOT NULL CONSTRAINT DF_TripPacking_Category DEFAULT (N'Đồ cá nhân'),
    title         NVARCHAR(200)     NOT NULL,
    is_checked    BIT               NOT NULL CONSTRAINT DF_TripPacking_Checked DEFAULT (0),
    created_at    DATETIME2(0)      NOT NULL CONSTRAINT DF_TripPacking_CreatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_TripPackingItems PRIMARY KEY CLUSTERED (packing_id),
    CONSTRAINT FK_TripPackingItems_Trips FOREIGN KEY (trip_id)
        REFERENCES dbo.Trips(trip_id) ON DELETE CASCADE,
    CONSTRAINT CK_TripPackingItems_Category CHECK (
        category IN (N'Giấy tờ', N'Quần áo', N'Đồ cá nhân', N'Điện tử')
    )
);
GO

-- ============================================================================
-- 9. BẢNG TRIP_NOTES (Nhật ký / Ghi chú chuyến đi)
-- ============================================================================
CREATE TABLE dbo.TripNotes (
    note_id       INT IDENTITY(1,1) NOT NULL,
    trip_id       INT               NOT NULL,
    content       NVARCHAR(MAX)     NOT NULL,
    note_date     DATE              NOT NULL CONSTRAINT DF_TripNotes_Date DEFAULT (CAST(GETDATE() AS DATE)),
    created_at    DATETIME2(0)      NOT NULL CONSTRAINT DF_TripNotes_CreatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_TripNotes PRIMARY KEY CLUSTERED (note_id),
    CONSTRAINT FK_TripNotes_Trips FOREIGN KEY (trip_id)
        REFERENCES dbo.Trips(trip_id) ON DELETE CASCADE
);
GO

-- ============================================================================
-- 10. BẢNG TRIP_MEMORIES (Ảnh kỷ niệm: ảnh mẫu, upload hoặc URL)
-- ============================================================================
CREATE TABLE dbo.TripMemories (
    memory_id     INT IDENTITY(1,1) NOT NULL,
    trip_id       INT               NOT NULL,
    source_type   VARCHAR(20)       NOT NULL CONSTRAINT DF_TripMemories_Type DEFAULT ('SAMPLE'),
    image_key     VARCHAR(100)      NULL,
    image_uri     NVARCHAR(1000)    NULL,
    caption       NVARCHAR(300)     NULL,
    created_at    DATETIME2(0)      NOT NULL CONSTRAINT DF_TripMemories_CreatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_TripMemories PRIMARY KEY CLUSTERED (memory_id),
    CONSTRAINT FK_TripMemories_Trips FOREIGN KEY (trip_id)
        REFERENCES dbo.Trips(trip_id) ON DELETE CASCADE,
    CONSTRAINT CK_TripMemories_SourceType CHECK (source_type IN ('SAMPLE', 'UPLOAD', 'URL')),
    CONSTRAINT CK_TripMemories_HasMedia CHECK (image_key IS NOT NULL OR image_uri IS NOT NULL)
);
GO

-- ============================================================================
-- 11. BẢNG TRIP_AUDIT_LOGS (Nhật ký sự kiện hệ thống & cảnh báo vượt ngân sách)
-- ============================================================================
CREATE TABLE dbo.TripAuditLogs (
    log_id        BIGINT IDENTITY(1,1) NOT NULL,
    trip_id       INT                  NULL,
    user_id       INT                  NULL,
    action_type   VARCHAR(40)          NOT NULL, -- CREATE_TRIP, DELETE_TRIP, OVER_BUDGET, TRIM_STOPS...
    detail        NVARCHAR(500)        NOT NULL,
    created_at    DATETIME2(0)         NOT NULL CONSTRAINT DF_TripAuditLogs_CreatedAt DEFAULT (SYSUTCDATETIME()),

    CONSTRAINT PK_TripAuditLogs PRIMARY KEY CLUSTERED (log_id)
);
GO

-- ============================================================================
-- INDEXES TỐI ƯU TRUY VẤN
-- ============================================================================
CREATE NONCLUSTERED INDEX IX_Places_Category_City ON dbo.Places (category, city);
CREATE NONCLUSTERED INDEX IX_Trips_User_StartDate ON dbo.Trips (user_id, start_date DESC);
CREATE NONCLUSTERED INDEX IX_TripStops_Trip_Day ON dbo.TripStops (trip_id, day_number, sort_order);
CREATE NONCLUSTERED INDEX IX_TripExpenses_Trip_Cat ON dbo.TripExpenses (trip_id, category);
CREATE NONCLUSTERED INDEX IX_TripPacking_Trip_Cat ON dbo.TripPackingItems (trip_id, category);
CREATE NONCLUSTERED INDEX IX_TripNotes_Trip_Date ON dbo.TripNotes (trip_id, note_date DESC);
CREATE NONCLUSTERED INDEX IX_TripMemories_Trip ON dbo.TripMemories (trip_id, created_at DESC);
CREATE NONCLUSTERED INDEX IX_TripAuditLogs_Trip ON dbo.TripAuditLogs (trip_id, created_at DESC);
GO

PRINT N'✅ Khởi tạo thành công Schema MyTripDB (11 bảng + Indexes).';
GO
