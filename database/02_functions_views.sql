-- ============================================================================
-- MyTrip Database - SQL Server (T-SQL)
-- File: 02_functions_views.sql
-- Mô tả: Các hàm (Scalar & Table-Valued Functions) và Views tổng hợp dữ liệu
--        phục vụ Home, Trips, Map, TripDetail và Profile.
-- ============================================================================

USE MyTripDB;
GO

-- ============================================================================
-- 1. SCALAR FUNCTION: fn_GetTripEndDate
--    Tính ngày kết thúc chuyến đi (start_date + days - 1)
-- ============================================================================
CREATE OR ALTER FUNCTION dbo.fn_GetTripEndDate (
    @start_date DATE,
    @days       INT
)
RETURNS DATE
AS
BEGIN
    DECLARE @safeDays INT = CASE WHEN @days < 1 THEN 1 ELSE @days END;
    RETURN DATEADD(DAY, @safeDays - 1, @start_date);
END;
GO

-- ============================================================================
-- 2. SCALAR FUNCTION: fn_GetTripStatus
--    Trả về trạng thái chuyến đi theo ngày hiện tại:
--    N'Sắp đi' | N'Đang đi' | N'Đã đi'
-- ============================================================================
CREATE OR ALTER FUNCTION dbo.fn_GetTripStatus (
    @start_date DATE,
    @days       INT
)
RETURNS NVARCHAR(20)
AS
BEGIN
    DECLARE @today DATE = CAST(GETDATE() AS DATE);
    DECLARE @end_date DATE = dbo.fn_GetTripEndDate(@start_date, @days);

    RETURN CASE
        WHEN @today < @start_date THEN N'Sắp đi'
        WHEN @today <= @end_date  THEN N'Đang đi'
        ELSE N'Đã đi'
    END;
END;
GO

-- ============================================================================
-- 3. SCALAR FUNCTION: fn_GetBudgetUsagePercent
--    Tính phần trăm ngân sách đã chi tiêu của một chuyến đi
-- ============================================================================
CREATE OR ALTER FUNCTION dbo.fn_GetBudgetUsagePercent (
    @trip_id INT
)
RETURNS INT
AS
BEGIN
    DECLARE @budget BIGINT, @spent BIGINT;
    SELECT @budget = budget, @spent = total_spent
    FROM dbo.Trips
    WHERE trip_id = @trip_id;

    IF @budget IS NULL OR @budget <= 0 RETURN 0;
    RETURN CAST((@spent * 100) / @budget AS INT);
END;
GO

-- ============================================================================
-- 4. INLINE TVF: fn_GetExpenseBreakdown
--    Phân tích chi phí theo đủ 5 danh mục chuẩn của app MyTrip kèm tỷ lệ %
-- ============================================================================
CREATE OR ALTER FUNCTION dbo.fn_GetExpenseBreakdown (
    @trip_id INT
)
RETURNS TABLE
AS
RETURN
(
    WITH Categories AS (
        SELECT N'Ăn uống'        AS category, 1 AS sort_idx UNION ALL
        SELECT N'Di chuyển',                  2 UNION ALL
        SELECT N'Lưu trú',                    3 UNION ALL
        SELECT N'Vé & tham quan',             4 UNION ALL
        SELECT N'Khác',                       5
    ),
    TotalTrip AS (
        SELECT ISNULL(SUM(amount), 0) AS grand_total
        FROM dbo.TripExpenses
        WHERE trip_id = @trip_id
    )
    SELECT
        c.category,
        c.sort_idx,
        ISNULL(SUM(e.amount), 0) AS total_amount,
        CASE
            WHEN t.grand_total > 0
                THEN CAST((ISNULL(SUM(e.amount), 0) * 100) / t.grand_total AS INT)
            ELSE 0
        END AS percent_of_spent
    FROM Categories c
    CROSS JOIN TotalTrip t
    LEFT JOIN dbo.TripExpenses e
        ON e.trip_id = @trip_id AND e.category = c.category
    GROUP BY c.category, c.sort_idx, t.grand_total
);
GO

-- ============================================================================
-- 5. INLINE TVF: fn_GetUserStats
--    Thống kê tổng hợp cho màn hình ProfileFragment
-- ============================================================================
CREATE OR ALTER FUNCTION dbo.fn_GetUserStats (
    @user_id INT
)
RETURNS TABLE
AS
RETURN
(
    SELECT
        u.user_id,
        u.full_name,
        u.email,
        u.is_dark_mode,
        (SELECT COUNT(*) FROM dbo.Trips t WHERE t.user_id = u.user_id) AS total_trips,
        (SELECT COUNT(*) FROM dbo.UserFavoritePlaces f WHERE f.user_id = u.user_id) AS total_favorites,
        ISNULL((SELECT SUM(t.total_spent) FROM dbo.Trips t WHERE t.user_id = u.user_id), 0) AS total_spent,
        (SELECT COUNT(*) FROM dbo.Trips t WHERE t.user_id = u.user_id AND dbo.fn_GetTripStatus(t.start_date, t.days) = N'Sắp đi') AS upcoming_trips,
        (SELECT COUNT(*) FROM dbo.Trips t WHERE t.user_id = u.user_id AND dbo.fn_GetTripStatus(t.start_date, t.days) = N'Đang đi') AS ongoing_trips,
        (SELECT COUNT(*) FROM dbo.Trips t WHERE t.user_id = u.user_id AND dbo.fn_GetTripStatus(t.start_date, t.days) = N'Đã đi') AS past_trips
    FROM dbo.Users u
    WHERE u.user_id = @user_id
);
GO

-- ============================================================================
-- 6. VIEW: vw_TripSummary
--    Tổng hợp đầy đủ thông tin chuyến đi (trạng thái, ngày kết thúc, chi phí,
--    tiến độ checklist, số điểm dừng) cho HomeFragment, TripsFragment, TripDetail
-- ============================================================================
CREATE OR ALTER VIEW dbo.vw_TripSummary
AS
SELECT
    t.trip_id,
    t.user_id,
    t.name,
    t.cover_image_key,
    t.cover_image_url,
    t.start_date,
    dbo.fn_GetTripEndDate(t.start_date, t.days) AS end_date,
    t.days,
    CASE WHEN t.days > 1 THEN t.days - 1 ELSE 0 END AS nights,
    t.budget,
    t.total_spent,
    (t.budget - t.total_spent) AS remaining_budget,
    CASE
        WHEN t.budget > 0 THEN CAST((t.total_spent * 100) / t.budget AS INT)
        ELSE 0
    END AS spent_percent,
    CAST(CASE WHEN t.total_spent > t.budget THEN 1 ELSE 0 END AS BIT) AS is_over_budget,
    t.companion,
    t.trip_kind,
    dbo.fn_GetTripStatus(t.start_date, t.days) AS trip_status,
    ISNULL(s.stop_count, 0) AS stop_count,
    ISNULL(p.checked_count, 0) AS packing_checked_count,
    ISNULL(p.total_count, 0) AS packing_total_count,
    t.created_at,
    t.updated_at
FROM dbo.Trips t
LEFT JOIN (
    SELECT trip_id, COUNT(*) AS stop_count
    FROM dbo.TripStops
    GROUP BY trip_id
) s ON s.trip_id = t.trip_id
LEFT JOIN (
    SELECT
        trip_id,
        SUM(CASE WHEN is_checked = 1 THEN 1 ELSE 0 END) AS checked_count,
        COUNT(*) AS total_count
    FROM dbo.TripPackingItems
    GROUP BY trip_id
) p ON p.trip_id = t.trip_id;
GO

-- ============================================================================
-- 7. VIEW: vw_MapPlaces
--    Các địa điểm có tọa độ hiển thị trên MapFragment
-- ============================================================================
CREATE OR ALTER VIEW dbo.vw_MapPlaces
AS
SELECT
    place_id,
    name,
    city,
    category,
    image_key,
    image_url,
    rating,
    x_ratio,
    y_ratio,
    latitude,
    longitude,
    description
FROM dbo.Places
WHERE x_ratio > 0 AND y_ratio > 0;
GO

PRINT N'✅ Khởi tạo thành công Functions & Views.';
GO
