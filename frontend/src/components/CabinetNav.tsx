// Пункты личного кабинета — используются и в меню шапки, и в боковой панели
import { NavLink } from 'react-router-dom';
import { useGuest } from '../store/GuestContext';
import { useAccount } from '../store/AccountContext';
import { initialsOf } from '../lib/format';
import { Icon, type IconName } from './Icon';

const ITEMS: { to: string; label: string; icon: IconName; countFavs: boolean }[] = [
  { to: '/history', label: 'История броней', icon: 'history', countFavs: false },
  { to: '/favorites', label: 'Избранное', icon: 'heart', countFavs: true },
  { to: '/profile', label: 'Профиль', icon: 'profile', countFavs: false }
];

export function UserBlock() {
  const { account } = useAccount();
  const name = account?.name ?? '';
  return (
    <>
      <span className="avatar">{account ? initialsOf(name) : '?'}</span>
      <span className="user-text">
        <span className="user-name">{account ? name || 'Без имени' : 'Гость'}</span>
        <span className="user-sub">
          {account ? account.phone ?? account.email ?? 'Добавьте телефон' : 'Войдите, чтобы покупать туры'}
        </span>
      </span>
    </>
  );
}

export function CabinetNav({ onPick }: { onPick?: () => void }) {
  const guest = useGuest();
  return (
    <>
      {ITEMS.map((item) => {
        const count = item.countFavs ? guest.favs.length : 0;
        return (
          // NavLink сам ставит aria-current="page" на активный пункт
          <NavLink key={item.to} to={item.to} className="nav-item" onClick={onPick}>
            <Icon name={item.icon} />
            <span className="label-text">{item.label}</span>
            {count > 0 && <span className="count-badge">{count}</span>}
          </NavLink>
        );
      })}
    </>
  );
}
