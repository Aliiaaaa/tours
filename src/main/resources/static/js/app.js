// Сайт Kettik для клиентов.
// Экраны: туры, расписание, тур, оформление, готово + личный кабинет (история броней, избранное, профиль).
// Навигация через адрес после # (например #/tour/3), поэтому кнопка «Назад» в браузере работает.

const app = document.getElementById('app');
const side = document.getElementById('side');
const menu = document.getElementById('menu');
const avatarBtn = document.getElementById('avatar-btn');

const ICONS = {
  history: 'M12 7v5l3 2M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0z',
  fav: 'M12 20s-7-4.4-9-9a4.8 4.8 0 0 1 9-3 4.8 4.8 0 0 1 9 3c-2 4.6-9 9-9 9z',
  profile: 'M20 21a8 8 0 0 0-16 0M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8z',
  back: 'M15 18l-6-6 6-6',
  pin: 'M12 21s-7-6.2-7-11.5a7 7 0 0 1 14 0C19 14.8 12 21 12 21z',
  check: 'M5 12.5l4.5 4.5L19 7.5',
  chevron: 'M9 6l6 6-6 6'
};

function icon(name, size = 18, extra = '') {
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" ${extra}><path d="${ICONS[name]}"></path></svg>`;
}

const CABINET = [
  ['history', 'История броней', 'history'],
  ['favorites', 'Избранное', 'fav'],
  ['profile', 'Профиль', 'profile']
];

const state = {
  country: '',           // '' = все страны
  kind: '',              // '' = все форматы
  scheduleDay: null,     // выбранный день в расписании (ISO-строка)
  tour: null,            // открытый тур (TourDetailsResponse)
  dateId: null,          // выбранная дата выезда
  people: 1,
  lastBooking: null      // ответ сервера после успешной брони
};

// ---------- Маршрутизация ----------

function navigate(hash) {
  if (location.hash === hash) {
    route();
  } else {
    location.hash = hash;
  }
}

async function route() {
  const hash = location.hash || '#/';
  closeMenu();
  window.scrollTo(0, 0);
  const tourMatch = hash.match(/^#\/tour\/(\d+)$/);
  const section = sectionOf(hash);

  renderTopNav(section);
  renderHeaderUser();
  const inCabinet = CABINET.some(([id]) => id === section);
  side.hidden = !inCabinet;
  if (inCabinet) renderSide(section);

  try {
    if (tourMatch) await showTour(tourMatch[1]);
    else if (hash === '#/schedule') await showSchedule();
    else if (hash === '#/checkout') showCheckout();
    else if (hash === '#/done') showDone();
    else if (hash === '#/history') await showHistory();
    else if (hash === '#/favorites') await showFavorites();
    else if (hash === '#/profile') showProfile();
    else if (['#/about', '#/certs', '#/contacts'].includes(hash)) showInfo(section);
    else await showHome();
  } catch (e) {
    showError(e);
  }
}

function sectionOf(hash) {
  if (hash.startsWith('#/tour/') || hash === '#/checkout' || hash === '#/done' || hash === '#/' || hash === '') return 'home';
  return hash.replace('#/', '');
}

window.addEventListener('hashchange', route);

function showError(e) {
  app.innerHTML = `
    <div class="page">
      <div class="empty">
        <p>${esc(e.message || 'Что-то пошло не так')}</p>
        <a href="#/" class="btn btn-outline">На главную</a>
      </div>
    </div>`;
}

// ---------- Шапка и кабинет ----------

function renderTopNav(section) {
  document.querySelectorAll('#top-nav a').forEach((a) => {
    if (a.dataset.section === section) a.setAttribute('aria-current', 'page');
    else a.removeAttribute('aria-current');
  });
}

function counts() {
  return { history: guest.bookings.length, favorites: guest.favs.length, profile: 0 };
}

function renderHeaderUser() {
  document.getElementById('avatar-initials').textContent = initialsOf(guest.name);
  const badge = document.getElementById('avatar-badge');
  const total = guest.bookings.length + guest.favs.length;
  badge.hidden = total === 0;
  badge.textContent = total;
}

function userBlock() {
  return `
    <span class="avatar">${esc(initialsOf(guest.name))}</span>
    <span class="user-text">
      <span class="user-name">${esc(guest.name.trim() || 'Гость')}</span>
      <span class="user-sub">${esc(guest.phone.trim() || 'Добавьте телефон')}</span>
    </span>`;
}

function cabinetLinks(current) {
  const c = counts();
  return CABINET.map(([id, label, iconName]) => `
    <a href="#/${id}" class="nav-item" ${current === id ? 'aria-current="page"' : ''}>
      ${icon(iconName)}
      <span class="label-text">${label}</span>
      ${c[id] > 0 ? `<span class="count-badge">${c[id]}</span>` : ''}
    </a>`).join('');
}

function renderSide(current) {
  side.innerHTML = `
    <div class="side-in">
      <a href="#/profile" class="side-user">${userBlock()}</a>
      <nav aria-label="Кабинет"><div class="side-list">${cabinetLinks(current)}</div></nav>
      <div class="side-help">
        <strong>Нужна помощь?</strong>
        <span>Менеджер ответит в WhatsApp и поможет выбрать тур.</span>
        <a href="#" data-whatsapp>Написать менеджеру</a>
      </div>
    </div>`;
}

function openMenu() {
  menu.innerHTML = `<div class="menu-user">${userBlock()}</div>${cabinetLinks(sectionOf(location.hash || '#/'))}`;
  menu.hidden = false;
  avatarBtn.setAttribute('aria-expanded', 'true');
}

function closeMenu() {
  menu.hidden = true;
  avatarBtn.setAttribute('aria-expanded', 'false');
}

avatarBtn.addEventListener('click', (event) => {
  event.stopPropagation();
  if (menu.hidden) openMenu();
  else closeMenu();
});
document.addEventListener('click', (event) => {
  if (!menu.hidden && !menu.contains(event.target)) closeMenu();
});
document.addEventListener('keydown', (event) => {
  if (event.key === 'Escape') closeMenu();
});

// ---------- Туры (главная) ----------

async function showHome() {
  app.innerHTML = `
    <div class="page">
      <section>
        <h1>Туры по Кыргызстану, Казахстану и Узбекистану</h1>
        <p class="lead">Kettik — с душой о Кыргызстане. Выберите тур, посмотрите даты и забронируйте онлайн.</p>
      </section>

      <div class="toolbar" id="tours">
        <div class="group" role="group" aria-label="Страна">
          ${[['', 'Все страны'], ['KG', 'Кыргызстан'], ['KZ', 'Казахстан'], ['UZ', 'Узбекистан']]
            .map(([id, label]) => `<button type="button" class="pill" data-action="country" data-value="${id}" aria-pressed="${state.country === id}">${label}</button>`)
            .join('')}
        </div>
        <div class="segmented" role="group" aria-label="Формат">
          ${[['', 'Все'], ['ONE_DAY', 'Однодневные'], ['MULTI_DAY', 'Многодневные']]
            .map(([id, label]) => `<button type="button" data-action="kind" data-value="${id}" aria-pressed="${state.kind === id}">${label}</button>`)
            .join('')}
        </div>
      </div>

      <p class="count" id="tour-count"></p>
      <div id="tour-list"><p class="loading">Загружаем туры…</p></div>
    </div>`;

  await loadTours();
}

async function loadTours() {
  const list = document.getElementById('tour-list');
  const tours = await api.getTours(state.country, state.kind);
  document.getElementById('tour-count').textContent = 'Найдено: ' + toursWord(tours.length);

  if (tours.length === 0) {
    list.innerHTML = '<div class="empty"><p>Таких туров пока нет. Попробуйте другой фильтр.</p></div>';
    return;
  }
  list.innerHTML = `<div class="grid">${tours.map(tourCard).join('')}</div>`;
}

const HEART = `<svg width="16" height="16" viewBox="0 0 24 24" fill="#C4472B" stroke="#C4472B" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" role="img" aria-label="В избранном"><path d="${ICONS.fav}"></path></svg>`;

function tourCard(t) {
  let next = 'Даты по запросу';
  let dotClass = '';
  if (t.nextDeparture) {
    next = formatDay(t.nextDeparture) + ' · ' + seatsWord(t.nextAvailableSeats);
    dotClass = t.nextAvailableSeats <= 2 ? 'few' : 'ok';
  }
  const price = t.price ? formatSom(t.price) : 'Цена по запросу';

  return `
    <button type="button" class="card" data-action="open-tour" data-id="${t.id}">
      <span class="cover" style="background:${toneFor(t.id)}">
        ${mountainsSvg(300)}
        ${t.discountPercent ? `<span class="badge-discount">−${t.discountPercent}%</span>` : ''}
        ${isFav(t.id) ? `<span class="badge-fav">${HEART}</span>` : ''}
      </span>
      <span class="card-body">
        <span class="meta">${esc(COUNTRY_LABEL[t.country])} · ${esc(kindLabel(t))}</span>
        <span class="card-title">${esc(t.name)}</span>
        <span class="price-row">
          <span class="price">${price}</span>
          ${t.oldPrice ? `<span class="old-price">${formatSom(t.oldPrice)}</span>` : ''}
        </span>
        <span class="next"><span class="dot ${dotClass}"></span>${esc(next)}</span>
      </span>
    </button>`;
}

// ---------- Расписание ----------

// Неделя начинается с завтрашнего дня
function weekDays() {
  const today = new Date();
  const days = [];
  for (let i = 1; i <= 7; i++) {
    days.push(new Date(today.getFullYear(), today.getMonth(), today.getDate() + i));
  }
  return days;
}

async function showSchedule() {
  const days = weekDays();
  if (!state.scheduleDay || !days.some((d) => toIsoDate(d) === state.scheduleDay)) {
    state.scheduleDay = toIsoDate(days[0]);
  }

  app.innerHTML = `
    <div class="page">
      <div class="between" style="flex-wrap:wrap;align-items:baseline;margin-bottom:6px">
        <h1 class="h-page">Расписание на неделю</h1>
        <span class="muted small">${esc(formatDay(toIsoDate(days[0])))} – ${esc(formatDay(toIsoDate(days[6])))}</span>
      </div>
      <p class="sublead" style="margin-bottom:20px">Выберите день и посмотрите, какие туры выезжают. Нажмите на тур, чтобы забронировать.</p>
      <div class="week" role="group" aria-label="День недели" id="week"></div>
      <div id="day-list"><p class="loading">Загружаем…</p></div>
    </div>`;

  await loadScheduleDay();
}

async function loadScheduleDay() {
  document.getElementById('week').innerHTML = weekDays().map((d) => {
    const iso = toIsoDate(d);
    const wd = d.toLocaleDateString('ru-RU', { weekday: 'short' });
    return `<button type="button" class="day" data-action="day" data-value="${iso}" aria-pressed="${iso === state.scheduleDay}">
        <span class="wd">${esc(wd)}</span><span class="num">${d.getDate()}</span>
      </button>`;
  }).join('');

  const dayList = document.getElementById('day-list');
  const items = await api.getSchedule(state.scheduleDay);
  if (items.length === 0) {
    dayList.innerHTML = '<div class="empty" style="margin-top:12px"><p>В этот день выездов нет.</p></div>';
    return;
  }
  dayList.innerHTML = `<div class="list">${items.map((it) => `
    <button type="button" class="row" data-action="open-tour" data-id="${it.tourId}">
      <span>
        <span class="row-title">${esc(it.tourName)}</span>
        <span class="row-meta">${esc(COUNTRY_LABEL[it.country])} · ${it.kind === 'ONE_DAY' ? '1 день' : 'многодневный'} · ${it.availableSeats > 0 ? 'свободно ' + seatsWord(it.availableSeats) : 'мест нет'}</span>
      </span>
      <span class="row-end">${it.price ? formatSom(it.price) : 'по запросу'} ${icon('chevron', 16, 'style="color:#8A8A8A"')}</span>
    </button>`).join('')}</div>`;
}

// ---------- Страница тура ----------

async function showTour(id) {
  app.innerHTML = '<p class="loading">Загружаем тур…</p>';
  const tour = await api.getTour(id);
  if (!state.tour || state.tour.id !== tour.id) {
    state.dateId = null;
    state.people = 1;
  }
  state.tour = tour;
  renderTour();
}

function selectedDate() {
  return state.tour.dates.find((d) => d.id === state.dateId) || null;
}

function favButton() {
  const on = isFav(state.tour.id);
  const fill = on ? 'currentColor' : 'none';
  return `<button type="button" class="fav-btn" data-action="fav" aria-pressed="${on}">
      <svg width="16" height="16" viewBox="0 0 24 24" fill="${fill}" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${ICONS.fav}"></path></svg>
      ${on ? 'В избранном' : 'В избранное'}
    </button>`;
}

function renderTour() {
  const t = state.tour;
  const canBookOnline = t.price && t.dates.length > 0;

  app.innerHTML = `
    <div class="page" style="padding-top:20px">
      <a href="#/" class="btn btn-link">${icon('back', 16)} Все туры</a>
      <div class="tour-layout">
        <div class="tour-main">
          <div class="hero" style="background:${toneFor(t.id)}">${mountainsSvg(225)}</div>
          <div style="display:flex;flex-direction:column;gap:8px">
            <span class="meta" style="font-size:13px">${esc(COUNTRY_LABEL[t.country])} · ${esc(kindLabel(t))}</span>
            <div class="title-row">
              <h1 style="font-size:30px">${esc(t.name)}</h1>
              <span id="fav-slot">${favButton()}</span>
            </div>
            ${t.place ? `<p class="place">${icon('pin', 16)} ${esc(t.place)}</p>` : ''}
            ${t.description ? `<p class="desc">${esc(t.description)}</p>` : ''}
          </div>
          ${t.included.length ? `
          <div class="section">
            <h2>Что входит в стоимость</h2>
            <div class="included">${t.included.map((i) => `<span>${icon('check', 18, 'style="color:var(--ok)"')} ${esc(i)}</span>`).join('')}</div>
          </div>` : ''}
        </div>

        <aside class="aside" aria-label="Бронирование" id="booking-box">
          ${canBookOnline ? bookingBox() : requestBox()}
        </aside>
      </div>
    </div>`;
}

function bookingBox() {
  const t = state.tour;
  const chosen = selectedDate();
  const maxPeople = chosen ? Math.min(chosen.availableSeats, 20) : 1;
  const total = t.price * state.people;

  const dates = t.dates.map((d) => {
    const sold = d.availableSeats === 0;
    const few = d.availableSeats <= 2;
    return `<button type="button" class="date-btn" data-action="date" data-id="${d.id}"
              aria-pressed="${d.id === state.dateId}" ${sold ? 'disabled' : ''}>
        <span class="d">${esc(formatDay(d.departureDate))}</span>
        <span class="s ${few ? 'few' : ''}">${sold ? 'мест нет' : seatsWord(d.availableSeats)}</span>
      </button>`;
  }).join('');

  return `
    <div>
      <span class="muted small">Цена за человека</span>
      <div class="price-row" style="margin-top:0">
        <span class="big-price">${formatSom(t.price)}</span>
        ${t.oldPrice ? `<span class="old-price" style="font-size:15px">${formatSom(t.oldPrice)}</span>` : ''}
      </div>
      ${t.oldPrice ? '<span class="small" style="color:var(--ok)">Цена со скидкой</span>' : ''}
    </div>
    <div>
      <div class="label" style="margin-bottom:8px">Дата выезда</div>
      <div class="dates">${dates}</div>
    </div>
    <div class="between">
      <span class="label">Количество человек</span>
      <div class="stepper">
        <button type="button" data-action="minus" aria-label="Меньше" ${state.people <= 1 ? 'disabled' : ''}>−</button>
        <span aria-live="polite">${state.people}</span>
        <button type="button" data-action="plus" aria-label="Больше" ${!chosen || state.people >= maxPeople ? 'disabled' : ''}>+</button>
      </div>
    </div>
    <div class="between total">
      <span class="muted">Итого</span>
      <strong>${formatSom(total)}</strong>
    </div>
    <button type="button" class="btn btn-block" data-action="buy" ${chosen ? '' : 'disabled'}>Купить тур</button>
    <span class="hint">${chosen ? 'Осталось ' + seatsWord(chosen.availableSeats) + ' на ' + esc(formatDay(chosen.departureDate)) : 'Выберите дату, чтобы продолжить'}</span>`;
}

function requestBox() {
  const t = state.tour;
  return `
    <div>
      <span class="muted small">Цена за человека</span>
      <div class="big-price">${t.price ? formatSom(t.price) : 'По запросу'}</div>
    </div>
    <p class="muted small" style="margin:0">Даты скоро появятся. Напишите менеджеру — подберём дату и забронируем место.</p>
    <a href="#" class="btn btn-block" data-whatsapp>Узнать даты в WhatsApp</a>`;
}

// ---------- Оформление брони ----------

function showCheckout() {
  const t = state.tour;
  const chosen = t && selectedDate();
  if (!t || !chosen) {
    navigate('#/');
    return;
  }
  const total = formatSom(t.price * state.people);

  app.innerHTML = `
    <div class="page narrow" style="padding-top:20px">
      <a href="#/tour/${t.id}" class="btn btn-link">${icon('back', 16)} Назад к туру</a>
      <h1 class="h-page" style="margin-top:8px">Оформление брони</h1>
      <div class="checkout-layout">
        <form class="form" id="checkout-form" novalidate>
          <div class="field">
            <label for="f-name" class="label">Имя и фамилия</label>
            <input id="f-name" name="customerName" autocomplete="name" placeholder="Как к вам обращаться" value="${esc(guest.name)}">
            <span class="error" data-error="customerName"></span>
          </div>
          <div class="field">
            <label for="f-phone" class="label">Телефон (WhatsApp)</label>
            <input id="f-phone" name="phone" type="tel" autocomplete="tel" placeholder="+996 ___ ___ ___" value="${esc(guest.phone)}">
            <span class="error" data-error="phone"></span>
            <span class="muted small">Пришлём подтверждение и детали сбора</span>
          </div>
          <p class="alert" id="form-alert" role="alert" hidden></p>
          <button type="submit" class="btn btn-block" id="submit-btn">Забронировать · ${total}</button>
          <span class="muted small" style="text-align:center;font-size:12px">Оплата — после подтверждения менеджером. Нажимая кнопку, вы соглашаетесь с условиями участия в туре.</span>
        </form>

        <aside class="summary" aria-label="Ваш заказ">
          <span class="muted small">Ваш заказ</span>
          <strong style="font-size:18px">${esc(t.name)}</strong>
          <div class="between"><span class="muted">Дата</span><span>${esc(formatDay(chosen.departureDate))}</span></div>
          <div class="between"><span class="muted">Участники</span><span>${state.people} чел.</span></div>
          <div class="between"><span class="muted">Цена за человека</span><span>${formatSom(t.price)}</span></div>
          <div class="between total"><strong style="font-size:15px">Итого</strong><strong style="font-size:18px">${total}</strong></div>
        </aside>
      </div>
    </div>`;

  document.getElementById('checkout-form').addEventListener('submit', submitBooking);
}

async function submitBooking(event) {
  event.preventDefault();
  const form = event.target;
  const name = form.customerName.value.trim();
  const phone = form.phone.value.trim();

  clearFieldErrors(form);
  const alertBox = document.getElementById('form-alert');
  alertBox.hidden = true;

  // Быстрая проверка в браузере (сервер всё равно проверит ещё раз)
  const localErrors = {};
  if (!name) localErrors.customerName = 'Укажите имя';
  if (!phone) localErrors.phone = 'Укажите телефон';
  if (Object.keys(localErrors).length) {
    showFieldErrors(form, localErrors);
    return;
  }

  const button = document.getElementById('submit-btn');
  const buttonText = button.textContent;
  button.disabled = true;
  button.textContent = 'Отправляем…';

  try {
    state.lastBooking = await api.createBooking({ tripDateId: state.dateId, customerName: name, phone, people: state.people });
    rememberBooking(state.lastBooking.id, phone);
    // Профиль пустой — запомним имя и телефон, чтобы в следующий раз не вводить
    if (!guest.name) guest.name = name;
    if (!guest.phone) guest.phone = phone;
    saveGuest();
    navigate('#/done');
  } catch (e) {
    if (e.fieldErrors && Object.keys(e.fieldErrors).length) showFieldErrors(form, e.fieldErrors);
    else {
      alertBox.textContent = e.message;
      alertBox.hidden = false;
    }
    button.disabled = false;
    button.textContent = buttonText;
  }
}

function clearFieldErrors(form) {
  form.querySelectorAll('[data-error]').forEach((el) => (el.textContent = ''));
  form.querySelectorAll('input').forEach((el) => el.classList.remove('invalid'));
}

function showFieldErrors(form, errors) {
  Object.entries(errors).forEach(([field, message]) => {
    const slot = form.querySelector(`[data-error="${field}"]`);
    if (slot) slot.textContent = message;
    const input = form.querySelector(`[name="${field}"]`);
    if (input) input.classList.add('invalid');
  });
}

// ---------- Готово ----------

function showDone() {
  const b = state.lastBooking;
  if (!b) {
    navigate('#/');
    return;
  }
  app.innerHTML = `
    <div class="page">
      <div class="done">
        <span class="done-icon">${icon('check', 28, 'style="color:var(--ok)" stroke-width="2.5"')}</span>
        <h1 style="font-size:26px">Место забронировано</h1>
        <p style="margin:0;font-size:16px">${esc(b.tourName)}, ${esc(formatDay(b.departureDate))} — ${b.people} чел., ${formatSom(b.totalPrice)}.</p>
        <p class="muted" style="margin:0">Номер брони <strong>#${b.id}</strong>. Менеджер напишет вам в WhatsApp с деталями сбора.</p>
        <div class="done-actions">
          <a href="#/history" class="btn">Мои брони</a>
          <a href="#/" class="btn btn-outline">Смотреть другие туры</a>
        </div>
      </div>
    </div>`;
}

// ---------- Кабинет: история броней ----------

async function showHistory() {
  app.innerHTML = `
    <div class="page narrow">
      <h1 class="h-page">История броней</h1>
      <p class="sublead">Все ваши бронирования в одном месте. Статус обновляется, когда менеджер обрабатывает бронь.</p>
      <div id="history-list"><p class="loading">Загружаем брони…</p></div>
    </div>`;

  const box = document.getElementById('history-list');
  if (guest.bookings.length === 0) {
    box.innerHTML = `<div class="empty"><p>Здесь появятся туры, которые вы забронируете.</p><a href="#/" class="btn">Выбрать тур</a></div>`;
    return;
  }

  // Брони могли оформляться на разные телефоны — спрашиваем сервер по каждому телефону отдельно
  const byPhone = {};
  guest.bookings.forEach((b) => (byPhone[b.phone] = (byPhone[b.phone] || []).concat(b.id)));
  const results = await Promise.all(Object.entries(byPhone).map(([phone, ids]) => api.getMyBookings(ids, phone)));
  const bookings = results.flat().sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));

  if (bookings.length === 0) {
    box.innerHTML = `<div class="empty"><p>Не удалось найти ваши брони на сервере.</p><a href="#/" class="btn">Выбрать тур</a></div>`;
    return;
  }

  box.innerHTML = `<div class="history">${bookings.map((b) => `
    <div class="history-row">
      <span class="history-thumb" style="background:${toneFor(b.tourId)}"></span>
      <span class="history-main">
        <a href="#/tour/${b.tourId}" style="font-weight:700;color:var(--text);text-decoration:none">${esc(b.tourName)}</a>
        <span class="small" style="color:var(--muted-2)">${esc(formatDay(b.departureDate))} · ${b.people} чел. · бронь #${b.id}</span>
      </span>
      <span class="chip chip-${b.status}">${CLIENT_STATUS_LABEL[b.status]}</span>
      <span class="history-total">${formatSom(b.totalPrice)}</span>
    </div>`).join('')}</div>`;
}

// ---------- Кабинет: избранное ----------

async function showFavorites() {
  app.innerHTML = `
    <div class="page">
      <h1 class="h-page">Избранное</h1>
      <p class="sublead">Туры, которые вы сохранили, чтобы вернуться к ним позже.</p>
      <div id="fav-list"><p class="loading">Загружаем…</p></div>
    </div>`;

  const box = document.getElementById('fav-list');
  const tours = guest.favs.length ? (await api.getTours()).filter((t) => isFav(t.id)) : [];
  if (tours.length === 0) {
    box.innerHTML = `<div class="empty"><p>Пока пусто. Откройте тур и нажмите «В избранное».</p><a href="#/" class="btn">Смотреть туры</a></div>`;
    return;
  }
  box.innerHTML = `<div class="grid">${tours.map(tourCard).join('')}</div>`;
}

// ---------- Кабинет: профиль ----------

function showProfile() {
  app.innerHTML = `
    <div class="page slim">
      <h1 class="h-page">Профиль</h1>
      <p class="sublead">Эти данные подставятся при бронировании.</p>
      <div class="profile-card">
        <span class="avatar big">${esc(initialsOf(guest.name))}</span>
        <span style="display:flex;flex-direction:column;gap:2px">
          <span style="font-size:18px;font-weight:700">${esc(guest.name.trim() || 'Гость')}</span>
          <span class="muted" style="font-size:14px">${bookingsWord(guest.bookings.length)} · ${guest.favs.length} в избранном</span>
        </span>
      </div>
      <form class="form" id="profile-form" novalidate>
        <div class="field">
          <label for="p-name" class="label">Имя и фамилия</label>
          <input id="p-name" name="name" autocomplete="name" placeholder="Как к вам обращаться" value="${esc(guest.name)}">
        </div>
        <div class="field">
          <label for="p-phone" class="label">Телефон (WhatsApp)</label>
          <input id="p-phone" name="phone" type="tel" autocomplete="tel" placeholder="+996 ___ ___ ___" value="${esc(guest.phone)}">
        </div>
        <div style="display:flex;align-items:center;gap:12px">
          <button type="submit" class="btn">Сохранить</button>
          <span class="saved" id="saved" role="status" hidden>Сохранено</span>
        </div>
      </form>
    </div>`;

  const form = document.getElementById('profile-form');
  form.addEventListener('submit', (event) => {
    event.preventDefault();
    guest.name = form.name.value.trim();
    guest.phone = form.phone.value.trim();
    saveGuest();
    renderHeaderUser();
    renderSide('profile');
    showProfile();
    document.getElementById('saved').hidden = false;
  });
}

// ---------- О нас, сертификаты, контакты ----------

function showInfo(section) {
  const pages = {
    about: ['О нас', 'Kettik — команда гидов и организаторов туров по Кыргызстану, Казахстану и Узбекистану. Возим группы из Бишкека в горы, к озёрам и в города Центральной Азии.'],
    certs: ['Сертификаты', 'Подарочный сертификат на тур — хороший подарок. Напишите менеджеру в WhatsApp, и мы оформим сертификат на нужную сумму.'],
    contacts: ['Контакты', 'Бишкек. Instagram @kettik.kg. Быстрее всего ответим в WhatsApp.']
  };
  const [title, text] = pages[section];
  app.innerHTML = `
    <div class="page slim">
      <h1 class="h-page">${title}</h1>
      <p class="sublead" style="font-size:16px">${text}</p>
      <a href="#" class="btn" data-whatsapp>Написать в WhatsApp</a>
    </div>`;
}

// ---------- Обработка кликов (один обработчик на всю страницу) ----------

app.addEventListener('click', async (event) => {
  const el = event.target.closest('[data-action]');
  if (!el) return;

  try {
    switch (el.dataset.action) {
      case 'country':
        state.country = el.dataset.value;
        document.querySelectorAll('[data-action="country"]').forEach((b) => b.setAttribute('aria-pressed', b === el));
        await loadTours();
        break;
      case 'kind':
        state.kind = el.dataset.value;
        document.querySelectorAll('[data-action="kind"]').forEach((b) => b.setAttribute('aria-pressed', b === el));
        await loadTours();
        break;
      case 'day':
        state.scheduleDay = el.dataset.value;
        await loadScheduleDay();
        break;
      case 'open-tour':
        navigate('#/tour/' + el.dataset.id);
        break;
      case 'fav':
        toggleFav(state.tour.id);
        document.getElementById('fav-slot').innerHTML = favButton();
        renderHeaderUser();
        break;
      case 'date':
        state.dateId = Number(el.dataset.id);
        state.people = 1;
        document.getElementById('booking-box').innerHTML = bookingBox();
        break;
      case 'minus':
        state.people = Math.max(1, state.people - 1);
        document.getElementById('booking-box').innerHTML = bookingBox();
        break;
      case 'plus': {
        const chosen = selectedDate();
        if (chosen) state.people = Math.min(chosen.availableSeats, 20, state.people + 1);
        document.getElementById('booking-box').innerHTML = bookingBox();
        break;
      }
      case 'buy':
        navigate('#/checkout');
        break;
    }
  } catch (e) {
    showError(e);
  }
});

// Ссылки WhatsApp пока без номера — не даём им прыгать наверх страницы
document.addEventListener('click', (event) => {
  if (event.target.closest('[data-whatsapp]')) event.preventDefault();
});

route();
