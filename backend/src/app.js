const express = require('express');
const cors = require('cors');
const authRoutes = require('./routes/authRoutes');
const placeRoutes = require('./routes/placeRoutes');
const tripRoutes = require('./routes/tripRoutes');
const googleRoutes = require('./routes/googleRoutes');

const app = express();

app.use(cors());
app.use(express.json());

app.get('/api/health', (_req, res) => {
  res.json({ status: 'ok', service: 'MyTrip Backend API (SQL Server)' });
});

app.use('/api/auth', authRoutes);
app.use('/api/places', placeRoutes);
app.use('/api/trips', tripRoutes);
app.use('/api/google', googleRoutes);

// Global error handler (bắt cả lỗi THROW từ Trigger / Stored Procedure SQL Server)
app.use((err, _req, res, _next) => {
  const sqlNumber = err?.number;
  if (sqlNumber >= 50000 && sqlNumber < 51000) {
    return res.status(400).json({ code: sqlNumber, message: err.message });
  }
  console.error('[API Error]', err);
  return res.status(500).json({ message: 'Lỗi hệ thống máy chủ.', detail: err.message });
});

module.exports = app;
