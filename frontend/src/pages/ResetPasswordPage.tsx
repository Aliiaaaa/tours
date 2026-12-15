// Сюда ведёт ссылка из письма «Сброс пароля»: /reset-password?token=...
// Человек дважды вводит новый пароль, сервер проверяет код из ссылки и сохраняет пароль.
import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';

export function ResetPasswordPage() {
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const [password, setPassword] = useState('');
  const [repeat, setRepeat] = useState('');
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);
  const [done, setDone] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError('');
    if (password.length < 8) {
      setError('Пароль – не меньше 8 символов');
      return;
    }
    if (password !== repeat) {
      setError('Пароли не совпадают');
      return;
    }
    setSending(true);
    try {
      await api.resetPassword(token, password);
      setDone(true);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setSending(false);
    }
  }

  if (!token) {
    return (
      <div className="page slim">
        <h1 className="h-page">Ссылка неполная</h1>
        <p className="alert" role="alert">Откройте ссылку из письма целиком или запросите новую в окне «Войти» → «Забыли пароль?».</p>
        <p><Link to="/" className="btn">На главную</Link></p>
      </div>
    );
  }

  if (done) {
    return (
      <div className="page slim">
        <h1 className="h-page">Пароль изменён</h1>
        <p className="hint-box" role="status">Теперь войдите с новым паролем: кнопка «Войти» вверху страницы.</p>
        <p><Link to="/" className="btn">На главную</Link></p>
      </div>
    );
  }

  return (
    <div className="page slim">
      <h1 className="h-page">Новый пароль</h1>
      <form className="form" onSubmit={submit} noValidate>
        <div className="field">
          <label className="label" htmlFor="reset-password">Новый пароль</label>
          <input id="reset-password" type="password" autoComplete="new-password" placeholder="Не меньше 8 символов"
            value={password} onChange={(e) => setPassword(e.target.value)} />
        </div>
        <div className="field">
          <label className="label" htmlFor="reset-repeat">Повторите пароль</label>
          <input id="reset-repeat" type="password" autoComplete="new-password"
            value={repeat} onChange={(e) => setRepeat(e.target.value)} />
        </div>
        {error && <p className="alert" role="alert">{error}</p>}
        <button type="submit" className="btn" disabled={sending}>{sending ? 'Сохраняем…' : 'Сохранить пароль'}</button>
      </form>
    </div>
  );
}
