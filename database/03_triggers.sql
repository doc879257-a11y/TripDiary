-- ============================================================================
-- MyTrip Database - SQL Server (T-SQL)
-- File: 03_triggers.sql
-- Mô tả: Các Trigger tự động đảm bảo toàn vẹn nghiệp vụ:
--   1. trg_TripExpenses_SyncTotalSpent: Tự đồng bộ Trips.total_spent & log vượt ngân sách
--   2. trg_TripStops_ValidateDay: Chặn thêm/sửa điểm dừng vượt quá số ngày chuyến đi
--   3. trg_Trips_UpdatedAt_And_TrimStops: Tự cập nhật updated_at & cắt điểm dừng dư khi giảm days
--   4. trg_Trips_Audit: Ghi nhận lịch sử tạo/xóa chuyến đi vào TripAuditLogs
--   5. trg_Users_UpdatedAt: Tự cập nhật updated_at cho bảng Users
-- ============================================================================

USE MyTripDB;
GO

-- ============================================================================
-- 1. TRIGGER: trg_TripExpenses_SyncTotalSpent
--    Mỗi khi thêm / sửa / xóa khoản chi trong TripExpenses:
--    - Tính lại chính xác Trips.total_spent (hỗ trợ xử lý nhiều dòng cùng lúc)
--    - Nếu total_spent > budget, ghi log cảnh báo OVER_BUDGET vào TripAuditLogs
-- ============================================================================
CREATE OR ALTER TRIGGER dbo.trg_TripExpenses_SyncTotalSpent
ON dbo.TripExpenses
AFTER INSERT, UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;

    DECLARE @AffectedTrips TABLE (trip_id INT PRIMARY KEY);

    INSERT INTO @AffectedTrips (trip_id)
    SELECT DISTINCT trip_id FROM inserted WHERE trip_id IS NOT NULL
    UNION
    SELECT DISTINCT trip_id FROM deleted WHERE trip_id IS NOT NULL;

    UPDATE t
    SET
        t.total_spent = ISNULL(agg.sum_amount, 0),
        t.updated_at  = SYSUTCDATETIME()
    FROM dbo.Trips t
    INNER JOIN @AffectedTrips a ON a.trip_id = t.trip_id
    OUTER APPLY (
        SELECT SUM(e.amount) AS sum_amount
        FROM dbo.TripExpenses e
        WHERE e.trip_id = t.trip_id
    ) agg;

    -- Ghi log cảnh báo nếu chuyến đi vượt ngân sách
    INSERT INTO dbo.TripAuditLogs (trip_id, user_id, action_type, detail)
    SELECT
        t.trip_id,
        t.user_id,
        'OVER_BUDGET',
        N'Chuyến đi "' + t.name + N'" đã vượt ngân sách ('
            + CAST(t.total_spent AS NVARCHAR(30)) + N' / '
            + CAST(t.budget AS NVARCHAR(30)) + N' VNĐ).'
    FROM dbo.Trips t
    INNER JOIN @AffectedTrips a ON a.trip_id = t.trip_id
    WHERE t.budget > 0 AND t.total_spent > t.budget;
END;
GO

-- ============================================================================
-- 2. TRIGGER: trg_TripStops_ValidateDay
--    Đảm bảo day_number của điểm dừng không vượt quá tổng số ngày (Trips.days)
-- ============================================================================
CREATE OR ALTER TRIGGER dbo.trg_TripStops_ValidateDay
ON dbo.TripStops
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    IF EXISTS (
        SELECT 1
        FROM inserted i
        INNER JOIN dbo.Trips t ON t.trip_id = i.trip_id
        WHERE i.day_number < 1 OR i.day_number > t.days
    )
    BEGIN
        ROLLBACK TRANSACTION;
        THROW 50001, N'Ngày lịch trình (day_number) không hợp lệ hoặc vượt quá số ngày của chuyến đi.', 1;
    END
END;
GO

-- ============================================================================
-- 3. TRIGGER: trg_Trips_UpdatedAt_And_TrimStops
--    Khi cập nhật bảng Trips:
--    - Tự động cập nhật cột updated_at
--    - Nếu người dùng giảm số ngày (days), tự động xóa các TripStops có day_number > days
--      và ghi log TRIM_STOPS
-- ============================================================================
CREATE OR ALTER TRIGGER dbo.trg_Trips_UpdatedAt_And_TrimStops
ON dbo.Trips
AFTER UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    -- Tránh đệ quy nếu chỉ có updated_at / total_spent đổi
    IF TRIGGER_NESTLEVEL() > 1 RETURN;

    UPDATE t
    SET t.updated_at = SYSUTCDATETIME()
    FROM dbo.Trips t
    INNER JOIN inserted i ON i.trip_id = t.trip_id;

    -- Xử lý khi số ngày bị giảm
    IF UPDATE(days)
    BEGIN
        DECLARE @Trimmed TABLE (trip_id INT, removed_count INT);

        INSERT INTO @Trimmed (trip_id, removed_count)
        SELECT i.trip_id, COUNT(s.stop_id)
        FROM inserted i
        INNER JOIN dbo.TripStops s ON s.trip_id = i.trip_id
        WHERE s.day_number > i.days
        GROUP BY i.trip_id;

        DELETE s
        FROM dbo.TripStops s
        INNER JOIN inserted i ON i.trip_id = s.trip_id
        WHERE s.day_number > i.days;

        INSERT INTO dbo.TripAuditLogs (trip_id, user_id, action_type, detail)
        SELECT
            i.trip_id,
            i.user_id,
            'TRIM_STOPS',
            N'Đã tự động cắt ' + CAST(tr.removed_count AS NVARCHAR(10))
                + N' điểm dừng do giảm số ngày chuyến đi xuống '
                + CAST(i.days AS NVARCHAR(10)) + N' ngày.'
        FROM inserted i
        INNER JOIN @Trimmed tr ON tr.trip_id = i.trip_id
        WHERE tr.removed_count > 0;
    END
END;
GO

-- ============================================================================
-- 4. TRIGGER: trg_Trips_Audit
--    Ghi lịch sử khi tạo mới hoặc xóa chuyến đi
-- ============================================================================
CREATE OR ALTER TRIGGER dbo.trg_Trips_Audit
ON dbo.Trips
AFTER INSERT, DELETE
AS
BEGIN
    SET NOCOUNT ON;

    INSERT INTO dbo.TripAuditLogs (trip_id, user_id, action_type, detail)
    SELECT
        i.trip_id,
        i.user_id,
        'CREATE_TRIP',
        N'Tạo mới chuyến đi "' + i.name + N'" (' + CAST(i.days AS NVARCHAR(10)) + N' ngày).'
    FROM inserted i;

    INSERT INTO dbo.TripAuditLogs (trip_id, user_id, action_type, detail)
    SELECT
        d.trip_id,
        d.user_id,
        'DELETE_TRIP',
        N'Đã xóa chuyến đi "' + d.name + N'".'
    FROM deleted d;
END;
GO

-- ============================================================================
-- 5. TRIGGER: trg_Users_UpdatedAt
-- ============================================================================
CREATE OR ALTER TRIGGER dbo.trg_Users_UpdatedAt
ON dbo.Users
AFTER UPDATE
AS
BEGIN
    SET NOCOUNT ON;
    IF TRIGGER_NESTLEVEL() > 1 RETURN;

    UPDATE u
    SET u.updated_at = SYSUTCDATETIME()
    FROM dbo.Users u
    INNER JOIN inserted i ON i.user_id = u.user_id;
END;
GO

PRINT N'✅ Khởi tạo thành công 5 Triggers.';
GO
