import { Link, Navigate, useLocation } from 'react-router-dom';
import { formatDay, formatDeadline, formatSom } from '../lib/format';
import type { Booking } from '../types';
import { Icon } from '../components/Icon';
import { useAccount } from '../store/AccountContext';

export function DonePage() {
  const booking = (useLocation().state as { booking?: Booking } | null)?.booking;
  const { account } = useAccount();
  if (!booking) return <Navigate to="/" replace />;

  return (
    <div className="page">
      <div className="done">
        <span className="done-icon"><Icon name="check" size={28} strokeWidth={2.5} color="var(--ok)" /></span>
        <h1 style={{ fontSize: 26 }}>Место забронировано</h1>
        <p style={{ margin: 0, fontSize: 16 }}>
          {booking.tourName}, {formatDay(booking.departureDate)} – {booking.people} чел., {formatSom(booking.totalPrice)}.
        </p>
        <p className="muted" style={{ margin: 0 }}>
          Номер брони <strong>#{booking.id}</strong>. Бронь сохранена в профиле.
          {account?.telegramLinked ? ' Подтверждение уже отправили вам в Telegram.' : ''} Менеджер пришлёт реквизиты для оплаты.
        </p>
        {booking.paymentDeadline && (
          <p className="hint-box" style={{ margin: 0 }}>
            ⏳ Внесите {booking.paymentPlan === 'PREPAYMENT' ? `предоплату от ${formatSom(booking.minimumPayment)}` : `оплату ${formatSom(booking.totalPrice)}`}
            {' '}до <strong>{formatDeadline(booking.paymentDeadline)}</strong> – иначе бронь отменится и места уйдут в продажу.
          </p>
        )}
        <div className="done-actions">
          <Link to="/history" className="btn">Мои брони</Link>
          <Link to="/" className="btn btn-outline">Смотреть другие туры</Link>
        </div>
      </div>
    </div>
  );
}
