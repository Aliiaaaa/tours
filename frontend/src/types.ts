// Типы данных — точно такие же поля, как в DTO на Java-бэкенде.

export type Country = 'KG' | 'KZ' | 'UZ';
export type TourKind = 'ONE_DAY' | 'MULTI_DAY';
export type BookingStatus = 'NEW' | 'CONFIRMED' | 'PAID' | 'CANCELLED';

/** TourSummaryResponse — карточка в каталоге */
export interface TourSummary {
  id: number;
  name: string;
  country: Country;
  kind: TourKind;
  durationDays: number;
  price: number | null;
  oldPrice: number | null;
  discountPercent: number | null;
  organizerName: string;
  nextDeparture: string | null;
  nextAvailableSeats: number | null;
}

/** TripDateResponse — дата выезда */
export interface TripDate {
  id: number;
  departureDate: string;
  capacity: number;
  availableSeats: number;
}

/** TourDetailsResponse — страница тура */
export interface TourDetails {
  id: number;
  name: string;
  country: Country;
  kind: TourKind;
  durationDays: number;
  price: number | null;
  oldPrice: number | null;
  place: string | null;
  description: string | null;
  included: string[];
  organizerName: string;
  organizerPhone: string | null;
  dates: TripDate[];
}

/** ScheduleItemResponse — строка расписания */
export interface ScheduleItem {
  tripDateId: number;
  tourId: number;
  tourName: string;
  country: Country;
  kind: TourKind;
  price: number | null;
  availableSeats: number;
}

/** BookingResponse — бронь */
export interface Booking {
  id: number;
  tourId: number;
  tourName: string;
  departureDate: string;
  customerName: string;
  phone: string;
  people: number;
  pricePerPerson: number;
  totalPrice: number;
  status: BookingStatus;
  managerNote: string | null;
  createdAt: string;
}

export interface CreateBookingRequest {
  tripDateId: number;
  customerName: string;
  phone: string;
  people: number;
}

/** Сообщение в чате с ИИ-помощником */
export interface ChatMessage {
  role: 'user' | 'assistant';
  content: string;
}

/** AssistantResponse — ответ помощника */
export interface AssistantResponse {
  reply: string;
  tours: TourSummary[];
  aiPowered: boolean;
}

/** CurrentUserResponse — вошедший менеджер */
export interface CurrentUser {
  username: string;
  roles: string[];
}
