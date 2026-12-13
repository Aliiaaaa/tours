import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { COUNTRY_LABEL, formatDay, formatSom, kindLabel, plural, seatsWord, toneFor, tripStatusShort } from '../lib/format';
import { useGuest } from '../store/GuestContext';
import { useAccount } from '../store/AccountContext';
import type { TourDetails } from '../types';
import { Icon } from '../components/Icon';
import { Mountains } from '../components/Mountains';
import { ErrorBox, Loading } from '../components/States';

export interface CheckoutState {
  tour: TourDetails;
  tripDateId: number;
  people: number;
}

const MAX_PEOPLE = 20;

export function TourPage() {
  const { id = '' } = useParams();
  const { data: tour, error, loading } = useAsync(() => api.getTour(id), [id]);

  if (error) return <div className="page"><ErrorBox error={error} /></div>;
  if (loading || !tour) return <Loading text="Загружаем тур…" />;
  // key={tour.id}: при переходе на другой тур выбранная дата и количество людей сбрасываются
  return <TourView key={tour.id} tour={tour} />;
}

function TourView({ tour }: { tour: TourDetails }) {
  const navigate = useNavigate();
  const { isFav, toggleFav } = useGuest();
  const { account, requireLogin } = useAccount();
  const [dateId, setDateId] = useState<number | null>(null);
  const [people, setPeople] = useState(1);

  const fav = isFav(tour.id);
  const canBookOnline = tour.price !== null && tour.dates.length > 0;

  return (
    <div className="page" style={{ paddingTop: 20 }}>
      <Link to="/" className="btn btn-link"><Icon name="back" size={16} /> Все туры</Link>
      <div className="tour-layout">
        <div className="tour-main">
          <Gallery tour={tour} />
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <span className="meta" style={{ fontSize: 13 }}>{COUNTRY_LABEL[tour.country]} · {kindLabel(tour)}</span>
            <div className="title-row">
              <h1 style={{ fontSize: 30 }}>{tour.name}</h1>
              <button type="button" className="fav-btn" aria-pressed={fav} onClick={() => toggleFav(tour.id)}>
                <Icon name="heart" size={16} fill={fav ? 'currentColor' : 'none'} />
                {fav ? 'В избранном' : 'В избранное'}
              </button>
            </div>
            {tour.place && <p className="place"><Icon name="pin" size={16} /> {tour.place}</p>}
            <DepartureRule tour={tour} />
            {tour.description && <p className="desc">{tour.description}</p>}
          </div>
          {tour.included.length > 0 && (
            <div className="section">
              <h2>Что входит в стоимость</h2>
              <div className="included">
                {tour.included.map((item) => (
                  <span key={item}><Icon name="check" color="var(--ok)" /> {item}</span>
                ))}
              </div>
            </div>
          )}
        </div>

        <aside className="aside" aria-label="Бронирование">
          {canBookOnline ? (
            <BookingBox
              tour={tour}
              dateId={dateId}
              people={people}
              onDate={(id) => { setDateId(id); setPeople(1); }}
              onPeople={setPeople}
              onBuy={() => {
                if (dateId === null) return;
                const state: CheckoutState = { tour, tripDateId: dateId, people };
                // Покупка только после входа: гостю открываем окно входа, после него — сразу оформление
                if (account) navigate('/checkout', { state });
                else requireLogin({ path: '/checkout', state });
              }}
            />
          ) : (
            <>
              <div>
                <span className="muted small">Цена за человека</span>
                <div className="big-price">{tour.price ? formatSom(tour.price) : 'По запросу'}</div>
              </div>
              <p className="muted small" style={{ margin: 0 }}>
                Даты скоро появятся. Напишите менеджеру — подберём дату и забронируем место.
              </p>
              <a href="#" className="btn btn-block" onClick={(e) => e.preventDefault()}>Узнать даты в WhatsApp</a>
            </>
          )}
        </aside>
      </div>
    </div>
  );
}

/** Фото тура: большое + миниатюры. Если фото нет — цветная обложка с горами. */
function Gallery({ tour }: { tour: TourDetails }) {
  const [index, setIndex] = useState(0);
  if (tour.photos.length === 0) {
    return <div className="hero" style={{ background: toneFor(tour.id) }}><Mountains height={225} /></div>;
  }
  const current = tour.photos[Math.min(index, tour.photos.length - 1)];
  return (
    <div className="gallery">
      <div className="hero"><img src={current} alt={tour.name} className="cover-img" /></div>
      {tour.photos.length > 1 && (
        <div className="thumbs">
          {tour.photos.map((url, i) => (
            <button key={url} type="button" className="thumb" aria-pressed={url === current}
              aria-label={`Фото ${i + 1}`} onClick={() => setIndex(i)}>
              <img src={url} alt="" loading="lazy" />
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

/** Условия выезда для туров «под набор». Для туров с фиксированными датами ничего не пишем. */
function DepartureRule({ tour }: { tour: TourDetails }) {
  if (tour.guaranteedDeparture) return null;
  return (
    <p className="rule">
      Выезд при наборе группы от {plural(tour.minGroupSize, 'человека', 'человек', 'человек')}.
      Если группа не наберётся, предупредим за 5 дней и предложим перенос или вернём 100%.
    </p>
  );
}

interface BookingBoxProps {
  tour: TourDetails;
  dateId: number | null;
  people: number;
  onDate: (id: number) => void;
  onPeople: (n: number) => void;
  onBuy: () => void;
}

function BookingBox({ tour, dateId, people, onDate, onPeople, onBuy }: BookingBoxProps) {
  const price = tour.price ?? 0;
  const chosen = tour.dates.find((d) => d.id === dateId) ?? null;
  const maxPeople = chosen ? Math.min(chosen.availableSeats, MAX_PEOPLE) : 1;

  return (
    <>
      <div>
        <span className="muted small">Цена за человека</span>
        <div className="price-row" style={{ marginTop: 0 }}>
          <span className="big-price">{formatSom(price)}</span>
          {tour.oldPrice && <span className="old-price" style={{ fontSize: 15 }}>{formatSom(tour.oldPrice)}</span>}
        </div>
        {tour.oldPrice && <span className="small" style={{ color: 'var(--ok)' }}>Цена со скидкой</span>}
      </div>

      <div>
        <div className="label" style={{ marginBottom: 8 }}>Дата выезда</div>
        <div className="dates">
          {tour.dates.map((d) => {
            const cancelled = d.status === 'CANCELLED';
            const sold = cancelled || d.availableSeats === 0;
            return (
              <button key={d.id} type="button" className={`date-btn ${cancelled ? 'cancelled' : ''}`} disabled={sold}
                aria-pressed={d.id === dateId} onClick={() => onDate(d.id)}>
                <span className="d">{formatDay(d.departureDate)}</span>
                <span className={`s ${d.availableSeats <= 2 ? 'few' : ''}`}>
                  {cancelled ? 'отменён' : sold ? 'мест нет' : seatsWord(d.availableSeats)}
                </span>
                {!sold && !tour.guaranteedDeparture && (
                  <span className={`t ${d.status === 'CONFIRMED' ? 'ok' : ''}`}>{tripStatusShort(d.status, d.peopleToGo)}</span>
                )}
              </button>
            );
          })}
        </div>
      </div>

      <div className="between">
        <span className="label">Количество человек</span>
        <div className="stepper">
          <button type="button" aria-label="Меньше" disabled={people <= 1} onClick={() => onPeople(people - 1)}>−</button>
          <span aria-live="polite">{people}</span>
          <button type="button" aria-label="Больше" disabled={!chosen || people >= maxPeople} onClick={() => onPeople(people + 1)}>+</button>
        </div>
      </div>

      <div className="between total">
        <span className="muted">Итого</span>
        <strong>{formatSom(price * people)}</strong>
      </div>

      <button type="button" className="btn btn-block" disabled={!chosen} onClick={onBuy}>Купить тур</button>
      <span className="hint">
        {chosen ? `Осталось ${seatsWord(chosen.availableSeats)} на ${formatDay(chosen.departureDate)}` : 'Выберите дату, чтобы продолжить'}
      </span>
    </>
  );
}
