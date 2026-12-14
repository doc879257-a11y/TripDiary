# MyTrip Backend API (Node.js + Express + SQL Server)

Backend mẫu kết nối trực tiếp tới CSDL **MyTripDB** trên SQL Server thông qua gói `mssql`, gọi toàn bộ **22 Stored Procedures**, **Views** và **Functions** đã định nghĩa trong thư mục `../database/`.

## 1. Cài đặt & Chạy

```powershell
cd backend
cp .env.example .env
# Sửa DB_SERVER, DB_USER, DB_PASSWORD trong .env cho khớp SQL Server của bạn
npm install
npm run dev
```

## 2. Danh sách Endpoints chính

| Nhóm | Method & Path | Stored Procedure / Function gọi |
|---|---|---|
| **Auth** | `POST /api/auth/register` | `sp_RegisterUser` |
| **Auth** | `POST /api/auth/login` | `sp_GetUserByEmail`, `sp_GetUserProfile` |
| **Profile** | `GET /api/auth/profile` | `sp_GetUserProfile` (`fn_GetUserStats`) |
| **Profile** | `PATCH /api/auth/preferences` | `sp_UpdateUserPreferences` |
| **Profile** | `POST /api/auth/reset-sample-data` | `sp_ResetUserSampleData` |
| **Home** | `GET /api/places/home?q=...` | `sp_SearchHome` |
| **Places** | `GET /api/places?category=...&onlyFavorites=...` | `sp_GetPlacesForUser` |
| **Favorites** | `POST /api/places/:placeId/favorite` | `sp_ToggleFavoritePlace` |
| **Map** | `GET /api/places/map?tripId=...` | `sp_GetMapPlacesForTrip` (`vw_MapPlaces`) |
| **Trips** | `GET /api/trips?status=...` | `sp_GetTripsByUser` (`vw_TripSummary`) |
| **Trips** | `POST /api/trips` | `sp_CreateTrip` (tự sinh checklist) |
| **Trips** | `GET /api/trips/:tripId` | `sp_GetTripDetail` (7 ResultSets) |
| **Trips** | `PUT /api/trips/:tripId` | `sp_UpdateTrip` (trigger cắt stops dư) |
| **Trips** | `DELETE /api/trips/:tripId` | `sp_DeleteTrip` |
| **Stops** | `POST /api/trips/:tripId/stops` / `DELETE /api/trips/stops/:stopId` | `sp_AddTripStop`, `sp_RemoveTripStop` |
| **Expenses** | `POST /api/trips/:tripId/expenses` / `DELETE /api/trips/expenses/:expenseId` | `sp_AddExpense`, `sp_RemoveExpense` (trigger sync `total_spent`) |
| **Packing** | `POST /api/trips/:tripId/packing`, `PATCH /api/trips/packing/:packingId/toggle`, `DELETE /api/trips/packing/:packingId` | `sp_AddPackingItem`, `sp_TogglePackingItem`, `sp_DeletePackingItem` |
| **Notes** | `POST /api/trips/:tripId/notes`, `DELETE /api/trips/notes/:noteId` | `sp_AddTripNote`, `sp_RemoveTripNote` |
| **Memories** | `POST /api/trips/:tripId/memories`, `DELETE /api/trips/memories/:memoryId` | `sp_AddTripMemory`, `sp_RemoveTripMemory` |
