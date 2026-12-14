// Помощники для красивого вывода: цены, даты, склонения.
import type { BookingStatus, CancelReason, Country, TripStatus } from '../types';

export const COUNTRY_LABEL: Record<Country, string> = { KG: 'Кыргызстан', KZ: 'Казахстан', UZ: 'Узбекистан' };

export const STATUS_LABEL: Record<BookingStatus, string> = {
  NEW: 'Новая', CONFIRMED: 'Подтверждена', PREPAID: 'Предоплата', PAID: 'Оплачена', CANCELLED: 'Отказ',
  EXPIRED: 'Не оплатили', REFUND_REQUESTED: 'Нужен возврат', TRIP_CANCELLED: 'Выезд отменён', REFUNDED: 'Возврат'
};

/** Как статус видит клиент в «Истории броней» */
export const CLIENT_STATUS_LABEL: Record<BookingStatus, string> = {
  NEW: 'Ждёт оплаты', CONFIRMED: 'Ждёт оплаты', PREPAID: 'Предоплата внесена', PAID: 'Оплачено', CANCELLED: 'Отменено',
  EXPIRED: 'Отменена: нет оплаты', REFUND_REQUESTED: 'Оформляем возврат', TRIP_CANCELLED: 'Выезд отменён',
  REFUNDED: 'Возврат оформлен'
};

export const TRIP_STATUS_LABEL: Record<TripStatus, string> = {
  RECRUITING: 'Набор группы', CONFIRMED: 'Выезд подтверждён', CANCELLED: 'Отменён'
};

export const CANCEL_REASON_LABEL: Record<CancelReason, string> = {
  WEATHER: 'погодные условия', LOW_DEMAND: 'недобор группы', OTHER: 'другая причина'
};

/**
 * Короткая подпись состояния выезда для клиента. Сколько человек уже записалось, клиенту не показываем –
 * только «под набор группы».
 */
export function tripStatusShort(status: TripStatus, peopleToGo: number): string {
  if (status === 'CANCELLED') return 'выезд отменён';
  if (status === 'CONFIRMED' || peopleToGo === 0) return '✓ выезд подтверждён';
  return 'под набор группы';
}

export function formatSom(n: number): string {
  return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ' ') + ' сом';
}

/** Русские склонения: 1 место, 2 места, 5 мест */
export function plural(n: number, one: string, few: string, many: string): string {
  const m10 = n % 10;
  const m100 = n % 100;
  if (m10 === 1 && m100 !== 11) return `${n} ${one}`;
  if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return `${n} ${few}`;
  return `${n} ${many}`;
}
export const seatsWord = (n: number) => plural(n, 'место', 'места', 'мест');
export const toursWord = (n: number) => plural(n, 'тур', 'тура', 'туров');
export const bookingsWord = (n: number) => plural(n, 'бронь', 'брони', 'броней');

/** "2026-12-19" → Date без сдвига часового пояса */
export function parseIsoDate(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}

export function toIsoDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

/** "2026-12-19" → "19 декабря" */
export function formatDay(iso: string): string {
  return parseIsoDate(iso).toLocaleDateString('ru-RU', { day: 'numeric', month: 'long' });
}

export function formatDateTime(isoInstant: string): string {
  return new Date(isoInstant).toLocaleString('ru-RU', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });
}

export function kindLabel(tour: { kind: string; durationDays: number }): string {
  if (tour.kind === 'ONE_DAY') return '1 день';
  return plural(tour.durationDays, 'день', 'дня', 'дней');
}

/** Цвет «обложки» тура, пока нет фото – стабильный для каждого тура */
const TONES = ['#4E7A86', '#4F8288', '#5F7F72', '#5D7493', '#5E8064', '#76825C', '#A0705A', '#8A7656', '#56778C', '#77708F', '#A08A5C'];
export function toneFor(id: number): string {
  return TONES[id % TONES.length];
}

export function initialsOf(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return 'Г';
  return parts.slice(0, 2).map((p) => p[0].toUpperCase()).join('');
}

export function onlyDigits(value: string): string {
  return value.replace(/\D/g, '');
}

/** Места для клиента без точных цифр: «мест нет», «мало мест» (3 и меньше) или «есть места». */
export function seatsHint(available: number | null | undefined): string {
  if (!available || available <= 0) return 'мест нет';
  return available <= 3 ? 'мало мест' : 'есть места';
}

/** «15.12 в 19:30» – для сроков оплаты */
export function formatDeadline(iso: string): string {
  const d = new Date(iso);
  return d.toLocaleDateString('ru-RU', { day: 'numeric', month: 'long' }) + ' в '
    + d.toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' });
}
