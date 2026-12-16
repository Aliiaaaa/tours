// Кабинет менеджера → «Сертификаты»: заявки с сайта. Менеджер пишет покупателю в WhatsApp,
// принимает оплату и отмечает «Оформлен» (или «Отказ»).
import { useState } from 'react';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { formatDateTime, formatDay, formatSom, onlyDigits } from '../lib/format';
import type { Certificate, CertificateKind, CertificateStatus } from '../types';
import { ErrorBox, Loading } from '../components/States';

const KIND_LABEL: Record<CertificateKind, string> = {
  TOUR_DATE: 'Тур на дату',
  TOUR_OPEN_DATE: 'Тур, открытая дата',
  AMOUNT: 'На сумму'
};

const STATUS_LABEL: Record<CertificateStatus, string> = { NEW: 'Новая', DONE: 'Оформлен', CANCELLED: 'Отказ' };
const TABS: (CertificateStatus | 'ALL')[] = ['NEW', 'DONE', 'CANCELLED', 'ALL'];

function whatsappTo(c: Certificate) {
  const what = c.tourName ? `на тур «${c.tourName}»` : `на сумму ${formatSom(c.amount ?? 0)}`;
  const text = `Здравствуйте, ${c.buyerName}! Получили вашу заявку на подарочный сертификат ${what} для ${c.recipientName}. `;
  return `https://wa.me/${onlyDigits(c.buyerPhone)}?text=${encodeURIComponent(text)}`;
}

export function CertificatesPanel({ onError, onToast, onChanged }: {
  onError: (e: Error) => void; onToast: (text: string) => void; onChanged: () => void;
}) {
  const { data, error, loading, reload } = useAsync(() => api.getCertificates(), []);
  const [tab, setTab] = useState<CertificateStatus | 'ALL'>('NEW');
  const [busyId, setBusyId] = useState<number | null>(null);

  async function setStatus(c: Certificate, status: CertificateStatus) {
    setBusyId(c.id);
    try {
      await api.setCertificateStatus(c.id, status);
      onToast(status === 'DONE' ? `Сертификат №${c.id} оформлен` : `Заявка №${c.id}: ${STATUS_LABEL[status].toLowerCase()}`);
      reload();
      onChanged();
    } catch (e) {
      onError(e as Error);
    } finally {
      setBusyId(null);
    }
  }

  const all = data ?? [];
  const list = tab === 'ALL' ? all : all.filter((c) => c.status === tab);

  return (
    <div>
      <div className="bk-head">
        <h1 className="h-page" style={{ margin: 0 }}>Сертификаты</h1>
        <button type="button" className="btn btn-link" onClick={reload}>Обновить</button>
      </div>
      <p className="muted" style={{ marginTop: -6 }}>
        Заявки с сайта. Напишите покупателю в WhatsApp, примите оплату и отметьте «Оформлен».
      </p>

      <nav className="bk-tabs" aria-label="Статусы">
        {TABS.map((t) => {
          const count = t === 'ALL' ? all.length : all.filter((c) => c.status === t).length;
          return (
            <button key={t} type="button" aria-current={tab === t ? 'page' : undefined} onClick={() => setTab(t)}>
              {t === 'ALL' ? 'Все' : STATUS_LABEL[t]} <span className="bk-tab-count">{count}</span>
            </button>
          );
        })}
      </nav>

      {error && <ErrorBox error={error} />}
      {!error && loading && !data && <Loading />}
      {!error && data && list.length === 0 && (
        <div className="empty"><p>{all.length === 0 ? 'Заявок на сертификаты пока нет.' : 'Здесь пусто.'}</p></div>
      )}

      <div className="cert-list">
        {list.map((c) => (
          <article key={c.id} className={`cert-card cert-${c.status.toLowerCase()}`}>
            <div className="cert-card-head">
              <span className="cert-badge">{KIND_LABEL[c.kind]}</span>
              <span className="muted small">№{c.id} · {formatDateTime(c.createdAt)}</span>
              <span className={`cert-status cert-status-${c.status.toLowerCase()}`}>{STATUS_LABEL[c.status]}</span>
            </div>
            <div className="cert-card-body">
              <div>
                <div className="cert-what">
                  {c.tourName
                    ? <>«{c.tourName}»{c.tourDays ? `, ${c.tourDays} дн.` : ''} · {c.people} чел.</>
                    : <>Сумма {formatSom(c.amount ?? 0)}</>}
                </div>
                <div className="muted small">
                  {c.departureDate ? `Выезд ${formatDay(c.departureDate)}` : c.kind === 'TOUR_OPEN_DATE' ? 'Дату выберет получатель' : 'На любой тур'}
                </div>
                <div className="cert-people">
                  <span><span className="muted">Кому:</span> <strong>{c.recipientName}</strong></span>
                  <span><span className="muted">От:</span> {c.buyerName}, <a href={whatsappTo(c)} target="_blank" rel="noopener noreferrer">{c.buyerPhone}</a></span>
                </div>
                {c.greeting && <p className="cert-greeting">«{c.greeting}»</p>}
              </div>
              <div className="cert-side">
                <div className="cert-sum">{c.total ? formatSom(c.total) : 'цена по запросу'}</div>
                <a href={whatsappTo(c)} target="_blank" rel="noopener noreferrer" className="btn btn-small">Написать в WhatsApp</a>
                {c.status === 'NEW' ? (
                  <div className="cert-actions">
                    <button type="button" className="btn btn-outline btn-small" disabled={busyId === c.id} onClick={() => setStatus(c, 'DONE')}>
                      Оформлен
                    </button>
                    <button type="button" className="btn btn-link btn-small" disabled={busyId === c.id} onClick={() => setStatus(c, 'CANCELLED')}>
                      Отказ
                    </button>
                  </div>
                ) : (
                  <button type="button" className="btn btn-link btn-small" disabled={busyId === c.id} onClick={() => setStatus(c, 'NEW')}>
                    Вернуть в новые
                  </button>
                )}
              </div>
            </div>
          </article>
        ))}
      </div>
    </div>
  );
}
