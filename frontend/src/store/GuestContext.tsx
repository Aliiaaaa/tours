// Данные браузера: избранное, имя и телефон для подстановки.
// Хранятся в localStorage. Когда клиент входит, избранное синхронизируется с аккаунтом (см. AccountContext).
// Context делает эти данные доступными в любом компоненте через useGuest().
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';

export interface SavedBooking {
  id: number;
  phone: string;
}

interface GuestData {
  name: string;
  phone: string;
  favs: number[];
  bookings: SavedBooking[];
}

interface GuestContextValue extends GuestData {
  isFav: (tourId: number) => boolean;
  toggleFav: (tourId: number) => void;
  rememberBooking: (booking: SavedBooking, name: string) => void;
  saveProfile: (name: string, phone: string) => void;
  /** Заменить избранное целиком — когда пришло избранное из аккаунта */
  replaceFavs: (tourIds: number[]) => void;
}

const STORAGE_KEY = 'kettik.guest.v1';
const EMPTY: GuestData = { name: '', phone: '', favs: [], bookings: [] };

function load(): GuestData {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return EMPTY;
    const data = JSON.parse(raw);
    return {
      name: typeof data.name === 'string' ? data.name : '',
      phone: typeof data.phone === 'string' ? data.phone : '',
      favs: Array.isArray(data.favs) ? data.favs : [],
      bookings: Array.isArray(data.bookings) ? data.bookings : []
    };
  } catch {
    return EMPTY;
  }
}

const GuestContext = createContext<GuestContextValue | null>(null);

export function GuestProvider({ children }: { children: ReactNode }) {
  const [guest, setGuest] = useState<GuestData>(load);

  // Каждый раз, когда данные меняются, сохраняем их в браузере
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(guest));
    } catch {
      // браузер может запретить хранилище (например, приватный режим) — работаем без него
    }
  }, [guest]);

  const isFav = useCallback((tourId: number) => guest.favs.includes(tourId), [guest.favs]);

  const toggleFav = useCallback((tourId: number) => {
    setGuest((g) => ({
      ...g,
      favs: g.favs.includes(tourId) ? g.favs.filter((x) => x !== tourId) : [...g.favs, tourId]
    }));
  }, []);

  const rememberBooking = useCallback((booking: SavedBooking, name: string) => {
    setGuest((g) => ({
      ...g,
      bookings: [...g.bookings, booking],
      // Если профиль пустой — запоминаем имя и телефон, чтобы в следующий раз не вводить
      name: g.name || name,
      phone: g.phone || booking.phone
    }));
  }, []);

  const saveProfile = useCallback((name: string, phone: string) => {
    setGuest((g) => ({ ...g, name, phone }));
  }, []);

  const replaceFavs = useCallback((tourIds: number[]) => {
    setGuest((g) => ({ ...g, favs: tourIds }));
  }, []);

  const value = useMemo(
    () => ({ ...guest, isFav, toggleFav, rememberBooking, saveProfile, replaceFavs }),
    [guest, isFav, toggleFav, rememberBooking, saveProfile, replaceFavs]
  );

  return <GuestContext.Provider value={value}>{children}</GuestContext.Provider>;
}

export function useGuest(): GuestContextValue {
  const ctx = useContext(GuestContext);
  if (!ctx) throw new Error('useGuest нужно вызывать внутри <GuestProvider>');
  return ctx;
}
