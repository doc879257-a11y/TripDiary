# TripDiary (MyTrip) – Ứng dụng Quản lý và Lưu giữ Hành trình Du lịch

Hệ thống gồm 3 thành phần chính:
- **`app/`**: Ứng dụng di động Android (Kotlin, XML + ViewBinding, Material Design 3, MVVM, Room, Retrofit/OkHttp, Coil, OSMDroid + OSRM, Photon/Nominatim + Wikimedia).
- **`backend/`**: Máy chủ REST API (Node.js + Express, xác thực JWT, mã hóa mật khẩu `bcryptjs`, kết nối SQL Server qua `mssql`).
- **`database/`**: Bộ script cơ sở dữ liệu Microsoft SQL Server (`MyTripDB`: 11 bảng, 5 hàm, 2 view, 5 trigger, 23 stored procedure và dữ liệu mẫu).

*(Lưu ý: Hệ thống là ứng dụng quản lý hành trình du lịch cá nhân nên không có phân hệ Admin riêng; toàn bộ dữ liệu được quản lý tập trung qua `backend/` và `database/`.)*

---

## 1. Yêu cầu môi trường
- **Android Studio** (khuyến nghị bản mới nhất, JDK 11+, Android SDK API 34–37).
- **Node.js** >= 18 và **npm**.
- **Microsoft SQL Server** (SQL Server 2019/2022 hoặc SQL Server Express) và **SQL Server Management Studio (SSMS)**.
- Máy ảo Android (Android Emulator) hoặc điện thoại Android thật (bật USB Debugging).

---

## 2. Hướng dẫn cài đặt và chạy hệ thống

### Bước 1: Khởi tạo cơ sở dữ liệu SQL Server (`database/`)
1. Mở **SQL Server Management Studio (SSMS)** và kết nối tới SQL Server.
2. Mở và chạy lần lượt **5 file SQL** trong thư mục `database/` theo đúng thứ tự:
   1. `database/01_schema.sql` – Tạo database `MyTripDB` và 11 bảng.
   2. `database/02_functions_views.sql` – Tạo 5 hàm và 2 view.
   3. `database/03_triggers.sql` – Tạo 5 trigger nghiệp vụ.
   4. `database/04_procedures.sql` – Tạo 23 stored procedure.
   5. `database/05_seed_data.sql` – Nạp dữ liệu mẫu ban đầu (tài khoản, địa điểm, mẫu checklist...).

### Bước 2: Cấu hình và chạy Backend API (`backend/`)
1. Mở terminal tại thư mục `backend/`:
   ```powershell
   cd backend
   npm install
   ```
2. Sao chép file `backend/.env.example` thành `backend/.env` và cập nhật thông tin SQL Server của máy bạn:
   ```env
   PORT=3000
   DB_SERVER=localhost
   DB_PORT=1433
   DB_DATABASE=MyTripDB
   DB_USER=sa
   DB_PASSWORD=mat_khau_sql_cua_ban
   DB_ENCRYPT=false
   DB_TRUST_SERVER_CERTIFICATE=true
   JWT_SECRET=mytrip_super_secret_key
   ```
3. Khởi chạy server Backend:
   ```powershell
   npm run dev
   ```
   Khi thành công, terminal hiển thị:
   - `Đã kết nối thành công tới SQL Server (MyTripDB).`
   - `MyTrip API đang chạy tại http://localhost:3000`

### Bước 3: Chạy ứng dụng Android (`app/`)
1. Mở thư mục gốc dự án bằng **Android Studio** và chờ **Gradle Sync** hoàn tất.
2. Cấu hình địa chỉ kết nối Backend trong `app/build.gradle.kts` (biến `API_BASE_URL`):
   - **Chạy trên Android Emulator:** giữ `http://10.0.2.2:3000/api/`
   - **Chạy trên điện thoại thật qua cáp USB:** đặt `http://127.0.0.1:3000/api/` và chạy lệnh chuyển tiếp cổng trong terminal:
     ```powershell
     adb reverse tcp:3000 tcp:3000
     ```
   - **Chạy trên điện thoại thật qua cùng mạng Wi-Fi:** đặt `http://<IP_LAN_MAY_TINH>:3000/api/` (mở cổng 3000 trên Windows Firewall).
3. Bấm **Run (▶)** trong Android Studio để cài đặt và chạy ứng dụng.

---

## 3. Tài khoản sử dụng
- Người dùng có thể bấm **Đăng ký** trực tiếp trên ứng dụng để tạo tài khoản mới (lưu vào SQL Server, tách biệt hoàn toàn dữ liệu từng tài khoản).
- Hoặc đăng nhập bằng tài khoản mẫu có trong `database/05_seed_data.sql`.

---

## 4. Các chức năng chính đã triển khai
- **Xác thực tài khoản**: Đăng ký, đăng nhập xác thực JWT với SQL Server, tự động xóa bộ nhớ đệm Room khi đăng xuất.
- **Khám phá & Tìm kiếm địa điểm trực tuyến**: Tìm kiếm địa điểm theo thời gian thực (Photon/Nominatim) kèm ảnh thực tế (Wikipedia/Wikimedia Commons), lưu địa điểm yêu thích.
- **Quản lý chuyến đi & Lịch trình**: Tạo, xem, sửa, xóa chuyến đi; lọc theo trạng thái (`Tất cả`, `Sắp đi`, `Đang đi`, `Đã đi`); thêm/xóa điểm dừng theo từng ngày; khóa chỉnh sửa đối với chuyến `Đã đi` và ngày trong quá khứ.
- **Checklist vật dụng**: Phân nhóm 4 danh mục (`Giấy tờ`, `Quần áo`, `Đồ cá nhân`, `Điện tử`), gợi ý nhanh, tính tiến độ hoàn thành.
- **Quản lý & Thống kê chi tiêu**: Ghi nhận khoản chi theo 5 hạng mục, tính tổng chi, ngân sách còn lại và cảnh báo vượt ngân sách.
- **Nhật ký & Kỷ niệm du lịch**: Viết nhật ký theo ngày; thêm ảnh kỷ niệm từ Thư viện hoặc chụp trực tiếp bằng Camera; xem lại toàn bộ ảnh kỷ niệm gom theo từng chuyến đi ở trang Cá nhân.
- **Bản đồ hành trình (mở rộng)**: Bản đồ OpenStreetMap (CartoDB Voyager), đánh số điểm dừng và vẽ tuyến đường di chuyển thực tế kèm quãng đường (km) và thời gian ước tính qua OSRM API.
- **Giao diện Tối (Dark Mode)**: Chuyển đổi Sáng/Tối đồng bộ toàn ứng dụng.
