// Пункты личного кабинета — используются и в меню шапки, и в боковой панели
import { NavLink } from 'react-router-dom';
import { useGuest } from '../store/GuestContext';
import { initialsOf } from '../lib/format';
import { Icon, type IconName } from './Icon';

const ITEMS: { to: string; label: string; icon: IconName; count: 'bookings' | 'favs' | null }[] = [
  { to: '/history', label: 'История броней', icon: 'history', count: 'bookings' },
  { to: '/favorites', label: 'Избранное', icon: 'heart', count: 'favs' },
  { to: '/profile', label: 'Профиль', icon: 'profile', count: null }
];

export function UserBlock() {
  const { name, phone } = useGuest();
  return (
    <>
      <span className="avatar">{initialsOf(name)}</span>
      <span className="user-text">
        <span className="user-name">{name.trim() || 'Гость'}</span>
        <span className="user-sub">{phone.trim() || 'Добавьте телефон'}</span>
      </span>
    </>
  );
}

export function CabinetNav({ onPick }: { onPick?: () => void }) {
  const guest = useGuest();
  return (
    <>
      {ITEMS.map((item) => {
        const count = item.count ? guest[item.count].length : 0;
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
