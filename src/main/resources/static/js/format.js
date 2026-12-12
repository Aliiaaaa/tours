// Маленькие помощники для красивого вывода: цены, даты, склонения.

const COUNTRY_LABEL = { KG: 'Кыргызстан', KZ: 'Казахстан', UZ: 'Узбекистан' };
const STATUS_LABEL = { NEW: 'Новая', CONFIRMED: 'Подтверждена', PAID: 'Оплачена', CANCELLED: 'Отказ' };
// Как статус видит клиент в «Истории броней»
const CLIENT_STATUS_LABEL = { NEW: 'Ждёт подтверждения', CONFIRMED: 'Ждёт оплаты', PAID: 'Оплачено', CANCELLED: 'Отменено' };

// Защита от XSS: любой текст из базы вставляем в HTML только через эту функцию.
function esc(value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function formatSom(n) {
  return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ' ') + ' сом';
}

// Русские склонения: 1 место, 2 места, 5 мест
function plural(n, one, few, many) {
  const m10 = n % 10, m100 = n % 100;
  if (m10 === 1 && m100 !== 11) return n + ' ' + one;
  if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return n + ' ' + few;
  return n + ' ' + many;
}
const seatsWord = (n) => plural(n, 'место', 'места', 'мест');
const toursWord = (n) => plural(n, 'тур', 'тура', 'туров');
const bookingsWord = (n) => plural(n, 'бронь', 'брони', 'броней');

// "2026-12-19" → объект Date без сдвига часового пояса
function parseIsoDate(iso) {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}

function toIsoDate(date) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

// "2026-12-19" → "19 декабря"
function formatDay(iso) {
  return parseIsoDate(iso).toLocaleDateString('ru-RU', { day: 'numeric', month: 'long' });
}

function formatDateTime(isoInstant) {
  return new Date(isoInstant).toLocaleString('ru-RU', {
    day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit'
  });
}

function kindLabel(tour) {
  if (tour.kind === 'ONE_DAY') return '1 день';
  return plural(tour.durationDays, 'день', 'дня', 'дней');
}

// Цвет «обложки» тура (пока нет фото) — стабильный для каждого тура
const TONES = ['#4E7A86', '#4F8288', '#5F7F72', '#5D7493', '#5E8064', '#76825C', '#A0705A', '#8A7656', '#56778C', '#77708F', '#A08A5C'];
function toneFor(id) {
  return TONES[Number(id) % TONES.length];
}

// Силуэт гор поверх цветного фона
function mountainsSvg(height) {
  const h = height;
  return `<svg viewBox="0 0 400 ${h}" preserveAspectRatio="xMidYMax slice" aria-hidden="true">
    <path d="M0 ${h} L0 ${h * 0.6} L70 ${h * 0.4} L130 ${h * 0.55} L215 ${h * 0.23} L300 ${h * 0.53} L345 ${h * 0.42} L400 ${h * 0.55} L400 ${h}Z" fill="rgba(255,255,255,0.16)"></path>
    <path d="M0 ${h} L0 ${h * 0.77} L110 ${h * 0.57} L190 ${h * 0.74} L275 ${h * 0.53} L400 ${h * 0.79} L400 ${h}Z" fill="rgba(0,0,0,0.2)"></path>
  </svg>`;
}
