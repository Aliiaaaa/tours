// Общие состояния экрана: загрузка, ошибка, пусто
import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';

export function Loading({ text = 'Загружаем…' }: { text?: string }) {
  return <p className="loading">{text}</p>;
}

export function ErrorBox({ error }: { error: Error }) {
  return (
    <div className="empty">
      <p>{error.message || 'Что-то пошло не так'}</p>
      <Link to="/" className="btn btn-outline">На главную</Link>
    </div>
  );
}

export function Empty({ children, action }: { children: ReactNode; action?: ReactNode }) {
  return (
    <div className="empty">
      <p>{children}</p>
      {action}
    </div>
  );
}
