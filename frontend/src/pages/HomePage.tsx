import { useState } from 'react';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { toursWord } from '../lib/format';
import type { Country, TourKind } from '../types';
import { TourCard } from '../components/TourCard';
import { Empty, ErrorBox, Loading } from '../components/States';

const COUNTRIES: [Country | '', string][] = [['', 'Все страны'], ['KG', 'Кыргызстан'], ['KZ', 'Казахстан'], ['UZ', 'Узбекистан']];
const KINDS: [TourKind | '', string][] = [['', 'Все'], ['ONE_DAY', 'Однодневные'], ['MULTI_DAY', 'Многодневные']];

export function HomePage() {
  const [country, setCountry] = useState<Country | ''>('');
  const [kind, setKind] = useState<TourKind | ''>('');
  // Когда меняется страна или формат – список загружается заново
  const { data: tours, error, loading } = useAsync(() => api.getTours(country, kind), [country, kind]);

  return (
    <div className="page">
      <section>
        <h1>Туры по Кыргызстану, Казахстану и Узбекистану</h1>
        <p className="lead">Групповые поездки из Бишкека – в горы, к озёрам и в города Центральной Азии. Выберите тур, посмотрите даты и забронируйте онлайн.</p>
      </section>

      <div className="toolbar">
        <div className="group" role="group" aria-label="Страна">
          {COUNTRIES.map(([id, label]) => (
            <button key={id} type="button" className="pill" aria-pressed={country === id} onClick={() => setCountry(id)}>
              {label}
            </button>
          ))}
        </div>
        <div className="segmented" role="group" aria-label="Формат">
          {KINDS.map(([id, label]) => (
            <button key={id} type="button" aria-pressed={kind === id} onClick={() => setKind(id)}>
              {label}
            </button>
          ))}
        </div>
      </div>

      {error && <ErrorBox error={error} />}
      {!error && loading && !tours && <Loading text="Загружаем туры…" />}
      {!error && tours && (
        <>
          <p className="count">Найдено: {toursWord(tours.length)}</p>
          {tours.length === 0
            ? <Empty>Таких туров пока нет. Попробуйте другой фильтр.</Empty>
            : <div className="grid">{tours.map((t) => <TourCard key={t.id} tour={t} />)}</div>}
        </>
      )}
    </div>
  );
}
