// Подарочный сертификат: клиент заполняет форму, заявка попадает менеджеру в кабинет (вкладка «Сертификаты»).
// Оплату менеджер принимает сам – здесь только заявка.
import { useState, type FormEvent } from 'react';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { formatDay, formatSom, kindLabel, seatsHint } from '../lib/format';
import { whatsappUrl } from '../lib/site';
import type { Certificate, CertificateForm, CertificateKind } from '../types';
import { Icon } from '../components/Icon';

const KINDS: { id: CertificateKind; title: string; text: string }[] = [
  { id: 'TOUR_DATE', title: 'Тур на дату', text: 'Вы выбираете тур и дату выезда – получателю остаётся только собрать рюкзак.' },
  { id: 'TOUR_OPEN_DATE', title: 'Тур с открытой датой', text: 'Вы выбираете тур, а дату получатель выберет сам, когда ему удобно.' },
  { id: 'AMOUNT', title: 'Сумма на любой тур', text: 'Получатель сам выберет тур и дату, а сумма пойдёт в оплату.' }
];

const AMOUNTS = [3000, 5000, 10000, 15000];

const EMPTY: CertificateForm = {
  buyerName: '', buyerPhone: '+996 ', recipientName: '', kind: 'TOUR_OPEN_DATE',
  tourId: null, tripDateId: null, amount: 5000, people: 1, greeting: ''
};

export function CertificatesPage() {
  const [form, setForm] = useState<CertificateForm>(EMPTY);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [serverError, setServerError] = useState('');
  const [sending, setSending] = useState(false);
  const [done, setDone] = useState<Certificate | null>(null);

  const { data: tours } = useAsync(() => api.getTours(), []);
  // Даты нужны только для «Тур на дату»
  const needDates = form.kind === 'TOUR_DATE' && form.tourId !== null;
  const { data: tour } = useAsync(
    async () => (needDates && form.tourId !== null ? api.getTour(form.tourId) : null), [needDates, form.tourId]);

  const set = <K extends keyof CertificateForm>(key: K, value: CertificateForm[K]) => setForm((f) => ({ ...f, [key]: value }));
  const withTour = form.kind !== 'AMOUNT';
  const selectedTour = tours?.find((t) => t.id === form.tourId) ?? null;
  // Пока грузятся даты нового тура, старые не показываем
  const dates = (tour && tour.id === form.tourId ? tour.dates : [])
    .filter((d) => d.status !== 'CANCELLED' && d.availableSeats > 0);
  const total = form.kind === 'AMOUNT' ? form.amount : selectedTour?.price ? selectedTour.price * form.people : null;

  function pickKind(kind: CertificateKind) {
    setForm((f) => ({ ...f, kind, tripDateId: null, people: kind === 'AMOUNT' ? 1 : f.people }));
    setErrors({});
  }

  function validate() {
    const e: Record<string, string> = {};
    if (!form.recipientName.trim()) e.recipientName = 'Кому дарите?';
    if (withTour && form.tourId === null) e.tourId = 'Выберите тур';
    if (form.kind === 'TOUR_DATE' && form.tripDateId === null) e.tripDateId = 'Выберите дату выезда';
    if (form.kind === 'AMOUNT' && (!form.amount || form.amount < 1000)) e.amount = 'Сумма – от 1 000 сом';
    if (!form.buyerName.trim()) e.buyerName = 'Как вас зовут?';
    if (form.buyerPhone.replace(/\D/g, '').length < 9) e.buyerPhone = 'Укажите номер полностью';
    return e;
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    setServerError('');
    const found = validate();
    setErrors(found);
    if (Object.keys(found).length > 0) {
      document.querySelector<HTMLElement>('.cert-form [aria-invalid="true"], .cert-form .error:not(:empty)')
        ?.scrollIntoView({ behavior: 'smooth', block: 'center' });
      return;
    }
    setSending(true);
    try {
      setDone(await api.createCertificate({
        ...form,
        tourId: withTour ? form.tourId : null,
        tripDateId: form.kind === 'TOUR_DATE' ? form.tripDateId : null,
        amount: form.kind === 'AMOUNT' ? form.amount : null
      }));
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } catch (e) {
      setServerError((e as Error).message);
    } finally {
      setSending(false);
    }
  }

  if (done) {
    return (
      <div className="page slim">
        <div className="cert-success">
          <span className="cert-success-icon" aria-hidden="true"><Icon name="gift" size={30} /></span>
          <h1 className="h-page">Заявка №{done.id} принята</h1>
          <p className="sublead">
            Сертификат для <strong>{done.recipientName}</strong>
            {done.tourName ? ` – «${done.tourName}»` : ''}{done.total ? `, ${formatSom(done.total)}` : ''}.
            Менеджер напишет вам в WhatsApp, расскажет, как оплатить, и пришлёт готовый сертификат.
          </p>
          <div className="cert-success-actions">
            <a href={whatsappUrl(`Здравствуйте! Оставил(а) заявку на сертификат №${done.id}.`)} className="btn"
              target="_blank" rel="noopener noreferrer"><Icon name="whatsapp" size={16} /> Написать менеджеру</a>
            <button type="button" className="btn btn-outline" onClick={() => { setDone(null); setForm(EMPTY); }}>
              Ещё один сертификат
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="page narrow">
      <section className="cert-hero">
        <span className="cert-hero-icon" aria-hidden="true"><Icon name="gift" size={28} /></span>
        <div>
          <h1 className="h-page">Подарочный сертификат</h1>
          <p className="sublead" style={{ margin: '6px 0 0' }}>
            Подарите впечатления: горы, озёра и города Центральной Азии. Заполните форму – менеджер свяжется с вами,
            примет оплату и пришлёт красивый сертификат.
          </p>
        </div>
      </section>

      <form className="form cert-form" onSubmit={submit} noValidate>
        <fieldset className="cert-step">
          <legend><span className="cert-num">1</span> Какой сертификат</legend>
          <div className="cert-kinds" role="radiogroup" aria-label="Вид сертификата">
            {KINDS.map((k) => (
              <button key={k.id} type="button" role="radio" aria-checked={form.kind === k.id}
                className="cert-kind" onClick={() => pickKind(k.id)}>
                <strong>{k.title}</strong>
                <span>{k.text}</span>
              </button>
            ))}
          </div>
        </fieldset>

        <fieldset className="cert-step">
          <legend><span className="cert-num">2</span> {form.kind === 'AMOUNT' ? 'Сумма' : 'Тур'}</legend>

          {withTour && (
            <div className="field">
              <label className="label" htmlFor="c-tour">Тур</label>
              <select id="c-tour" value={form.tourId ?? ''} aria-invalid={!!errors.tourId}
                className={errors.tourId ? 'invalid' : ''}
                onChange={(e) => setForm((f) => ({ ...f, tourId: e.target.value ? Number(e.target.value) : null, tripDateId: null }))}>
                <option value="">Выберите тур…</option>
                {(tours ?? []).map((t) => (
                  <option key={t.id} value={t.id}>
                    {t.name} · {kindLabel(t)}{t.price ? ` · ${formatSom(t.price)}` : ''}
                  </option>
                ))}
              </select>
              <span className="error">{errors.tourId ?? ''}</span>
            </div>
          )}

          {form.kind === 'TOUR_DATE' && form.tourId !== null && (
            <div className="field">
              <span className="label">Дата выезда</span>
              {dates.length === 0 ? (
                <p className="muted small" style={{ margin: 0 }}>
                  {tour && tour.id === form.tourId ? 'Свободных дат сейчас нет – выберите «Тур с открытой датой».' : 'Загружаем даты…'}
                </p>
              ) : (
                <div className="dates">
                  {dates.map((d) => (
                    <button key={d.id} type="button" className="date-btn" aria-pressed={form.tripDateId === d.id}
                      onClick={() => set('tripDateId', d.id)}>
                      <span className="d">{formatDay(d.departureDate)}</span>
                      <span className={`s ${d.availableSeats <= 3 ? 'few' : ''}`}>{seatsHint(d.availableSeats)}</span>
                    </button>
                  ))}
                </div>
              )}
              <span className="error">{errors.tripDateId ?? ''}</span>
            </div>
          )}

          {withTour && (
            <div className="field">
              <span className="label" id="c-people">Сколько человек</span>
              <div className="stepper" role="group" aria-labelledby="c-people">
                <button type="button" aria-label="Меньше" disabled={form.people <= 1} onClick={() => set('people', form.people - 1)}>−</button>
                <span aria-live="polite">{form.people}</span>
                <button type="button" aria-label="Больше" disabled={form.people >= 10} onClick={() => set('people', form.people + 1)}>+</button>
              </div>
            </div>
          )}

          {form.kind === 'AMOUNT' && (
            <div className="field">
              <label className="label" htmlFor="c-amount">Сумма, сом</label>
              <div className="cert-amounts">
                {AMOUNTS.map((a) => (
                  <button key={a} type="button" className="pill" aria-pressed={form.amount === a} onClick={() => set('amount', a)}>
                    {formatSom(a)}
                  </button>
                ))}
              </div>
              <input id="c-amount" type="number" inputMode="numeric" min={1000} step={500} value={form.amount ?? ''}
                aria-invalid={!!errors.amount} className={errors.amount ? 'invalid' : ''}
                onChange={(e) => set('amount', e.target.value ? Number(e.target.value) : null)} placeholder="Своя сумма" />
              <span className="error">{errors.amount ?? ''}</span>
            </div>
          )}
        </fieldset>

        <fieldset className="cert-step">
          <legend><span className="cert-num">3</span> Кому и от кого</legend>
          <div className="field">
            <label className="label" htmlFor="c-to">Кому дарите</label>
            <input id="c-to" value={form.recipientName} maxLength={100} placeholder="Например: Айгерим" autoComplete="off"
              aria-invalid={!!errors.recipientName} className={errors.recipientName ? 'invalid' : ''}
              onChange={(e) => set('recipientName', e.target.value)} />
            <span className="error">{errors.recipientName ?? ''}</span>
          </div>
          <div className="field">
            <label className="label" htmlFor="c-greet">Поздравление на сертификате <span className="muted">(необязательно)</span></label>
            <textarea id="c-greet" rows={3} maxLength={500} value={form.greeting}
              placeholder="С днём рождения! Пусть этот год будет полон путешествий"
              onChange={(e) => set('greeting', e.target.value)} />
          </div>
          <div className="form-row">
            <div className="field">
              <label className="label" htmlFor="c-name">Ваше имя</label>
              <input id="c-name" value={form.buyerName} maxLength={100} autoComplete="name"
                aria-invalid={!!errors.buyerName} className={errors.buyerName ? 'invalid' : ''}
                onChange={(e) => set('buyerName', e.target.value)} />
              <span className="error">{errors.buyerName ?? ''}</span>
            </div>
            <div className="field">
              <label className="label" htmlFor="c-phone">Ваш WhatsApp</label>
              <input id="c-phone" type="tel" value={form.buyerPhone} autoComplete="tel"
                aria-invalid={!!errors.buyerPhone} className={errors.buyerPhone ? 'invalid' : ''}
                onChange={(e) => set('buyerPhone', e.target.value)} />
              <span className="error">{errors.buyerPhone ?? ''}</span>
            </div>
          </div>
        </fieldset>

        <div className="cert-total">
          <div>
            <span className="muted small">Стоимость сертификата</span>
            <div className="big-price">{total ? formatSom(total) : '—'}</div>
            {withTour && selectedTour && !selectedTour.price && <span className="muted small">Цену тура уточнит менеджер</span>}
          </div>
          {serverError && <p className="alert" role="alert">{serverError}</p>}
          <button type="submit" className="btn btn-buy" disabled={sending}>{sending ? 'Отправляем…' : 'Оставить заявку'}</button>
          <span className="muted small">Оплата – после разговора с менеджером. Ничего не списываем.</span>
        </div>
      </form>
    </div>
  );
}
