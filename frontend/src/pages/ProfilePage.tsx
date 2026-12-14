import { useEffect, useState, type FormEvent } from 'react';
import { api, ApiError } from '../api/client';
import { initialsOf } from '../lib/format';
import { useAccount } from '../store/AccountContext';
import type { Account } from '../types';
import { Loading } from '../components/States';

export function ProfilePage() {
  const { account } = useAccount();
  if (account === undefined) return <Loading text="Загружаем профиль…" />;
  return account ? <AccountView account={account} /> : <GuestView />;
}

/** Гость: объясняем, зачем входить, и даём кнопку входа. */
function GuestView() {
  const { requireLogin } = useAccount();
  return (
    <div className="page slim">
      <h1 className="h-page">Профиль</h1>
      <div className="login-promo">
        <span className="avatar big">?</span>
        <div>
          <h2 style={{ margin: 0, fontSize: 20 }}>Войдите, чтобы покупать туры</h2>
          <p className="muted" style={{ margin: '6px 0 0' }}>
            Пароль не нужен: вход через Telegram или Google. В профиле – все ваши брони, избранное и уведомления о выездах.
          </p>
        </div>
        <button type="button" className="btn" onClick={() => requireLogin()}>Войти</button>
      </div>
      <ul className="login-benefits">
        <li>Брони и их статусы в одном месте – даже сделанные раньше на ваш номер</li>
        <li>Если выезд отменят из-за погоды – сразу узнаете в Telegram</li>
        <li>Избранное сохраняется в аккаунте, а не только в этом браузере</li>
      </ul>
    </div>
  );
}

function AccountView({ account }: { account: Account }) {
  const { setAccount, logout, linkTelegram } = useAccount();
  const [name, setName] = useState(account.name ?? '');
  const [phone, setPhone] = useState(account.phone ?? '');
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [googleEnabled, setGoogleEnabled] = useState(false);

  useEffect(() => {
    api.authProviders().then((p) => setGoogleEnabled(p.google)).catch(() => undefined);
  }, []);

  // Профиль обновился (например, привязали Telegram) – подставляем новые данные
  useEffect(() => {
    setName(account.name ?? '');
    setPhone(account.phone ?? '');
  }, [account.name, account.phone]);

  async function save(event: FormEvent) {
    event.preventDefault();
    setError('');
    setFieldErrors({});
    try {
      const patch: { name: string; phone?: string } = { name: name.trim() };
      if (!account.phoneVerified && phone.trim()) patch.phone = phone.trim();
      setAccount(await api.updateAccount(patch));
      setSaved(true);
    } catch (e) {
      if (e instanceof ApiError && Object.keys(e.fieldErrors).length) setFieldErrors(e.fieldErrors);
      else setError((e as Error).message);
    }
  }

  async function toggleNotifications() {
    try {
      setAccount(await api.updateAccount({ notificationsEnabled: !account.notificationsEnabled }));
    } catch (e) {
      setError((e as Error).message);
    }
  }

  return (
    <div className="page slim">
      <h1 className="h-page">Профиль</h1>

      <div className="profile-card">
        <span className="avatar big">{initialsOf(account.name ?? '')}</span>
        <span style={{ display: 'flex', flexDirection: 'column', gap: 2, flex: 1, minWidth: 0 }}>
          <span style={{ fontSize: 18, fontWeight: 700 }}>{account.name || 'Без имени'}</span>
          <span className="muted" style={{ fontSize: 14 }}>
            {[account.phone, account.email].filter(Boolean).join(' · ') || 'Добавьте телефон'}
          </span>
        </span>
        <button type="button" className="btn btn-outline btn-small" onClick={() => void logout()}>Выйти</button>
      </div>

      <form className="form" onSubmit={save} noValidate>
        <div className="field">
          <label htmlFor="p-name" className="label">Имя и фамилия</label>
          <input id="p-name" autoComplete="name" placeholder="Как к вам обращаться" value={name}
            onChange={(e) => { setName(e.target.value); setSaved(false); }} />
          {fieldErrors.name && <span className="error">{fieldErrors.name}</span>}
        </div>
        <div className="field">
          <label htmlFor="p-phone" className="label">
            Телефон {account.phoneVerified && <span className="verified">✓ подтверждён через Telegram</span>}
          </label>
          <input id="p-phone" type="tel" autoComplete="tel" placeholder="+996 ___ ___ ___" value={phone}
            disabled={account.phoneVerified}
            onChange={(e) => { setPhone(e.target.value); setSaved(false); }} />
          {fieldErrors.phone && <span className="error">{fieldErrors.phone}</span>}
          {!account.phoneVerified && (
            <span className="muted small">Чтобы подтянуть брони, сделанные раньше на этот номер, привяжите Telegram ниже.</span>
          )}
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
          <button type="submit" className="btn">Сохранить</button>
          {saved && <span className="saved" role="status">Сохранено</span>}
        </div>
      </form>

      <section className="login-methods">
        <h2>Способы входа</h2>
        <div className="method">
          <span className="method-icon tg">TG</span>
          <span className="method-text">
            <strong>Telegram</strong>
            <span className="muted small">
              {account.telegramLinked
                ? account.telegramUsername ? `@${account.telegramUsername}` : 'Привязан'
                : 'Подтвердит номер и будет присылать уведомления о бронях'}
            </span>
          </span>
          {account.telegramLinked
            ? <span className="chip chip-PAID">Привязан</span>
            : <button type="button" className="btn btn-outline btn-small" onClick={linkTelegram}>Привязать</button>}
        </div>
        {(googleEnabled || account.googleLinked) && (
        <div className="method">
          <span className="method-icon g">G</span>
          <span className="method-text">
            <strong>Google</strong>
            <span className="muted small">{account.googleLinked ? account.email ?? 'Привязан' : 'Вход одним кликом через Gmail'}</span>
          </span>
          {account.googleLinked
            ? <span className="chip chip-PAID">Привязан</span>
            : <a href="/api/auth/customer/google/link" className="btn btn-outline btn-small">Привязать</a>}
        </div>
        )}
        {account.telegramLinked && (
          <label className="check" style={{ marginTop: 6 }}>
            <input type="checkbox" checked={account.notificationsEnabled} onChange={toggleNotifications} />
            Присылать уведомления о бронях в Telegram
          </label>
        )}
      </section>

      {error && <p className="alert" role="alert">{error}</p>}
    </div>
  );
}
