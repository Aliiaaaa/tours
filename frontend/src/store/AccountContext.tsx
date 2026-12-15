// Вход клиента. Хранит, кто вошёл, и открывает окно входа, когда нужно (например, при покупке).
// Ещё синхронизирует избранное: при входе избранное из браузера добавляется к избранному в аккаунте.
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { useNavigate } from 'react-router-dom';
import { api, ApiError } from '../api/client';
import type { Account } from '../types';
import { useGuest } from './GuestContext';
import { LoginModal } from '../components/LoginModal';
import { CompleteProfileModal, profileDismissed } from '../components/CompleteProfileModal';

/** Куда перейти после входа. state – например, выбранный тур и дата для оформления. */
export interface AfterLogin {
  path: string;
  state?: unknown;
}

const NEXT_KEY = 'kettik.afterLogin';

interface AccountContextValue {
  /** undefined – ещё проверяем, null – гость, иначе – вошедший клиент */
  account: Account | null | undefined;
  setAccount: (account: Account | null) => void;
  refresh: () => Promise<Account | null>;
  logout: () => Promise<void>;
  /** Открыть окно входа. После входа перейти в next (если задан). */
  requireLogin: (next?: AfterLogin) => void;
  /** Открыть окно привязки Telegram к уже открытому аккаунту */
  linkTelegram: () => void;
}

const AccountContext = createContext<AccountContextValue | null>(null);

/** Для входа через Google страница уходит на google.com – куда вернуться, запоминаем в sessionStorage */
export function rememberAfterLogin(next: AfterLogin | undefined) {
  try {
    if (next) sessionStorage.setItem(NEXT_KEY, JSON.stringify(next));
    else sessionStorage.removeItem(NEXT_KEY);
  } catch {
    // хранилище недоступно – после входа просто откроем профиль
  }
}

export function takeAfterLogin(): AfterLogin | null {
  try {
    const raw = sessionStorage.getItem(NEXT_KEY);
    sessionStorage.removeItem(NEXT_KEY);
    return raw ? (JSON.parse(raw) as AfterLogin) : null;
  } catch {
    return null;
  }
}

export function AccountProvider({ children }: { children: ReactNode }) {
  const navigate = useNavigate();
  const guest = useGuest();
  const [account, setAccount] = useState<Account | null | undefined>(undefined);
  const [modal, setModal] = useState<{ mode: 'login' | 'link'; next?: AfterLogin } | null>(null);
  // «Почти готово»: после входа через Google или Telegram не хватает ФИО или номера WhatsApp
  const [askProfile, setAskProfile] = useState(false);
  useEffect(() => {
    setAskProfile(!!account && !account.profileComplete && !profileDismissed(account.id));
  }, [account]);

  const refresh = useCallback(async () => {
    try {
      const me = await api.account();
      setAccount(me);
      return me;
    } catch (e) {
      // 401 – не вошёл (или вошёл менеджер, а не клиент). Другие ошибки тоже считаем «гость».
      if (!(e instanceof ApiError) || e.status !== 401) console.warn(e);
      setAccount(null);
      return null;
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  const logout = useCallback(async () => {
    await api.logout().catch(() => undefined);
    setAccount(null);
  }, []);

  // ---------- Избранное ----------
  // При входе объединяем избранное браузера и аккаунта; дальше каждое изменение отправляем на сервер.
  const syncedFor = useRef<number | null>(null);
  const favs = guest.favs;
  const replaceFavs = guest.replaceFavs;
  useEffect(() => {
    if (!account) {
      syncedFor.current = null;
      return;
    }
    if (syncedFor.current !== account.id) {
      syncedFor.current = account.id;
      api.mergeFavorites(favs).then(replaceFavs).catch(() => undefined);
      return;
    }
    const timer = setTimeout(() => {
      api.setFavorites(favs).catch(() => undefined);
    }, 400);
    return () => clearTimeout(timer);
    // favs меняется при нажатии на сердечко; replaceFavs не меняется
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [account?.id, favs]);

  const requireLogin = useCallback((next?: AfterLogin) => setModal({ mode: 'login', next }), []);
  const linkTelegram = useCallback(() => setModal({ mode: 'link' }), []);

  const value = useMemo(
    () => ({ account, setAccount, refresh, logout, requireLogin, linkTelegram }),
    [account, refresh, logout, requireLogin, linkTelegram]
  );

  return (
    <AccountContext.Provider value={value}>
      {children}
      {modal && (
        <LoginModal
          mode={modal.mode}
          next={modal.next}
          onClose={() => setModal(null)}
          onSuccess={(me) => {
            const next = modal.next;
            setAccount(me);
            setModal(null);
            if (next) navigate(next.path, { state: next.state });
          }}
        />
      )}
      {!modal && askProfile && account && (
        <CompleteProfileModal account={account} onSaved={setAccount} onClose={() => setAskProfile(false)} />
      )}
    </AccountContext.Provider>
  );
}

export function useAccount(): AccountContextValue {
  const ctx = useContext(AccountContext);
  if (!ctx) throw new Error('useAccount нужно вызывать внутри <AccountProvider>');
  return ctx;
}
