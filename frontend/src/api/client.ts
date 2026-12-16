// Всё общение с бэкендом в одном месте.
// Если сервер вернул ошибку, бросаем ApiError с понятным сообщением из ErrorResponse.
import type { Report, BookingEvent, StaffMember, StaffRole, Account, AuthProviders, TelegramStart, TelegramStatus, AdminTour, AssistantResponse, Booking, CancelReason, CancelTripResponse, CurrentUser, DayOfWeek, ManagerTrip, ScheduleResult, TourForm, BookingStatus, ChatMessage, Country, CreateBookingRequest, ScheduleItem, TourDetails, TourKind, TourSummary, EmailLoginResult, RegisterRequest, Certificate, CertificateForm, CertificateStatus } from '../types';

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

/** Если cookie с токеном ещё нет (самый первый запрос) – получаем её любым GET-запросом */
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
  const isForm = body instanceof FormData; // загрузка файлов: браузер сам поставит нужный Content-Type
  if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json';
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
      body: body === undefined ? undefined : isForm ? body : JSON.stringify(body)
    });
  } catch {
    throw new ApiError('Нет связи с сервером. Проверьте, что бэкенд запущен.', 0);
  }

  if (response.status === 204) return undefined as T; // «успешно, без содержимого» – например, выход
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

  // Вход клиента и профиль
  authProviders() {
    return request<AuthProviders>('GET', '/api/auth/customer/providers');
  },
  telegramStart() {
    return request<TelegramStart>('POST', '/api/auth/customer/telegram/start');
  },
  telegramStatus(token: string) {
    return request<TelegramStatus>('GET', '/api/auth/customer/telegram/status?token=' + encodeURIComponent(token));
  },
  /** Только режим разработки: бот не настроен, подтверждаем вход номером с сайта */
  telegramDevConfirm(token: string, phone: string, name: string) {
    return request<void>('POST', '/api/auth/customer/telegram/dev-confirm', { token, phone, name });
  },
  account() {
    return request<Account>('GET', '/api/account/me');
  },
  updateAccount(patch: { name?: string; phone?: string; notificationsEnabled?: boolean }) {
    return request<Account>('PATCH', '/api/account/me', patch);
  },
  accountBookings() {
    return request<Booking[]>('GET', '/api/account/bookings');
  },
  /** Отменить свою бронь (до оплаты) или отказаться с возвратом (оплачена, за 7+ дней) */
  cancelMyBooking(id: number) {
    return request<Booking>('POST', `/api/account/bookings/${id}/cancel`);
  },
  /** Перенести свою бронь на другую дату того же тура (за 3+ дня) */
  transferMyBooking(id: number, tripDateId: number) {
    return request<Booking>('POST', `/api/account/bookings/${id}/transfer`, { tripDateId });
  },
  mergeFavorites(tourIds: number[]) {
    return request<number[]>('POST', '/api/account/favorites/merge', tourIds);
  },
  setFavorites(tourIds: number[]) {
    return request<number[]>('PUT', '/api/account/favorites', tourIds);
  },

  /** ИИ-помощник: отправляем переписку, получаем ответ и подобранные туры */
  askAssistant(messages: ChatMessage[]) {
    return request<AssistantResponse>('POST', '/api/assistant', { messages });
  },

  // Вход менеджера
  me() {
    return request<CurrentUser>('GET', '/api/auth/me');
  },
  /** Окно «Войти»: почта + пароль. Сервер сам понимает, сотрудник это или клиент. */
  emailLogin(email: string, password: string) {
    return request<EmailLoginResult>('POST', '/api/auth/email-login', { username: email, password });
  },
  /** Регистрация клиента по почте – сразу и вход */
  register(body: RegisterRequest) {
    return request<Account>('POST', '/api/auth/customer/register', body);
  },
  /** «Забыли пароль?» – отправить письмо со ссылкой. Ответ одинаковый, есть такая почта или нет */
  forgotPassword(email: string) {
    return request<void>('POST', '/api/auth/customer/password/forgot', { email });
  },
  /** Новый пароль по коду из письма */
  resetPassword(token: string, newPassword: string) {
    return request<void>('POST', '/api/auth/customer/password/reset', { token, newPassword });
  },
  login(username: string, password: string) {
    return request<CurrentUser>('POST', '/api/auth/login', { username, password });
  },
  /** Сотрудник меняет свой пароль (в том числе временный при первом входе) */
  changePassword(currentPassword: string, newPassword: string) {
    return request<CurrentUser>('POST', '/api/auth/password', { currentPassword, newPassword });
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
  /** Настройки кабинета: реквизиты для шаблонов сообщений */
  /** Заявка на подарочный сертификат с сайта */
  createCertificate(form: CertificateForm) {
    return request<Certificate>('POST', '/api/certificates', form);
  },
  /** Заявки на сертификаты – кабинет менеджера */
  getCertificates() {
    return request<Certificate[]>('GET', '/api/manager/certificates');
  },
  setCertificateStatus(id: number, status: CertificateStatus) {
    return request<Certificate>('PATCH', `/api/manager/certificates/${id}`, { status });
  },
  managerSettings() {
    return request<{ paymentDetails: string }>('GET', '/api/manager/settings');
  },
  /** Отчёт за период (даты включительно) */
  report(from: string, to: string) {
    return request<Report>('GET', `/api/manager/report?from=${from}&to=${to}`);
  },
  /** История брони: кто и когда что делал */
  bookingHistory(id: number) {
    return request<BookingEvent[]>('GET', `/api/manager/bookings/${id}/history`);
  },
  /** Менеджер записывает полученную оплату */
  recordPayment(id: number, amount: number) {
    return request<Booking>('POST', `/api/manager/bookings/${id}/payments`, { amount });
  },
  cancelTrip(id: number, reason: CancelReason, note: string) {
    return request<CancelTripResponse>('POST', `/api/manager/trips/${id}/cancel`, { reason, note });
  },

  // Админка туров (только роль ADMIN)
  admin: {
    tours: () => request<AdminTour[]>('GET', '/api/admin/tours'),
    tour: (id: number) => request<AdminTour>('GET', `/api/admin/tours/${id}`),
    create: (form: TourForm) => request<AdminTour>('POST', '/api/admin/tours', form),
    update: (id: number, form: TourForm) => request<AdminTour>('PUT', `/api/admin/tours/${id}`, form),
    publish: (id: number) => request<AdminTour>('POST', `/api/admin/tours/${id}/publish`),
    unpublish: (id: number) => request<AdminTour>('POST', `/api/admin/tours/${id}/unpublish`),
    remove: (id: number) => request<void>('DELETE', `/api/admin/tours/${id}`),
    /** Несколько отдельных дат сразу (отмечены в календаре) */
    addDates: (id: number, dates: string[], capacity: number) =>
      request<ScheduleResult>('POST', `/api/admin/tours/${id}/dates/batch`, { dates, capacity }),
    addDate: (id: number, departureDate: string, capacity: number) =>
      request<AdminTour>('POST', `/api/admin/tours/${id}/dates`, { departureDate, capacity }),
    addSchedule: (id: number, from: string, to: string, daysOfWeek: DayOfWeek[], capacity: number) =>
      request<ScheduleResult>('POST', `/api/admin/tours/${id}/schedule`, { from, to, daysOfWeek, capacity }),
    changeCapacity: (dateId: number, capacity: number) =>
      request<AdminTour>('PATCH', `/api/admin/dates/${dateId}`, { capacity }),
    deleteDate: (dateId: number) => request<AdminTour>('DELETE', `/api/admin/dates/${dateId}`),
    uploadPhotos: (id: number, files: File[]) => {
      const form = new FormData();
      files.forEach((file) => form.append('files', file));
      return request<AdminTour>('POST', `/api/admin/tours/${id}/photos`, form);
    },
    staff: () => request<StaffMember[]>('GET', '/api/admin/staff'),
    createStaff: (data: { name: string; email: string; role: StaffRole; password: string }) =>
      request<StaffMember>('POST', '/api/admin/staff', data),
    updateStaff: (id: number, data: { name?: string; role?: StaffRole; active?: boolean }) =>
      request<StaffMember>('PATCH', `/api/admin/staff/${id}`, data),
    resetStaffPassword: (id: number, password: string) =>
      request<StaffMember>('POST', `/api/admin/staff/${id}/password`, { password }),
    /** Как тур выглядит на сайте – работает и для черновика */
    previewTour: (id: number | string) => request<TourDetails>('GET', `/api/admin/tours/${id}/preview`),
    uploadProgramPdf: (id: number, file: File) => {
      const form = new FormData();
      form.append('file', file);
      return request<AdminTour>('POST', `/api/admin/tours/${id}/program-pdf`, form);
    },
    deleteProgramPdf: (id: number) => request<AdminTour>('DELETE', `/api/admin/tours/${id}/program-pdf`),
    deletePhoto: (id: number, name: string) =>
      request<AdminTour>('DELETE', `/api/admin/tours/${id}/photos/${encodeURIComponent(name)}`),
    /** Отправить напоминания «завтра выезд» сейчас, не дожидаясь 19:00 */
    runReminders: () => request<{ sent: number }>('POST', '/api/admin/reminders/run'),
    makeCover: (id: number, name: string) =>
      request<AdminTour>('POST', `/api/admin/tours/${id}/photos/${encodeURIComponent(name)}/cover`)
  }
};
