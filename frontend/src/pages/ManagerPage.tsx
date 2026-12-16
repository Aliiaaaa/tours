// Кабинет менеджера: вход, заявки по выездам, выезды, отчёт. Админу – ещё «Туры» и «Сотрудники».
import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api, ApiError } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { CANCEL_REASON_LABEL, COUNTRY_LABEL, TRIP_STATUS_LABEL, bookingsWord, formatDay, formatSom, initialsOf, onlyDigits } from '../lib/format';
import type { Booking, CancelReason, Certificate, CurrentUser, ManagerTrip } from '../types';
import { ErrorBox, Loading } from '../components/States';
import { AdminToursPanel } from './AdminTours';
import { ChangePasswordForm, StaffPanel } from './AdminStaff';
import { ReportPanel } from './ReportPanel';
import { BookingsPanel } from './ManagerBookings';
import { SITE } from '../lib/site';
import { CertificatesPanel } from './ManagerCertificates';

interface Toast {
  text: string;
  error?: boolean;
}

/**
 * Страница менеджера: сначала узнаём, вошёл ли он (GET /api/auth/me).
 * Не вошёл – показываем форму входа, вошёл – кабинет с меню слева.
 */
export function ManagerPage() {
  // undefined – ещё проверяем, null – не вошёл
  const [user, setUser] = useState<CurrentUser | null | undefined>(undefined);
  const [changingPassword, setChangingPassword] = useState(false);

  async function refreshUser() {
    try {
      const u = await api.me();
      setUser(u.roles.includes('ROLE_MANAGER') ? u : null);
    } catch {
      setUser(null);
    }
  }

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

  const inCabinet = user && !user.mustChangePassword && !changingPassword;
  return (
    <>
      {!inCabinet && <ManagerHeader user={user ?? null} onLogout={logout} onChangePassword={() => setChangingPassword(true)} />}
      {user === undefined && <Loading text="Проверяем вход…" />}
      {user === null && <LoginForm onLogin={setUser} />}
      {/* Первый вход по временному паролю – сначала свой пароль, потом кабинет */}
      {user && (user.mustChangePassword || changingPassword) && (
        <main className="page slim">
          <ChangePasswordForm
            required={user.mustChangePassword}
            onDone={() => { setChangingPassword(false); refreshUser(); }}
            onCancel={user.mustChangePassword ? undefined : () => setChangingPassword(false)}
          />
        </main>
      )}
      {inCabinet && (
        <ManagerDashboard
          user={user}
          onLogout={logout}
          onChangePassword={() => setChangingPassword(true)}
          onUnauthorized={() => setUser(null)}
        />
      )}
    </>
  );
}

function ManagerHeader({ user, onLogout, onChangePassword }: {
  user: CurrentUser | null; onLogout: () => void; onChangePassword: () => void;
}) {
  return (
    <header className="header">
      <div className="header-pill">
        <Link to="/" className="logo">{SITE.name}</Link>
        <nav className="nav" aria-label="Меню менеджера">
          <Link to="/manager" aria-current="page">Заявки</Link>
          <Link to="/">Сайт для клиентов</Link>
        </nav>
        {user && (
          <div className="header-actions">
            <span className="muted small" title={user.username}>{user.name}</span>
            {user.staffAccount && !user.mustChangePassword && (
              <button type="button" className="btn btn-link btn-small" onClick={onChangePassword}>Сменить пароль</button>
            )}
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
      setError('Введите почту и пароль');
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
        <h1 className="h-page">Вход для сотрудников</h1>
        <p className="sublead">Войдите с почтой и паролем, которые выдал администратор.</p>
        <form className="form" onSubmit={submit} noValidate>
          <div className="field">
            <label htmlFor="login-username" className="label">Почта</label>
            <input id="login-username" type="email" inputMode="email" autoComplete="username" placeholder="name@gmail.com"
              value={username} onChange={(e) => setUsername(e.target.value)} />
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

type Section = 'bookings' | 'trips' | 'certs' | 'report' | 'tours' | 'staff';

function ManagerDashboard({ user, onLogout, onChangePassword, onUnauthorized }: {
  user: CurrentUser; onLogout: () => void; onChangePassword: () => void; onUnauthorized: () => void;
}) {
  const isAdmin = user.roles.includes('ROLE_ADMIN');
  const displayName = user.name || user.username;
  const { data, error, loading, reload } = useAsync(() => api.getBookings(), []);
  const { data: settings } = useAsync(() => api.managerSettings().catch(() => ({ paymentDetails: '' })), []);
  // Для счётчика «Выезды» в меню: сколько выездов ждут решения
  const { data: trips, reload: reloadTrips } = useAsync(() => api.getTrips(30).catch(() => [] as ManagerTrip[]), []);
  // Для счётчика «Сертификаты»: сколько новых заявок
  const { data: certificates, reload: reloadCertificates } = useAsync(
    () => api.getCertificates().catch(() => [] as Certificate[]), []);
  const [toast, setToast] = useState<Toast | null>(null);
  // /manager?tour=5 – сразу открыть редактор тура (например, из предпросмотра)
  const [params] = useSearchParams();
  const openTourId = isAdmin && params.get('tour') ? Number(params.get('tour')) : undefined;
  const [section, setSection] = useState<Section>(openTourId ? 'tours' : 'bookings');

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

  const newCount = (data ?? []).filter((b) => b.status === 'NEW').length;
  const decisions = (trips ?? []).filter((t) => t.needsDecision).length;
  const newCertificates = (certificates ?? []).filter((c) => c.status === 'NEW').length;
  const menu: { id: Section; label: string; badge?: number; adminOnly?: boolean }[] = [
    { id: 'bookings', label: 'Заявки', badge: newCount },
    { id: 'trips', label: 'Выезды', badge: decisions },
    { id: 'certs', label: 'Сертификаты', badge: newCertificates },
    { id: 'report', label: 'Отчёт' },
    { id: 'tours', label: 'Туры', adminOnly: true },
    { id: 'staff', label: 'Сотрудники', adminOnly: true }
  ];

  return (
    <div className="cab">
      <aside className="cab-side">
        <Link to="/" className="logo cab-logo">{SITE.name}</Link>
        <nav className="cab-nav" aria-label="Разделы кабинета">
          {menu.filter((m) => !m.adminOnly || isAdmin).map((m) => (
            <button key={m.id} type="button" aria-current={section === m.id ? 'page' : undefined} onClick={() => setSection(m.id)}>
              <span>{m.label}</span>
              {!!m.badge && (
                <span className={`cab-badge ${m.id === 'trips' ? 'cab-badge-warn' : ''}`}
                  title={m.id === 'trips' ? 'Выезды, по которым нужно решение' : m.id === 'certs' ? 'Новые заявки на сертификаты' : 'Новые заявки'}>{m.badge}</span>
              )}
            </button>
          ))}
        </nav>
        <div className="cab-user">
          <span className="avatar">{initialsOf(displayName)}</span>
          <span className="cab-user-text">
            <strong title={user.username}>{displayName}</strong>
            <span className="muted small">{isAdmin ? 'Админ' : 'Менеджер'}</span>
          </span>
          <div className="cab-user-links">
            <Link to="/" className="small">Сайт для клиентов</Link>
            {user.staffAccount && <button type="button" className="btn btn-link btn-small" onClick={onChangePassword}>Сменить пароль</button>}
            <button type="button" className="btn btn-link btn-small" onClick={onLogout}>Выйти</button>
          </div>
        </div>
      </aside>

      <main className="cab-main">
        {section === 'report' ? (
          <ReportPanel onError={handleError} />
        ) : section === 'certs' ? (
          <CertificatesPanel onError={handleError} onToast={(text) => setToast({ text })} onChanged={reloadCertificates} />
        ) : section === 'staff' && isAdmin ? (
          <StaffPanel currentLogin={user.username} onError={handleError} onToast={(text) => setToast({ text })} />
        ) : section === 'tours' && isAdmin ? (
          <AdminToursPanel onError={handleError} onToast={(text) => setToast({ text })} initialTourId={openTourId} />
        ) : section === 'trips' ? (
          <TripsPanel
            isAdmin={isAdmin}
            onError={handleError}
            onToast={(text) => setToast({ text })}
            onBookingsChanged={() => { reload(); reloadTrips(); }}
          />
        ) : (
          <BookingsPanel
            login={user.username}
            bookings={data}
            loading={loading}
            error={error instanceof ApiError && error.status === 401 ? null : error}
            reload={() => { reload(); reloadTrips(); }}
            paymentDetails={settings?.paymentDetails ?? ''}
            onError={handleError}
            onToast={(text) => setToast({ text })}
          />
        )}
      </main>

      {toast && <div className={`toast ${toast.error ? 'error' : ''}`} role="status">{toast.text}</div>}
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
