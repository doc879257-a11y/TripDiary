const express = require('express');
const tripRepo = require('../repositories/tripRepository');
const { requireAuth } = require('../middleware/auth');

const router = express.Router();
router.use(requireAuth);

// GET /api/trips?status=Tất cả|Sắp đi|Đang đi|Đã đi
router.get('/', async (req, res, next) => {
  try {
    const trips = await tripRepo.getTripsByUser(req.user.userId, req.query.status || 'Tất cả');
    return res.json(trips);
  } catch (err) {
    return next(err);
  }
});

// POST /api/trips
router.post('/', async (req, res, next) => {
  try {
    const trip = await tripRepo.createTrip(req.user.userId, req.body);
    return res.status(201).json(trip);
  } catch (err) {
    return next(err);
  }
});

// GET /api/trips/:tripId
router.get('/:tripId', async (req, res, next) => {
  try {
    const detail = await tripRepo.getTripDetail(Number(req.params.tripId), req.user.userId);
    return res.json(detail);
  } catch (err) {
    return next(err);
  }
});

// PUT /api/trips/:tripId
router.put('/:tripId', async (req, res, next) => {
  try {
    const updated = await tripRepo.updateTrip(Number(req.params.tripId), req.user.userId, req.body);
    return res.json(updated);
  } catch (err) {
    return next(err);
  }
});

// DELETE /api/trips/:tripId
router.delete('/:tripId', async (req, res, next) => {
  try {
    const result = await tripRepo.deleteTrip(Number(req.params.tripId), req.user.userId);
    return res.json(result);
  } catch (err) {
    return next(err);
  }
});

// --- Lịch trình (Stops) ---
router.post('/:tripId/stops', async (req, res, next) => {
  try {
    const result = await tripRepo.addTripStop(Number(req.params.tripId), req.user.userId, req.body);
    return res.status(result.added ? 201 : 200).json(result);
  } catch (err) {
    return next(err);
  }
});

router.delete('/stops/:stopId', async (req, res, next) => {
  try {
    const result = await tripRepo.removeTripStop(Number(req.params.stopId), req.user.userId);
    return res.json(result);
  } catch (err) {
    return next(err);
  }
});

// --- Chi phí (Expenses) ---
router.post('/:tripId/expenses', async (req, res, next) => {
  try {
    const result = await tripRepo.addExpense(Number(req.params.tripId), req.user.userId, req.body);
    return res.status(201).json(result);
  } catch (err) {
    return next(err);
  }
});

router.delete('/expenses/:expenseId', async (req, res, next) => {
  try {
    const result = await tripRepo.removeExpense(Number(req.params.expenseId), req.user.userId);
    return res.json(result);
  } catch (err) {
    return next(err);
  }
});

// --- Vật dụng (Packing) ---
router.post('/:tripId/packing', async (req, res, next) => {
  try {
    const result = await tripRepo.addPackingItem(Number(req.params.tripId), req.user.userId, req.body);
    return res.status(201).json(result);
  } catch (err) {
    return next(err);
  }
});

router.patch('/packing/:packingId/toggle', async (req, res, next) => {
  try {
    const result = await tripRepo.togglePackingItem(Number(req.params.packingId), req.user.userId);
    return res.json(result);
  } catch (err) {
    return next(err);
  }
});

router.delete('/packing/:packingId', async (req, res, next) => {
  try {
    const result = await tripRepo.deletePackingItem(Number(req.params.packingId), req.user.userId);
    return res.json(result);
  } catch (err) {
    return next(err);
  }
});

// --- Nhật ký (Notes) ---
router.post('/:tripId/notes', async (req, res, next) => {
  try {
    const result = await tripRepo.addTripNote(Number(req.params.tripId), req.user.userId, req.body);
    return res.status(201).json(result);
  } catch (err) {
    return next(err);
  }
});

router.delete('/notes/:noteId', async (req, res, next) => {
  try {
    const result = await tripRepo.removeTripNote(Number(req.params.noteId), req.user.userId);
    return res.json(result);
  } catch (err) {
    return next(err);
  }
});

// --- Kỷ niệm (Memories) ---
router.post('/:tripId/memories', async (req, res, next) => {
  try {
    const result = await tripRepo.addTripMemory(Number(req.params.tripId), req.user.userId, req.body);
    return res.status(201).json(result);
  } catch (err) {
    return next(err);
  }
});

router.delete('/memories/:memoryId', async (req, res, next) => {
  try {
    const result = await tripRepo.removeTripMemory(Number(req.params.memoryId), req.user.userId);
    return res.json(result);
  } catch (err) {
    return next(err);
  }
});

module.exports = router;
