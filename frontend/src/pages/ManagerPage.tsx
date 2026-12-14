// Кабинет менеджера: вход, заявки (воронка продаж), выезды. Админу – ещё вкладка «Туры».
import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api, ApiError } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { CANCEL_REASON_LABEL, COUNTRY_LABEL, STATUS_LABEL, TRIP_STATUS_LABEL, bookingsWord, formatDateTime, formatDay, formatSom, onlyDigits } from '../lib/format';
import type { Booking, BookingStatus, CancelReason, CurrentUser, ManagerTrip } from '../types';
import { ErrorBox, Loading } from '../components/States';
import { AdminToursPanel } from './AdminTours';

/** Статусы, которые менеджер ставит вручную */
const STATUSES: BookingStatus[] = ['NEW', 'CONFIRMED', 'PAID', 'CANCELLED'];
/** Для фильтра – ещё и статусы после отмены выезда */
const FILTER_STATUSES: BookingStatus[] = ['NEW', 'CONFIRMED', 'PREPAID', 'PAID', 'REFUND_REQUESTED', 'CANCELLED', 'EXPIRED',
  'TRIP_CANCELLED', 'REFUNDED'];

interface Toast {
  text: string;
  error?: boolean;
}

/**
 * Страница менеджера: сначала узнаём, вошёл ли он (GET /api/auth/me).
 * Не вошёл – показываем форму входа, вошёл – заявки.
 */
export function ManagerPage() {
  // undefined – ещё проверяем, null – не вошёл
  const [user, setUser] = useState<CurrentUser | null | undefined>(undefined);

  useEffect(() => {
    // Вошёл клиент сайта (роль CUSTOMER), а не менеджер – показываем форму входа менеджера
    api.me().then((u) => setUser(u.roles.includes('ROLE_MANAGER') ? u : null)).catch(() => setUser(null));
  }, []);

  async function logout() {
    try {
      await api.logout();
    } finally {
      setUser(null);
    }
  }

  return (
    <>
      <ManagerHeader user={user ?? null} onLogout={logout} />
      {user === undefined && <Loading text="Проверяем вход…" />}
      {user === null && <LoginForm onLogin={setUser} />}
      {user && <ManagerDashboard isAdmin={user.roles.includes('ROLE_ADMIN')} onUnauthorized={() => setUser(null)} />}
    </>
  );
}

function ManagerHeader({ user, onLogout }: { user: CurrentUser | null; onLogout: () => void }) {
  return (
    <header className="header">
      <div className="header-pill">
        <Link to="/" className="logo">Kettik</Link>
        <nav className="nav" aria-label="Меню менеджера">
          <Link to="/manager" aria-current="page">Заявки</Link>
          <Link to="/">Сайт для клиентов</Link>
        </nav>
        {user && (
          <div className="header-actions">
            <span className="muted small">{user.username}</span>
            <button type="button" className="btn btn-outline" onClick={onLogout}>Выйти</button>
          </div>
        )}
      </div>
    </header>
  );
}

function LoginForm({ onLogin }: { onLogin: (user: CurrentUser) => void }) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!username.trim() || !password) {
      setError('Введите логин и пароль');
      return;
    }
    setSending(true);
    setError('');
    try {
      onLogin(await api.login(username.trim(), password));
    } catch (e) {
      setError((e as Error).message);
      setPassword('');
      setSending(false);
    }
  }

  return (
    <main className="page slim">
      <div className="login-card">
        <h1 className="h-page">Вход для менеджера</h1>
        <p className="sublead">Заявки клиентов доступны только сотрудникам Kettik.</p>
        <form className="form" onSubmit={submit} noValidate>
          <div className="field">
            <label htmlFor="login-username" className="label">Логин</label>
            <input id="login-username" autoComplete="username" value={username} onChange={(e) => setUsername(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="login-password" className="label">Пароль</label>
            <input id="login-password" type="password" autoComplete="current-password" value={password}
              onChange={(e) => setPassword(e.target.value)} />
          </div>
          {error && <p className="alert" role="alert">{error}</p>}
          <button type="submit" className="btn btn-block" disabled={sending}>{sending ? 'Входим…' : 'Войти'}</button>
        </form>
      </div>
    </main>
  );
}

function ManagerDashboard({ isAdmin, onUnauthorized }: { isAdmin: boolean; onUnauthorized: () => void }) {
  const { data, error, loading, reload } = useAsync(() => api.getBookings(), []);
  const [filter, setFilter] = useState<BookingStatus | ''>('');
  const [editingId, setEditingId] = useState<number | null>(null);
  const [toast, setToast] = useState<Toast | null>(null);
  // /manager?tour=5 – сразу открыть редактор тура (например, из предпросмотра)
  const [params] = useSearchParams();
  const openTourId = isAdmin && params.get('tour') ? Number(params.get('tour')) : undefined;
  const [tab, setTab] = useState<'bookings' | 'trips' | 'tours'>(openTourId ? 'tours' : 'bookings');

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(null), 3000);
    return () => clearTimeout(timer);
  }, [toast]);

  // Сессия истекла (или менеджер вышел в другой вкладке) – возвращаем на форму входа
  useEffect(() => {
    if (error instanceof ApiError && error.status === 401) onUnauthorized();
  }, [error, onUnauthorized]);

  function handleError(e: Error) {
    if (e instanceof ApiError && e.status === 401) onUnauthorized();
    else setToast({ text: e.message, error: true });
  }

  const all = data ?? [];
  const rows = filter ? all.filter((b) => b.status === filter) : all;
  const count = (s: BookingStatus) => all.filter((b) => b.status === s).length;
  // Выручка – сколько реально получили (предоплаты тоже), без возвращённых денег
  const revenue = all.filter((b) => b.status === 'PAID' || b.status === 'PREPAID')
    .reduce((sum, b) => sum + (b.paidAmount || (b.status === 'PAID' ? b.totalPrice : 0)), 0);

  return (
    <>
      <main className="page">
        <div className="segmented" role="tablist" aria-label="Раздел" style={{ marginBottom: 20 }}>
          <button type="button" role="tab" aria-selected={tab === 'bookings'} aria-pressed={tab === 'bookings'} onClick={() => setTab('bookings')}>
            Заявки
          </button>
          <button type="button" role="tab" aria-selected={tab === 'trips'} aria-pressed={tab === 'trips'} onClick={() => setTab('trips')}>
            Выезды
          </button>
          {isAdmin && (
            <button type="button" role="tab" aria-selected={tab === 'tours'} aria-pressed={tab === 'tours'} onClick={() => setTab('tours')}>
              Туры
            </button>
          )}
        </div>

        {tab === 'tours' && isAdmin ? (
          <AdminToursPanel onError={handleError} onToast={(text) => setToast({ text })} initialTourId={openTourId} />
        ) : tab === 'trips' ? (
          <TripsPanel
            isAdmin={isAdmin}
            onError={handleError}
            onToast={(text) => setToast({ text })}
            onBookingsChanged={reload}
          />
        ) : (
        <>
        <div className="between" style={{ flexWrap: 'wrap' }}>
          <h1 className="h-page">Заявки</h1>
          <button type="button" className="btn btn-outline btn-small" onClick={reload}>Обновить</button>
        </div>
        <p className="sublead" style={{ marginBottom: 0 }}>Брони с сайта. Меняйте статус по мере работы с клиентом.</p>

        <div className="stats">
          <Stat label="Новые" value={count('NEW')} />
          <Stat label="Подтверждены" value={count('CONFIRMED')} />
          <Stat label="Предоплата" value={count('PREPAID')} />
          <Stat label="Оплачены" value={count('PAID')} />
          <Stat label="Отказы и неоплаченные" value={count('CANCELLED') + count('EXPIRED')} />
          <Stat label="Нужен перенос или возврат" value={count('TRIP_CANCELLED') + count('REFUND_REQUESTED')}
            warn={count('TRIP_CANCELLED') + count('REFUND_REQUESTED') > 0} />
          <Stat label="Выручка (оплачено)" value={formatSom(revenue)} />
        </div>

        <div className="toolbar" style={{ marginTop: 20 }}>
          <div className="group" role="group" aria-label="Статус">
            {([['', 'Все'], ...FILTER_STATUSES.map((s) => [s, STATUS_LABEL[s]])] as [BookingStatus | '', string][]).map(([id, label]) => (
              <button key={id} type="button" className="pill" aria-pressed={filter === id} onClick={() => setFilter(id)}>{label}</button>
            ))}
          </div>
        </div>

        {error && !(error instanceof ApiError && error.status === 401) && <div style={{ marginTop: 20 }}><ErrorBox error={error} /></div>}
        {!error && loading && !data && <Loading text="Загружаем заявки…" />}
        {!error && data && rows.length === 0 && <div className="empty" style={{ marginTop: 20 }}><p>Заявок пока нет.</p></div>}
        {!error && rows.length > 0 && (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>№</th><th>Создана</th><th>Клиент</th><th>Тур и дата</th>
                  <th>Чел.</th><th>Сумма</th><th>Статус</th><th>Заметка</th><th />
                </tr>
              </thead>
              <tbody>
                {rows.map((b) => (
                  <BookingRow
                    key={b.id}
                    booking={b}
                    editing={editingId === b.id}
                    onEdit={() => setEditingId(b.id)}
                    onCancelEdit={() => setEditingId(null)}
                    onSaved={() => {
                      setEditingId(null);
                      setToast({ text: `Заявка #${b.id} обновлена` });
                      reload();
                    }}
                    onError={handleError}
                  />
                ))}
              </tbody>
            </table>
          </div>
        )}
        </>
        )}
      </main>

      {toast && <div className={`toast ${toast.error ? 'error' : ''}`} role="status">{toast.text}</div>}
    </>
  );
}

function Stat({ label, value, warn }: { label: string; value: number | string; warn?: boolean }) {
  return (
    <div className={`stat ${warn ? 'stat-warn' : ''}`}>
      <div className="muted small">{label}</div>
      <div className="n">{value}</div>
    </div>
  );
}

interface RowProps {
  booking: Booking;
  editing: boolean;
  onEdit: () => void;
  onCancelEdit: () => void;
  onSaved: () => void;
  onError: (e: Error) => void;
}

function BookingRow({ booking: b, editing, onEdit, onCancelEdit, onSaved, onError }: RowProps) {
  return (
    <>
      <tr>
        <td>#{b.id}</td>
        <td className="muted">{formatDateTime(b.createdAt)}</td>
        <td>
          <strong>{b.customerName}</strong><br />
          <a href={`https://wa.me/${onlyDigits(b.phone)}`} target="_blank" rel="noopener noreferrer">{b.phone}</a>
        </td>
        <td>{b.tourName}<br /><span className="muted">{formatDay(b.departureDate)}</span></td>
        <td>{b.people}</td>
        <td style={{ whiteSpace: 'nowrap' }}>
          {formatSom(b.totalPrice)}
          {b.paidAmount > 0 && b.paidAmount < b.totalPrice && (
            <span className="small" style={{ display: 'block', color: 'var(--ok)' }}>оплачено {formatSom(b.paidAmount)}</span>
          )}
          {(b.status === 'NEW' || b.status === 'CONFIRMED') && b.paymentDeadline && (
            <span className="small" style={{ display: 'block', color: 'var(--warn)' }} title="Без оплаты бронь отменится сама">
              {b.paymentPlan === 'PREPAYMENT' ? 'предоплата' : 'оплата'} до {formatDateTime(b.paymentDeadline)}
            </span>
          )}
        </td>
        <td><span className={`chip chip-${b.status}`}>{STATUS_LABEL[b.status]}</span></td>
        <td className="muted">
          {b.status === 'TRIP_CANCELLED' && (
            <span className="small" style={{ color: 'var(--danger)', display: 'block' }}>
              {b.cancelReason ? CANCEL_REASON_LABEL[b.cancelReason] : 'выезд отменён'}
              {b.paidBeforeTripCancel ? ' · была оплата' : ''}
            </span>
          )}
          {b.managerNote || (b.status === 'TRIP_CANCELLED' ? '' : '–')}
        </td>
        <td>
          {!editing && (b.status === 'NEW' || b.status === 'CONFIRMED' || b.status === 'PREPAID' || b.status === 'PAID') && (
            <button type="button" className="btn btn-outline btn-small" onClick={onEdit}>
              {b.status === 'PAID' ? 'Изменить' : 'Оплата / статус'}
            </button>
          )}
          {!editing && b.status === 'TRIP_CANCELLED' && (
            <button type="button" className="btn btn-small" onClick={onEdit}>Перенос / возврат</button>
          )}
          {!editing && b.status === 'REFUND_REQUESTED' && (
            <button type="button" className="btn btn-small" onClick={onEdit}>Оформить возврат</button>
          )}
        </td>
      </tr>
      {editing && (
        <tr className="edit-row">
          <td colSpan={9}>
            {b.status === 'TRIP_CANCELLED'
              ? <ResolveForm booking={b} onCancel={onCancelEdit} onSaved={onSaved} onError={onError} />
              : b.status === 'REFUND_REQUESTED'
                ? <RefundForm booking={b} onCancel={onCancelEdit} onSaved={onSaved} onError={onError} />
                : (
                  <>
                    {b.paidAmount < b.totalPrice && <PaymentForm booking={b} onSaved={onSaved} onError={onError} />}
                    <EditForm booking={b} onCancel={onCancelEdit} onSaved={onSaved} onError={onError} />
                  </>
                )}
          </td>
        </tr>
      )}
    </>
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
    <form className="edit-box" onSubmit={submit} style={{ marginBottom: 10 }}>
      <div className="field" style={{ flex: '0 1 200px' }}>
        <label className="label" htmlFor={`pay-${booking.id}`}>Получено, сом</label>
        <input id={`pay-${booking.id}`} inputMode="numeric" value={amount}
          onChange={(e) => setAmount(e.target.value.replace(/\D/g, ''))} />
      </div>
      <button type="submit" className="btn btn-small" disabled={saving}>Записать оплату</button>
      <p className="muted small" style={{ flexBasis: '100%', margin: 0 }}>
        Оплачено {formatSom(booking.paidAmount)} из {formatSom(booking.totalPrice)}, осталось {formatSom(left)}.
        {booking.paymentPlan === 'PREPAYMENT' ? ` Минимальная предоплата – ${formatSom(booking.minimumPayment)}.` : ''}
        {' '}Клиенту придёт уведомление в Telegram.
      </p>
    </form>
  );
}

/** Клиент отказался от оплаченной брони вовремя – менеджер возвращает деньги и закрывает бронь. */
function RefundForm({ booking, onCancel, onSaved, onError }: {
  booking: Booking; onCancel: () => void; onSaved: () => void; onError: (e: Error) => void;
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
    <div className="edit-box">
      <span>Клиент отказался от поездки (за 7+ дней). Верните <strong>{formatSom(amount)}</strong> и отметьте возврат.</span>
      <button type="button" className="btn btn-small" disabled={saving} onClick={refund}>
        {confirm ? 'Да, деньги вернули' : 'Возврат оформлен'}
      </button>
      <button type="button" className="btn btn-link" onClick={onCancel}>Отмена</button>
    </div>
  );
}

function EditForm({ booking, onCancel, onSaved, onError }: {
  booking: Booking; onCancel: () => void; onSaved: () => void; onError: (e: Error) => void;
}) {
  const [status, setStatus] = useState<BookingStatus>(booking.status);
  const [note, setNote] = useState(booking.managerNote ?? '');
  const [confirmCancel, setConfirmCancel] = useState(false);
  const [saving, setSaving] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    // Отказ нельзя отменить, поэтому переспрашиваем
    if (status === 'CANCELLED' && !confirmCancel) {
      setConfirmCancel(true);
      return;
    }
    setSaving(true);
    try {
      await api.updateBooking(booking.id, status, note);
      onSaved();
    } catch (e) {
      onError(e as Error);
      setSaving(false);
    }
  }

  return (
    <form className="edit-box" onSubmit={submit}>
      <div className="field" style={{ flex: '0 1 200px' }}>
        <label className="label" htmlFor={`st-${booking.id}`}>Статус</label>
        <select id={`st-${booking.id}`} value={status} onChange={(e) => { setStatus(e.target.value as BookingStatus); setConfirmCancel(false); }}>
          {STATUSES.map((s) => <option key={s} value={s}>{STATUS_LABEL[s]}</option>)}
        </select>
      </div>
      <div className="field">
        <label className="label" htmlFor={`nt-${booking.id}`}>Заметка</label>
        <input id={`nt-${booking.id}`} value={note} onChange={(e) => setNote(e.target.value)}
          placeholder="Например: оплатит наличными при посадке" />
      </div>
      <button type="submit" className="btn btn-small" disabled={saving}>
        {confirmCancel ? 'Да, оформить отказ' : 'Сохранить'}
      </button>
      <button type="button" className="btn btn-link" onClick={onCancel}>Отмена</button>
      <p className="muted small" style={{ flexBasis: '100%', margin: 0 }}>
        {confirmCancel
          ? 'Места вернутся в продажу, а отменённую бронь восстановить нельзя. Нажмите ещё раз, чтобы подтвердить.'
          : 'При статусе «Отказ» места вернутся в продажу. «Оплачена» = получена вся сумма; частичную оплату записывайте выше.'}
      </p>
    </form>
  );
}

// ---------- Перенос или возврат по брони с отменённого выезда ----------

function ResolveForm({ booking, onCancel, onSaved, onError }: {
  booking: Booking; onCancel: () => void; onSaved: () => void; onError: (e: Error) => void;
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
    <div className="resolve">
      <form className="edit-box" onSubmit={transfer}>
        <div className="field" style={{ flex: '1 1 260px' }}>
          <label className="label" htmlFor={`tr-${booking.id}`}>Перенести на дату</label>
          <select id={`tr-${booking.id}`} value={dateId} disabled={loading || options.length === 0}
            onChange={(e) => setDateId(e.target.value ? Number(e.target.value) : '')}>
            <option value="">{loading ? 'Загружаем даты…' : options.length ? 'Выберите дату' : 'Нет дат со свободными местами'}</option>
            {options.map((d) => (
              <option key={d.id} value={d.id}>{formatDay(d.departureDate)} – свободно {d.availableSeats}</option>
            ))}
          </select>
        </div>
        <button type="submit" className="btn btn-small" disabled={saving || dateId === ''}>Перенести</button>
        <span className="muted small">или</span>
        <button type="button" className="btn btn-outline btn-small" disabled={saving} onClick={refund}>
          {confirmRefund ? 'Да, оформить возврат' : 'Возврат 100%'}
        </button>
        <button type="button" className="btn btn-link" onClick={onCancel}>Отмена</button>
      </form>
      <p className="muted small" style={{ margin: '8px 0 0' }}>
        {confirmRefund
          ? booking.paidBeforeTripCancel
            ? `Клиенту нужно вернуть ${formatSom(booking.paidAmount || booking.totalPrice)}. Нажмите ещё раз, чтобы подтвердить.`
            : 'Оплаты не было – бронь просто закроется. Нажмите ещё раз, чтобы подтвердить.'
          : 'При переносе бронь сохранит свой статус (оплаченная останется оплаченной).'}
      </p>
    </div>
  );
}

// ---------- Вкладка «Выезды» ----------

const REASONS: CancelReason[] = ['WEATHER', 'LOW_DEMAND', 'OTHER'];

/** Готовый текст для WhatsApp: менеджеру остаётся только нажать «Отправить» */
function whatsappLink(b: Booking): string {
  const reason = b.cancelReason === 'WEATHER' ? ' из-за погодных условий'
    : b.cancelReason === 'LOW_DEMAND' ? ', так как не набралась группа' : '';
  const text = `Здравствуйте, ${b.customerName}! К сожалению, выезд «${b.tourName}» ${formatDay(b.departureDate)} отменён${reason}. `
    + 'Мы можем перенести вашу бронь на другую дату или вернуть 100% оплаты. Как вам удобнее?';
  return `https://wa.me/${onlyDigits(b.phone)}?text=${encodeURIComponent(text)}`;
}

function TripsPanel({ isAdmin, onError, onToast, onBookingsChanged }: {
  isAdmin: boolean;
  onError: (e: Error) => void; onToast: (text: string) => void; onBookingsChanged: () => void;
}) {
  const { data: trips, error, loading, reload } = useAsync(() => api.getTrips(30), []);
  const [cancellingId, setCancellingId] = useState<number | null>(null);
  const [notify, setNotify] = useState<{ trip: ManagerTrip; bookings: Booking[] } | null>(null);

  // Истекла сессия – возвращаем на вход. Остальные ошибки показываем прямо на вкладке
  useEffect(() => {
    if (error instanceof ApiError && error.status === 401) onError(error);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [error]);

  async function confirm(trip: ManagerTrip) {
    try {
      await api.confirmTrip(trip.tripDateId);
      onToast(`Выезд «${trip.tourName}» ${formatDay(trip.departureDate)} подтверждён`);
      reload();
    } catch (e) {
      onError(e as Error);
    }
  }

  const list = trips ?? [];
  const needDecision = list.filter((t) => t.needsDecision);

  return (
    <>
      <div className="between" style={{ flexWrap: 'wrap' }}>
        <h1 className="h-page">Выезды</h1>
        <button type="button" className="btn btn-outline btn-small" onClick={reload}>Обновить</button>
      </div>
      <p className="sublead">
        Ближайшие 30 дней. Туры «под набор» нужно подтвердить или отменить не позже чем за 5 дней до выезда,
        чтобы успеть предупредить клиентов.
      </p>

      {notify && (
        <div className="notify">
          <div className="between" style={{ alignItems: 'flex-start' }}>
            <div>
              <strong>Выезд «{notify.trip.tourName}» {formatDay(notify.trip.departureDate)} отменён.</strong>
              <div className="small">
                {notify.bookings.length
                  ? 'Сообщите клиентам – текст в WhatsApp уже подготовлен. Потом оформите перенос или возврат во вкладке «Заявки».'
                  : 'Активных броней на этот выезд не было.'}
              </div>
            </div>
            <button type="button" className="btn btn-link" onClick={() => setNotify(null)}>Скрыть</button>
          </div>
          {notify.bookings.length > 0 && (
            <ul className="notify-list">
              {notify.bookings.map((b) => (
                <li key={b.id}>
                  <span><strong>{b.customerName}</strong> · {b.people} чел. · {formatSom(b.totalPrice)}{b.paidBeforeTripCancel ? ' (оплачено)' : ''}</span>
                  <a href={whatsappLink(b)} target="_blank" rel="noopener noreferrer" className="btn btn-small">Написать в WhatsApp</a>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      {needDecision.length > 0 && (
        <div className="decision">
          <strong>Нужно решение: {needDecision.length}</strong>
          <span className="small">Группа не набрана, а до выезда 5 дней или меньше – подтвердите или отмените.</span>
        </div>
      )}

      {error && !(error instanceof ApiError && error.status === 401) && <ErrorBox error={error} />}
      {loading && !trips && <Loading text="Загружаем выезды…" />}
      {trips && list.length === 0 && <div className="empty"><p>В ближайшие 30 дней выездов нет.</p></div>}
      {list.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr><th>Дата</th><th>Тур</th><th>Набор</th><th>Броней</th><th>Статус</th><th /></tr>
            </thead>
            <tbody>
              {list.map((t) => (
                <TripRow
                  key={t.tripDateId}
                  trip={t}
                  canCancel={isAdmin}
                  cancelling={cancellingId === t.tripDateId}
                  onConfirm={() => confirm(t)}
                  onStartCancel={() => setCancellingId(t.tripDateId)}
                  onStopCancel={() => setCancellingId(null)}
                  onCancelled={(bookings, trip) => {
                    setCancellingId(null);
                    setNotify({ trip, bookings });
                    reload();
                    onBookingsChanged();
                  }}
                  onError={onError}
                />
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}

function TripRow({ trip: t, canCancel, cancelling, onConfirm, onStartCancel, onStopCancel, onCancelled, onError }: {
  trip: ManagerTrip;
  /** Отменять выезд может только админ */
  canCancel: boolean;
  cancelling: boolean;
  onConfirm: () => void;
  onStartCancel: () => void;
  onStopCancel: () => void;
  onCancelled: (bookings: Booking[], trip: ManagerTrip) => void;
  onError: (e: Error) => void;
}) {
  const cancelled = t.status === 'CANCELLED';
  return (
    <>
      <tr className={t.needsDecision ? 'row-warn' : ''}>
        <td style={{ whiteSpace: 'nowrap' }}>
          <strong>{formatDay(t.departureDate)}</strong>
          {t.needsDecision && t.decisionDeadline && <span className="small deadline">решить до {formatDay(t.decisionDeadline)}</span>}
        </td>
        <td>
          {t.tourName}<br />
          <span className="muted small">{COUNTRY_LABEL[t.country]}{t.guaranteedDeparture ? ' · гарантированный выезд' : ''}</span>
        </td>
        <td style={{ whiteSpace: 'nowrap' }}>
          {cancelled ? '–' : t.guaranteedDeparture
            ? `${t.bookedSeats} из ${t.capacity}`
            : <>{t.bookedSeats} / мин. {t.minGroupSize}<br /><span className="muted small">мест {t.capacity}</span></>}
        </td>
        <td>{t.activeBookings}</td>
        <td>
          <span className={`chip chip-trip-${t.status}`}>{TRIP_STATUS_LABEL[t.status]}</span>
          {cancelled && t.cancelReason && <span className="muted small" style={{ display: 'block' }}>{CANCEL_REASON_LABEL[t.cancelReason]}</span>}
        </td>
        <td style={{ whiteSpace: 'nowrap' }}>
          {t.status === 'RECRUITING' && <button type="button" className="btn btn-small" onClick={onConfirm}>Подтвердить</button>}{' '}
          {!cancelled && !cancelling && canCancel && (
            <button type="button" className="btn btn-danger-outline btn-small" onClick={onStartCancel}>Отменить</button>
          )}
          {!cancelled && !canCancel && t.needsDecision && (
            <span className="muted small" style={{ display: 'block', whiteSpace: 'normal' }}>Отменить может только админ</span>
          )}
        </td>
      </tr>
      {cancelling && (
        <tr className="edit-row">
          <td colSpan={6}>
            <CancelTripForm trip={t} onCancel={onStopCancel} onCancelled={onCancelled} onError={onError} />
          </td>
        </tr>
      )}
    </>
  );
}

function CancelTripForm({ trip, onCancel, onCancelled, onError }: {
  trip: ManagerTrip;
  onCancel: () => void;
  onCancelled: (bookings: Booking[], trip: ManagerTrip) => void;
  onError: (e: Error) => void;
}) {
  const [reason, setReason] = useState<CancelReason>('WEATHER');
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    try {
      const result = await api.cancelTrip(trip.tripDateId, reason, note);
      onCancelled(result.affectedBookings, result.trip);
    } catch (e) {
      onError(e as Error);
      setSaving(false);
    }
  }

  return (
    <form className="edit-box" onSubmit={submit}>
      <div className="field" style={{ flex: '0 1 220px' }}>
        <label className="label" htmlFor={`rs-${trip.tripDateId}`}>Причина</label>
        <select id={`rs-${trip.tripDateId}`} value={reason} onChange={(e) => setReason(e.target.value as CancelReason)}>
          {REASONS.map((r) => (
            // Гарантированный выезд из-за недобора не отменяем
            <option key={r} value={r} disabled={r === 'LOW_DEMAND' && trip.guaranteedDeparture}>{CANCEL_REASON_LABEL[r]}</option>
          ))}
        </select>
      </div>
      <div className="field">
        <label className="label" htmlFor={`cn-${trip.tripDateId}`}>Пояснение для клиентов</label>
        <input id={`cn-${trip.tripDateId}`} value={note} maxLength={500} onChange={(e) => setNote(e.target.value)}
          placeholder="Например: закрыт перевал из-за снегопада" />
      </div>
      <button type="submit" className="btn btn-small" disabled={saving}>
        {saving ? 'Отменяем…' : `Отменить выезд (${bookingsWord(trip.activeBookings)})`}
      </button>
      <button type="button" className="btn btn-link" onClick={onCancel}>Не отменять</button>
      <p className="muted small" style={{ flexBasis: '100%', margin: 0 }}>
        Все брони на этот выезд получат статус «Выезд отменён». Дальше по каждой – перенос на другую дату или возврат 100%.
      </p>
    </form>
  );
}
