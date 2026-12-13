import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import { useGuest } from '../store/GuestContext';
import { useAccount } from '../store/AccountContext';
import { initialsOf } from '../lib/format';
import { CabinetNav, UserBlock } from './CabinetNav';
import { Icon } from './Icon';

const TOP_NAV = [
  { to: '/schedule', label: 'Расписание' },
  { to: '/about', label: 'О нас' },
  { to: '/certs', label: 'Сертификаты' },
  { to: '/contacts', label: 'Контакты' }
];

// «Туры» подсвечиваем и на страницах тура, оформления и «готово»
const TOURS_SECTION = /^\/(tours\/|checkout|done)/;

export function Header() {
  const { favs } = useGuest();
  const { account, requireLogin } = useAccount();
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);
  const location = useLocation();
  const badge = favs.length;

  // Закрываем меню при переходе на другую страницу, по клику мимо и по Esc
  useEffect(() => {
    setMenuOpen(false);
  }, [location.pathname]);
  useEffect(() => {
    if (!menuOpen) return;
    const onClick = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) setMenuOpen(false);
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMenuOpen(false);
    };
    document.addEventListener('mousedown', onClick);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onClick);
      document.removeEventListener('keydown', onKey);
    };
  }, [menuOpen]);

  return (
    <header className="header">
      <div className="header-pill" ref={menuRef}>
        <Link to="/" className="logo">Kettik</Link>
        <nav className="nav" aria-label="Основное меню">
          <Link to="/" aria-current={location.pathname === '/' || TOURS_SECTION.test(location.pathname) ? 'page' : undefined}>
            Туры
          </Link>
          {/* NavLink сам ставит aria-current="page", когда адрес совпадает */}
          {TOP_NAV.map((item) => (
            <NavLink key={item.to} to={item.to}>{item.label}</NavLink>
          ))}
        </nav>
        <div className="header-actions">
          <a href="#" className="btn" onClick={(e) => e.preventDefault()}>
            <Icon name="whatsapp" size={16} />
            WhatsApp
          </a>
          <button
            type="button"
            className="avatar-btn"
            aria-expanded={menuOpen}
            aria-haspopup="true"
            aria-label="Личный кабинет"
            onClick={() => setMenuOpen((open) => !open)}
          >
            {account ? initialsOf(account.name ?? '') : <Icon name="profile" size={18} />}
            {badge > 0 && <span className="avatar-badge">{badge}</span>}
          </button>
        </div>

        {menuOpen && (
          <div className="menu">
            <div className="menu-user"><UserBlock /></div>
            {account === null && (
              <button type="button" className="btn btn-block menu-login" onClick={() => { setMenuOpen(false); requireLogin(); }}>
                Войти
              </button>
            )}
            <CabinetNav onPick={() => setMenuOpen(false)} />
          </div>
        )}
      </div>
    </header>
  );
}
