// Типы данных – точно такие же поля, как в DTO на Java-бэкенде.

export type Country = 'KG' | 'KZ' | 'UZ';
export type TourKind = 'ONE_DAY' | 'MULTI_DAY';
export type BookingStatus = 'NEW' | 'CONFIRMED' | 'PREPAID' | 'PAID' | 'CANCELLED' | 'EXPIRED' | 'REFUND_REQUESTED'
  | 'TRIP_CANCELLED' | 'REFUNDED';

export type PaymentPlan = 'FULL' | 'PREPAYMENT';
/** RECRUITING – набор группы, CONFIRMED – выезд точно будет, CANCELLED – отменён */
export type TripStatus = 'RECRUITING' | 'CONFIRMED' | 'CANCELLED';
export type CancelReason = 'WEATHER' | 'LOW_DEMAND' | 'OTHER';

/** TourSummaryResponse – карточка в каталоге */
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
  /** Адрес обложки или null – тогда рисуем горы */
  coverPhoto: string | null;
}

/** TripDateResponse – дата выезда */
export interface TripDate {
  id: number;
  departureDate: string;
  capacity: number;
  availableSeats: number;
  status: TripStatus;
  /** Сколько человек не хватает до минимума группы (0 – набрано) */
  peopleToGo: number;
  cancelReason: CancelReason | null;
}

/** TourDetailsResponse – страница тура */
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
  /** Гарантированный выезд – едет при любом наборе */
  guaranteedDeparture: boolean;
  minGroupSize: number;
  /** Адреса фото, первое – обложка */
  photos: string[];
  /** Время сбора «07:00:00» или null */
  meetingTime: string | null;
  meetingPoint: string | null;
  /** Ссылка на место сбора в 2ГИС (или другой карте) – необязательно */
  mapUrl: string | null;
  /** Что не входит в стоимость */
  notIncluded: string[];
  /** Адрес PDF с программой или null */
  programPdf: string | null;
  /** Картинки страниц PDF по порядку */
  programPages: string[];
}

/** ScheduleItemResponse – строка расписания */
export interface ScheduleItem {
  tripDateId: number;
  tourId: number;
  tourName: string;
  country: Country;
  kind: TourKind;
  price: number | null;
  availableSeats: number;
  status: TripStatus;
  peopleToGo: number;
}

/** BookingResponse – бронь */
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
  tripStatus: TripStatus;
  cancelReason: CancelReason | null;
  cancelNote: string | null;
  /** Была ли бронь оплачена до отмены выезда – тогда при возврате отдаём деньги */
  paidBeforeTripCancel: boolean;
  /** Сколько уже заплачено */
  paidAmount: number;
  paymentPlan: PaymentPlan;
  /** Сколько нужно внести, чтобы бронь не сгорела */
  minimumPayment: number;
  /** До какого момента внести оплату (ISO) или null – оплата внесена */
  paymentDeadline: string | null;
  /** Что клиент может сделать сам */
  canCancel: boolean;
  canRequestRefund: boolean;
  canTransfer: boolean;
  refundUntil: string | null;
  transferUntil: string | null;
  /** Про выезд – кабинет менеджера группирует брони по выездам и фильтрует по стране и длительности */
  tripDateId: number;
  country: Country;
  durationDays: number;
  tripCapacity: number;
  tripBookedSeats: number;
  minGroupSize: number;
  guaranteedDeparture: boolean;
}

export interface CreateBookingRequest {
  tripDateId: number;
  customerName: string;
  phone: string;
  people: number;
  paymentPlan: PaymentPlan;
}

/** Сообщение в чате с ИИ-помощником */
export interface ChatMessage {
  role: 'user' | 'assistant';
  content: string;
}

/** AssistantResponse – ответ помощника */
export interface AssistantResponse {
  reply: string;
  tours: TourSummary[];
  aiPowered: boolean;
}

/** CurrentUserResponse – вошедший сотрудник */
export interface CurrentUser {
  username: string;
  roles: string[];
  /** Имя сотрудника (у встроенного входа – логин) */
  name: string;
  /** Личный аккаунт из базы – может сам сменить пароль */
  staffAccount: boolean;
  /** Вошёл по временному паролю от админа – сначала нужно придумать свой */
  mustChangePassword: boolean;
}

export type StaffRole = 'MANAGER' | 'ADMIN';

/** ReportResponse – отчёт за период */
export interface Report {
  from: string;
  to: string;
  newBookings: number;
  newPeople: number;
  newBookingsSum: number;
  payments: number;
  paymentsSum: number;
  refunds: number;
  refundsSum: number;
  cancelled: number;
  expired: number;
  tripCancelledBookings: number;
  byStaff: { name: string; payments: number; paymentsSum: number; actions: number }[];
  byTour: { tourName: string; bookings: number; people: number; sum: number }[];
}

/** BookingEventResponse – запись истории брони: кто и что сделал */
export interface BookingEvent {
  at: string;
  /** Имя сотрудника, «Клиент» или «Система» */
  actor: string;
  text: string;
}

/** StaffResponse – сотрудник в админке */
export interface StaffMember {
  id: number;
  name: string;
  email: string;
  role: StaffRole;
  active: boolean;
  mustChangePassword: boolean;
  createdAt: string;
  lastLoginAt: string | null;
}

/** ManagerTripResponse – выезд в кабинете менеджера */
export interface ManagerTrip {
  tripDateId: number;
  tourId: number;
  tourName: string;
  country: Country;
  departureDate: string;
  capacity: number;
  bookedSeats: number;
  minGroupSize: number;
  guaranteedDeparture: boolean;
  status: TripStatus;
  cancelReason: CancelReason | null;
  cancelNote: string | null;
  activeBookings: number;
  /** Минимум не набран, до выезда ≤ 5 дней – пора решить и предупредить клиентов */
  needsDecision: boolean;
  decisionDeadline: string | null;
}

export interface CancelTripResponse {
  trip: ManagerTrip;
  affectedBookings: Booking[];
}

// ---------- Админка туров ----------

export interface Photo {
  name: string;
  url: string;
}

export interface AdminTripDate {
  id: number;
  departureDate: string;
  capacity: number;
  bookedSeats: number;
  status: TripStatus;
  /** Есть брони – удалить дату нельзя, только отменить выезд */
  hasBookings: boolean;
}

export interface AdminTour {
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
  guaranteedDeparture: boolean;
  minGroupSize: number;
  published: boolean;
  photos: Photo[];
  dates: AdminTripDate[];
  hasBookings: boolean;
  meetingTime: string | null;
  meetingPoint: string | null;
  mapUrl: string | null;
  notIncluded: string[];
  programPdf: string | null;
  programPages: string[];
}

/** Данные формы тура – то же, что CreateTourRequest на бэкенде */
export interface TourForm {
  name: string;
  country: Country;
  kind: TourKind;
  durationDays: number;
  price: number | null;
  oldPrice: number | null;
  place: string;
  description: string;
  included: string[];
  guaranteedDeparture: boolean;
  minGroupSize: number;
  /** «07:00» или null */
  meetingTime: string | null;
  meetingPoint: string;
  /** Ссылка на 2ГИС, можно пусто */
  mapUrl: string;
  notIncluded: string[];
}

export type DayOfWeek = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

export interface ScheduleResult {
  created: string[];
  skipped: number;
}

// ---------- Аккаунт клиента ----------

export interface Account {
  id: number;
  name: string | null;
  phone: string | null;
  /** true – номер подтверждён через Telegram */
  phoneVerified: boolean;
  email: string | null;
  telegramLinked: boolean;
  telegramUsername: string | null;
  googleLinked: boolean;
  notificationsEnabled: boolean;
  favorites: number[];
  /** Есть пароль для входа по почте */
  passwordLogin: boolean;
  /** Указаны ФИО (фамилия и имя) и номер WhatsApp. Нет – просим дополнить профиль. */
  profileComplete: boolean;
}

/** Вход по почте из окна «Войти»: сотрудник (откроем кабинет) или клиент */
export interface EmailLoginResult {
  kind: 'STAFF' | 'CUSTOMER';
  user: CurrentUser | null;
  account: Account | null;
}

export interface RegisterRequest {
  name: string;
  phone: string;
  email: string;
  password: string;
}

export interface AuthProviders {
  telegram: boolean;
  /** username бота или null в режиме разработки */
  telegramBot: string | null;
  telegramDevMode: boolean;
  google: boolean;
}

export interface TelegramStart {
  token: string;
  botUrl: string | null;
  devMode: boolean;
}

export interface TelegramStatus {
  status: 'WAITING' | 'CONFIRMED' | 'EXPIRED';
  botOpened: boolean;
  account: Account | null;
}

// ---------- Подарочные сертификаты ----------

/** TOUR_DATE – тур на дату, TOUR_OPEN_DATE – тур с открытой датой, AMOUNT – на сумму */
export type CertificateKind = 'TOUR_DATE' | 'TOUR_OPEN_DATE' | 'AMOUNT';
export type CertificateStatus = 'NEW' | 'DONE' | 'CANCELLED';

/** Форма на сайте – CreateCertificateRequest на бэкенде */
export interface CertificateForm {
  buyerName: string;
  buyerPhone: string;
  recipientName: string;
  kind: CertificateKind;
  tourId: number | null;
  tripDateId: number | null;
  amount: number | null;
  people: number;
  greeting: string;
}

/** Заявка на сертификат в кабинете менеджера */
export interface Certificate {
  id: number;
  createdAt: string;
  buyerName: string;
  buyerPhone: string;
  recipientName: string;
  kind: CertificateKind;
  tourId: number | null;
  tourName: string | null;
  tourDays: number | null;
  departureDate: string | null;
  amount: number | null;
  people: number;
  /** Сколько стоит; null – цена тура «по запросу» */
  total: number | null;
  greeting: string | null;
  status: CertificateStatus;
}
