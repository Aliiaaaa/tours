import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { api, ApiError } from '../api/client';
import { formatDay, formatSom } from '../lib/format';
import { useGuest } from '../store/GuestContext';
import { useAccount } from '../store/AccountContext';
import { Loading } from '../components/States';
import type { Account, PaymentPlan } from '../types';

/** Предоплата для многодневных туров – та же сумма, что в настройках сервера (kettik.payment.prepayment-per-person) */
const MAX_PEOPLE = 20;
const PREPAYMENT_PER_PERSON = 3000;
import { Icon } from '../components/Icon';
import type { CheckoutState } from './TourPage';

export function CheckoutPage() {
  const location = useLocation();
  const draft = location.state as CheckoutState | null;
  // Если открыли /checkout напрямую, без выбранного тура – отправляем на главную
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
  const { tour, tripDateId } = draft;
  const date = tour.dates.find((d) => d.id === tripDateId);
  // Сколько человек едет – выбирают здесь (на странице тура только дата)
  const maxPeople = Math.max(1, Math.min(date?.availableSeats ?? 1, MAX_PEOPLE));
  const [people, setPeople] = useState(Math.min(Math.max(1, draft.people), maxPeople));
  const price = tour.price ?? 0;
  const total = formatSom(price * people);
  // Предоплата – только для многодневных туров: от 3000 сом за человека (но не больше всей суммы)
  const canPrepay = tour.kind === 'MULTI_DAY';
  const prepayment = Math.min(PREPAYMENT_PER_PERSON * people, price * people);
  const [plan, setPlan] = useState<PaymentPlan>('FULL');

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
    // ФИО и номер WhatsApp обязательны: по ним менеджер оформляет бронь и связывается с туристом
    if (name.trim().split(/\s+/).filter(Boolean).length < 2) errors.customerName = 'Укажите ФИО: хотя бы фамилию и имя';
    if (phone.replace(/\D/g, '').length < 9) errors.phone = 'Укажите номер WhatsApp полностью';
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;

    setSending(true);
    try {
      const booking = await api.createBooking({
        tripDateId, customerName: name.trim(), phone: phone.trim(), people, paymentPlan: canPrepay ? plan : 'FULL'
      });
      guest.saveProfile(name.trim(), phone.trim());
      void refresh(); // телефон мог сохраниться в профиль
      // replace: чтобы кнопка «Назад» не вернула на уже отправленную форму
      navigate('/done', { replace: true, state: { booking } });
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        // сессия закончилась – входим заново и возвращаемся к оформлению
        setSending(false);
        requireLogin({ path: '/checkout', state: { ...draft, people } });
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
            <label htmlFor="f-name" className="label">ФИО</label>
            <input id="f-name" name="customerName" autoComplete="name" placeholder="Садыкова Айгерим Бакытовна"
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
              {account.telegramLinked ? 'Подтверждение придёт в Telegram, детали сбора – от менеджера' : 'Пришлём подтверждение и детали сбора'}
            </span>
          </div>
          <div className="field">
            <div className="between">
              <span className="label" id="f-people">Количество человек</span>
              <div className="stepper" role="group" aria-labelledby="f-people">
                <button type="button" aria-label="Меньше" disabled={people <= 1} onClick={() => setPeople(people - 1)}>−</button>
                <span aria-live="polite">{people}</span>
                <button type="button" aria-label="Больше" disabled={people >= maxPeople} onClick={() => setPeople(people + 1)}>+</button>
              </div>
            </div>
            {date && date.availableSeats <= 3 && (
              <span className="muted small">На эту дату осталось мало мест</span>
            )}
          </div>
          <fieldset className="field pay-plan">
            <legend className="label">Оплата</legend>
            {canPrepay ? (
              <>
                <label className="pay-option">
                  <input type="radio" name="plan" checked={plan === 'PREPAYMENT'} onChange={() => setPlan('PREPAYMENT')} />
                  <span><strong>Предоплата от {formatSom(prepayment)}</strong>
                    <span className="muted small">{formatSom(PREPAYMENT_PER_PERSON)} за человека, остальное – до выезда</span></span>
                </label>
                <label className="pay-option">
                  <input type="radio" name="plan" checked={plan === 'FULL'} onChange={() => setPlan('FULL')} />
                  <span><strong>Полная оплата · {total}</strong>
                    <span className="muted small">Сразу вся сумма</span></span>
                </label>
              </>
            ) : (
              <p className="muted small" style={{ margin: 0 }}>Полная оплата · {total}</p>
            )}
            <p className="hint-box" style={{ margin: 0 }}>
              Менеджер пришлёт реквизиты в WhatsApp{account.telegramLinked ? ' и Telegram' : ''}.
              Без оплаты бронь держится <strong>2 дня</strong>, потом места уходят в продажу.
            </p>
          </fieldset>

          <details className="rules-box">
            <summary>Условия отмены и переноса</summary>
            <ul>
              <li>До оплаты бронь можно отменить в профиле в любой момент.</li>
              <li>Отказ за 7 дней и раньше – вернём деньги.</li>
              <li>За 3–6 дней – можно перенести на другую дату этого тура.</li>
              <li>Меньше чем за 3 дня – без возврата и переноса.</li>
              <li>Если выезд отменим мы (погода, недобор группы) – перенос или возврат 100%.</li>
            </ul>
          </details>

          {formError && <p className="alert" role="alert">{formError}</p>}
          <button type="submit" className="btn btn-block" disabled={sending}>
            {sending ? 'Отправляем…' : 'Забронировать'}
          </button>
          <span className="muted small" style={{ textAlign: 'center', fontSize: 12 }}>
            Нажимая кнопку, вы соглашаетесь с условиями участия в туре и правилами отмены.
          </span>
        </form>

        <aside className="summary" aria-label="Ваш заказ">
          <span className="muted small">Ваш заказ</span>
          <strong style={{ fontSize: 18 }}>{tour.name}</strong>
          <div className="between"><span className="muted">Дата</span><span>{date ? formatDay(date.departureDate) : '–'}</span></div>
          <div className="between"><span className="muted">Участники</span><span>{people} чел.</span></div>
          <div className="between"><span className="muted">Цена за человека</span><span>{formatSom(price)}</span></div>
          <div className="between total"><strong style={{ fontSize: 15 }}>Итого</strong><strong style={{ fontSize: 18 }}>{total}</strong></div>
          {canPrepay && plan === 'PREPAYMENT' && (
            <div className="between"><span className="muted">Предоплата сейчас</span><strong>от {formatSom(prepayment)}</strong></div>
          )}
        </aside>
      </div>
    </div>
  );
}
