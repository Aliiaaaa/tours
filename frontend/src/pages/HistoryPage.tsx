import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { CANCEL_REASON_LABEL, CLIENT_STATUS_LABEL, formatDay, formatDeadline, formatSom, seatsHint, toneFor } from '../lib/format';
import type { Booking } from '../types';
import { useAccount } from '../store/AccountContext';
import { Empty, ErrorBox, Loading } from '../components/States';

export function HistoryPage() {
  const { account, requireLogin } = useAccount();
  if (account === undefined) return <Loading text="Загружаем брони…" />;
  if (account === null) {
    return (
      <div className="page narrow">
        <h1 className="h-page">История броней</h1>
        <Empty action={<button type="button" className="btn" onClick={() => requireLogin({ path: '/history' })}>Войти</button>}>
          Войдите через Telegram или Google – здесь появятся все ваши брони, даже сделанные раньше на ваш номер.
        </Empty>
      </div>
    );
  }
  return <AccountHistory accountId={account.id} />;
}

function AccountHistory({ accountId }: { accountId: number }) {
  const [version, setVersion] = useState(0); // меняем – список загружается заново
  const { data: bookings, error, loading } = useAsync(() => api.accountBookings(), [accountId, version]);
  const [toast, setToast] = useState('');
  const reload = (message: string) => {
    setToast(message);
    setVersion((v) => v + 1);
  };

  return (
    <div className="page narrow">
      <h1 className="h-page">История броней</h1>
      <p className="sublead">
        Все ваши бронирования. До оплаты бронь можно отменить; оплаченную – отменить с возвратом за 7+ дней
        или перенести на другую дату за 3+ дня до выезда.
      </p>
      {toast && <p className="saved" role="status" style={{ marginTop: 0 }}>{toast}</p>}

      {error && <ErrorBox error={error} />}
      {!error && loading && !bookings && <Loading text="Загружаем брони…" />}
      {!error && bookings && bookings.length === 0 && (
        <Empty action={<Link to="/" className="btn">Выбрать тур</Link>}>Здесь появятся туры, которые вы забронируете.</Empty>
      )}
      {!error && bookings && bookings.length > 0 && (
        <div className="history">
          {bookings.map((b) => <BookingRow key={b.id} booking={b} onChanged={reload} />)}
        </div>
      )}
    </div>
  );
}

function BookingRow({ booking: b, onChanged }: { booking: Booking; onChanged: (message: string) => void }) {
  const [confirming, setConfirming] = useState(false);
  const [transferring, setTransferring] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const left = b.totalPrice - b.paidAmount;

  async function cancel() {
    setBusy(true);
    setError('');
    try {
      const updated = await api.cancelMyBooking(b.id);
      setConfirming(false);
      setBusy(false);
      onChanged(updated.status === 'REFUND_REQUESTED'
        ? `Бронь #${b.id} отменена. Вернём ${formatSom(b.paidAmount || b.totalPrice)} – менеджер свяжется с вами.`
        : `Бронь #${b.id} отменена.`);
    } catch (e) {
      setError((e as Error).message);
      setBusy(false);
      setConfirming(false);
    }
  }

  return (
    <div className="history-row">
      <span className="history-thumb" style={{ background: toneFor(b.tourId) }} />
      <span className="history-main">
        <Link to={`/tours/${b.tourId}`} style={{ fontWeight: 700, color: 'var(--text)', textDecoration: 'none' }}>{b.tourName}</Link>
        <span className="small" style={{ color: 'var(--muted-2)' }}>
          {formatDay(b.departureDate)} · {b.people} чел. · бронь #{b.id}
        </span>
      </span>
      <span className={`chip chip-${b.status}`}>{CLIENT_STATUS_LABEL[b.status]}</span>
      <span className="history-total">{formatSom(b.totalPrice)}</span>

      {/* Оплата */}
      {(b.status === 'NEW' || b.status === 'CONFIRMED') && b.paymentDeadline && (
        <p className="history-alert">
          ⏳ Внесите {b.paymentPlan === 'PREPAYMENT' ? `предоплату от ${formatSom(b.minimumPayment)}` : `оплату ${formatSom(b.totalPrice)}`}
          {' '}до <strong>{formatDeadline(b.paymentDeadline)}</strong>, иначе бронь отменится. Реквизиты пришлёт менеджер.
        </p>
      )}
      {b.status === 'PREPAID' && (
        <p className="history-info">Предоплата {formatSom(b.paidAmount)} получена. Осталось доплатить до выезда: {formatSom(left)}.</p>
      )}
      {b.status === 'EXPIRED' && (
        <p className="history-info">Бронь отменилась: оплата не поступила за 2 дня. Если ещё хотите поехать – оформите заново.</p>
      )}
      {b.status === 'REFUND_REQUESTED' && (
        <p className="history-info">Вы отказались от поездки. Вернём {formatSom(b.paidAmount || b.totalPrice)} – менеджер свяжется с вами.</p>
      )}
      {b.status === 'TRIP_CANCELLED' && (
        <p className="history-alert">
          Выезд отменён{b.cancelReason ? `: ${CANCEL_REASON_LABEL[b.cancelReason]}` : ''}.
          {b.cancelNote ? ` ${b.cancelNote}.` : ''} Менеджер свяжется с вами и предложит перенос на другую дату
          или вернёт 100% оплаты.
        </p>
      )}
      {b.status === 'REFUNDED' && (b.paidBeforeTripCancel || b.paidAmount > 0) && (
        <p className="history-info">Возврат оформлен: {formatSom(b.paidAmount || b.totalPrice)}.</p>
      )}

      {/* Что клиент может сделать сам */}
      {(b.canCancel || b.canRequestRefund || b.canTransfer) && !confirming && !transferring && (
        <div className="history-actions">
          {b.canTransfer && (
            <button type="button" className="btn btn-outline btn-small" onClick={() => setTransferring(true)}>Перенести на другую дату</button>
          )}
          {(b.canCancel || b.canRequestRefund) && (
            <button type="button" className="btn btn-danger-outline btn-small" onClick={() => setConfirming(true)}>
              {b.canRequestRefund ? 'Отменить с возвратом денег' : 'Отменить бронь'}
            </button>
          )}
          <span className="muted small">
            {b.canRequestRefund && b.refundUntil ? `Возврат – до ${formatDay(b.refundUntil)}. ` : ''}
            {b.canTransfer && b.transferUntil ? `Перенос – до ${formatDay(b.transferUntil)}.` : ''}
          </span>
        </div>
      )}
      {(b.status === 'PAID' || b.status === 'PREPAID') && !b.canRequestRefund && !b.canTransfer
        && b.tripStatus !== 'CANCELLED' && new Date(b.departureDate) > new Date() && (
        <p className="history-info">До выезда меньше 3 дней – отмена и перенос уже недоступны. Вопросы – менеджеру в WhatsApp.</p>
      )}

      {confirming && (
        <div className="history-confirm" role="alertdialog" aria-label="Подтвердите отмену">
          <span>
            {b.canRequestRefund
              ? `Отменить бронь #${b.id}? Мы вернём ${formatSom(b.paidAmount || b.totalPrice)}, места уйдут в продажу.`
              : `Отменить бронь #${b.id}? Места уйдут в продажу.`}
          </span>
          <button type="button" className="btn btn-danger btn-small" disabled={busy} onClick={cancel}>{busy ? 'Отменяем…' : 'Да, отменить'}</button>
          <button type="button" className="btn btn-outline btn-small" disabled={busy} onClick={() => setConfirming(false)}>Нет</button>
        </div>
      )}
      {transferring && (
        <TransferPicker booking={b} onCancel={() => setTransferring(false)}
          onDone={(date) => { setTransferring(false); onChanged(`Бронь #${b.id} перенесена на ${formatDay(date)}.`); }} />
      )}
      {error && <p className="alert" role="alert" style={{ gridColumn: '1 / -1', margin: 0 }}>{error}</p>}
    </div>
  );
}

/** Выбор новой даты того же тура: только будущие, не отменённые, где хватает мест. */
function TransferPicker({ booking: b, onCancel, onDone }: {
  booking: Booking; onCancel: () => void; onDone: (date: string) => void;
}) {
  const { data: tour, error, loading } = useAsync(() => api.getTour(b.tourId), [b.tourId]);
  const [dateId, setDateId] = useState<number | null>(null);
  const [busy, setBusy] = useState(false);
  const [saveError, setSaveError] = useState('');
  const options = (tour?.dates ?? []).filter((d) =>
    d.status !== 'CANCELLED' && d.availableSeats >= b.people && d.departureDate !== b.departureDate);

  async function save() {
    if (dateId === null) return;
    setBusy(true);
    setSaveError('');
    try {
      const updated = await api.transferMyBooking(b.id, dateId);
      onDone(updated.departureDate);
    } catch (e) {
      setSaveError((e as Error).message);
      setBusy(false);
    }
  }

  return (
    <div className="history-transfer">
      <strong>Новая дата для «{b.tourName}»</strong>
      {loading && <span className="muted small">Загружаем даты…</span>}
      {error && <ErrorBox error={error} />}
      {tour && options.length === 0 && <span className="muted small">Других дат со свободными местами пока нет. Напишите менеджеру.</span>}
      {options.length > 0 && (
        <div className="dates">
          {options.map((d) => (
            <button key={d.id} type="button" className="date-btn" aria-pressed={d.id === dateId} onClick={() => setDateId(d.id)}>
              <span className="d">{formatDay(d.departureDate)}</span>
              <span className={`s ${d.availableSeats <= 3 ? 'few' : ''}`}>{seatsHint(d.availableSeats)}</span>
            </button>
          ))}
        </div>
      )}
      {saveError && <p className="alert" role="alert" style={{ margin: 0 }}>{saveError}</p>}
      <div style={{ display: 'flex', gap: 8 }}>
        <button type="button" className="btn btn-small" disabled={dateId === null || busy} onClick={save}>
          {busy ? 'Переносим…' : 'Перенести'}
        </button>
        <button type="button" className="btn btn-outline btn-small" disabled={busy} onClick={onCancel}>Отмена</button>
      </div>
    </div>
  );
}
