// Вкладка «Заявки» кабинета менеджера.
// Брони сгруппированы по выездам (один тур + одна дата = один блок), сначала ближайшие выезды.
// Сверху – поиск, фильтры по стране и длительности (запоминаются), статусы и предупреждение о сгорающих бронях.
// Нажал на бронь – справа выезжает карточка со всем про клиента.
import { useEffect, useRef, useState, type CSSProperties, type FormEvent } from 'react';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { COUNTRY_LABEL, STATUS_LABEL, formatDateTime, formatDay, formatDeadline, formatSom, onlyDigits, parseIsoDate, plural, toIsoDate } from '../lib/format';
import type { Booking, BookingStatus, Country } from '../types';
import { ErrorBox, Loading } from '../components/States';
import { templatesFor, whatsappLink } from '../lib/messageTemplates';

// ---------- Статусы: вкладки и цвет точки ----------

type TabId = 'all' | 'new' | 'confirmed' | 'prepaid' | 'paid' | 'refund' | 'closed';

const TABS: { id: TabId; label: string; statuses: BookingStatus[] | null }[] = [
  { id: 'all', label: 'Все', statuses: null },
  { id: 'new', label: 'Новые', statuses: ['NEW'] },
  { id: 'confirmed', label: 'Подтверждены', statuses: ['CONFIRMED'] },
  { id: 'prepaid', label: 'Предоплата', statuses: ['PREPAID'] },
  { id: 'paid', label: 'Оплачены', statuses: ['PAID'] },
  { id: 'refund', label: 'Возврат и перенос', statuses: ['REFUND_REQUESTED', 'TRIP_CANCELLED'] },
  { id: 'closed', label: 'Отказы', statuses: ['CANCELLED', 'EXPIRED', 'REFUNDED'] }
];

const DOT: Record<BookingStatus, string> = {
  NEW: '#3B82F6', CONFIRMED: '#F59E0B', PREPAID: '#84CC16', PAID: '#16A34A',
  REFUND_REQUESTED: '#DC2626', TRIP_CANCELLED: '#DC2626',
  CANCELLED: '#BDBDBD', EXPIRED: '#BDBDBD', REFUNDED: '#BDBDBD'
};

const CLOSED: BookingStatus[] = ['CANCELLED', 'EXPIRED', 'REFUNDED'];
const ACTIVE: BookingStatus[] = ['NEW', 'CONFIRMED', 'PREPAID', 'PAID'];

// ---------- Фильтры по стране и длительности: каждый менеджер видит «свои» туры ----------

type CountryFilter = Country | 'ALL';
type DurationFilter = 'all' | 'one' | 'multi';

const COUNTRIES: CountryFilter[] = ['ALL', 'KG', 'KZ', 'UZ'];
const DURATIONS: { id: DurationFilter; label: string }[] = [
  { id: 'all', label: 'Все' },
  { id: 'one', label: '1 день' },
  { id: 'multi', label: '2 дня и больше' }
];

interface Filters {
  country: CountryFilter;
  duration: DurationFilter;
}

const filtersKey = (login: string) => `kettik.manager.filters.${login}`;

/** Выбор фильтров запоминаем в браузере – в следующий раз кабинет откроется так же */
function loadFilters(login: string): Filters {
  try {
    const saved = JSON.parse(localStorage.getItem(filtersKey(login)) ?? '{}');
    return {
      country: COUNTRIES.includes(saved.country) ? saved.country : 'ALL',
      duration: DURATIONS.some((d) => d.id === saved.duration) ? saved.duration : 'all'
    };
  } catch {
    return { country: 'ALL', duration: 'all' };
  }
}

function saveFilters(login: string, filters: Filters) {
  try {
    localStorage.setItem(filtersKey(login), JSON.stringify(filters));
  } catch {
    // браузер не даёт сохранить (приватный режим) – просто не запоминаем
  }
}

// ---------- Даты ----------

const todayIso = () => toIsoDate(new Date());

/** Сколько дней до выезда: 0 – сегодня, 1 – завтра, меньше нуля – уже прошёл */
function daysLeft(iso: string): number {
  return Math.round((parseIsoDate(iso).getTime() - parseIsoDate(todayIso()).getTime()) / 86_400_000);
}

/** «18 дек, пт» */
function shortDay(iso: string): string {
  const d = parseIsoDate(iso);
  const day = d.toLocaleDateString('ru-RU', { day: 'numeric', month: 'short' }).replace('.', '');
  return `${day}, ${d.toLocaleDateString('ru-RU', { weekday: 'short' })}`;
}

/** Бронь сгорит сегодня, если не оплатят */
function burnsToday(b: Booking): boolean {
  return (b.status === 'NEW' || b.status === 'CONFIRMED') && !!b.paymentDeadline
    && toIsoDate(new Date(b.paymentDeadline)) === todayIso();
}

const timeOf = (instant: string) => new Date(instant).toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' });

/** Что написать в колонке «Оплата» – коротко и словами */
function payInfo(b: Booking): { text: string; tone: 'red' | 'green' | '' } {
  if (b.status === 'REFUND_REQUESTED') return { text: `Вернуть ${formatSom(b.paidAmount || b.totalPrice)}`, tone: 'red' };
  if (b.status === 'TRIP_CANCELLED') return { text: b.paidBeforeTripCancel ? 'Перенос или возврат денег' : 'Перенести или закрыть', tone: 'red' };
  if (CLOSED.includes(b.status)) return { text: '', tone: '' };
  if (burnsToday(b)) return { text: `Сгорит сегодня в ${timeOf(b.paymentDeadline!)}`, tone: 'red' };
  if (b.paidAmount >= b.totalPrice) return { text: 'оплачено', tone: 'green' };
  if (b.paidAmount > 0) return { text: `${formatSom(b.paidAmount)} из ${formatSom(b.totalPrice)}`, tone: '' };
  return { text: `к оплате ${formatSom(b.totalPrice)}`, tone: '' };
}

// ---------- Выезд = блок броней ----------

interface TripBlock {
  key: string;
  tourId: number;
  tourName: string;
  departureDate: string;
  booked: number;
  capacity: number;
  /** Все брони выезда – для подсказок; rows – только те, что прошли фильтры */
  rows: Booking[];
  note: string;
  noteTone: 'red' | 'orange' | 'muted';
}

function tripNote(b: Booking, left: number): { note: string; noteTone: TripBlock['noteTone'] } {
  if (b.tripStatus === 'CANCELLED') return { note: 'выезд отменён', noteTone: 'red' };
  if (left < 0) return { note: 'выезд прошёл', noteTone: 'muted' };
  if (b.tripBookedSeats >= b.tripCapacity) return { note: 'мест нет', noteTone: 'red' };
  // «Под набор»: до выезда неделя или меньше, а людей меньше минимума
  if (!b.guaranteedDeparture && b.tripStatus !== 'CONFIRMED' && b.tripBookedSeats < b.minGroupSize && left <= 7) {
    return { note: 'недобор', noteTone: 'red' };
  }
  if (left === 0) return { note: 'сегодня', noteTone: 'orange' };
  if (left === 1) return { note: 'завтра', noteTone: 'orange' };
  if (left <= 3) return { note: `через ${plural(left, 'день', 'дня', 'дней')}`, noteTone: 'orange' };
  return { note: '', noteTone: 'muted' };
}

function groupByTrip(list: Booking[]): TripBlock[] {
  const blocks = new Map<string, TripBlock>();
  for (const b of list) {
    const key = b.tripDateId ? String(b.tripDateId) : `${b.tourId}|${b.departureDate}`;
    let block = blocks.get(key);
    if (!block) {
      block = {
        key, tourId: b.tourId, tourName: b.tourName, departureDate: b.departureDate,
        booked: b.tripBookedSeats, capacity: b.tripCapacity, rows: [],
        ...tripNote(b, daysLeft(b.departureDate))
      };
      blocks.set(key, block);
    }
    block.rows.push(b);
  }
  return Array.from(blocks.values()).sort((a, b) =>
    a.departureDate.localeCompare(b.departureDate) || a.tourName.localeCompare(b.tourName, 'ru'));
}

/**
 * Пастельный цвет блока – свой у каждого тура: менеджер сразу видит, где какой тур.
 * Цвет зависит от номера тура, поэтому у одного тура он всегда одинаковый.
 */
const TOUR_COLORS = [
  { bg: '#DCEEFC', line: '#8FC3EE' }, // голубой
  { bg: '#FFF1C2', line: '#EBCB5E' }, // жёлтый
  { bg: '#D9F2E3', line: '#86CFA3' }, // мятный
  { bg: '#FBDCE6', line: '#EDA0B8' }, // розовый
  { bg: '#E6DEF8', line: '#B6A3E8' }, // лавандовый
  { bg: '#FFE3CE', line: '#F0AF7C' }, // персиковый
  { bg: '#D6F0F0', line: '#7FC9C9' }, // бирюзовый
  { bg: '#EAF2CC', line: '#BCD271' }  // салатовый
];

function tourColor(tourId: number) {
  return TOUR_COLORS[Math.abs(tourId) % TOUR_COLORS.length];
}

// ---------- Вкладка «Заявки» ----------

export function BookingsPanel({ login, bookings, loading, error, reload, paymentDetails, onError, onToast }: {
  login: string;
  bookings: Booking[] | null;
  loading: boolean;
  error: Error | null;
  reload: () => void;
  paymentDetails: string;
  onError: (e: Error) => void;
  onToast: (text: string) => void;
}) {
  const [filters, setFilters] = useState<Filters>(() => loadFilters(login));
  const [tab, setTab] = useState<TabId>('all');
  const [search, setSearch] = useState('');
  const [onlyBurning, setOnlyBurning] = useState(false);
  const [showPast, setShowPast] = useState(false);
  const [collapsed, setCollapsed] = useState<Set<string>>(new Set());
  const [openId, setOpenId] = useState<number | null>(null);

  function changeFilters(next: Partial<Filters>) {
    const value = { ...filters, ...next };
    setFilters(value);
    saveFilters(login, value);
    setOpenId(null);
  }

  const all = bookings ?? [];
  // 1. Страна и длительность – «мои туры». От них считаются и счётчики на вкладках
  const mine = all.filter((b) =>
    (filters.country === 'ALL' || b.country === filters.country)
    && (filters.duration === 'all' || (filters.duration === 'one' ? b.durationDays <= 1 : b.durationDays > 1)));
  // 2. Прошедшие выезды прячем, пока не попросят
  const today = todayIso();
  const pastCount = new Set(mine.filter((b) => b.departureDate < today).map((b) => b.tripDateId)).size;
  const current = showPast ? mine : mine.filter((b) => b.departureDate >= today);
  // 3. Поиск по имени, телефону, номеру брони
  const query = search.trim().toLowerCase();
  const queryDigits = onlyDigits(query);
  const found = current.filter((b) => !query
    || b.customerName.toLowerCase().includes(query)
    || String(b.id) === query.replace(/^[#№]/, '')
    // по телефону ищем по цифрам: «0555 12 34 56» найдёт «+996 555 123 456»
    || (queryDigits.length >= 3 && onlyDigits(b.phone).includes(queryDigits.replace(/^0/, ''))));
  // 4. Статус и «сгорают сегодня»
  const statuses = TABS.find((t) => t.id === tab)!.statuses;
  const visible = found.filter((b) => (!statuses || statuses.includes(b.status)) && (!onlyBurning || burnsToday(b)));
  const blocks = groupByTrip(visible);
  const burning = found.filter(burnsToday).length;
  const opened = all.find((b) => b.id === openId) ?? null;

  function toggleBlock(key: string) {
    const next = new Set(collapsed);
    if (next.has(key)) next.delete(key); else next.add(key);
    setCollapsed(next);
  }

  return (
    <>
      <div className="bk-head">
        <h1 className="h-page">Заявки</h1>
        <div className="bk-head-right">
          <label className="bk-search">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
              <circle cx="11" cy="11" r="7" /><path d="M20 20l-3.5-3.5" />
            </svg>
            <input type="search" aria-label="Поиск" placeholder="Поиск по имени или телефону" value={search}
              onChange={(e) => setSearch(e.target.value)} />
          </label>
          <button type="button" className="btn btn-link btn-small" onClick={reload}>Обновить</button>
        </div>
      </div>

      <div className="bk-filters" role="group" aria-label="Фильтры">
        <div className="segmented" role="group" aria-label="Страна">
          {COUNTRIES.map((c) => (
            <button key={c} type="button" aria-pressed={filters.country === c} onClick={() => changeFilters({ country: c })}>
              {c === 'ALL' ? 'Все страны' : COUNTRY_LABEL[c]}
            </button>
          ))}
        </div>
        <div className="segmented" role="group" aria-label="Длительность">
          {DURATIONS.map((d) => (
            <button key={d.id} type="button" aria-pressed={filters.duration === d.id} onClick={() => changeFilters({ duration: d.id })}>
              {d.label}
            </button>
          ))}
        </div>
      </div>

      <nav className="bk-tabs" aria-label="Статусы">
        {TABS.map((t) => (
          <button key={t.id} type="button" aria-current={tab === t.id ? 'page' : undefined}
            onClick={() => { setTab(t.id); setOnlyBurning(false); }}>
            {t.label} <span className="bk-tab-count">{t.statuses ? found.filter((b) => t.statuses!.includes(b.status)).length : found.length}</span>
          </button>
        ))}
      </nav>

      {burning > 0 && (
        <button type="button" className="bk-burn" aria-pressed={onlyBurning}
          onClick={() => { setOnlyBurning(!onlyBurning); setTab('all'); }}>
          <span className="bk-dot" style={{ background: '#D93025' }} />
          {onlyBurning
            ? 'Показаны только сгорающие сегодня · показать все'
            : `${plural(burning, 'бронь сгорит', 'брони сгорят', 'броней сгорят')} сегодня без оплаты`}
        </button>
      )}

      {error && <ErrorBox error={error} />}
      {!error && loading && !bookings && <Loading text="Загружаем заявки…" />}
      {!error && bookings && blocks.length === 0 && (
        <div className="empty"><p>{all.length === 0 ? 'Заявок пока нет.' : 'Под эти фильтры броней нет.'}</p></div>
      )}

      <div className="bk-blocks">
        {blocks.map((g) => {
          const isOpen = !collapsed.has(g.key);
          return (
            <section key={g.key} className="bk-trip" aria-label={`${g.tourName}, ${formatDay(g.departureDate)}`}
              style={{ '--tour-bg': tourColor(g.tourId).bg, '--tour-line': tourColor(g.tourId).line } as CSSProperties}>
              <button type="button" className="bk-trip-head" aria-expanded={isOpen} onClick={() => toggleBlock(g.key)}>
                <span className="bk-when">{shortDay(g.departureDate)}</span>
                <span className="bk-tour">
                  {g.tourName}
                  {g.note && <span className={`bk-note bk-note-${g.noteTone}`}>{g.note}</span>}
                </span>
                <span className="bk-seats">{g.booked} из {g.capacity} мест</span>
                <span className="bk-arrow" aria-hidden="true">{isOpen ? '▾' : '▸'}</span>
              </button>
              {isOpen && (
                <ul className="bk-rows">
                  {g.rows.map((b) => {
                    const pay = payInfo(b);
                    return (
                      <li key={b.id}>
                        <button type="button" className={`bk-row ${openId === b.id ? 'is-open' : ''}`}
                          aria-expanded={openId === b.id} onClick={() => setOpenId(openId === b.id ? null : b.id)}>
                          <span className="bk-name"><strong>{b.customerName}</strong><span className="muted"> · {b.people} чел.</span></span>
                          <span className={`bk-pay ${pay.tone ? `bk-pay-${pay.tone}` : ''}`}>{pay.text}</span>
                          <span className="bk-status"><span className="bk-dot" style={{ background: DOT[b.status] }} />{STATUS_LABEL[b.status]}</span>
                        </button>
                      </li>
                    );
                  })}
                </ul>
              )}
            </section>
          );
        })}
      </div>

      {pastCount > 0 && (
        <button type="button" className="btn btn-link btn-small bk-past" onClick={() => setShowPast(!showPast)}>
          {showPast ? 'Скрыть прошедшие выезды' : `Показать прошедшие выезды (${pastCount})`}
        </button>
      )}

      {opened && (
        <BookingDrawer
          key={opened.id}
          booking={opened}
          paymentDetails={paymentDetails}
          onClose={() => setOpenId(null)}
          onChanged={(text) => { onToast(text); reload(); }}
          onError={onError}
        />
      )}
    </>
  );
}

// ---------- Карточка брони справа ----------

function BookingDrawer({ booking: b, paymentDetails, onClose, onChanged, onError }: {
  booking: Booking;
  paymentDetails: string;
  onClose: () => void;
  onChanged: (toast: string) => void;
  onError: (e: Error) => void;
}) {
  const closeRef = useRef<HTMLButtonElement>(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;

  // Esc закрывает карточку; при открытии фокус на крестике – удобно с клавиатуры
  useEffect(() => {
    closeRef.current?.focus();
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') onCloseRef.current(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  const active = ACTIVE.includes(b.status);
  const pct = b.totalPrice ? Math.min(100, Math.round((b.paidAmount / b.totalPrice) * 100)) : 0;
  const templates = templatesFor(b, paymentDetails);

  return (
    <>
      <div className="drawer-backdrop" onClick={onClose} aria-hidden="true" />
      <aside className="drawer" role="dialog" aria-modal="true" aria-labelledby="drawer-title">
        <div className="drawer-top">
          <div>
            <div className="muted small">Бронь №{b.id} · создана {formatDateTime(b.createdAt)}</div>
            <h2 id="drawer-title" className="drawer-name">{b.customerName}</h2>
            <a href={`https://wa.me/${onlyDigits(b.phone)}`} target="_blank" rel="noopener noreferrer">{b.phone}</a>
          </div>
          <button ref={closeRef} type="button" className="drawer-close" aria-label="Закрыть" onClick={onClose}>×</button>
        </div>

        <div className="drawer-trip">
          <strong>{b.tourName}</strong>
          <span className="muted">{formatDay(b.departureDate)} · {COUNTRY_LABEL[b.country]} · {plural(b.durationDays, 'день', 'дня', 'дней')}</span>
          <span className="muted">{b.people} чел. · {formatSom(b.totalPrice)}</span>
          <span className="bk-status"><span className="bk-dot" style={{ background: DOT[b.status] }} />{STATUS_LABEL[b.status]}</span>
        </div>

        {active && (
          <div className="drawer-section">
            <h3>Оплата</h3>
            <div className="drawer-bar"><span style={{ width: `${pct}%` }} /></div>
            <p className="muted small" style={{ margin: 0 }}>
              Получено {formatSom(b.paidAmount)} из {formatSom(b.totalPrice)}
              {b.paidAmount < b.totalPrice && b.paymentDeadline && (b.status === 'NEW' || b.status === 'CONFIRMED') && (
                <span style={{ color: burnsToday(b) ? '#C5221F' : undefined }}> · оплатить до {formatDeadline(b.paymentDeadline)}</span>
              )}
            </p>
            {b.paidAmount < b.totalPrice && <PaymentForm booking={b} onSaved={() => onChanged(`Оплата по брони №${b.id} записана`)} onError={onError} />}
          </div>
        )}

        {active && <StatusActions booking={b} onChanged={onChanged} onError={onError} />}
        {b.status === 'REFUND_REQUESTED' && <RefundForm booking={b} onSaved={() => onChanged(`Возврат по брони №${b.id} оформлен`)} onError={onError} />}
        {b.status === 'TRIP_CANCELLED' && <ResolveForm booking={b} onSaved={() => onChanged(`Бронь №${b.id} обновлена`)} onError={onError} />}

        {templates.length > 0 && (
          <div className="drawer-section">
            <h3>Написать в WhatsApp</h3>
            <div className="drawer-chips">
              {templates.map((t) => (
                <a key={t.id} href={whatsappLink(b.phone, t.text)} target="_blank" rel="noopener noreferrer" title={t.text}>{t.label}</a>
              ))}
            </div>
            {!paymentDetails && templates.some((t) => t.id === 'pay' || t.id === 'remind') && (
              <p className="muted small" style={{ margin: 0 }}>Реквизиты не заданы – в тексте будет «[реквизиты]». Админ задаёт их в KETTIK_PAYMENT_DETAILS.</p>
            )}
          </div>
        )}

        <div className="drawer-section">
          <h3>История</h3>
          <BookingHistoryList bookingId={b.id} version={b.status + b.paidAmount + (b.managerNote ?? '')} />
        </div>

        <NoteForm booking={b} onSaved={() => onChanged('Заметка сохранена')} onError={onError} />
      </aside>
    </>
  );
}

/** «Подтвердить» и «Отказ». Отказ переспрашиваем: отменённую бронь не вернуть. */
function StatusActions({ booking: b, onChanged, onError }: {
  booking: Booking; onChanged: (toast: string) => void; onError: (e: Error) => void;
}) {
  const [confirmCancel, setConfirmCancel] = useState(false);
  const [saving, setSaving] = useState(false);

  async function setStatus(status: BookingStatus, toast: string) {
    setSaving(true);
    try {
      await api.updateBooking(b.id, status, b.managerNote ?? '');
      onChanged(toast);
    } catch (e) {
      onError(e as Error);
      setSaving(false);
    }
  }

  return (
    <div className="drawer-section">
      <div className="drawer-actions">
        {b.status === 'NEW' && (
          <button type="button" className="btn btn-outline" disabled={saving}
            onClick={() => setStatus('CONFIRMED', `Бронь №${b.id} подтверждена`)}>Подтвердить</button>
        )}
        <button type="button" className="btn btn-danger-outline" disabled={saving}
          onClick={() => confirmCancel ? setStatus('CANCELLED', `Бронь №${b.id}: отказ`) : setConfirmCancel(true)}>
          {confirmCancel ? 'Да, оформить отказ' : 'Отказ'}
        </button>
        {confirmCancel && <button type="button" className="btn btn-link" onClick={() => setConfirmCancel(false)}>Не надо</button>}
      </div>
      {confirmCancel && (
        <p className="muted small" style={{ margin: 0 }}>
          Места вернутся в продажу, а отменённую бронь восстановить нельзя.
          {b.paidAmount > 0 ? ` Клиент уже заплатил ${formatSom(b.paidAmount)} – деньги нужно вернуть.` : ''}
        </p>
      )}
    </div>
  );
}

function NoteForm({ booking, onSaved, onError }: { booking: Booking; onSaved: () => void; onError: (e: Error) => void }) {
  const [note, setNote] = useState(booking.managerNote ?? '');
  const [saving, setSaving] = useState(false);
  const changed = note.trim() !== (booking.managerNote ?? '');

  async function submit(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    try {
      // Тот же статус – сервер меняет только заметку
      await api.updateBooking(booking.id, booking.status, note);
      onSaved();
    } catch (e) {
      onError(e as Error);
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="drawer-section" onSubmit={submit}>
      <label htmlFor={`note-${booking.id}`}><h3>Заметка</h3></label>
      <textarea id={`note-${booking.id}`} rows={2} maxLength={1000} value={note} onChange={(e) => setNote(e.target.value)}
        placeholder="Например: попросила место у окна" />
      {changed && <button type="submit" className="btn btn-small" disabled={saving} style={{ alignSelf: 'flex-start' }}>Сохранить заметку</button>}
    </form>
  );
}

/** Кто и когда что делал с бронью: «Айгерим – записала оплату», «Клиент – отменил», «Система – не оплатили вовремя». */
function BookingHistoryList({ bookingId, version }: { bookingId: number; version: string }) {
  // version меняется после правки брони – тогда история загружается заново
  const { data, error, loading } = useAsync(() => api.bookingHistory(bookingId), [bookingId, version]);
  if (error) return <ErrorBox error={error} />;
  if (loading && !data) return <span className="muted small">Загружаем историю…</span>;
  if (!data || data.length === 0) {
    return <span className="muted small">Истории пока нет: бронь создана до того, как её начали записывать.</span>;
  }
  return (
    <ol className="drawer-history" aria-label={`История брони №${bookingId}`}>
      {data.map((e, i) => (
        <li key={i}>
          <span className="muted">{formatDateTime(e.at)}</span>
          <span><strong>{e.actor}</strong> – {e.text}</span>
        </li>
      ))}
    </ol>
  );
}

/** Записать полученные деньги: предоплату или доплату. Сервер сам поставит «Предоплата» или «Оплачена». */
function PaymentForm({ booking, onSaved, onError }: {
  booking: Booking; onSaved: () => void; onError: (e: Error) => void;
}) {
  const left = booking.totalPrice - booking.paidAmount;
  const suggested = booking.paidAmount === 0 && booking.paymentPlan === 'PREPAYMENT' ? booking.minimumPayment : left;
  const [amount, setAmount] = useState(String(suggested));
  const [saving, setSaving] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const value = Number(amount);
    if (!value || value <= 0) return;
    setSaving(true);
    try {
      await api.recordPayment(booking.id, value);
      onSaved();
    } catch (e) {
      onError(e as Error);
      setSaving(false);
    }
  }

  return (
    <form className="drawer-pay" onSubmit={submit}>
      <input aria-label="Получено, сом" inputMode="numeric" value={amount}
        onChange={(e) => setAmount(e.target.value.replace(/\D/g, ''))} />
      <button type="submit" className="btn btn-small" disabled={saving}>Записать оплату</button>
      <p className="muted small" style={{ flexBasis: '100%', margin: 0 }}>
        {booking.paymentPlan === 'PREPAYMENT' && booking.paidAmount === 0 ? `Минимальная предоплата – ${formatSom(booking.minimumPayment)}. ` : ''}
        Клиенту придёт уведомление в Telegram.
      </p>
    </form>
  );
}

/** Клиент отказался от оплаченной брони вовремя – менеджер возвращает деньги и закрывает бронь. */
function RefundForm({ booking, onSaved, onError }: {
  booking: Booking; onSaved: () => void; onError: (e: Error) => void;
}) {
  const [confirm, setConfirm] = useState(false);
  const [saving, setSaving] = useState(false);
  const amount = booking.paidAmount || booking.totalPrice;

  async function refund() {
    if (!confirm) {
      setConfirm(true);
      return;
    }
    setSaving(true);
    try {
      await api.refundBooking(booking.id);
      onSaved();
    } catch (e) {
      onError(e as Error);
      setSaving(false);
    }
  }

  return (
    <div className="drawer-section">
      <h3>Возврат</h3>
      <p style={{ margin: 0 }}>Клиент отказался от поездки (за 7+ дней). Верните <strong>{formatSom(amount)}</strong> и отметьте возврат.</p>
      <div className="drawer-actions">
        <button type="button" className="btn btn-small" disabled={saving} onClick={refund}>
          {confirm ? 'Да, деньги вернули' : 'Возврат оформлен'}
        </button>
        {confirm && <button type="button" className="btn btn-link" onClick={() => setConfirm(false)}>Не надо</button>}
      </div>
    </div>
  );
}

/** Выезд отменён: перенести бронь на другую дату того же тура или вернуть деньги. */
function ResolveForm({ booking, onSaved, onError }: {
  booking: Booking; onSaved: () => void; onError: (e: Error) => void;
}) {
  // Свободные даты того же тура, куда влезает вся группа клиента
  const { data: tour, loading } = useAsync(() => api.getTour(booking.tourId), [booking.tourId]);
  const options = (tour?.dates ?? []).filter(
    (d) => d.status !== 'CANCELLED' && d.availableSeats >= booking.people && d.departureDate !== booking.departureDate
  );
  const [dateId, setDateId] = useState<number | ''>('');
  const [confirmRefund, setConfirmRefund] = useState(false);
  const [saving, setSaving] = useState(false);

  async function run(action: () => Promise<unknown>) {
    setSaving(true);
    try {
      await action();
      onSaved();
    } catch (e) {
      onError(e as Error);
      setSaving(false);
    }
  }

  function transfer(event: FormEvent) {
    event.preventDefault();
    if (dateId !== '') run(() => api.transferBooking(booking.id, dateId));
  }

  function refund() {
    if (!confirmRefund) {
      setConfirmRefund(true);
      return;
    }
    run(() => api.refundBooking(booking.id));
  }

  return (
    <div className="drawer-section">
      <h3>Выезд отменён</h3>
      <p className="muted small" style={{ margin: 0 }}>
        Перенесите бронь на другую дату (статус и оплата сохранятся) или оформите возврат.
      </p>
      <form className="drawer-pay" onSubmit={transfer}>
        <select aria-label="Перенести на дату" value={dateId} disabled={loading || options.length === 0}
          onChange={(e) => setDateId(e.target.value ? Number(e.target.value) : '')}>
          <option value="">{loading ? 'Загружаем даты…' : options.length ? 'Выберите дату' : 'Нет дат со свободными местами'}</option>
          {options.map((d) => (
            <option key={d.id} value={d.id}>{formatDay(d.departureDate)} – свободно {d.availableSeats}</option>
          ))}
        </select>
        <button type="submit" className="btn btn-small" disabled={saving || dateId === ''}>Перенести</button>
      </form>
      <div className="drawer-actions">
        <button type="button" className="btn btn-outline btn-small" disabled={saving} onClick={refund}>
          {confirmRefund ? 'Да, оформить возврат' : 'Возврат 100%'}
        </button>
        {confirmRefund && <button type="button" className="btn btn-link" onClick={() => setConfirmRefund(false)}>Не надо</button>}
      </div>
      {confirmRefund && (
        <p className="muted small" style={{ margin: 0 }}>
          {booking.paidBeforeTripCancel
            ? `Клиенту нужно вернуть ${formatSom(booking.paidAmount || booking.totalPrice)}. Нажмите ещё раз, чтобы подтвердить.`
            : 'Оплаты не было – бронь просто закроется. Нажмите ещё раз, чтобы подтвердить.'}
        </p>
      )}
    </div>
  );
}
