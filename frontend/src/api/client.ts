// Всё общение с бэкендом в одном месте.
// Если сервер вернул ошибку, бросаем ApiError с понятным сообщением из ErrorResponse.
import type { Booking, BookingStatus, Country, CreateBookingRequest, ScheduleItem, TourDetails, TourKind, TourSummary } from '../types';

export class ApiError extends Error {
  status: number;
  fieldErrors: Record<string, string>;

  constructor(message: string, status: number, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

async function request<T>(method: string, url: string, body?: unknown): Promise<T> {
  let response: Response;
  try {
    response = await fetch(url, {
      method,
      headers: body !== undefined ? { 'Content-Type': 'application/json' } : undefined,
      body: body !== undefined ? JSON.stringify(body) : undefined
    });
  } catch {
    throw new ApiError('Нет связи с сервером. Проверьте, что бэкенд запущен.', 0);
  }

  const text = await response.text();
  const data = text ? JSON.parse(text) : null;

  if (!response.ok) {
    throw new ApiError(data?.message ?? 'Ошибка ' + response.status, response.status, data?.fieldErrors ?? {});
  }
  return data as T;
}

export const api = {
  getTours(country?: Country | '', kind?: TourKind | '') {
    const params = new URLSearchParams();
    if (country) params.set('country', country);
    if (kind) params.set('kind', kind);
    const query = params.toString();
    return request<TourSummary[]>('GET', '/api/tours' + (query ? '?' + query : ''));
  },
  getTour(id: number | string) {
    return request<TourDetails>('GET', '/api/tours/' + encodeURIComponent(id));
  },
  getSchedule(isoDate: string) {
    return request<ScheduleItem[]>('GET', '/api/schedule?date=' + encodeURIComponent(isoDate));
  },
  createBooking(booking: CreateBookingRequest) {
    return request<Booking>('POST', '/api/bookings', booking);
  },
  /** Свои брони: номера броней + телефон, с которым бронировали */
  getMyBookings(ids: number[], phone: string) {
    return request<Booking[]>('GET', '/api/bookings/my?ids=' + ids.join(',') + '&phone=' + encodeURIComponent(phone));
  },

  // Кабинет менеджера
  getBookings(status?: BookingStatus) {
    return request<Booking[]>('GET', '/api/manager/bookings' + (status ? '?status=' + status : ''));
  },
  updateBooking(id: number, status: BookingStatus, managerNote: string) {
    return request<Booking>('PATCH', '/api/manager/bookings/' + id, { status, managerNote });
  }
};
