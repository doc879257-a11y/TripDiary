const { sql, getPool } = require('../config/db');

async function getTripsByUser(userId, status = 'Tất cả') {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('user_id', sql.Int, userId)
    .input('status', sql.NVarChar(20), status)
    .execute('dbo.sp_GetTripsByUser');
  return result.recordset;
}

async function createTrip(userId, data) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('user_id', sql.Int, userId)
    .input('name', sql.NVarChar(200), data.name)
    .input('cover_image_key', sql.VarChar(100), data.coverImageKey || 'img_danang')
    .input('cover_image_url', sql.NVarChar(500), data.coverImageUrl || null)
    .input('start_date', sql.Date, data.startDate)
    .input('days', sql.Int, data.days)
    .input('budget', sql.BigInt, data.budget)
    .input('companion', sql.NVarChar(50), data.companion || 'Cặp đôi')
    .input('trip_kind', sql.NVarChar(50), data.tripKind || 'Biển')
    .input('auto_generate_checklist', sql.Bit, data.autoGenerateChecklist !== false ? 1 : 0)
    .execute('dbo.sp_CreateTrip');
  return result.recordset[0];
}

async function updateTrip(tripId, userId, data) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('trip_id', sql.Int, tripId)
    .input('user_id', sql.Int, userId)
    .input('name', sql.NVarChar(200), data.name)
    .input('cover_image_key', sql.VarChar(100), data.coverImageKey)
    .input('cover_image_url', sql.NVarChar(500), data.coverImageUrl || null)
    .input('start_date', sql.Date, data.startDate)
    .input('days', sql.Int, data.days)
    .input('budget', sql.BigInt, data.budget)
    .input('companion', sql.NVarChar(50), data.companion)
    .input('trip_kind', sql.NVarChar(50), data.tripKind)
    .execute('dbo.sp_UpdateTrip');
  return result.recordset[0];
}

async function deleteTrip(tripId, userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('trip_id', sql.Int, tripId)
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_DeleteTrip');
  return result.recordset[0];
}

async function getTripDetail(tripId, userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('trip_id', sql.Int, tripId)
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_GetTripDetail');

  return {
    trip: result.recordsets[0]?.[0] || null,
    stops: result.recordsets[1] || [],
    expenses: result.recordsets[2] || [],
    expenseBreakdown: result.recordsets[3] || [],
    packingList: result.recordsets[4] || [],
    notes: result.recordsets[5] || [],
    memories: result.recordsets[6] || []
  };
}

// --- Stops ---
async function addTripStop(tripId, userId, { dayNumber, placeId, note = null }) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('trip_id', sql.Int, tripId)
    .input('user_id', sql.Int, userId)
    .input('day_number', sql.Int, dayNumber)
    .input('place_id', sql.VarChar(50), placeId)
    .input('note', sql.NVarChar(300), note)
    .execute('dbo.sp_AddTripStop');
  return result.recordset[0];
}

async function removeTripStop(stopId, userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('stop_id', sql.Int, stopId)
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_RemoveTripStop');
  return result.recordset[0];
}

// --- Expenses ---
async function addExpense(tripId, userId, { name, amount, category, expenseDate = null }) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('trip_id', sql.Int, tripId)
    .input('user_id', sql.Int, userId)
    .input('name', sql.NVarChar(200), name)
    .input('amount', sql.BigInt, amount)
    .input('category', sql.NVarChar(50), category)
    .input('expense_date', sql.Date, expenseDate)
    .execute('dbo.sp_AddExpense');
  return result.recordset[0];
}

async function removeExpense(expenseId, userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('expense_id', sql.Int, expenseId)
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_RemoveExpense');
  return result.recordset[0];
}

// --- Packing ---
async function addPackingItem(tripId, userId, { title, category = 'Đồ cá nhân' }) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('trip_id', sql.Int, tripId)
    .input('user_id', sql.Int, userId)
    .input('title', sql.NVarChar(200), title)
    .input('category', sql.NVarChar(50), category)
    .execute('dbo.sp_AddPackingItem');
  return result.recordset[0];
}

async function togglePackingItem(packingId, userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('packing_id', sql.Int, packingId)
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_TogglePackingItem');
  return result.recordset[0];
}

async function deletePackingItem(packingId, userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('packing_id', sql.Int, packingId)
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_DeletePackingItem');
  return result.recordset[0];
}

// --- Notes ---
async function addTripNote(tripId, userId, { content, noteDate = null }) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('trip_id', sql.Int, tripId)
    .input('user_id', sql.Int, userId)
    .input('content', sql.NVarChar(sql.MAX), content)
    .input('note_date', sql.Date, noteDate)
    .execute('dbo.sp_AddTripNote');
  return result.recordset[0];
}

async function removeTripNote(noteId, userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('note_id', sql.Int, noteId)
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_RemoveTripNote');
  return result.recordset[0];
}

// --- Memories ---
async function addTripMemory(tripId, userId, { sourceType = 'SAMPLE', imageKey = null, imageUri = null, caption = null }) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('trip_id', sql.Int, tripId)
    .input('user_id', sql.Int, userId)
    .input('source_type', sql.VarChar(20), sourceType)
    .input('image_key', sql.VarChar(100), imageKey)
    .input('image_uri', sql.NVarChar(1000), imageUri)
    .input('caption', sql.NVarChar(300), caption)
    .execute('dbo.sp_AddTripMemory');
  return result.recordset[0];
}

async function removeTripMemory(memoryId, userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('memory_id', sql.Int, memoryId)
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_RemoveTripMemory');
  return result.recordset[0];
}

module.exports = {
  getTripsByUser,
  createTrip,
  updateTrip,
  deleteTrip,
  getTripDetail,
  addTripStop,
  removeTripStop,
  addExpense,
  removeExpense,
  addPackingItem,
  togglePackingItem,
  deletePackingItem,
  addTripNote,
  removeTripNote,
  addTripMemory,
  removeTripMemory
};
