import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { COUNTRY_LABEL, formatDay, formatSom, seatsWord, toIsoDate, tripStatusShort } from '../lib/format';
import { Icon } from '../components/Icon';
import { Empty, ErrorBox, Loading } from '../components/States';

/** Неделя начинается с завтрашнего дня */
function nextSevenDays(): Date[] {
  const today = new Date();
  return Array.from({ length: 7 }, (_, i) => new Date(today.getFullYear(), today.getMonth(), today.getDate() + i + 1));
}

export function SchedulePage() {
  const navigate = useNavigate();
  const days = useMemo(nextSevenDays, []);
  const [day, setDay] = useState(() => toIsoDate(days[0]));
  const { data: items, error, loading } = useAsync(() => api.getSchedule(day), [day]);

  return (
    <div className="page">
      <div className="between" style={{ flexWrap: 'wrap', alignItems: 'baseline', marginBottom: 6 }}>
        <h1 className="h-page">Расписание на неделю</h1>
        <span className="muted small">{formatDay(toIsoDate(days[0]))} – {formatDay(toIsoDate(days[6]))}</span>
      </div>
      <p className="sublead" style={{ marginBottom: 20 }}>
        Выберите день и посмотрите, какие туры выезжают. Нажмите на тур, чтобы забронировать.
      </p>

      <div className="week" role="group" aria-label="День недели">
        {days.map((d) => {
          const iso = toIsoDate(d);
          return (
            <button key={iso} type="button" className="day" aria-pressed={iso === day} onClick={() => setDay(iso)}>
              <span className="wd">{d.toLocaleDateString('ru-RU', { weekday: 'short' })}</span>
              <span className="num">{d.getDate()}</span>
            </button>
          );
        })}
      </div>

      <div style={{ marginTop: 12 }}>
        {error && <ErrorBox error={error} />}
        {!error && loading && <Loading />}
        {!error && !loading && items && items.length === 0 && <Empty>В этот день выездов нет.</Empty>}
        {!error && !loading && items && items.length > 0 && (
          <div className="list">
            {items.map((it) => (
              <button key={it.tripDateId} type="button" className="row" onClick={() => navigate(`/tours/${it.tourId}`)}>
                <span>
                  <span className="row-title">{it.tourName}</span>
                  <span className="row-meta">
                    {COUNTRY_LABEL[it.country]} · {it.kind === 'ONE_DAY' ? '1 день' : 'многодневный'} ·{' '}
                    {it.status === 'CANCELLED'
                      ? 'выезд отменён'
                      : `${it.availableSeats > 0 ? `свободно ${seatsWord(it.availableSeats)}` : 'мест нет'} · ${tripStatusShort(it.status, it.peopleToGo)}`}
                  </span>
                </span>
                <span className="row-end">
                  {it.price ? formatSom(it.price) : 'по запросу'}
                  <Icon name="chevron" size={16} color="#8A8A8A" />
                </span>
              </button>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
