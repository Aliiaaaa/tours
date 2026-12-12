// Всё общение с бэкендом в одном месте.
// Если сервер вернул ошибку, бросаем ApiError с понятным сообщением из ErrorResponse.

class ApiError extends Error {
  constructor(message, status, fieldErrors) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors || {};
  }
}

const api = {
  async request(method, url, body) {
    const options = { method, headers: {} };
    if (body !== undefined) {
      options.headers['Content-Type'] = 'application/json';
      options.body = JSON.stringify(body);
    }

    let response;
    try {
      response = await fetch(url, options);
    } catch (e) {
      throw new ApiError('Нет связи с сервером. Проверьте, что бэкенд запущен.', 0);
    }

    const text = await response.text();
    const data = text ? JSON.parse(text) : null;

    if (!response.ok) {
      const message = (data && data.message) || 'Ошибка ' + response.status;
      throw new ApiError(message, response.status, data && data.fieldErrors);
    }
    return data;
  },

  // Клиентская часть
  getTours(country, kind) {
    const params = new URLSearchParams();
    if (country) params.set('country', country);
    if (kind) params.set('kind', kind);
    const query = params.toString();
    return this.request('GET', '/api/tours' + (query ? '?' + query : ''));
  },
  getTour(id) {
    return this.request('GET', '/api/tours/' + encodeURIComponent(id));
  },
  getSchedule(isoDate) {
    return this.request('GET', '/api/schedule?date=' + encodeURIComponent(isoDate));
  },
  createBooking(booking) {
    return this.request('POST', '/api/bookings', booking);
  },
  // Свои брони: номера броней + телефон, с которым бронировали
  getMyBookings(ids, phone) {
    return this.request('GET', '/api/bookings/my?ids=' + ids.join(',') + '&phone=' + encodeURIComponent(phone));
  },

  // Кабинет менеджера
  getBookings(status) {
    return this.request('GET', '/api/manager/bookings' + (status ? '?status=' + encodeURIComponent(status) : ''));
  },
  updateBooking(id, status, managerNote) {
    return this.request('PATCH', '/api/manager/bookings/' + encodeURIComponent(id), { status, managerNote });
  }
};
