// Все адреса сайта и какой компонент показывать на каждом
import { Route, Routes } from 'react-router-dom';
import { Layout } from './components/Layout';
import { HomePage } from './pages/HomePage';
import { SchedulePage } from './pages/SchedulePage';
import { TourPage } from './pages/TourPage';
import { CheckoutPage } from './pages/CheckoutPage';
import { DonePage } from './pages/DonePage';
import { HistoryPage } from './pages/HistoryPage';
import { FavoritesPage } from './pages/FavoritesPage';
import { ProfilePage } from './pages/ProfilePage';
import { ContactsPage } from './pages/InfoPage';
import { AboutPage } from './pages/AboutPage';
import { CertificatesPage } from './pages/CertificatesPage';
import { ManagerPage } from './pages/ManagerPage';
import { LoginDonePage } from './pages/LoginDonePage';
import { ResetPasswordPage } from './pages/ResetPasswordPage';
import { NotFoundPage } from './pages/NotFoundPage';

export function App() {
  return (
    <Routes>
      {/* Страницы сайта для клиентов – внутри общей раскладки с шапкой и подвалом */}
      <Route element={<Layout />}>
        <Route path="/" element={<HomePage />} />
        <Route path="/schedule" element={<SchedulePage />} />
        <Route path="/tours/:id" element={<TourPage />} />
        <Route path="/checkout" element={<CheckoutPage />} />
        <Route path="/done" element={<DonePage />} />
        <Route path="/history" element={<HistoryPage />} />
        <Route path="/favorites" element={<FavoritesPage />} />
        <Route path="/profile" element={<ProfilePage />} />
        <Route path="/login/done" element={<LoginDonePage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/about" element={<AboutPage />} />
        <Route path="/certs" element={<CertificatesPage />} />
        <Route path="/contacts" element={<ContactsPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
      {/* Кабинет менеджера – со своей шапкой */}
      <Route path="/manager" element={<ManagerPage />} />
    </Routes>
  );
}
