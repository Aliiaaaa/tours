// «Контакты». «О нас» – AboutPage, «Сертификаты» – CertificatesPage.
import { SITE, whatsappUrl } from '../lib/site';
import { Icon } from '../components/Icon';

export function ContactsPage() {
  return (
    <div className="page slim">
      <h1 className="h-page">Контакты</h1>
      <p className="sublead" style={{ fontSize: 16 }}>Быстрее всего ответим в WhatsApp – поможем выбрать тур и дату.</p>
      <ul className="contacts">
        <li>
          <span className="muted small">WhatsApp</span>
          <a href={whatsappUrl()} target="_blank" rel="noopener noreferrer"><strong>{SITE.whatsappDisplay}</strong></a>
        </li>
        <li>
          <span className="muted small">Город</span>
          <strong>{SITE.city}</strong>
        </li>
        <li>
          <span className="muted small">Отвечаем</span>
          <strong>Каждый день, 9:00–21:00</strong>
        </li>
      </ul>
      <a href={whatsappUrl()} className="btn" target="_blank" rel="noopener noreferrer">
        <Icon name="whatsapp" size={16} /> Написать в WhatsApp
      </a>
    </div>
  );
}
