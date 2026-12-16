import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import { useGuest } from '../store/GuestContext';
import { useAccount } from '../store/AccountContext';
import { initialsOf } from '../lib/format';
import { CabinetNav, UserBlock } from './CabinetNav';
import { Icon } from './Icon';
import { SITE, whatsappUrl } from '../lib/site';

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
        <Link to="/" className="logo">{SITE.name}</Link>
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
          <a href={whatsappUrl()} className="btn header-wa" target="_blank" rel="noopener noreferrer" aria-label="Написать в WhatsApp">
            <Icon name="whatsapp" size={16} />
            <span className="header-wa-text">WhatsApp</span>
          </a>
          <button
            type="button"
            className="avatar-btn"
            aria-expanded={menuOpen}
            aria-haspopup="true"
            aria-label="Меню и личный кабинет"
            onClick={() => setMenuOpen((open) => !open)}
          >
            {/* На телефоне вместо аватара – кнопка ☰: в ней и меню сайта, и кабинет */}
            <span className="avatar-face">{account ? initialsOf(account.name ?? '') : <Icon name="profile" size={18} />}</span>
            <span className="avatar-burger"><Icon name={menuOpen ? 'close' : 'menu'} size={20} /></span>
            {badge > 0 && <span className="avatar-badge">{badge}</span>}
          </button>
        </div>

        {menuOpen && (
          <div className="menu">
            {/* Меню сайта – только на телефоне, на компьютере оно в шапке */}
            <nav className="menu-site-nav" aria-label="Меню сайта">
              <Link to="/" className="nav-item">Туры</Link>
              {TOP_NAV.map((item) => (
                <NavLink key={item.to} to={item.to} className="nav-item">{item.label}</NavLink>
              ))}
            </nav>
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
