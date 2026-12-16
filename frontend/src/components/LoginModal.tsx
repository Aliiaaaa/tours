// Окно входа: почта + пароль (одна форма для клиентов и сотрудников), Telegram (через бота, как у P24) или Google.
// Сотрудник вводит свою почту и пароль – сайт открывает кабинет. Клиент без аккаунта – «Зарегистрироваться».
// mode="link" – привязать Telegram к уже открытому аккаунту (тогда только Telegram).
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useLocation } from 'react-router-dom';
import { api } from '../api/client';
import { SITE } from '../lib/site';
import type { Account, AuthProviders } from '../types';
import { rememberAfterLogin, type AfterLogin } from '../store/AccountContext';
import { Icon } from './Icon';

interface Props {
  mode: 'login' | 'link';
  next?: AfterLogin;
  onClose: () => void;
  onSuccess: (account: Account) => void;
}

type TelegramStep =
  | { kind: 'idle' }
  | { kind: 'starting' }
  | { kind: 'waiting'; token: string; botUrl: string | null; devMode: boolean; botOpened: boolean };

const POLL_MS = 2000;

export function LoginModal({ mode, next, onClose, onSuccess }: Props) {
  const location = useLocation();
  const [providers, setProviders] = useState<AuthProviders | null>(null);
  const [step, setStep] = useState<TelegramStep>({ kind: 'idle' });
  const [error, setError] = useState('');
  const [view, setView] = useState<'main' | 'register' | 'forgot'>('main');
  const dialogRef = useRef<HTMLDivElement>(null);
  // onSuccess приходит новой функцией при каждой перерисовке – держим последнюю в ref, чтобы не перезапускать опрос
  const onSuccessRef = useRef(onSuccess);
  onSuccessRef.current = onSuccess;

  useEffect(() => {
    api.authProviders().then(setProviders).catch((e) => setError((e as Error).message));
  }, []);

  // Esc закрывает окно; фокус сразу в окно – удобно с клавиатуры и для экранных дикторов
  useEffect(() => {
    dialogRef.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  // Пока ждём человека в Telegram – раз в 2 секунды спрашиваем сервер
  const waitingToken = step.kind === 'waiting' ? step.token : null;
  useEffect(() => {
    if (!waitingToken) return;
    let stopped = false;
    const timer = setInterval(async () => {
      try {
        const status = await api.telegramStatus(waitingToken);
        if (stopped) return;
        if (status.status === 'CONFIRMED' && status.account) {
          clearInterval(timer);
          onSuccessRef.current(status.account);
        } else if (status.status === 'EXPIRED') {
          clearInterval(timer);
          setStep({ kind: 'idle' });
          setError('Ссылка для входа устарела. Нажмите «Войти через Telegram» ещё раз.');
        } else if (status.botOpened) {
          setStep((s) => (s.kind === 'waiting' && !s.botOpened ? { ...s, botOpened: true } : s));
        }
      } catch (e) {
        if (stopped) return;
        clearInterval(timer);
        setStep({ kind: 'idle' });
        setError((e as Error).message);
      }
    }, POLL_MS);
    return () => {
      stopped = true;
      clearInterval(timer);
    };
  }, [waitingToken]);

  async function startTelegram() {
    setError('');
    // Новую вкладку открываем сразу по клику – иначе браузер посчитает её всплывающей рекламой и заблокирует
    const tab = providers?.telegramDevMode ? null : window.open('about:blank', '_blank');
    setStep({ kind: 'starting' });
    try {
      const start = await api.telegramStart();
      if (start.botUrl && tab) tab.location.href = start.botUrl;
      else tab?.close();
      setStep({ kind: 'waiting', token: start.token, botUrl: start.botUrl, devMode: start.devMode, botOpened: false });
    } catch (e) {
      tab?.close();
      setStep({ kind: 'idle' });
      setError((e as Error).message);
    }
  }

  function startGoogle() {
    // Страница уйдёт на google.com и вернётся на /login/done – запоминаем, куда идти дальше
    rememberAfterLogin(next ?? { path: location.pathname + location.search });
    window.location.href = '/oauth2/authorization/google';
  }

  const title = mode === 'link' ? 'Привязать Telegram' : `Вход в ${SITE.name}`;

  return (
    <div className="modal-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="modal login-modal" role="dialog" aria-modal="true" aria-labelledby="login-title" tabIndex={-1} ref={dialogRef}>
        <button type="button" className="modal-close" aria-label="Закрыть" onClick={onClose}><Icon name="close" /></button>
        {view === 'register' ? (
          <RegisterForm
            onBack={() => { setError(''); setView('main'); }}
            onSuccess={(account) => onSuccessRef.current(account)}
          />
        ) : view === 'forgot' ? (
          <ForgotPasswordForm onBack={() => { setError(''); setView('main'); }} />
        ) : (<>
        <h2 id="login-title">{title}</h2>
        <p className="muted" style={{ margin: 0 }}>
          {mode === 'link'
            ? 'Подтвердите номер через бота: старые брони на этот номер появятся в профиле, а уведомления будут приходить в Telegram.'
            : next?.path === '/checkout'
              ? 'Войдите, чтобы оформить бронь. Она сохранится в профиле.'
              : 'Брони, избранное и уведомления – в одном аккаунте.'}
        </p>

        {mode === 'login' && step.kind !== 'waiting' && (
          <EmailLoginForm onCustomer={(account) => onSuccessRef.current(account)} onError={setError} />
        )}
        {mode === 'login' && step.kind !== 'waiting' && (
          <p className="login-switch" style={{ marginTop: 0 }}>
            <button type="button" className="btn-link-inline" onClick={() => { setError(''); setView('forgot'); }}>Забыли пароль?</button>
          </p>
        )}

        {mode === 'login' && step.kind !== 'waiting' && providers && (providers.telegram || providers.google) && (
          <div className="login-or" aria-hidden="true">или</div>
        )}

        {!providers && !error && <p className="muted small">Загружаем…</p>}

        {providers && step.kind !== 'waiting' && (
          <div className="login-buttons">
            {providers.telegram && (
              <button type="button" className="btn-telegram" disabled={step.kind === 'starting'} onClick={startTelegram}>
                <TelegramLogo /> {step.kind === 'starting' ? 'Открываем бота…' : 'Войти через Telegram'}
              </button>
            )}
            {mode === 'login' && providers.google && (
              <button type="button" className="btn-google" onClick={startGoogle}>
                <GoogleLogo /> Войти через Google
              </button>
            )}
            {mode === 'link' && !providers.telegram && (
              <p className="alert" role="alert">Вход через Telegram пока не настроен.</p>
            )}
          </div>
        )}

        {step.kind === 'waiting' && !step.devMode && (
          <div className="login-wait" role="status">
            <span className="spinner" aria-hidden="true" />
            <div>
              <strong>{step.botOpened ? 'Бот открыт – нажмите «📱 Поделиться номером»' : 'Откройте бота в Telegram и нажмите «Start»'}</strong>
              <p className="muted small" style={{ margin: '4px 0 0' }}>
                Как только вы поделитесь номером, эта страница обновится сама.
              </p>
              {step.botUrl && (
                <a href={step.botUrl} target="_blank" rel="noopener noreferrer" className="btn btn-outline btn-small" style={{ marginTop: 10 }}>
                  Открыть бота ещё раз
                </a>
              )}
            </div>
          </div>
        )}

        {step.kind === 'waiting' && step.devMode && (
          <DevConfirm token={step.token} onError={setError} />
        )}

        {error && <p className="alert" role="alert">{error}</p>}

        {mode === 'login' && step.kind !== 'waiting' && (
          <p className="login-switch">
            Нет аккаунта?{' '}
            <button type="button" className="btn-link-inline" onClick={() => { setError(''); setView('register'); }}>Зарегистрироваться</button>
          </p>
        )}

        {providers && step.kind !== 'waiting' && (providers.telegram || providers.google) && (
          <p className="muted small" style={{ margin: 0 }}>
            Через Telegram мы получим только ваше имя и номер телефона{mode === 'login' && providers.google ? ', через Google – имя и почту' : ''}.
          </p>
        )}
        </>)}
      </div>
    </div>
  );
}

/**
 * Вход по почте и паролю. Одна форма для всех: сотрудника сервер узнаёт по почте – тогда открываем кабинет,
 * клиента – остаёмся на сайте. Поле не type="email": встроенный логин админа – просто «admin».
 */
function EmailLoginForm({ onCustomer, onError }: { onCustomer: (account: Account) => void; onError: (message: string) => void }) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [sending, setSending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    onError('');
    if (!email.trim() || !password) {
      onError('Введите почту и пароль');
      return;
    }
    setSending(true);
    try {
      const result = await api.emailLogin(email.trim(), password);
      if (result.kind === 'STAFF') {
        // Сотрудник – сразу в кабинет. Полная загрузка страницы: кабинет сам спросит, кто вошёл
        window.location.assign('/manager');
        return;
      }
      if (result.account) onCustomer(result.account);
    } catch (e) {
      onError((e as Error).message);
      setSending(false);
    }
  }

  return (
    <form className="form login-email" onSubmit={submit} noValidate>
      <div className="field">
        <label className="label" htmlFor="login-email">Почта</label>
        <input id="login-email" inputMode="email" autoComplete="username" placeholder="you@gmail.com"
          value={email} onChange={(e) => setEmail(e.target.value)} />
      </div>
      <div className="field">
        <label className="label" htmlFor="login-password">Пароль</label>
        <input id="login-password" type="password" autoComplete="current-password"
          value={password} onChange={(e) => setPassword(e.target.value)} />
      </div>
      <button type="submit" className="btn" disabled={sending}>{sending ? 'Входим…' : 'Войти'}</button>
    </form>
  );
}

/** Регистрация по почте. ФИО и номер WhatsApp обязательны: по ним менеджер оформляет бронь и связывается. */
function RegisterForm({ onBack, onSuccess }: { onBack: () => void; onSuccess: (account: Account) => void }) {
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('+996 ');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [serverError, setServerError] = useState('');
  const [sending, setSending] = useState(false);

  function validate() {
    const e: Record<string, string> = {};
    if (name.trim().split(/\s+/).filter(Boolean).length < 2) e.name = 'Укажите хотя бы фамилию и имя';
    if (phone.replace(/\D/g, '').length < 9) e.phone = 'Укажите номер полностью';
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim())) e.email = 'Проверьте почту';
    if (password.length < 8) e.password = 'Не меньше 8 символов';
    return e;
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    setServerError('');
    const found = validate();
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    setSending(true);
    try {
      onSuccess(await api.register({ name: name.trim(), phone: phone.trim(), email: email.trim(), password }));
    } catch (e) {
      setServerError((e as Error).message);
      setSending(false);
    }
  }

  return (
    <>
      <button type="button" className="modal-back" aria-label="Назад ко входу" onClick={onBack}>←</button>
      <h2 id="login-title" style={{ marginTop: 28 }}>Регистрация</h2>
      <form className="form" onSubmit={submit} noValidate>
        <div className="field">
          <label className="label" htmlFor="reg-name">ФИО</label>
          <input id="reg-name" autoComplete="name" placeholder="Садыкова Айгерим Бакытовна" value={name}
            onChange={(e) => setName(e.target.value)} className={errors.name ? 'invalid' : ''} aria-invalid={!!errors.name} />
          <span className="error">{errors.name ?? ''}</span>
        </div>
        <div className="field">
          <label className="label" htmlFor="reg-phone">Номер WhatsApp</label>
          <input id="reg-phone" type="tel" autoComplete="tel" value={phone}
            onChange={(e) => setPhone(e.target.value)} className={errors.phone ? 'invalid' : ''} aria-invalid={!!errors.phone} />
          <span className="error">{errors.phone ?? ''}</span>
        </div>
        <div className="field">
          <label className="label" htmlFor="reg-email">Почта</label>
          <input id="reg-email" type="email" autoComplete="email" placeholder="you@gmail.com" value={email}
            onChange={(e) => setEmail(e.target.value)} className={errors.email ? 'invalid' : ''} aria-invalid={!!errors.email} />
          <span className="error">{errors.email ?? ''}</span>
        </div>
        <div className="field">
          <label className="label" htmlFor="reg-password">Пароль</label>
          <input id="reg-password" type="password" autoComplete="new-password" placeholder="Не меньше 8 символов" value={password}
            onChange={(e) => setPassword(e.target.value)} className={errors.password ? 'invalid' : ''} aria-invalid={!!errors.password} />
          <span className="error">{errors.password ?? ''}</span>
        </div>
        <p className="muted small" style={{ margin: 0 }}>ФИО и номер WhatsApp обязательны: по ним менеджер оформляет бронь и связывается с вами.</p>
        {serverError && <p className="alert" role="alert">{serverError}</p>}
        <button type="submit" className="btn" disabled={sending}>{sending ? 'Создаём…' : 'Создать аккаунт'}</button>
      </form>
      <p className="login-switch">
        Уже есть аккаунт? <button type="button" className="btn-link-inline" onClick={onBack}>Войти</button>
      </p>
    </>
  );
}

/**
 * «Забыли пароль?»: почта → письмо со ссылкой на /reset-password.
 * Сервер отвечает одинаково, есть такая почта или нет, – поэтому и мы пишем «если такая почта есть».
 */
function ForgotPasswordForm({ onBack }: { onBack: () => void }) {
  const [email, setEmail] = useState('');
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError('');
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim())) {
      setError('Проверьте почту');
      return;
    }
    setSending(true);
    try {
      await api.forgotPassword(email.trim());
      setSent(true);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setSending(false);
    }
  }

  return (
    <>
      <button type="button" className="modal-back" aria-label="Назад ко входу" onClick={onBack}>←</button>
      <h2 id="login-title" style={{ marginTop: 28 }}>Восстановление пароля</h2>
      {sent ? (
        <>
          <p className="hint-box" role="status" style={{ margin: 0 }}>
            Если почта <b>{email.trim()}</b> зарегистрирована, мы отправили на неё письмо со ссылкой.
            Ссылка работает 30 минут. Проверьте и папку «Спам».
          </p>
          <button type="button" className="btn" onClick={onBack}>Вернуться ко входу</button>
        </>
      ) : (
        <form className="form" onSubmit={submit} noValidate>
          <p className="muted" style={{ margin: 0 }}>Введите почту, с которой вы регистрировались. Мы пришлём ссылку, чтобы задать новый пароль.</p>
          <div className="field">
            <label className="label" htmlFor="forgot-email">Почта</label>
            <input id="forgot-email" type="email" autoComplete="email" placeholder="you@gmail.com"
              value={email} onChange={(e) => setEmail(e.target.value)} />
          </div>
          {error && <p className="alert" role="alert">{error}</p>}
          <button type="submit" className="btn" disabled={sending}>{sending ? 'Отправляем…' : 'Отправить ссылку'}</button>
        </form>
      )}
    </>
  );
}

/** Режим разработки: бот ещё не подключён – подтверждаем вход номером прямо на сайте. */
function DevConfirm({ token, onError }: { token: string; onError: (message: string) => void }) {
  const [phone, setPhone] = useState('+996 ');
  const [name, setName] = useState('');
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    onError('');
    setSending(true);
    try {
      await api.telegramDevConfirm(token, phone.trim(), name.trim());
      setSent(true); // вход завершит опрос статуса
    } catch (e) {
      onError((e as Error).message);
      setSending(false);
    }
  }

  return (
    <form className="form dev-login" onSubmit={submit}>
      <p className="hint-box" style={{ margin: 0 }}>
        Режим разработки: Telegram-бот ещё не подключён. Введите номер – так сайт проверит вход без бота.
        С настоящим ботом этого окна не будет.
      </p>
      <div className="field">
        <label className="label" htmlFor="dev-phone">Телефон</label>
        <input id="dev-phone" type="tel" value={phone} onChange={(e) => setPhone(e.target.value)} autoComplete="tel" />
      </div>
      <div className="field">
        <label className="label" htmlFor="dev-name">Имя</label>
        <input id="dev-name" value={name} onChange={(e) => setName(e.target.value)} autoComplete="name" />
      </div>
      <button type="submit" className="btn" disabled={sending}>{sent ? 'Входим…' : 'Подтвердить вход'}</button>
    </form>
  );
}

function TelegramLogo() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true">
      <circle cx="12" cy="12" r="12" fill="#fff" />
      <path fill="#229ED9" d="M17.6 7.2 15.7 16.6c-.1.6-.5.8-1 .5l-2.8-2.1-1.4 1.3c-.2.2-.3.3-.6.3l.2-2.9 5.3-4.8c.2-.2 0-.3-.3-.1l-6.6 4.1-2.8-.9c-.6-.2-.6-.6.1-.9l11-4.2c.5-.2 1 .1.8.9z" />
    </svg>
  );
}

function GoogleLogo() {
  return (
    <svg width="20" height="20" viewBox="0 0 48 48" aria-hidden="true">
      <path fill="#FFC107" d="M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z" />
      <path fill="#FF3D00" d="m6.3 14.7 6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z" />
      <path fill="#4CAF50" d="M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-8l-6.5 5C9.5 39.6 16.2 44 24 44z" />
      <path fill="#1976D2" d="M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.4-.4-3.5z" />
    </svg>
  );
}
