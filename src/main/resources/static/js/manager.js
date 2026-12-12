// Кабинет менеджера: список заявок, фильтр по статусу, смена статуса и заметки.

const STATUSES = ['NEW', 'CONFIRMED', 'PAID', 'CANCELLED'];

const managerState = {
  filter: '',        // '' = все статусы
  all: [],           // все заявки (для сводки)
  editingId: null    // какая заявка сейчас открыта для редактирования
};

const bookingsBox = document.getElementById('bookings');

async function loadBookings() {
  try {
    managerState.all = await api.getBookings();
    render();
  } catch (e) {
    bookingsBox.innerHTML = `<p class="empty">${esc(e.message)}</p>`;
  }
}

function render() {
  renderStats();
  renderFilter();
  renderTable();
}

function renderStats() {
  const count = (status) => managerState.all.filter((b) => b.status === status).length;
  const revenue = managerState.all
    .filter((b) => b.status === 'PAID')
    .reduce((sum, b) => sum + b.totalPrice, 0);

  document.getElementById('stats').innerHTML = `
    <div class="stat"><div class="muted small">Новые</div><div class="n">${count('NEW')}</div></div>
    <div class="stat"><div class="muted small">Подтверждены</div><div class="n">${count('CONFIRMED')}</div></div>
    <div class="stat"><div class="muted small">Оплачены</div><div class="n">${count('PAID')}</div></div>
    <div class="stat"><div class="muted small">Отказы</div><div class="n">${count('CANCELLED')}</div></div>
    <div class="stat"><div class="muted small">Выручка (оплачено)</div><div class="n">${formatSom(revenue)}</div></div>`;
}

function renderFilter() {
  const options = [['', 'Все'], ...STATUSES.map((s) => [s, STATUS_LABEL[s]])];
  document.getElementById('status-filter').innerHTML = options
    .map(([id, label]) => `<button type="button" class="pill" data-filter="${id}" aria-pressed="${managerState.filter === id}">${label}</button>`)
    .join('');
}

function renderTable() {
  const rows = managerState.filter
    ? managerState.all.filter((b) => b.status === managerState.filter)
    : managerState.all;

  if (rows.length === 0) {
    bookingsBox.innerHTML = '<p class="empty" style="margin-top:20px">Заявок пока нет.</p>';
    return;
  }

  bookingsBox.innerHTML = `
    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>№</th><th>Создана</th><th>Клиент</th><th>Тур и дата</th>
            <th>Чел.</th><th>Сумма</th><th>Статус</th><th>Заметка</th><th></th>
          </tr>
        </thead>
        <tbody>${rows.map(rowHtml).join('')}</tbody>
      </table>
    </div>`;
}

function rowHtml(b) {
  const main = `
    <tr>
      <td>#${b.id}</td>
      <td class="muted">${esc(formatDateTime(b.createdAt))}</td>
      <td><strong>${esc(b.customerName)}</strong><br><a href="https://wa.me/${esc(b.phone.replace(/\D/g, ''))}" target="_blank" rel="noopener">${esc(b.phone)}</a></td>
      <td>${esc(b.tourName)}<br><span class="muted">${esc(formatDay(b.departureDate))}</span></td>
      <td>${b.people}</td>
      <td style="white-space:nowrap">${formatSom(b.totalPrice)}</td>
      <td><span class="chip chip-${b.status}">${STATUS_LABEL[b.status]}</span></td>
      <td class="muted">${esc(b.managerNote || '—')}</td>
      <td>${b.status === 'CANCELLED' ? '' : `<button type="button" class="btn btn-outline btn-small" data-edit="${b.id}">Изменить</button>`}</td>
    </tr>`;

  if (managerState.editingId !== b.id) return main;

  const nextStatuses = STATUSES
    .map((s) => `<option value="${s}" ${s === b.status ? 'selected' : ''}>${STATUS_LABEL[s]}</option>`)
    .join('');

  return main + `
    <tr class="edit-row">
      <td colspan="9">
        <form class="edit-box" data-save="${b.id}">
          <div class="field" style="flex:0 1 200px">
            <label class="label" for="st-${b.id}">Статус</label>
            <select id="st-${b.id}" name="status">${nextStatuses}</select>
          </div>
          <div class="field">
            <label class="label" for="nt-${b.id}">Заметка</label>
            <input id="nt-${b.id}" name="note" value="${esc(b.managerNote || '')}" placeholder="Например: оплатит наличными при посадке">
          </div>
          <button type="submit" class="btn btn-small">Сохранить</button>
          <button type="button" class="btn btn-link" data-cancel-edit>Отмена</button>
        </form>
        <p class="muted small" style="margin:8px 0 0">При статусе «Отказ» места вернутся в продажу. Отменённую бронь восстановить нельзя.</p>
      </td>
    </tr>`;
}

function toast(message, isError) {
  const el = document.createElement('div');
  el.className = 'toast' + (isError ? ' error' : '');
  el.textContent = message;
  document.body.appendChild(el);
  setTimeout(() => el.remove(), 3000);
}

// ---------- События ----------

document.getElementById('refresh').addEventListener('click', loadBookings);

document.getElementById('status-filter').addEventListener('click', (event) => {
  const btn = event.target.closest('[data-filter]');
  if (!btn) return;
  managerState.filter = btn.dataset.filter;
  renderFilter();
  renderTable();
});

bookingsBox.addEventListener('click', (event) => {
  const edit = event.target.closest('[data-edit]');
  if (edit) {
    managerState.editingId = Number(edit.dataset.edit);
    renderTable();
    return;
  }
  if (event.target.closest('[data-cancel-edit]')) {
    managerState.editingId = null;
    renderTable();
  }
});

bookingsBox.addEventListener('submit', async (event) => {
  const form = event.target.closest('[data-save]');
  if (!form) return;
  event.preventDefault();

  const id = Number(form.dataset.save);
  const status = form.status.value;
  if (status === 'CANCELLED' && !confirmCancel()) return;

  try {
    await api.updateBooking(id, status, form.note.value);
    managerState.editingId = null;
    toast('Заявка #' + id + ' обновлена');
    await loadBookings();
  } catch (e) {
    toast(e.message, true);
  }
});

// Отмену переспрашиваем прямо в форме: второй клик по «Сохранить» подтверждает.
let cancelArmedAt = 0;
function confirmCancel() {
  const now = Date.now();
  if (now - cancelArmedAt < 5000) {
    cancelArmedAt = 0;
    return true;
  }
  cancelArmedAt = now;
  toast('Нажмите «Сохранить» ещё раз, чтобы подтвердить отказ', true);
  return false;
}

loadBookings();
