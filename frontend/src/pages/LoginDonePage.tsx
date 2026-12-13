// Сюда возвращает Google после входа. Обновляем профиль и идём туда, откуда человек начал вход.
import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { takeAfterLogin, useAccount } from '../store/AccountContext';
import { Loading } from '../components/States';

export function LoginDonePage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { refresh } = useAccount();
  const error = params.get('error');
  const [message] = useState(() =>
    error === 'google' ? 'Не получилось войти через Google. Попробуйте ещё раз.' : error
  );

  useEffect(() => {
    if (error) {
      takeAfterLogin();
      void refresh();
      return;
    }
    void refresh().then((me) => {
      const next = takeAfterLogin();
      if (me && next) navigate(next.path, { replace: true, state: next.state });
      else navigate('/profile', { replace: true });
    });
  }, [error, refresh, navigate]);

  if (!message) return <Loading text="Входим…" />;
  return (
    <div className="page slim">
      <h1 className="h-page">Вход не выполнен</h1>
      <p className="alert" role="alert">{message}</p>
      <p><Link to="/profile" className="btn">В профиль</Link></p>
    </div>
  );
}
