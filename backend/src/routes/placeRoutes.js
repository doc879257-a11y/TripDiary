const express = require('express');
const placeRepo = require('../repositories/placeRepository');
const { requireAuth } = require('../middleware/auth');

const router = express.Router();
router.use(requireAuth);

// GET /api/places/home?q=...
router.get('/home', async (req, res, next) => {
  try {
    const data = await placeRepo.searchHome(req.user.userId, req.query.q || null);
    return res.json(data);
  } catch (err) {
    return next(err);
  }
});

// GET /api/places?category=...&search=...&onlyFavorites=true|false
router.get('/', async (req, res, next) => {
  try {
    const places = await placeRepo.getPlacesForUser(req.user.userId, {
      category: req.query.category || null,
      search: req.query.search || null,
      onlyFavorites: req.query.onlyFavorites === 'true'
    });
    return res.json(places);
  } catch (err) {
    return next(err);
  }
});

// POST /api/places/:placeId/favorite
router.post('/:placeId/favorite', async (req, res, next) => {
  try {
    const result = await placeRepo.toggleFavoritePlace(req.user.userId, req.params.placeId);
    return res.json(result);
  } catch (err) {
    return next(err);
  }
});

// GET /api/places/map?tripId=...
router.get('/map', async (req, res, next) => {
  try {
    const tripId = req.query.tripId ? Number(req.query.tripId) : null;
    const places = await placeRepo.getMapPlacesForTrip(req.user.userId, tripId);
    return res.json(places);
  } catch (err) {
    return next(err);
  }
});

module.exports = router;
