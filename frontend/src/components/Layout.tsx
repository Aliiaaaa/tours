// Общая раскладка сайта: шапка, (боковая панель кабинета), страница, подвал
import { Link, Outlet, useLocation } from 'react-router-dom';
import { Header } from './Header';
import { CabinetNav, UserBlock } from './CabinetNav';
import { AssistantWidget } from './AssistantWidget';
import { useEffect } from 'react';
import { SITE, whatsappUrl } from '../lib/site';

const CABINET_PATHS = ['/history', '/favorites', '/profile'];

export function Layout() {
  const { pathname } = useLocation();
  const inCabinet = CABINET_PATHS.includes(pathname);

  // При переходе на новую страницу прокручиваем наверх
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [pathname]);

  return (
    <>
      <Header />
      <div className="layout">
        {inCabinet && (
          <aside className="side" aria-label="Личный кабинет">
            <div className="side-in">
              <Link to="/profile" className="side-user"><UserBlock /></Link>
              <nav aria-label="Кабинет">
                <div className="side-list"><CabinetNav /></div>
              </nav>
              <div className="side-help">
                <strong>Нужна помощь?</strong>
                <span>Менеджер ответит в WhatsApp и поможет выбрать тур.</span>
                <a href={whatsappUrl()} target="_blank" rel="noopener noreferrer">Написать менеджеру</a>
              </div>
            </div>
          </aside>
        )}
        <main className="content">
          <Outlet />
        </main>
      </div>
      <footer className="footer">
        <div className="footer-in">
          <span className="logo">{SITE.name}</span>
          <span>
            <a href={whatsappUrl()} target="_blank" rel="noopener noreferrer">WhatsApp {SITE.whatsappDisplay}</a> · {SITE.city}
          </span>
        </div>
      </footer>
      {SITE.assistantEnabled && <AssistantWidget />}
    </>
  );
}
