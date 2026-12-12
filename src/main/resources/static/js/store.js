// Данные гостя, которые хранятся в браузере: профиль, избранное и номера своих броней.
// Регистрации нет — всё лежит в localStorage этого браузера.

const store = {
  KEY: 'kettik.guest.v1',

  load() {
    try {
      const raw = localStorage.getItem(this.KEY);
      const data = raw ? JSON.parse(raw) : {};
      return {
        name: data.name || '',
        phone: data.phone || '',
        favs: Array.isArray(data.favs) ? data.favs : [],
        bookings: Array.isArray(data.bookings) ? data.bookings : [] // [{ id, phone }]
      };
    } catch (e) {
      return { name: '', phone: '', favs: [], bookings: [] };
    }
  },

  save(data) {
    try {
      localStorage.setItem(this.KEY, JSON.stringify(data));
    } catch (e) {
      // браузер может запретить хранилище (например, приватный режим) — просто работаем без него
    }
  }
};

const guest = store.load();

function saveGuest() {
  store.save(guest);
}

function isFav(tourId) {
  return guest.favs.includes(Number(tourId));
}

function toggleFav(tourId) {
  const id = Number(tourId);
  guest.favs = isFav(id) ? guest.favs.filter((x) => x !== id) : guest.favs.concat(id);
  saveGuest();
}

function rememberBooking(id, phone) {
  guest.bookings.push({ id, phone });
  saveGuest();
}

function initialsOf(name) {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return 'Г';
  return parts.slice(0, 2).map((p) => p[0].toUpperCase()).join('');
}
