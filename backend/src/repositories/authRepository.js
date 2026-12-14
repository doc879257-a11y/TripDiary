const { sql, getPool } = require('../config/db');

async function registerUser({ fullName, email, passwordHash }) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('full_name', sql.NVarChar(120), fullName)
    .input('email', sql.NVarChar(150), email)
    .input('password_hash', sql.NVarChar(255), passwordHash)
    .execute('dbo.sp_RegisterUser');
  return result.recordset[0];
}

async function getUserByEmail(email) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('email', sql.NVarChar(150), email)
    .execute('dbo.sp_GetUserByEmail');
  return result.recordset[0] || null;
}

async function getUserProfile(userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_GetUserProfile');
  return result.recordset[0] || null;
}

async function updateUserPreferences(userId, { fullName = null, isDarkMode = null }) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('user_id', sql.Int, userId)
    .input('full_name', sql.NVarChar(120), fullName)
    .input('is_dark_mode', sql.Bit, isDarkMode)
    .execute('dbo.sp_UpdateUserPreferences');
  return result.recordset[0] || null;
}

async function resetUserSampleData(userId) {
  const pool = await getPool();
  const result = await pool
    .request()
    .input('user_id', sql.Int, userId)
    .execute('dbo.sp_ResetUserSampleData');
  return result.recordset[0];
}

module.exports = {
  registerUser,
  getUserByEmail,
  getUserProfile,
  updateUserPreferences,
  resetUserSampleData
};
