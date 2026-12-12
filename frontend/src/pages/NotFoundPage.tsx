import { Link } from 'react-router-dom';
import { Empty } from '../components/States';

export function NotFoundPage() {
  return (
    <div className="page">
      <Empty action={<Link to="/" className="btn">На главную</Link>}>Такой страницы нет.</Empty>
    </div>
  );
}
