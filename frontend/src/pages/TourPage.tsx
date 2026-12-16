import { useState, type ReactNode } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { siteState } from './AdminTours';
import { COUNTRY_LABEL, formatDay, formatSom, kindLabel, seatsHint, toneFor } from '../lib/format';
import { useGuest } from '../store/GuestContext';
import { useAccount } from '../store/AccountContext';
import type { AdminTour, TourDetails } from '../types';
import { Icon } from '../components/Icon';
import { Mountains } from '../components/Mountains';
import { ErrorBox, Loading } from '../components/States';
import { whatsappUrl } from '../lib/site';

export interface CheckoutState {
  tour: TourDetails;
  tripDateId: number;
  people: number;
}


export function TourPage() {
  const { id = '' } = useParams();
  // ?preview=1 – админ смотрит, как будет выглядеть тур (в том числе черновик), ещё до публикации
  const [params] = useSearchParams();
  const preview = params.get('preview') === '1';
  const { data: tour, error, loading } = useAsync(() => (preview ? api.admin.previewTour(id) : api.getTour(id)), [id, preview]);

  if (error) return <div className="page"><ErrorBox error={error} /></div>;
  if (loading || !tour) return <Loading text="Загружаем тур…" />;
  // key={tour.id}: при переходе на другой тур выбранная дата и количество людей сбрасываются
  return (
    <>
      {preview && <PreviewBar tourId={tour.id} />}
      <TourView key={tour.id} tour={tour} preview={preview} />
    </>
  );
}

/**
 * Полоска сверху в предпросмотре (видит только админ): опубликовать тур прямо отсюда
 * или вернуться к редактированию.
 */
function PreviewBar({ tourId }: { tourId: number }) {
  const { data: adminTour, error } = useAsync(() => api.admin.tour(tourId), [tourId]);
  const [published, setPublished] = useState<AdminTour | null>(null);
  const [busy, setBusy] = useState(false);
  const [publishError, setPublishError] = useState('');
  const current = published ?? adminTour;
  const state = current ? siteState(current) : null;

  async function publish() {
    setBusy(true);
    setPublishError('');
    try {
      setPublished(await api.admin.publish(tourId));
    } catch (e) {
      setPublishError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="preview-bar" role="status">
      {state === 'live' ? (
        <span><strong>Тур опубликован</strong> – клиенты его видят.</span>
      ) : state === 'noDates' ? (
        <span><strong>Тур опубликован</strong>, но клиенты его не увидят, пока нет будущих дат – добавьте их в редакторе.</span>
      ) : (
        <span><strong>Предпросмотр – видите только вы.</strong> Клиенты этот тур пока не видят, купить здесь нельзя.</span>
      )}
      {(error || publishError) && <span className="preview-error">{publishError || 'Не удалось проверить тур – войдите как админ'}</span>}
      <div className="preview-actions">
        <Link to={`/manager?tour=${tourId}`} className="btn btn-small btn-light-outline">Вернуться к редактированию</Link>
        {state === 'draft' && (
          <button type="button" className="btn btn-small btn-light" disabled={busy} onClick={publish}>
            {busy ? 'Публикуем…' : 'Опубликовать'}
          </button>
        )}
        {state === 'live' && <Link to={`/tours/${tourId}`} className="btn btn-small btn-light">Открыть на сайте</Link>}
      </div>
    </div>
  );
}

function TourView({ tour, preview = false }: { tour: TourDetails; preview?: boolean }) {
  const navigate = useNavigate();
  const { account, requireLogin } = useAccount();
  const [dateId, setDateId] = useState<number | null>(null);
  const canBookOnline = tour.price !== null && tour.dates.length > 0;

  function buy() {
    if (dateId === null || preview) return;
    // Количество людей и оплату выбирают уже на странице оформления
    const state: CheckoutState = { tour, tripDateId: dateId, people: 1 };
    // Покупка только после входа: гостю открываем окно входа, после него – сразу оформление
    if (account) navigate('/checkout', { state });
    else requireLogin({ path: '/checkout', state });
  }

  const selected = tour.dates.find((d) => d.id === dateId);

  /** Кнопка внизу экрана телефона: без даты – прокручивает к датам, с датой – сразу покупка */
  function mobileAction() {
    if (dateId !== null) buy();
    else document.getElementById('dates-title')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  return (
    <div className={`page${canBookOnline && !preview ? ' has-buy-bar' : ''}`} style={{ paddingTop: 20 }}>
      <Link to="/" className="btn btn-link"><Icon name="back" size={16} /> Все туры</Link>
      <TourHero tour={tour} />

      <div className="tour-body">
        {tour.description && <p className="desc">{tour.description}</p>}
        <InfoPanel tour={tour} />
        {tour.programPdf && <ProgramPdf tour={tour} url={tour.programPdf} />}

        <section className="tour-dates" aria-labelledby="dates-title">
          <h2 id="dates-title" className="info-title">
            <span className="info-icon blue" aria-hidden="true"><CalendarIcon /></span>
            {canBookOnline ? 'Выберите дату выезда' : 'Даты выезда'}
          </h2>
          {canBookOnline ? (
            <>
              <div className="dates dates-wide">
                {tour.dates.map((d) => {
                  const cancelled = d.status === 'CANCELLED';
                  const sold = cancelled || d.availableSeats === 0;
                  return (
                    <button key={d.id} type="button" className={`date-btn ${cancelled ? 'cancelled' : ''}`} disabled={sold}
                      aria-pressed={d.id === dateId}
                      onClick={() => setDateId(d.id === dateId ? null : d.id)}>
                      <span className="d">{formatDay(d.departureDate)}</span>
                      <span className={`s ${d.availableSeats <= 3 ? 'few' : ''}`}>
                        {cancelled ? 'отменён' : seatsHint(d.availableSeats)}
                      </span>
                    </button>
                  );
                })}
              </div>
              <DepartureRule tour={tour} />
              <div className="buy-row">
                <div>
                  <span className="muted small">{dateId === null ? 'Цена за человека' : `Выезд ${formatDay(tour.dates.find((d) => d.id === dateId)?.departureDate ?? '')}`}</span>
                  <div className="price-row" style={{ marginTop: 0 }}>
                    <span className="big-price">{formatSom(tour.price ?? 0)}</span>
                    {tour.oldPrice && <span className="old-price" style={{ fontSize: 15 }}>{formatSom(tour.oldPrice)}</span>}
                    <span className="muted">за человека</span>
                  </div>
                </div>
                <button type="button" className="btn btn-buy" disabled={dateId === null || preview} onClick={buy}
                  title={preview ? 'В предпросмотре купить нельзя' : undefined}>Купить тур</button>
              </div>
              {dateId === null && <span className="hint">Выберите дату, чтобы продолжить</span>}
            </>
          ) : (
            <div className="buy-row">
              <p className="muted" style={{ margin: 0 }}>
                {tour.price ? `${formatSom(tour.price)} за человека. ` : 'Цена по запросу. '}
                Даты скоро появятся – напишите менеджеру, подберём дату и забронируем место.
              </p>
              <a href={whatsappUrl(`Здравствуйте! Подскажите даты тура «${tour.name}».`)} className="btn btn-buy"
                target="_blank" rel="noopener noreferrer">Узнать даты в WhatsApp</a>
            </div>
          )}
        </section>
      </div>

      {/* Телефон: цена и кнопка всегда внизу экрана, листать до конца страницы не нужно */}
      {canBookOnline && !preview && (
        <div className="buy-bar" role="region" aria-label="Покупка тура">
          <div className="buy-bar-info">
            <span className="buy-bar-price">{formatSom(tour.price ?? 0)}</span>
            <span className="buy-bar-sub">{selected ? `выезд ${formatDay(selected.departureDate)}` : 'за человека'}</span>
          </div>
          <button type="button" className="btn btn-buy" onClick={mobileAction}>
            {selected ? 'Купить тур' : 'Выбрать дату'}
          </button>
        </div>
      )}
    </div>
  );
}

/** Фото уже этой ширины на большом экране выглядит размытым. */
const SMALL_PHOTO_PX = 1200;

/** Большое фото с названием поверх. Если фото несколько – миниатюры под ним. Нет фото – цветная обложка с горами. */
function TourHero({ tour }: { tour: TourDetails }) {
  const { isFav, toggleFav } = useGuest();
  const [index, setIndex] = useState(0);
  // Маленькое фото не растягиваем на всю ширину (было бы размыто): ставим его по центру, а по бокам – размытый фон
  const [small, setSmall] = useState(false);
  const fav = isFav(tour.id);
  const current = tour.photos.length ? tour.photos[Math.min(index, tour.photos.length - 1)] : null;

  return (
    <div className="tour-hero-wrap">
      <section className={`tour-hero${small ? ' is-small' : ''}`} style={current ? undefined : { background: toneFor(tour.id) }}>
        {current && small && <img src={current} alt="" aria-hidden="true" className="tour-hero-bg" />}
        {current ? (
          <img key={current} src={current} alt={tour.name} className="tour-hero-img"
            onLoad={(e) => setSmall(e.currentTarget.naturalWidth < SMALL_PHOTO_PX)} />
        ) : <Mountains height={300} />}
        <div className="tour-hero-text">
          <div className="tour-hero-main">
            <div className="tour-chips">
              <span>{COUNTRY_LABEL[tour.country]}</span>
              <span>{kindLabel(tour)}</span>
            </div>
            <h1>{tour.name}</h1>
            {/* Место не повторяем, если там просто название страны */}
            {tour.place && tour.place !== COUNTRY_LABEL[tour.country] && <p>{tour.place}</p>}
          </div>
          <button type="button" className="hero-fav" aria-pressed={fav}
            aria-label={fav ? 'Убрать из избранного' : 'В избранное'} onClick={() => toggleFav(tour.id)}>
            <Icon name="heart" size={22} fill={fav ? 'currentColor' : 'none'} />
          </button>
        </div>
      </section>
      {tour.photos.length > 1 && (
        <div className="thumbs">
          {tour.photos.map((url, i) => (
            <button key={url} type="button" className="thumb" aria-pressed={url === current}
              aria-label={`Фото ${i + 1}`} onClick={() => setIndex(i)}>
              <img src={url} alt="" loading="lazy" />
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

/** Серый блок как на kettiktours.com: что входит, что нет, цена, сбор. Пустые разделы не показываем. */
function InfoPanel({ tour }: { tour: TourDetails }) {
  const meeting = [tour.meetingTime?.slice(0, 5), tour.meetingPoint].filter(Boolean).join(', ');
  const blocks = [
    tour.included.length > 0 && (
      <InfoBlock key="inc" icon={<PlusIcon />} tone="green" title="Включено в цену" items={tour.included} />
    ),
    tour.notIncluded.length > 0 && (
      <InfoBlock key="not" icon={<MinusIcon />} tone="red" title="Не включено" items={tour.notIncluded} />
    ),
    <InfoBlock key="price" icon={<ReceiptIcon />} tone="sky" title="Цена"
      items={[tour.price ? `${formatSom(tour.price)} за человека` : 'По запросу',
        ...(tour.kind === 'MULTI_DAY' && tour.price ? ['Можно внести предоплату'] : [])]} />,
    meeting && (
      <InfoBlock key="meet" icon={<PinIcon />} tone="pin" title="Сбор" items={[meeting]}>
        {tour.mapUrl && (
          <a href={tour.mapUrl} target="_blank" rel="noopener noreferrer" className="btn btn-outline btn-small map-link">
            <Icon name="pin" size={16} /> Открыть на карте (2ГИС)
          </a>
        )}
      </InfoBlock>
    )
  ].filter(Boolean);
  return <section className="info-panel" aria-label="О туре">{blocks}</section>;
}

function InfoBlock({ icon, tone, title, items, children }: {
  icon: ReactNode; tone: string; title: string; items: string[]; children?: ReactNode;
}) {
  return (
    <div className="info-block">
      <h2 className="info-title"><span className={`info-icon ${tone}`} aria-hidden="true">{icon}</span>{title}</h2>
      <ul>{items.map((item) => <li key={item}>{item}</li>)}</ul>
      {children}
    </div>
  );
}

/**
 * Программа тура из PDF, который загрузил админ. Сервер заранее превращает страницы в картинки –
 * показываем их одну под другой (чисто и одинаково на телефоне и компьютере). PDF можно скачать.
 */
function ProgramPdf({ tour, url }: { tour: TourDetails; url: string }) {
  const [open, setOpen] = useState(false);
  const pages = tour.programPages;
  return (
    <section className="program-pdf">
      <div className="program-head">
        <span className="pdf-badge" aria-hidden="true">PDF</span>
        <div className="program-title">
          <h2>Программа тура</h2>
          <span className="muted small">
            {tour.durationDays > 1 ? `По дням, ${tour.durationDays} дн.` : 'Подробно по часам'}
            {pages.length > 0 ? ` · ${pages.length} стр.` : ''}
          </span>
        </div>
        <a href={url} download className="btn btn-outline btn-small">Скачать</a>
        {pages.length > 0 ? (
          <button type="button" className="btn btn-small" aria-expanded={open} onClick={() => setOpen(!open)}>
            {open ? 'Свернуть' : 'Раскрыть программу'}
          </button>
        ) : (
          <a href={url} target="_blank" rel="noopener noreferrer" className="btn btn-small">Открыть</a>
        )}
      </div>
      {open && (
        <div className="program-pages">
          {pages.map((src, i) => (
            <img key={src} src={src} alt={`Программа тура «${tour.name}», страница ${i + 1}`} loading="lazy" />
          ))}
          <button type="button" className="btn btn-outline btn-small" onClick={() => setOpen(false)}>Свернуть программу</button>
        </div>
      )}
    </section>
  );
}

const svg = { width: 22, height: 22, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 2 } as const;
function CalendarIcon() { return <svg {...svg}><rect x="3" y="5" width="18" height="16" rx="2" /><path d="M3 10h18M8 3v4M16 3v4" /></svg>; }
function PlusIcon() { return <svg {...svg} strokeWidth={3}><path d="M12 5v14M5 12h14" /></svg>; }
function MinusIcon() { return <svg {...svg} strokeWidth={3}><path d="M5 12h14" /></svg>; }
function ReceiptIcon() { return <svg {...svg}><path d="M6 3h12v18l-3-2-3 2-3-2-3 2z" /><path d="M9 8h6M9 12h6" /></svg>; }
function PinIcon() {
  return <svg width="30" height="30" viewBox="0 0 24 24" fill="currentColor"><path d="M12 2a7 7 0 0 0-7 7c0 5 7 13 7 13s7-8 7-13a7 7 0 0 0-7-7zm0 9.5A2.5 2.5 0 1 1 12 6.5a2.5 2.5 0 0 1 0 5z" /></svg>;
}

/** Для туров «под набор»: честно предупреждаем о риске отмены, но без цифр «сколько записалось». */
function DepartureRule({ tour }: { tour: TourDetails }) {
  if (tour.guaranteedDeparture) return null;
  return (
    <p className="rule">
      Выезд под набор группы – есть риск отмены из-за недобора. Мы сообщим заранее, не позже чем за 5 дней,
      и предложим перенос на другую дату или вернём 100%.
    </p>
  );
}
