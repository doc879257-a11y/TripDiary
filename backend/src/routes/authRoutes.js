const express = require('express');
const bcrypt = require('bcryptjs');
const authRepo = require('../repositories/authRepository');
const { requireAuth, signToken } = require('../middleware/auth');

const router = express.Router();

// POST /api/auth/register
router.post('/register', async (req, res, next) => {
  try {
    const { fullName, email, password } = req.body;
    if (!fullName || !email || !password || password.length < 6) {
      return res.status(400).json({ message: 'Vui lòng nhập họ tên, email và mật khẩu (>= 6 ký tự).' });
    }
    const passwordHash = await bcrypt.hash(password, 10);
    const user = await authRepo.registerUser({ fullName, email, passwordHash });
    const token = signToken(user);
    return res.status(201).json({ token, user });
  } catch (err) {
    return next(err);
  }
});

// POST /api/auth/login
router.post('/login', async (req, res, next) => {
  try {
    const { email, password } = req.body;
    if (!email || !password) {
      return res.status(400).json({ message: 'Vui lòng nhập email và mật khẩu.' });
    }
    const user = await authRepo.getUserByEmail(email);
    if (!user) {
      return res.status(401).json({ message: 'Email hoặc mật khẩu không đúng.' });
    }
    const isMatch = await bcrypt.compare(password, user.password_hash);
    if (!isMatch) {
      return res.status(401).json({ message: 'Email hoặc mật khẩu không đúng.' });
    }
    const token = signToken(user);
    const profile = await authRepo.getUserProfile(user.user_id);
    return res.json({ token, user: profile });
  } catch (err) {
    return next(err);
  }
});

// GET /api/auth/profile
router.get('/profile', requireAuth, async (req, res, next) => {
  try {
    const profile = await authRepo.getUserProfile(req.user.userId);
    return res.json(profile);
  } catch (err) {
    return next(err);
  }
});

// PATCH /api/auth/preferences
router.patch('/preferences', requireAuth, async (req, res, next) => {
  try {
    const { fullName, isDarkMode } = req.body;
    const updated = await authRepo.updateUserPreferences(req.user.userId, { fullName, isDarkMode });
    return res.json(updated);
  } catch (err) {
    return next(err);
  }
});

// POST /api/auth/reset-sample-data
router.post('/reset-sample-data', requireAuth, async (req, res, next) => {
  try {
    const result = await authRepo.resetUserSampleData(req.user.userId);
    return res.json(result);
  } catch (err) {
    return next(err);
  }
});

module.exports = router;
