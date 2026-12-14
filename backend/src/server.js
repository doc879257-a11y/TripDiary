require('dotenv').config();
const app = require('./app');
const { getPool } = require('./config/db');

const PORT = Number(process.env.PORT || 3000);

async function start() {
  try {
    await getPool();
    console.log('✅ Đã kết nối thành công tới SQL Server (MyTripDB).');
    app.listen(PORT, () => {
      console.log(`🚀 MyTrip API đang chạy tại http://localhost:${PORT}`);
    });
  } catch (err) {
    console.error('❌ Không thể kết nối SQL Server:', err.message);
    process.exit(1);
  }
}

start();
