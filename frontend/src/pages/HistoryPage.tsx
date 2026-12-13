import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { CANCEL_REASON_LABEL, CLIENT_STATUS_LABEL, formatDay, formatSom, toneFor } from '../lib/format';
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
          Войдите через Telegram или Google — здесь появятся все ваши брони, даже сделанные раньше на ваш номер.
        </Empty>
      </div>
    );
  }
  return <AccountHistory accountId={account.id} />;
}

function AccountHistory({ accountId }: { accountId: number }) {
  const { data: bookings, error, loading } = useAsync(() => api.accountBookings(), [accountId]);

  return (
    <div className="page narrow">
      <h1 className="h-page">История броней</h1>
      <p className="sublead">Все ваши бронирования в одном месте. Статус обновляется, когда менеджер обрабатывает бронь.</p>

      {error && <ErrorBox error={error} />}
      {!error && loading && <Loading text="Загружаем брони…" />}
      {!error && !loading && bookings && bookings.length === 0 && (
        <Empty action={<Link to="/" className="btn">Выбрать тур</Link>}>Здесь появятся туры, которые вы забронируете.</Empty>
      )}
      {!error && !loading && bookings && bookings.length > 0 && (
        <div className="history">
          {bookings.map((b) => (
            <div key={b.id} className="history-row">
              <span className="history-thumb" style={{ background: toneFor(b.tourId) }} />
              <span className="history-main">
                <Link to={`/tours/${b.tourId}`} style={{ fontWeight: 700, color: 'var(--text)', textDecoration: 'none' }}>{b.tourName}</Link>
                <span className="small" style={{ color: 'var(--muted-2)' }}>
                  {formatDay(b.departureDate)} · {b.people} чел. · бронь #{b.id}
                </span>
              </span>
              <span className={`chip chip-${b.status}`}>{CLIENT_STATUS_LABEL[b.status]}</span>
              <span className="history-total">{formatSom(b.totalPrice)}</span>
              {b.status === 'TRIP_CANCELLED' && (
                <p className="history-alert">
                  Выезд отменён{b.cancelReason ? `: ${CANCEL_REASON_LABEL[b.cancelReason]}` : ''}.
                  {b.cancelNote ? ` ${b.cancelNote}.` : ''} Менеджер свяжется с вами и предложит перенос на другую дату
                  или вернёт 100% оплаты.
                </p>
              )}
              {b.status === 'REFUNDED' && b.paidBeforeTripCancel && (
                <p className="history-info">Выезд был отменён, мы вернули вам {formatSom(b.totalPrice)}.</p>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
