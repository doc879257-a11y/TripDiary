// 100% Free Open Maps Service: OpenStreetMap Nominatim + Wikipedia + OSRM (No API key required)
const USER_AGENT = 'MyTripBackend/1.0 (student-travel-planner)';

function mapOsmTypeToCategory(type = '') {
  if (['restaurant', 'cafe', 'fast_food', 'food_court', 'bakery', 'bar'].includes(type)) {
    return 'Ăn uống';
  }
  if (['hotel', 'hostel', 'guest_house', 'motel', 'resort'].includes(type)) {
    return 'Lưu trú';
  }
  if (['beach', 'bay', 'coastline', 'island'].includes(type)) {
    return 'Biển';
  }
  return 'Thăm quan';
}

async function fetchWikiInfo(title) {
  try {
    const params = new URLSearchParams({
      action: 'query',
      generator: 'search',
      gsrsearch: title,
      gsrlimit: '1',
      prop: 'pageimages|extracts',
      exintro: '1',
      explaintext: '1',
      exsentences: '2',
      piprop: 'thumbnail',
      pithumbsize: '800',
      format: 'json'
    });
    const resp = await fetch(`https://vi.wikipedia.org/w/api.php?${params.toString()}`, {
      headers: { 'User-Agent': USER_AGENT }
    });
    const data = await resp.json();
    const pages = data?.query?.pages ? Object.values(data.query.pages) : [];
    const first = pages[0];
    return {
      imageUrl: first?.thumbnail?.source || null,
      extract: first?.extract || null
    };
  } catch {
    return { imageUrl: null, extract: null };
  }
}

async function searchGooglePlaces(query, language = 'vi') {
  const params = new URLSearchParams({
    q: query,
    format: 'json',
    addressdetails: '1',
    limit: '8',
    'accept-language': language
  });

  const resp = await fetch(`https://nominatim.openstreetmap.org/search?${params.toString()}`, {
    headers: { 'User-Agent': USER_AGENT }
  });
  const list = await resp.json();

  return Promise.all(
    (list || []).map(async (item) => {
      const name = item.name || (item.display_name || '').split(',')[0].trim() || 'Địa điểm';
      const addr = item.address || {};
      const city = addr.city || addr.town || addr.state || addr.county || addr.country || 'Việt Nam';
      const wiki = await fetchWikiInfo(name);

      return {
        placeId: `osm_${item.place_id}`.slice(0, 50),
        name,
        city,
        address: item.display_name || '',
        category: mapOsmTypeToCategory(item.type),
        rating: 4.6,
        latitude: Number(item.lat),
        longitude: Number(item.lon),
        imageUrl: wiki.imageUrl,
        description: wiki.extract || item.display_name || `${name} - ${city}`
      };
    })
  );
}

async function getGoogleDirections({ origin, destination, waypoints = [] }) {
  // Chuyển từ "lat,lng" sang "lng,lat" cho OSRM
  const toLngLat = (pair) => {
    const [lat, lng] = String(pair).split(',').map((s) => s.trim());
    return `${lng},${lat}`;
  };

  const coords = [origin, ...waypoints, destination].map(toLngLat).join(';');
  const url = `https://router.project-osrm.org/route/v1/driving/${coords}?overview=full&geometries=polyline`;

  const resp = await fetch(url, { headers: { 'User-Agent': USER_AGENT } });
  const data = await resp.json();

  if (data.code !== 'Ok' || !data.routes?.length) {
    throw Object.assign(new Error('Không tìm thấy tuyến đường từ OSRM.'), { statusCode: 502 });
  }

  const route = data.routes[0];
  return {
    summary: 'Lộ trình OSRM',
    overviewPolyline: route.geometry || '',
    totalDistanceMeters: Math.round(route.distance || 0),
    totalDurationSeconds: Math.round(route.duration || 0),
    legs: []
  };
}

module.exports = {
  searchGooglePlaces,
  getGoogleDirections
};
