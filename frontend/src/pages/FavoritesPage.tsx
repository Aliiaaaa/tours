import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { useGuest } from '../store/GuestContext';
import { TourCard } from '../components/TourCard';
import { Empty, ErrorBox, Loading } from '../components/States';

export function FavoritesPage() {
  const { favs, isFav } = useGuest();
  const { data: tours, error, loading } = useAsync(() => api.getTours(), []);
  const favTours = (tours ?? []).filter((t) => isFav(t.id));

  return (
    <div className="page">
      <h1 className="h-page">Избранное</h1>
      <p className="sublead">Туры, которые вы сохранили, чтобы вернуться к ним позже.</p>

      {error && <ErrorBox error={error} />}
      {!error && loading && favs.length > 0 && <Loading />}
      {!error && (!loading || favs.length === 0) && favTours.length === 0 && (
        <Empty action={<Link to="/" className="btn">Смотреть туры</Link>}>Пока пусто. Откройте тур и нажмите «В избранное».</Empty>
      )}
      {!error && favTours.length > 0 && (
        <div className="grid">{favTours.map((t) => <TourCard key={t.id} tour={t} />)}</div>
      )}
    </div>
  );
}
