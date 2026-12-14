const express = require('express');
const googleMapsService = require('../services/googleMapsService');
const placeRepo = require('../repositories/placeRepository');
const { requireAuth } = require('../middleware/auth');

const router = express.Router();
router.use(requireAuth);

// GET /api/google/places/search?q=Hồ Gươm
router.get('/places/search', async (req, res, next) => {
  try {
    const q = (req.query.q || '').trim();
    if (!q) {
      return res.status(400).json({ message: 'Vui lòng nhập từ khóa tìm kiếm (q).' });
    }
    const results = await googleMapsService.searchGooglePlaces(q);
    return res.json(results);
  } catch (err) {
    if (err.statusCode) {
      return res.status(err.statusCode).json({ message: err.message });
    }
    return next(err);
  }
});

// POST /api/google/places/import (lưu địa điểm Google vào bảng dbo.Places)
router.post('/places/import', async (req, res, next) => {
  try {
    const saved = await placeRepo.upsertPlace(req.body);
    return res.status(201).json(saved);
  } catch (err) {
    return next(err);
  }
});

// GET /api/google/directions?origin=lat,lng&destination=lat,lng&waypoints=lat1,lng1|lat2,lng2
router.get('/directions', async (req, res, next) => {
  try {
    const { origin, destination, waypoints = '', mode = 'driving' } = req.query;
    if (!origin || !destination) {
      return res.status(400).json({ message: 'Thiếu tham số origin hoặc destination.' });
    }
    const waypointList = waypoints
      ? String(waypoints).split('|').map((s) => s.trim()).filter(Boolean)
      : [];
    const route = await googleMapsService.getGoogleDirections({
      origin,
      destination,
      waypoints: waypointList,
      mode
    });
    return res.json(route);
  } catch (err) {
    if (err.statusCode) {
      return res.status(err.statusCode).json({ message: err.message });
    }
    return next(err);
  }
});

module.exports = router;
