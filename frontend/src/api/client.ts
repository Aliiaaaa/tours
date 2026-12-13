// Всё общение с бэкендом в одном месте.
// Если сервер вернул ошибку, бросаем ApiError с понятным сообщением из ErrorResponse.
import type { AssistantResponse, Booking, CancelReason, CancelTripResponse, CurrentUser, ManagerTrip, BookingStatus, ChatMessage, Country, CreateBookingRequest, ScheduleItem, TourDetails, TourKind, TourSummary } from '../types';

export class ApiError extends Error {
  status: number;
  fieldErrors: Record<string, string>;

  constructor(message: string, status: number, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

/** CSRF-токен, который сервер кладёт в cookie XSRF-TOKEN (защита от поддельных запросов с чужих сайтов) */
function readCsrfToken(): string | null {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);
  return match ? decodeURIComponent(match[1]) : null;
}

/** Если cookie с токеном ещё нет (самый первый запрос) — получаем её любым GET-запросом */
async function ensureCsrfToken(): Promise<string | null> {
  let token = readCsrfToken();
  if (!token) {
    await fetch('/api/auth/me').catch(() => undefined);
    token = readCsrfToken();
  }
  return token;
}

async function request<T>(method: string, url: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  // Все запросы, которые что-то меняют, Spring Security пропускает только с CSRF-токеном
  if (method !== 'GET') {
    const token = await ensureCsrfToken();
    if (token) headers['X-XSRF-TOKEN'] = token;
  }

  let response: Response;
  try {
    response = await fetch(url, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined
    });
  } catch {
    throw new ApiError('Нет связи с сервером. Проверьте, что бэкенд запущен.', 0);
  }

  if (response.status === 204) return undefined as T; // «успешно, без содержимого» — например, выход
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

  /** ИИ-помощник: отправляем переписку, получаем ответ и подобранные туры */
  askAssistant(messages: ChatMessage[]) {
    return request<AssistantResponse>('POST', '/api/assistant', { messages });
  },

  // Вход менеджера
  me() {
    return request<CurrentUser>('GET', '/api/auth/me');
  },
  login(username: string, password: string) {
    return request<CurrentUser>('POST', '/api/auth/login', { username, password });
  },
  logout() {
    return request<void>('POST', '/api/auth/logout');
  },

  // Кабинет менеджера (нужен вход)
  getBookings(status?: BookingStatus) {
    return request<Booking[]>('GET', '/api/manager/bookings' + (status ? '?status=' + status : ''));
  },
  updateBooking(id: number, status: BookingStatus, managerNote: string) {
    return request<Booking>('PATCH', '/api/manager/bookings/' + id, { status, managerNote });
  },
  /** Перенос брони с отменённого выезда на другую дату того же тура */
  transferBooking(id: number, tripDateId: number) {
    return request<Booking>('POST', `/api/manager/bookings/${id}/transfer`, { tripDateId });
  },
  /** Возврат 100% по брони с отменённого выезда */
  refundBooking(id: number) {
    return request<Booking>('POST', `/api/manager/bookings/${id}/refund`);
  },
  getTrips(days = 30) {
    return request<ManagerTrip[]>('GET', '/api/manager/trips?days=' + days);
  },
  confirmTrip(id: number) {
    return request<ManagerTrip>('POST', `/api/manager/trips/${id}/confirm`);
  },
  cancelTrip(id: number, reason: CancelReason, note: string) {
    return request<CancelTripResponse>('POST', `/api/manager/trips/${id}/cancel`, { reason, note });
  }
};
