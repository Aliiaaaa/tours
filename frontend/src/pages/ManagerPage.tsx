// Кабинет менеджера: вход, сводка по статусам (воронка продаж), фильтр, смена статуса и заметки.
import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, ApiError } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { STATUS_LABEL, formatDateTime, formatDay, formatSom, onlyDigits } from '../lib/format';
import type { Booking, BookingStatus, CurrentUser } from '../types';
import { ErrorBox, Loading } from '../components/States';

const STATUSES: BookingStatus[] = ['NEW', 'CONFIRMED', 'PAID', 'CANCELLED'];

interface Toast {
  text: string;
  error?: boolean;
}

/**
 * Страница менеджера: сначала узнаём, вошёл ли он (GET /api/auth/me).
 * Не вошёл — показываем форму входа, вошёл — заявки.
 */
export function ManagerPage() {
  // undefined — ещё проверяем, null — не вошёл
  const [user, setUser] = useState<CurrentUser | null | undefined>(undefined);

  useEffect(() => {
    api.me().then(setUser).catch(() => setUser(null));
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
      {user && <ManagerDashboard onUnauthorized={() => setUser(null)} />}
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

function ManagerDashboard({ onUnauthorized }: { onUnauthorized: () => void }) {
  const { data, error, loading, reload } = useAsync(() => api.getBookings(), []);
  const [filter, setFilter] = useState<BookingStatus | ''>('');
  const [editingId, setEditingId] = useState<number | null>(null);
  const [toast, setToast] = useState<Toast | null>(null);

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(null), 3000);
    return () => clearTimeout(timer);
  }, [toast]);

  // Сессия истекла (или менеджер вышел в другой вкладке) — возвращаем на форму входа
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
  const revenue = all.filter((b) => b.status === 'PAID').reduce((sum, b) => sum + b.totalPrice, 0);

  return (
    <>
      <main className="page">
        <div className="between" style={{ flexWrap: 'wrap' }}>
          <h1 className="h-page">Заявки</h1>
          <button type="button" className="btn btn-outline btn-small" onClick={reload}>Обновить</button>
        </div>
        <p className="sublead" style={{ marginBottom: 0 }}>Брони с сайта. Меняйте статус по мере работы с клиентом.</p>

        <div className="stats">
          <Stat label="Новые" value={count('NEW')} />
          <Stat label="Подтверждены" value={count('CONFIRMED')} />
          <Stat label="Оплачены" value={count('PAID')} />
          <Stat label="Отказы" value={count('CANCELLED')} />
          <Stat label="Выручка (оплачено)" value={formatSom(revenue)} />
        </div>

        <div className="toolbar" style={{ marginTop: 20 }}>
          <div className="group" role="group" aria-label="Статус">
            {([['', 'Все'], ...STATUSES.map((s) => [s, STATUS_LABEL[s]])] as [BookingStatus | '', string][]).map(([id, label]) => (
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
      </main>

      {toast && <div className={`toast ${toast.error ? 'error' : ''}`} role="status">{toast.text}</div>}
    </>
  );
}

function Stat({ label, value }: { label: string; value: number | string }) {
  return (
    <div className="stat">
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
        <td style={{ whiteSpace: 'nowrap' }}>{formatSom(b.totalPrice)}</td>
        <td><span className={`chip chip-${b.status}`}>{STATUS_LABEL[b.status]}</span></td>
        <td className="muted">{b.managerNote || '—'}</td>
        <td>
          {b.status !== 'CANCELLED' && !editing && (
            <button type="button" className="btn btn-outline btn-small" onClick={onEdit}>Изменить</button>
          )}
        </td>
      </tr>
      {editing && (
        <tr className="edit-row">
          <td colSpan={9}>
            <EditForm booking={b} onCancel={onCancelEdit} onSaved={onSaved} onError={onError} />
          </td>
        </tr>
      )}
    </>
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
          : 'При статусе «Отказ» места вернутся в продажу.'}
      </p>
    </form>
  );
}
