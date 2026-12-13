import { useNavigate } from 'react-router-dom';
import type { TourSummary } from '../types';
import { COUNTRY_LABEL, formatDay, formatSom, kindLabel, seatsWord, toneFor } from '../lib/format';
import { useGuest } from '../store/GuestContext';
import { Mountains } from './Mountains';

export function TourCard({ tour }: { tour: TourSummary }) {
  const navigate = useNavigate();
  const { isFav } = useGuest();

  let next = 'Даты по запросу';
  let dot = '';
  if (tour.nextDeparture && tour.nextAvailableSeats !== null) {
    next = `${formatDay(tour.nextDeparture)} · ${seatsWord(tour.nextAvailableSeats)}`;
    dot = tour.nextAvailableSeats <= 2 ? 'few' : 'ok';
  }

  return (
    <button type="button" className="card" onClick={() => navigate(`/tours/${tour.id}`)}>
      <span className="cover" style={{ background: toneFor(tour.id) }}>
        {tour.coverPhoto
          ? <img src={tour.coverPhoto} alt="" className="cover-img" loading="lazy" />
          : <Mountains height={300} />}
        {!!tour.discountPercent && <span className="badge-discount">−{tour.discountPercent}%</span>}
        {isFav(tour.id) && (
          <span className="badge-fav">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="#C4472B" stroke="#C4472B" strokeWidth="2" role="img" aria-label="В избранном">
              <path d="M12 20s-7-4.4-9-9a4.8 4.8 0 0 1 9-3 4.8 4.8 0 0 1 9 3c-2 4.6-9 9-9 9z" />
            </svg>
          </span>
        )}
      </span>
      <span className="card-body">
        <span className="meta">{COUNTRY_LABEL[tour.country]} · {kindLabel(tour)}</span>
        <span className="card-title">{tour.name}</span>
        <span className="price-row">
          <span className="price">{tour.price ? formatSom(tour.price) : 'Цена по запросу'}</span>
          {tour.oldPrice && <span className="old-price">{formatSom(tour.oldPrice)}</span>}
        </span>
        <span className="next"><span className={`dot ${dot}`} />{next}</span>
      </span>
    </button>
  );
}
