# Cơ sở dữ liệu MyTripDB (SQL Server / T-SQL)

Bộ script SQL chuẩn hóa (3NF) đáp ứng đầy đủ toàn bộ chức năng của ứng dụng Android **MyTrip**, khắc phục các hạn chế của Room cục bộ (lưu `R.drawable` dạng số nguyên, nhúng JSON không có ID con, chưa hỗ trợ nhiều người dùng).

## 1. Thứ tự chạy Script trong SSMS / Azure Data Studio

Chạy lần lượt 5 file sau:
1. `01_schema.sql` — Tạo DB `MyTripDB`, 11 bảng, khóa chính/ngoại, ràng buộc `CHECK`/`UNIQUE` và Indexes.
2. `02_functions_views.sql` — Tạo 5 Functions (3 Scalar, 2 Inline TVF) và 2 Views.
3. `03_triggers.sql` — Tạo 5 Triggers tự động xử lý nghiệp vụ và toàn vẹn dữ liệu.
4. `04_procedures.sql` — Tạo 22 Stored Procedures cho toàn bộ luồng app.
5. `05_seed_data.sql` — Nạp 10 địa điểm, mẫu checklist, tài khoản demo (`demo@mytrip.vn` / `123456`) và 3 chuyến đi mẫu.

> **Lưu ý:** Có thể chạy nhanh bằng `sqlcmd`:
> ```powershell
> sqlcmd -S localhost -E -i database\01_schema.sql
> sqlcmd -S localhost -E -i database\02_functions_views.sql
> sqlcmd -S localhost -E -i database\03_triggers.sql
> sqlcmd -S localhost -E -i database\04_procedures.sql
> sqlcmd -S localhost -E -i database\05_seed_data.sql
> ```

## 2. Sơ đồ quan hệ thực thể (ERD)

```mermaid
erDiagram
    Users ||--o{ Trips : owns
    Users ||--o{ UserFavoritePlaces : marks
    Places ||--o{ UserFavoritePlaces : favorited_by
    Trips ||--o{ TripStops : schedules
    Places ||--o{ TripStops : visited_in
    Trips ||--o{ TripExpenses : has
    Trips ||--o{ TripPackingItems : packs
    Trips ||--o{ TripNotes : records
    Trips ||--o{ TripMemories : stores
    Trips ||--o{ TripAuditLogs : logs

    Users {
        int user_id PK
        nvarchar full_name
        nvarchar email UK
        nvarchar password_hash
        bit is_dark_mode
    }
    Places {
        varchar place_id PK
        nvarchar name
        nvarchar city
        nvarchar category
        varchar image_key
        decimal rating
        decimal x_ratio
        decimal y_ratio
    }
    Trips {
        int trip_id PK
        int user_id FK
        nvarchar name
        varchar cover_image_key
        date start_date
        int days
        bigint budget
        bigint total_spent
        nvarchar companion
        nvarchar trip_kind
    }
    TripStops {
        int stop_id PK
        int trip_id FK
        int day_number
        varchar place_id FK
        int sort_order
    }
    TripExpenses {
        int expense_id PK
        int trip_id FK
        nvarchar name
        bigint amount
        nvarchar category
        date expense_date
    }
    TripPackingItems {
        int packing_id PK
        int trip_id FK
        nvarchar category
        nvarchar title
        bit is_checked
    }
    TripNotes {
        int note_id PK
        int trip_id FK
        nvarchar content
        date note_date
    }
    TripMemories {
        int memory_id PK
        int trip_id FK
        varchar source_type
        varchar image_key
        nvarchar image_uri
    }
```

## 3. Tóm tắt Functions, Views, Triggers & Stored Procedures

| Loại | Tên đối tượng | Chức năng chính |
|---|---|---|
| **Function** | `fn_GetTripEndDate`, `fn_GetTripStatus` | Tính ngày kết thúc & trạng thái (`Sắp đi` / `Đang đi` / `Đã đi`) |
| **Function** | `fn_GetBudgetUsagePercent` | Tính % ngân sách đã chi |
| **TVF** | `fn_GetExpenseBreakdown` | Phân tích chi tiêu theo đủ 5 danh mục + % |
| **TVF** | `fn_GetUserStats` | Thống kê cho màn hình `ProfileFragment` |
| **View** | `vw_TripSummary`, `vw_MapPlaces` | Tổng hợp chuyến đi & lọc địa điểm có tọa độ bản đồ |
| **Trigger** | `trg_TripExpenses_SyncTotalSpent` | Tự đồng bộ `Trips.total_spent` và ghi cảnh báo `OVER_BUDGET` |
| **Trigger** | `trg_TripStops_ValidateDay` | Chặn thêm điểm dừng có `day_number > Trips.days` |
| **Trigger** | `trg_Trips_UpdatedAt_And_TrimStops` | Cập nhật `updated_at` & tự cắt điểm dừng thừa khi giảm `days` |
| **Trigger** | `trg_Trips_Audit`, `trg_Users_UpdatedAt` | Ghi lịch sử tạo/xóa chuyến đi và cập nhật timestamp |
| **Procedures** | 22 `sp_*` | Phủ toàn bộ Auth, Home, Places, Map, Favorites, Trips, Stops, Expenses, Packing, Notes, Memories, Reset Sample Data |
