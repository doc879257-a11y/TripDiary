# 📋 KẾ HOẠCH TÁI CẤU TRÚC MYTRIP THEO MVVM + ROOM + JETPACK (`docs/TODO.md`)

## 🟢 PHA 1: XÂY DỰNG TẦNG MODEL, ROOM DATABASE, REPOSITORY & VIEWMODEL
- [x] Cấu hình KSP (`2.3.10`), Room (`2.8.4`), Lifecycle ViewModel/LiveData (`2.10.0`), Fragment KTX (`1.6.2`), Coroutines (`1.9.0`), Gson (`2.10.1`) & `viewBinding = true` trong `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`
- [x] Tạo Entities & TypeConverters (`model/PlaceEntity.kt`, `model/TripEntity.kt`, `model/Converters.kt`)
- [x] Tạo DAOs & Singleton RoomDatabase (`data/local/PlaceDao.kt`, `data/local/TripDao.kt`, `data/local/AppDatabase.kt`) với tự động seed 10 địa điểm & 3 chuyến đi mẫu trên `Dispatchers.IO`
- [x] Tạo Single Source of Truth Repository (`repository/TripRepository.kt`)
- [x] Tạo ViewModels & Factories (`viewmodel/MainViewModel.kt`, `viewmodel/MainViewModelFactory.kt`, `viewmodel/TripDetailViewModel.kt`, `viewmodel/TripDetailViewModelFactory.kt`)

## 🟡 PHA 2: CẬP NHẬT TẦNG UI THEO CHUẨN LIFECYCLE & LISTADAPTER
- [x] **Nhánh 1 (`frontend-developer`):** Nâng cấp Adapters sang `ListAdapter` + `DiffUtil` (`PlaceListAdapter`, `TripHorizontalAdapter`, `TripListAdapter`), `PlaceDetailBottomSheetFragment` (Fragment Result API), `MainActivity` (`supportFragmentManager.commit`), và 5 Fragments (`_binding` Backing Property, `by activityViewModels`, `viewLifecycleOwner`)
- [x] **Nhánh 2 (`backend-developer`):** Nâng cấp `SplashActivity`, `AuthActivity`, `CreateTripActivity`, `TripDetailActivity` kết nối Room Database qua `TripRepository` / `TripDetailViewModel` theo Reactive UDF (`ExpenseAdapter`, `PackingAdapter` dùng `ListAdapter` + `DiffUtil`)

## 🔵 PHA 3: KIỂM TRA BIÊN DỊCH KSP & BÀN GIAO
- [x] Chạy `./gradlew.bat assembleDebug` kiểm tra KSP Room compiler & biên dịch 100% (`BUILD SUCCESSFUL` - 0 lỗi, 0 cảnh báo sau khi thay thế các lời gọi deprecated `bundleOf` & `Locale(String, String)` trong `PlaceDetailBottomSheetFragment.kt`, `TripDetailActivity.kt`, `TripRepository.kt`)
- [x] Cập nhật hoàn tất `docs/TODO.md` và báo cáo nghiệm thu

### ✅ Danh sách các file chính đã kiểm định
- **Cấu hình Gradle & Manifest:** `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- **Model & Room Database (KSP verified: `AppDatabase_Impl.kt`, `PlaceDao_Impl.kt`, `TripDao_Impl.kt`):**
  - `app/src/main/java/com/example/mytrip/model/PlaceEntity.kt`
  - `app/src/main/java/com/example/mytrip/model/TripEntity.kt`
  - `app/src/main/java/com/example/mytrip/model/Converters.kt`
  - `app/src/main/java/com/example/mytrip/data/local/PlaceDao.kt`
  - `app/src/main/java/com/example/mytrip/data/local/TripDao.kt`
  - `app/src/main/java/com/example/mytrip/data/local/AppDatabase.kt`
- **Repository & ViewModel Layer:**
  - `app/src/main/java/com/example/mytrip/repository/TripRepository.kt`
  - `app/src/main/java/com/example/mytrip/viewmodel/MainViewModel.kt`
  - `app/src/main/java/com/example/mytrip/viewmodel/MainViewModelFactory.kt`
  - `app/src/main/java/com/example/mytrip/viewmodel/TripDetailViewModel.kt`
  - `app/src/main/java/com/example/mytrip/viewmodel/TripDetailViewModelFactory.kt`
- **Activities:**
  - `app/src/main/java/com/example/mytrip/SplashActivity.kt`
  - `app/src/main/java/com/example/mytrip/AuthActivity.kt`
  - `app/src/main/java/com/example/mytrip/MainActivity.kt`
  - `app/src/main/java/com/example/mytrip/CreateTripActivity.kt`
  - `app/src/main/java/com/example/mytrip/TripDetailActivity.kt`
- **Fragments & BottomSheet:**
  - `app/src/main/java/com/example/mytrip/HomeFragment.kt`
  - `app/src/main/java/com/example/mytrip/MapFragment.kt`
  - `app/src/main/java/com/example/mytrip/TripsFragment.kt`
  - `app/src/main/java/com/example/mytrip/FavFragment.kt`
  - `app/src/main/java/com/example/mytrip/ProfileFragment.kt`
  - `app/src/main/java/com/example/mytrip/PlaceDetailBottomSheetFragment.kt`
- **Adapters (`ListAdapter` + `DiffUtil`):**
  - `app/src/main/java/com/example/mytrip/adapter/PlaceListAdapter.kt`
  - `app/src/main/java/com/example/mytrip/adapter/TripHorizontalAdapter.kt`
  - `app/src/main/java/com/example/mytrip/adapter/TripListAdapter.kt`
  - `app/src/main/java/com/example/mytrip/adapter/ExpenseAdapter.kt`
  - `app/src/main/java/com/example/mytrip/adapter/PackingAdapter.kt`
- **ViewBinding & Resources:** 19 file layout XML trong `app/src/main/res/layout/` sinh thành công 19 lớp Binding qua `:app:dataBindingGenBaseClassesDebug`; APK đầu ra: `app/build/outputs/apk/debug/app-debug.apk`
