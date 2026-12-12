// Простые страницы «О нас», «Сертификаты», «Контакты». Текст временный — замени на настоящий.
const PAGES = {
  about: {
    title: 'О нас',
    text: 'Kettik — команда гидов и организаторов туров по Кыргызстану, Казахстану и Узбекистану. Возим группы из Бишкека в горы, к озёрам и в города Центральной Азии.'
  },
  certs: {
    title: 'Сертификаты',
    text: 'Подарочный сертификат на тур — хороший подарок. Напишите менеджеру в WhatsApp, и мы оформим сертификат на нужную сумму.'
  },
  contacts: {
    title: 'Контакты',
    text: 'Бишкек. Instagram @kettik.kg. Быстрее всего ответим в WhatsApp.'
  }
};

export function InfoPage({ page }: { page: keyof typeof PAGES }) {
  const { title, text } = PAGES[page];
  return (
    <div className="page slim">
      <h1 className="h-page">{title}</h1>
      <p className="sublead" style={{ fontSize: 16 }}>{text}</p>
      <a href="#" className="btn" onClick={(e) => e.preventDefault()}>Написать в WhatsApp</a>
    </div>
  );
}
