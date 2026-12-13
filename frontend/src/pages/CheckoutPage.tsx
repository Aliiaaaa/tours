import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { api, ApiError } from '../api/client';
import { formatDay, formatSom } from '../lib/format';
import { useGuest } from '../store/GuestContext';
import { useAccount } from '../store/AccountContext';
import { Loading } from '../components/States';
import type { Account } from '../types';
import { Icon } from '../components/Icon';
import type { CheckoutState } from './TourPage';

export function CheckoutPage() {
  const location = useLocation();
  const draft = location.state as CheckoutState | null;
  // Если открыли /checkout напрямую, без выбранного тура — отправляем на главную
  if (!draft) return <Navigate to="/" replace />;
  return <CheckoutGate draft={draft} />;
}

/** Покупка только после входа: гостю показываем приглашение войти, после входа он вернётся сюда же. */
function CheckoutGate({ draft }: { draft: CheckoutState }) {
  const { account, requireLogin } = useAccount();
  if (account === undefined) return <Loading text="Проверяем вход…" />;
  if (account === null) {
    return (
      <div className="page slim" style={{ paddingTop: 20 }}>
        <Link to={`/tours/${draft.tour.id}`} className="btn btn-link"><Icon name="back" size={16} /> Назад к туру</Link>
        <div className="login-promo" style={{ marginTop: 12 }}>
          <div>
            <h1 style={{ margin: 0, fontSize: 22 }}>Войдите, чтобы оформить бронь</h1>
            <p className="muted" style={{ margin: '6px 0 0' }}>
              Это займёт полминуты: через Telegram или Google, без пароля. Бронь сохранится в профиле.
            </p>
          </div>
          <button type="button" className="btn" onClick={() => requireLogin({ path: '/checkout', state: draft })}>Войти</button>
        </div>
      </div>
    );
  }
  return <CheckoutForm draft={draft} account={account} />;
}

function CheckoutForm({ draft, account }: { draft: CheckoutState; account: Account }) {
  const navigate = useNavigate();
  const guest = useGuest();
  const { refresh, requireLogin } = useAccount();
  const { tour, tripDateId, people } = draft;
  const date = tour.dates.find((d) => d.id === tripDateId);
  const price = tour.price ?? 0;
  const total = formatSom(price * people);

  // Имя и телефон подставляются из профиля
  const [name, setName] = useState(account.name ?? guest.name);
  const [phone, setPhone] = useState(account.phone ?? guest.phone);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState('');
  const [sending, setSending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setFormError('');

    // Быстрая проверка в браузере (сервер всё равно проверит ещё раз)
    const errors: Record<string, string> = {};
    if (!name.trim()) errors.customerName = 'Укажите имя';
    if (!phone.trim()) errors.phone = 'Укажите телефон';
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;

    setSending(true);
    try {
      const booking = await api.createBooking({ tripDateId, customerName: name.trim(), phone: phone.trim(), people });
      guest.saveProfile(name.trim(), phone.trim());
      void refresh(); // телефон мог сохраниться в профиль
      // replace: чтобы кнопка «Назад» не вернула на уже отправленную форму
      navigate('/done', { replace: true, state: { booking } });
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        // сессия закончилась — входим заново и возвращаемся к оформлению
        setSending(false);
        requireLogin({ path: '/checkout', state: draft });
        return;
      }
      if (e instanceof ApiError && Object.keys(e.fieldErrors).length) setFieldErrors(e.fieldErrors);
      else setFormError((e as Error).message);
      setSending(false);
    }
  }

  return (
    <div className="page narrow" style={{ paddingTop: 20 }}>
      <Link to={`/tours/${tour.id}`} className="btn btn-link"><Icon name="back" size={16} /> Назад к туру</Link>
      <h1 className="h-page" style={{ marginTop: 8 }}>Оформление брони</h1>
      <div className="checkout-layout">
        <form className="form" onSubmit={submit} noValidate>
          <div className="field">
            <label htmlFor="f-name" className="label">Имя и фамилия</label>
            <input id="f-name" name="customerName" autoComplete="name" placeholder="Как к вам обращаться"
              value={name} onChange={(e) => setName(e.target.value)} className={fieldErrors.customerName ? 'invalid' : ''} />
            <span className="error">{fieldErrors.customerName ?? ''}</span>
          </div>
          <div className="field">
            <label htmlFor="f-phone" className="label">Телефон (WhatsApp)</label>
            <input id="f-phone" name="phone" type="tel" autoComplete="tel" placeholder="+996 ___ ___ ___"
              value={phone} onChange={(e) => setPhone(e.target.value)} className={fieldErrors.phone ? 'invalid' : ''}
              disabled={account.phoneVerified} />
            <span className="error">{fieldErrors.phone ?? ''}</span>
            <span className="muted small">
              {account.phoneVerified ? 'Номер подтверждён через Telegram. ' : ''}
              {account.telegramLinked ? 'Подтверждение придёт в Telegram, детали сбора — от менеджера' : 'Пришлём подтверждение и детали сбора'}
            </span>
          </div>
          {formError && <p className="alert" role="alert">{formError}</p>}
          <button type="submit" className="btn btn-block" disabled={sending}>
            {sending ? 'Отправляем…' : `Забронировать · ${total}`}
          </button>
          <span className="muted small" style={{ textAlign: 'center', fontSize: 12 }}>
            Оплата — после подтверждения менеджером. Нажимая кнопку, вы соглашаетесь с условиями участия в туре.
          </span>
        </form>

        <aside className="summary" aria-label="Ваш заказ">
          <span className="muted small">Ваш заказ</span>
          <strong style={{ fontSize: 18 }}>{tour.name}</strong>
          <div className="between"><span className="muted">Дата</span><span>{date ? formatDay(date.departureDate) : '—'}</span></div>
          <div className="between"><span className="muted">Участники</span><span>{people} чел.</span></div>
          <div className="between"><span className="muted">Цена за человека</span><span>{formatSom(price)}</span></div>
          <div className="between total"><strong style={{ fontSize: 15 }}>Итого</strong><strong style={{ fontSize: 18 }}>{total}</strong></div>
        </aside>
      </div>
    </div>
  );
}
