const { sql, getPool } = require('../config/db');

async function searchHome(userId, query = null) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('user_id', sql.Int, userId)
    .input('query', sql.NVarChar(150), query)
    .execute('dbo.sp_SearchHome');

  return {
    trips: result.recordsets[0] || [],
    places: result.recordsets[1] || []
  };
}

async function getPlacesForUser(userId, { category = null, search = null, onlyFavorites = false } = {}) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('user_id', sql.Int, userId)
    .input('category', sql.NVarChar(50), category)
    .input('search', sql.NVarChar(150), search)
    .input('only_favorites', sql.Bit, onlyFavorites ? 1 : 0)
    .execute('dbo.sp_GetPlacesForUser');
  return result.recordset;
}

async function toggleFavoritePlace(userId, placeId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('user_id', sql.Int, userId)
    .input('place_id', sql.VarChar(50), placeId)
    .execute('dbo.sp_ToggleFavoritePlace');
  return result.recordset[0];
}

async function getMapPlacesForTrip(userId, tripId = null) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('user_id', sql.Int, userId)
    .input('trip_id', sql.Int, tripId)
    .execute('dbo.sp_GetMapPlacesForTrip');
  return result.recordset;
}

async function upsertPlace(place) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('place_id', sql.VarChar(50), place.placeId)
    .input('name', sql.NVarChar(150), place.name)
    .input('city', sql.NVarChar(100), place.city || 'Việt Nam')
    .input('category', sql.NVarChar(50), place.category || 'Thăm quan')
    .input('image_key', sql.VarChar(100), place.imageKey || 'img_danang')
    .input('image_url', sql.NVarChar(500), place.imageUrl || null)
    .input('rating', sql.Decimal(2, 1), place.rating ?? 4.5)
    .input('latitude', sql.Decimal(9, 6), place.latitude ?? null)
    .input('longitude', sql.Decimal(9, 6), place.longitude ?? null)
    .input('description', sql.NVarChar(1000), place.description || '')
    .execute('dbo.sp_UpsertPlace');
  return result.recordset[0];
}

module.exports = {
  searchHome,
  getPlacesForUser,
  toggleFavoritePlace,
  getMapPlacesForTrip,
  upsertPlace
};
