// «О нас» – постоянная страница. Текст и цифры примерные: замени на настоящие, когда будут.
import { Link } from 'react-router-dom';
import { SITE, whatsappUrl } from '../lib/site';
import { Icon } from '../components/Icon';
import { Mountains } from '../components/Mountains';

const STATS = [
  { value: '6 лет', label: 'возим группы' },
  { value: '300+', label: 'поездок за год' },
  { value: '5 000+', label: 'путешественников' },
  { value: '3 страны', label: 'Кыргызстан, Казахстан, Узбекистан' }
];

const REASONS = [
  { emoji: '🧭', title: 'Опытные гиды', text: 'Гиды знают каждую тропу и перевал, говорят на русском и кыргызском, в каждой поездке – аптечка и связь.' },
  { emoji: '🚌', title: 'Удобная дорога', text: 'Комфортные автобусы и минивэны, а на дальние маршруты – спальные автобусы. Забираем из центра Бишкека.' },
  { emoji: '🧾', title: 'Честная цена', text: 'Что входит в стоимость, а что нет – написано на странице каждого тура. Без сюрпризов на месте.' },
  { emoji: '🤝', title: 'Дружная группа', text: 'Едут те, кто любит горы и новые места. Многие приходят одни, а возвращаются с друзьями.' }
];

const STEPS = [
  { title: 'Выберите тур', text: 'Посмотрите программу, даты и свободные места.' },
  { title: 'Забронируйте онлайн', text: 'Пара минут – и место за вами. Оплатить можно частями.' },
  { title: 'Получите напоминание', text: 'Накануне Telegram-бот пришлёт время, место сбора и ссылку на карту.' },
  { title: 'Едем!', text: 'Остальное – наша забота. Вам остаётся только наслаждаться.' }
];

export function AboutPage() {
  return (
    <div className="page about">
      <section className="about-hero">
        <Mountains height={320} />
        <div className="about-hero-text">
          <span className="about-kicker">{SITE.name} · {SITE.city}</span>
          <h1>Путешествия по Центральной Азии – легко и с душой</h1>
          <p>
            Мы – команда гидов и организаторов групповых туров. Возим людей из Бишкека в горы, к озёрам
            и в древние города Шёлкового пути, чтобы каждый выходной становился маленьким приключением.
          </p>
        </div>
      </section>

      <section className="about-stats" aria-label="Мы в цифрах">
        {STATS.map((s) => (
          <div key={s.label} className="about-stat">
            <strong>{s.value}</strong>
            <span>{s.label}</span>
          </div>
        ))}
      </section>

      <section className="about-section">
        <h2>Почему с нами</h2>
        <div className="about-reasons">
          {REASONS.map((r) => (
            <div key={r.title} className="about-reason">
              <span className="about-emoji" aria-hidden="true">{r.emoji}</span>
              <h3>{r.title}</h3>
              <p>{r.text}</p>
            </div>
          ))}
        </div>
      </section>

      <section className="about-section">
        <h2>Как всё проходит</h2>
        <ol className="about-steps">
          {STEPS.map((s, i) => (
            <li key={s.title}>
              <span className="about-step-num">{i + 1}</span>
              <div>
                <h3>{s.title}</h3>
                <p>{s.text}</p>
              </div>
            </li>
          ))}
        </ol>
      </section>

      <section className="about-cta">
        <div>
          <h2>Готовы к новым видам?</h2>
          <p>Выберите тур или напишите нам – подберём поездку под ваши даты и бюджет.</p>
        </div>
        <div className="about-cta-actions">
          <Link to="/" className="btn btn-light">Выбрать тур</Link>
          <a href={whatsappUrl('Здравствуйте! Помогите подобрать тур.')} className="btn btn-light-outline"
            target="_blank" rel="noopener noreferrer"><Icon name="whatsapp" size={16} /> Написать в WhatsApp</a>
        </div>
      </section>
    </div>
  );
}
