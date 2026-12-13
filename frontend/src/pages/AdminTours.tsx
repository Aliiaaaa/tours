// Админка туров (роль ADMIN): список туров, редактор тура, фото, даты и расписание, публикация.
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { COUNTRY_LABEL, TRIP_STATUS_LABEL, formatDay, formatSom, kindLabel, toIsoDate, toneFor } from '../lib/format';
import type { AdminTour, Country, DayOfWeek, TourForm, TourKind } from '../types';
import { ErrorBox, Loading } from '../components/States';

interface Props {
  onError: (e: Error) => void;
  onToast: (text: string) => void;
}

/** Вкладка «Туры»: либо список, либо редактор выбранного (или нового) тура */
export function AdminToursPanel({ onError, onToast }: Props) {
  // undefined — список, 'new' — новый тур, число — редактируем тур с этим id
  const [editing, setEditing] = useState<number | 'new' | undefined>(undefined);
  // Фильтры храним здесь, чтобы после редактирования тура вернуться к тому же списку
  const [filters, setFilters] = useState<Filters>(NO_FILTERS);

  if (editing !== undefined) {
    return (
      <TourEditor
        tourId={editing === 'new' ? null : editing}
        onBack={() => setEditing(undefined)}
        onCreated={(id) => setEditing(id)}
        onError={onError}
        onToast={onToast}
      />
    );
  }
  return <ToursList filters={filters} onFilters={setFilters} onOpen={setEditing} onNew={() => setEditing('new')} />;
}

// ---------- Список туров ----------

/** Как тур выглядит для клиентов. Правило то же, что на сервере: без будущих дат тур скрывается сам. */
function siteState(t: AdminTour): 'draft' | 'live' | 'noDates' {
  if (!t.published) return 'draft';
  const today = toIsoDate(new Date());
  const hasUpcoming = t.dates.some((d) => d.departureDate >= today && d.status !== 'CANCELLED');
  return t.price === null || hasUpcoming ? 'live' : 'noDates';
}

const SITE_CHIP: Record<ReturnType<typeof siteState>, [string, string]> = {
  live: ['chip-PAID', 'На сайте'],
  noDates: ['chip-CONFIRMED', 'Скрыт: нет дат'],
  draft: ['chip-CANCELLED', 'Черновик']
};

interface Filters {
  country: Country | '';
  status: 'published' | 'draft' | 'noDates' | '';
  query: string;
}

const NO_FILTERS: Filters = { country: '', status: '', query: '' };

const STATUS_FILTERS: [Filters['status'], string][] = [
  ['', 'Все'], ['published', 'На сайте'], ['noDates', 'Скрыты: нет дат'], ['draft', 'Черновики']
];

function ToursList({ filters, onFilters, onOpen, onNew }: {
  filters: Filters; onFilters: (f: Filters) => void; onOpen: (id: number) => void; onNew: () => void;
}) {
  const { data: tours, error, loading } = useAsync(() => api.admin.tours(), []);
  const today = toIsoDate(new Date());
  const set = (patch: Partial<Filters>) => onFilters({ ...filters, ...patch });

  const all = tours ?? [];
  const upcomingOf = (t: AdminTour) => t.dates.filter((d) => d.departureDate >= today && d.status !== 'CANCELLED');
  const query = filters.query.trim().toLowerCase();

  // Фильтры, кроме страны, — чтобы счётчики на вкладках стран показывали, сколько туров будет при клике
  const matchesRest = (t: AdminTour) =>
    (!query || t.name.toLowerCase().includes(query) || (t.place ?? '').toLowerCase().includes(query)) &&
    (filters.status === '' ||
      (filters.status === 'published' && siteState(t) === 'live') ||
      (filters.status === 'draft' && siteState(t) === 'draft') ||
      (filters.status === 'noDates' && siteState(t) === 'noDates'));
  const rest = all.filter(matchesRest);
  const shown = filters.country ? rest.filter((t) => t.country === filters.country) : rest;
  const countIn = (c: Country | '') => (c ? rest.filter((t) => t.country === c).length : rest.length);
  const hasFilters = filters.status !== '' || query !== '' || filters.country !== '';

  return (
    <>
      <div className="between" style={{ flexWrap: 'wrap' }}>
        <h1 className="h-page">Туры</h1>
        <button type="button" className="btn btn-small" onClick={onNew}>+ Новый тур</button>
      </div>
      <p className="sublead">Новый тур сначала сохраняется черновиком — клиенты увидят его после публикации. Когда выезды заканчиваются, тур сам пропадает с сайта, а с новыми датами возвращается.</p>

      {all.length > 0 && (
        <div className="admin-filters">
          <div className="segmented" role="group" aria-label="Страна">
            {(['', 'KG', 'KZ', 'UZ'] as (Country | '')[]).map((c) => (
              <button key={c || 'all'} type="button" aria-pressed={filters.country === c} onClick={() => set({ country: c })}>
                {c ? COUNTRY_LABEL[c] : 'Все страны'} <span className="seg-count">{countIn(c)}</span>
              </button>
            ))}
          </div>
          <div className="admin-filters-row">
            <div className="pills" role="group" aria-label="Статус">
              {STATUS_FILTERS.map(([value, label]) => (
                <button key={value || 'all'} type="button" className="pill" aria-pressed={filters.status === value}
                  onClick={() => set({ status: value })}>{label}</button>
              ))}
            </div>
            <input type="search" placeholder="Поиск по названию или месту" aria-label="Поиск" value={filters.query}
              onChange={(e) => set({ query: e.target.value })} />
          </div>
        </div>
      )}

      {error && <ErrorBox error={error} />}
      {loading && !tours && <Loading text="Загружаем туры…" />}
      {tours && all.length === 0 && <div className="empty"><p>Туров пока нет.</p></div>}
      {all.length > 0 && shown.length === 0 && (
        <div className="empty">
          <p>По этим условиям туров нет.</p>
          {hasFilters && <button type="button" className="btn btn-outline btn-small" onClick={() => onFilters(NO_FILTERS)}>Сбросить фильтры</button>}
        </div>
      )}
      {shown.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr><th /><th>Тур</th><th>Цена</th><th>Ближайшие даты</th><th>Статус</th><th /></tr>
            </thead>
            <tbody>
              {shown.map((t) => {
                const upcoming = upcomingOf(t);
                return (
                  <tr key={t.id}>
                    <td style={{ width: 72 }}>
                      <span className="admin-thumb" style={{ background: toneFor(t.id) }}>
                        {t.photos[0] && <img src={t.photos[0].url} alt="" />}
                      </span>
                    </td>
                    <td>
                      <strong>{t.name}</strong><br />
                      <span className="muted small">{COUNTRY_LABEL[t.country]} · {kindLabel(t)}</span>
                    </td>
                    <td style={{ whiteSpace: 'nowrap' }}>{t.price ? formatSom(t.price) : 'по запросу'}</td>
                    <td className="small">
                      {upcoming.length === 0
                        ? <span style={{ color: 'var(--warn)' }}>нет дат</span>
                        : `${upcoming.length} · ближайшая ${formatDay(upcoming[0].departureDate)}`}
                    </td>
                    <td><span className={`chip ${SITE_CHIP[siteState(t)][0]}`}>{SITE_CHIP[siteState(t)][1]}</span></td>
                    <td><button type="button" className="btn btn-outline btn-small" onClick={() => onOpen(t.id)}>Открыть</button></td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}

// ---------- Редактор тура ----------

const EMPTY_FORM: TourForm = {
  name: '', country: 'KG', kind: 'ONE_DAY', durationDays: 1, price: null, oldPrice: null,
  place: '', description: '', included: [], guaranteedDeparture: false, minGroupSize: 8
};

function toForm(t: AdminTour): TourForm {
  return {
    name: t.name, country: t.country, kind: t.kind, durationDays: t.durationDays, price: t.price, oldPrice: t.oldPrice,
    place: t.place ?? '', description: t.description ?? '', included: t.included,
    guaranteedDeparture: t.guaranteedDeparture, minGroupSize: t.minGroupSize
  };
}

interface EditorProps extends Props {
  tourId: number | null;
  onBack: () => void;
  onCreated: (id: number) => void;
}

function TourEditor({ tourId, onBack, onCreated, onError, onToast }: EditorProps) {
  const [tour, setTour] = useState<AdminTour | null>(null);
  const [loading, setLoading] = useState(tourId !== null);
  const [confirmDelete, setConfirmDelete] = useState(false);

  useEffect(() => {
    if (tourId === null) return;
    setLoading(true);
    api.admin.tour(tourId).then(setTour).catch(onError).finally(() => setLoading(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tourId]);

  async function run(action: () => Promise<AdminTour>, message: string) {
    try {
      setTour(await action());
      onToast(message);
    } catch (e) {
      onError(e as Error);
    }
  }

  async function remove() {
    if (!tour) return;
    if (!confirmDelete) {
      setConfirmDelete(true);
      return;
    }
    try {
      await api.admin.remove(tour.id);
      onToast(`Тур «${tour.name}» удалён`);
      onBack();
    } catch (e) {
      setConfirmDelete(false);
      onError(e as Error);
    }
  }

  if (loading) return <Loading text="Загружаем тур…" />;

  return (
    <div className="editor">
      <button type="button" className="btn btn-link" onClick={onBack}>‹ Все туры</button>
      <div className="between" style={{ flexWrap: 'wrap', alignItems: 'center', marginTop: 4 }}>
        <h1 className="h-page">{tour ? tour.name : 'Новый тур'}</h1>
        {tour && (
          <div className="editor-actions">
            <span className={`chip ${SITE_CHIP[siteState(tour)][0]}`}>{SITE_CHIP[siteState(tour)][1]}</span>
            {siteState(tour) === 'live'
              ? <a href={`/tours/${tour.id}`} target="_blank" rel="noopener noreferrer" className="btn btn-outline btn-small">На сайте ↗</a>
              : null}
            {tour.published
              ? <button type="button" className="btn btn-outline btn-small" onClick={() => run(() => api.admin.unpublish(tour.id), 'Тур скрыт с сайта')}>Скрыть</button>
              : <button type="button" className="btn btn-small" onClick={() => run(() => api.admin.publish(tour.id), 'Тур опубликован')}>Опубликовать</button>}
          </div>
        )}
      </div>
      {tour && !tour.published && (
        <p className="hint-box">Тур в черновике: добавьте фото и даты, проверьте описание и нажмите «Опубликовать».</p>
      )}
      {tour && siteState(tour) === 'noDates' && (
        <p className="hint-box">
          Выезды закончились, поэтому клиенты тур сейчас не видят. Добавьте новые даты ниже — и он сам вернётся на сайт.
          Брони и история клиентов по этому туру сохранены.
        </p>
      )}

      <section className="editor-section">
        <h2>Основное</h2>
        <DetailsForm
          key={tour?.id ?? 'new'}
          initial={tour ? toForm(tour) : EMPTY_FORM}
          submitText={tour ? 'Сохранить изменения' : 'Создать черновик'}
          onSubmit={async (form) => {
            try {
              if (tour) {
                setTour(await api.admin.update(tour.id, form));
                onToast('Изменения сохранены');
              } else {
                const created = await api.admin.create(form);
                onToast('Черновик создан — теперь добавьте фото и даты');
                onCreated(created.id);
              }
            } catch (e) {
              onError(e as Error);
            }
          }}
        />
      </section>

      {tour && (
        <>
          <section className="editor-section">
            <h2>Фото</h2>
            <PhotosEditor tour={tour} onChange={setTour} onError={onError} onToast={onToast} />
          </section>

          <section className="editor-section">
            <h2>Даты выезда</h2>
            <DatesEditor tour={tour} onChange={setTour} onError={onError} onToast={onToast} />
          </section>

          <section className="editor-section danger-zone">
            <h2>Удаление</h2>
            {tour.hasBookings ? (
              <p className="muted small" style={{ margin: 0 }}>
                По этому туру были брони, поэтому удалить его нельзя — иначе потеряется история заявок.
                Чтобы убрать тур с сайта, нажмите «Скрыть».
              </p>
            ) : (
              <div style={{ display: 'flex', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
                <button type="button" className="btn btn-outline btn-small" onClick={remove}>
                  {confirmDelete ? 'Да, удалить навсегда' : 'Удалить тур'}
                </button>
                {confirmDelete && <span className="small" style={{ color: 'var(--danger)' }}>Тур, его даты и фото удалятся без возможности восстановить.</span>}
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}

// ---------- Форма основных данных ----------

function DetailsForm({ initial, submitText, onSubmit }: {
  initial: TourForm; submitText: string; onSubmit: (form: TourForm) => Promise<void>;
}) {
  const [form, setForm] = useState<TourForm>(initial);
  const [includedText, setIncludedText] = useState(initial.included.join('\n'));
  const [priceOnRequest, setPriceOnRequest] = useState(initial.price === null && initial.name !== '');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const set = <K extends keyof TourForm>(key: K, value: TourForm[K]) => setForm((f) => ({ ...f, [key]: value }));
  const num = (value: string) => (value.trim() === '' ? null : Number(value));

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError('');
    if (!form.name.trim()) return setError('Укажите название тура');
    if (!priceOnRequest && !form.price) return setError('Укажите цену или отметьте «Цена по запросу»');
    if (!priceOnRequest && form.oldPrice !== null && form.price !== null && form.oldPrice <= form.price) {
      return setError('Старая цена должна быть больше текущей');
    }
    setSaving(true);
    await onSubmit({
      ...form,
      durationDays: form.kind === 'ONE_DAY' ? 1 : Math.max(2, form.durationDays),
      price: priceOnRequest ? null : form.price,
      oldPrice: priceOnRequest ? null : form.oldPrice,
      included: includedText.split('\n').map((s) => s.trim()).filter(Boolean),
      minGroupSize: form.guaranteedDeparture ? 1 : form.minGroupSize
    });
    setSaving(false);
  }

  return (
    <form className="form admin-form" onSubmit={submit} noValidate>
      <div className="field">
        <label className="label" htmlFor="t-name">Название</label>
        <input id="t-name" value={form.name} maxLength={150} onChange={(e) => set('name', e.target.value)} placeholder="Например: Сон-Куль" />
      </div>

      <div className="form-row">
        <div className="field">
          <label className="label" htmlFor="t-country">Страна</label>
          <select id="t-country" value={form.country} onChange={(e) => set('country', e.target.value as Country)}>
            {(Object.keys(COUNTRY_LABEL) as Country[]).map((c) => <option key={c} value={c}>{COUNTRY_LABEL[c]}</option>)}
          </select>
        </div>
        <div className="field">
          <label className="label" htmlFor="t-kind">Формат</label>
          <select id="t-kind" value={form.kind} onChange={(e) => {
            const kind = e.target.value as TourKind;
            setForm((f) => ({ ...f, kind, durationDays: kind === 'ONE_DAY' ? 1 : Math.max(2, f.durationDays) }));
          }}>
            <option value="ONE_DAY">Однодневный</option>
            <option value="MULTI_DAY">Многодневный</option>
          </select>
        </div>
        {form.kind === 'MULTI_DAY' && (
          <div className="field">
            <label className="label" htmlFor="t-days">Дней</label>
            <NumberInput id="t-days" min={2} max={30} value={form.durationDays} onChange={(n) => set('durationDays', n)} />
          </div>
        )}
      </div>

      <div className="field">
        <label className="label" htmlFor="t-place">Место</label>
        <input id="t-place" value={form.place} maxLength={200} onChange={(e) => set('place', e.target.value)} placeholder="Например: Нарынская область" />
      </div>

      <div className="form-row">
        <div className="field">
          <label className="label" htmlFor="t-price">Цена за человека, сом</label>
          <input id="t-price" type="number" min={1} disabled={priceOnRequest} value={priceOnRequest ? '' : form.price ?? ''}
            onChange={(e) => set('price', num(e.target.value))} />
        </div>
        <div className="field">
          <label className="label" htmlFor="t-old">Старая цена (если скидка)</label>
          <input id="t-old" type="number" min={1} disabled={priceOnRequest} value={priceOnRequest ? '' : form.oldPrice ?? ''}
            onChange={(e) => set('oldPrice', num(e.target.value))} />
        </div>
      </div>
      <label className="check">
        <input type="checkbox" checked={priceOnRequest} onChange={(e) => setPriceOnRequest(e.target.checked)} />
        Цена по запросу — бронирование только через менеджера
      </label>

      <div className="field">
        <label className="label" htmlFor="t-desc">Описание</label>
        <textarea id="t-desc" rows={4} maxLength={2000} value={form.description} onChange={(e) => set('description', e.target.value)}
          placeholder="Что увидят, чем запомнится маршрут" />
      </div>

      <div className="field">
        <label className="label" htmlFor="t-inc">Что входит в стоимость</label>
        <textarea id="t-inc" rows={4} value={includedText} onChange={(e) => setIncludedText(e.target.value)}
          placeholder={'По одному пункту в строке, например:\nТрансфер\nПитание\nУслуги гида'} />
      </div>

      <fieldset className="field rules">
        <legend className="label">Условия выезда</legend>
        <label className="check">
          <input type="radio" name="rules" checked={!form.guaranteedDeparture} onChange={() => set('guaranteedDeparture', false)} />
          Под набор группы — выезд подтверждается, когда наберётся минимум
        </label>
        {!form.guaranteedDeparture && (
          <div className="field" style={{ maxWidth: 220, marginLeft: 26 }}>
            <label className="label" htmlFor="t-min">Минимум человек</label>
            <NumberInput id="t-min" min={1} max={100} value={form.minGroupSize} onChange={(n) => set('minGroupSize', n)} />
          </div>
        )}
        <label className="check">
          <input type="radio" name="rules" checked={form.guaranteedDeparture} onChange={() => set('guaranteedDeparture', true)} />
          Фиксированные даты — едем при любом наборе
        </label>
      </fieldset>

      {error && <p className="alert" role="alert">{error}</p>}
      <div><button type="submit" className="btn" disabled={saving}>{saving ? 'Сохраняем…' : submitText}</button></div>
    </form>
  );
}

// ---------- Фото ----------

function PhotosEditor({ tour, onChange, onError, onToast }: {
  tour: AdminTour; onChange: (t: AdminTour) => void; onError: (e: Error) => void; onToast: (text: string) => void;
}) {
  const inputRef = useRef<HTMLInputElement>(null);
  const [uploading, setUploading] = useState(false);
  const left = 10 - tour.photos.length;

  async function upload(files: FileList | null) {
    if (!files || files.length === 0) return;
    setUploading(true);
    try {
      onChange(await api.admin.uploadPhotos(tour.id, Array.from(files)));
      onToast(files.length === 1 ? 'Фото загружено' : `Загружено фото: ${files.length}`);
    } catch (e) {
      onError(e as Error);
    } finally {
      setUploading(false);
      if (inputRef.current) inputRef.current.value = '';
    }
  }

  async function act(action: () => Promise<AdminTour>, message: string) {
    try {
      onChange(await action());
      onToast(message);
    } catch (e) {
      onError(e as Error);
    }
  }

  return (
    <>
      <p className="muted small" style={{ marginTop: 0 }}>JPG, PNG или WebP, до 5 МБ, не больше 10 фото. Первое фото — обложка в каталоге.</p>
      <div className="photo-grid">
        {tour.photos.map((photo, i) => (
          <figure key={photo.name} className="photo">
            <img src={photo.url} alt="" />
            {i === 0 && <span className="photo-badge">Обложка</span>}
            <figcaption>
              {i !== 0 && (
                <button type="button" className="btn btn-outline btn-small"
                  onClick={() => act(() => api.admin.makeCover(tour.id, photo.name), 'Обложка изменена')}>Сделать обложкой</button>
              )}
              <button type="button" className="btn btn-outline btn-small" aria-label="Удалить фото"
                onClick={() => act(() => api.admin.deletePhoto(tour.id, photo.name), 'Фото удалено')}>Удалить</button>
            </figcaption>
          </figure>
        ))}
        {left > 0 && (
          <button type="button" className="photo photo-add" disabled={uploading} onClick={() => inputRef.current?.click()}>
            {uploading ? 'Загружаем…' : '+ Добавить фото'}
          </button>
        )}
      </div>
      <input ref={inputRef} type="file" accept="image/jpeg,image/png,image/webp" multiple hidden
        onChange={(e) => upload(e.target.files)} />
    </>
  );
}

// ---------- Даты и расписание ----------

const DAYS: [DayOfWeek, string][] = [
  ['MONDAY', 'Пн'], ['TUESDAY', 'Вт'], ['WEDNESDAY', 'Ср'], ['THURSDAY', 'Чт'], ['FRIDAY', 'Пт'], ['SATURDAY', 'Сб'], ['SUNDAY', 'Вс']
];

function DatesEditor({ tour, onChange, onError, onToast }: {
  tour: AdminTour; onChange: (t: AdminTour) => void; onError: (e: Error) => void; onToast: (text: string) => void;
}) {
  const tomorrow = toIsoDate(new Date(Date.now() + 86400000));
  const inThreeWeeks = toIsoDate(new Date(Date.now() + 21 * 86400000));
  const defaultCapacity = tour.dates[0]?.capacity ?? 18;

  const [mode, setMode] = useState<'one' | 'schedule'>(tour.kind === 'ONE_DAY' ? 'schedule' : 'one');
  const [date, setDate] = useState(tomorrow);
  const [from, setFrom] = useState(tomorrow);
  const [to, setTo] = useState(inThreeWeeks);
  const [days, setDays] = useState<DayOfWeek[]>(['SATURDAY', 'SUNDAY']);
  const [capacity, setCapacity] = useState(defaultCapacity);
  const [saving, setSaving] = useState(false);

  async function add(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    try {
      if (mode === 'one') {
        onChange(await api.admin.addDate(tour.id, date, capacity));
        onToast(`Добавлен выезд ${formatDay(date)}`);
      } else {
        if (days.length === 0) throw new Error('Выберите хотя бы один день недели');
        const result = await api.admin.addSchedule(tour.id, from, to, days, capacity);
        onChange(await api.admin.tour(tour.id));
        onToast(`Создано выездов: ${result.created.length}${result.skipped ? `, уже были: ${result.skipped}` : ''}`);
      }
    } catch (e) {
      onError(e as Error);
    } finally {
      setSaving(false);
    }
  }

  async function act(action: () => Promise<AdminTour>, message: string) {
    try {
      onChange(await action());
      onToast(message);
    } catch (e) {
      onError(e as Error);
    }
  }

  return (
    <>
      {tour.dates.length === 0
        ? <p className="muted">Дат пока нет — добавьте их ниже, иначе тур нельзя будет забронировать на сайте.</p>
        : (
          <div className="table-wrap" style={{ marginTop: 0 }}>
            <table>
              <thead><tr><th>Дата</th><th>Мест</th><th>Занято</th><th>Статус</th><th /></tr></thead>
              <tbody>
                {tour.dates.map((d) => (
                  <DateRow key={d.id} date={d}
                    onCapacity={(value) => act(() => api.admin.changeCapacity(d.id, value), 'Количество мест изменено')}
                    onDelete={() => act(() => api.admin.deleteDate(d.id), `Выезд ${formatDay(d.departureDate)} удалён`)} />
                ))}
              </tbody>
            </table>
          </div>
        )}

      <form className="dates-form" onSubmit={add}>
        <div className="segmented" role="group" aria-label="Как добавить">
          <button type="button" aria-pressed={mode === 'schedule'} onClick={() => setMode('schedule')}>По расписанию</button>
          <button type="button" aria-pressed={mode === 'one'} onClick={() => setMode('one')}>Одна дата</button>
        </div>

        {mode === 'one' ? (
          <div className="form-row">
            <div className="field">
              <label className="label" htmlFor="d-date">Дата выезда</label>
              <input id="d-date" type="date" min={toIsoDate(new Date())} value={date} onChange={(e) => setDate(e.target.value)} />
            </div>
            <CapacityField value={capacity} onChange={setCapacity} />
          </div>
        ) : (
          <>
            <div className="form-row">
              <div className="field">
                <label className="label" htmlFor="d-from">С</label>
                <input id="d-from" type="date" min={toIsoDate(new Date())} value={from} onChange={(e) => setFrom(e.target.value)} />
              </div>
              <div className="field">
                <label className="label" htmlFor="d-to">По</label>
                <input id="d-to" type="date" min={from} value={to} onChange={(e) => setTo(e.target.value)} />
              </div>
              <CapacityField value={capacity} onChange={setCapacity} />
            </div>
            <div className="weekdays" role="group" aria-label="Дни недели">
              {DAYS.map(([day, label]) => (
                <button key={day} type="button" className="pill" aria-pressed={days.includes(day)}
                  onClick={() => setDays((list) => (list.includes(day) ? list.filter((x) => x !== day) : [...list, day]))}>
                  {label}
                </button>
              ))}
            </div>
            <p className="muted small" style={{ margin: 0 }}>Например: по субботам и воскресеньям на 3 недели вперёд. Даты, которые уже есть, пропустятся.</p>
          </>
        )}
        <div><button type="submit" className="btn btn-small" disabled={saving}>{saving ? 'Добавляем…' : mode === 'one' ? 'Добавить дату' : 'Создать выезды'}</button></div>
      </form>
    </>
  );
}

function CapacityField({ value, onChange }: { value: number; onChange: (n: number) => void }) {
  return (
    <div className="field" style={{ maxWidth: 140 }}>
      <label className="label" htmlFor="d-cap">Мест</label>
      <NumberInput id="d-cap" min={1} max={100} value={value} onChange={onChange} />
    </div>
  );
}

function DateRow({ date: d, onCapacity, onDelete }: {
  date: AdminTour['dates'][number]; onCapacity: (value: number) => void; onDelete: () => void;
}) {
  const [capacity, setCapacity] = useState(d.capacity);
  const past = d.departureDate < toIsoDate(new Date());
  const cancelled = d.status === 'CANCELLED';
  useEffect(() => setCapacity(d.capacity), [d.capacity]);

  return (
    <tr className={past ? 'row-past' : ''}>
      <td style={{ whiteSpace: 'nowrap' }}><strong>{formatDay(d.departureDate)}</strong>{past && <span className="muted small"> · прошёл</span>}</td>
      <td>
        {past || cancelled ? d.capacity : (
          <span className="inline-edit">
            <NumberInput min={Math.max(1, d.bookedSeats)} max={100} value={capacity} aria-label="Мест" onChange={setCapacity} />
            {capacity !== d.capacity && <button type="button" className="btn btn-small" onClick={() => onCapacity(capacity)}>OK</button>}
          </span>
        )}
      </td>
      <td>{d.bookedSeats}</td>
      <td><span className={`chip chip-trip-${d.status}`}>{TRIP_STATUS_LABEL[d.status]}</span></td>
      <td>
        {d.hasBookings
          ? <span className="muted small" title="Есть брони — отмените выезд во вкладке «Выезды»">есть брони</span>
          : <button type="button" className="btn btn-link" onClick={onDelete}>Удалить</button>}
      </td>
    </tr>
  );
}

/**
 * Поле для целого числа. Пока человек печатает, поле можно очистить и набрать любое число
 * (раньше пустое поле сразу превращалось в 1). Границы min/max проверяем, когда он уходит из поля.
 */
function NumberInput({ id, value, min, max, onChange, ...rest }: {
  id?: string; value: number; min: number; max: number; onChange: (n: number) => void; 'aria-label'?: string;
}) {
  const [text, setText] = useState(String(value));

  // Значение поменяли снаружи (например, сохранили тур) — показываем новое
  useEffect(() => {
    if (Number(text) !== value) setText(String(value));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [value]);

  function handleChange(raw: string) {
    const digits = raw.replace(/\D/g, '');
    setText(digits);
    if (digits !== '') onChange(Number(digits));
  }

  function handleBlur() {
    const n = text === '' ? min : Math.min(max, Math.max(min, Number(text)));
    setText(String(n));
    onChange(n);
  }

  return (
    <input id={id} type="text" inputMode="numeric" value={text} aria-label={rest['aria-label']}
      onChange={(e) => handleChange(e.target.value)} onBlur={handleBlur} />
  );
}
