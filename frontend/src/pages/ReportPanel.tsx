// Вкладка «Отчёт»: что произошло за день / неделю / месяц – новые брони, оплаты, отмены, кто сколько сделал.
// Кнопка «Скопировать для шефа» собирает короткий текст, который можно вставить в WhatsApp или Telegram.
import { useState } from 'react';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { formatDay, formatSom } from '../lib/format';
import type { Report } from '../types';
import { ErrorBox, Loading } from '../components/States';

type Period = 'today' | 'yesterday' | 'week' | 'month' | 'custom';

function iso(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** Границы периода: неделя – с понедельника, месяц – с 1-го числа, по сегодня. */
function range(period: Period): [string, string] {
  const today = new Date();
  if (period === 'yesterday') {
    const y = new Date(today);
    y.setDate(y.getDate() - 1);
    return [iso(y), iso(y)];
  }
  if (period === 'week') {
    const monday = new Date(today);
    monday.setDate(today.getDate() - ((today.getDay() + 6) % 7));
    return [iso(monday), iso(today)];
  }
  if (period === 'month') {
    return [iso(new Date(today.getFullYear(), today.getMonth(), 1)), iso(today)];
  }
  return [iso(today), iso(today)];
}

const PERIODS: [Period, string][] = [['today', 'Сегодня'], ['yesterday', 'Вчера'], ['week', 'Эта неделя'], ['month', 'Этот месяц'], ['custom', 'Свой период']];

export function ReportPanel({ onError }: { onError: (e: Error) => void }) {
  const [period, setPeriod] = useState<Period>('today');
  const [custom, setCustom] = useState<[string, string]>(range('week'));
  const [from, to] = period === 'custom' ? custom : range(period);
  const { data: report, error, loading } = useAsync(() => api.report(from, to), [from, to]);
  const [copied, setCopied] = useState(false);

  async function copy() {
    if (!report) return;
    try {
      await navigator.clipboard.writeText(reportText(report));
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch (e) {
      onError(e as Error);
    }
  }

  return (
    <div>
      <div className="between" style={{ flexWrap: 'wrap', alignItems: 'center' }}>
        <h1 className="h-page">Отчёт</h1>
        <button type="button" className="btn" disabled={!report} onClick={copy}>{copied ? 'Скопировано ✓' : 'Скопировать для шефа'}</button>
      </div>

      <div className="toolbar" style={{ marginTop: 12 }}>
        <div className="group" role="group" aria-label="Период">
          {PERIODS.map(([id, label]) => (
            <button key={id} type="button" className="pill" aria-pressed={period === id} onClick={() => setPeriod(id)}>{label}</button>
          ))}
        </div>
      </div>
      {period === 'custom' && (
        <div className="search-bar">
          <div className="field">
            <label className="label" htmlFor="r-from">С</label>
            <input id="r-from" type="date" value={custom[0]} max={custom[1]} onChange={(e) => setCustom([e.target.value, custom[1]])} />
          </div>
          <div className="field">
            <label className="label" htmlFor="r-to">По</label>
            <input id="r-to" type="date" value={custom[1]} min={custom[0]} onChange={(e) => setCustom([custom[0], e.target.value])} />
          </div>
        </div>
      )}

      {error && <div style={{ marginTop: 20 }}><ErrorBox error={error} /></div>}
      {loading && !report && <Loading text="Считаем…" />}
      {report && (
        <>
          <p className="muted small" style={{ margin: '16px 0 0' }}>{periodLabel(report)}</p>
          <div className="stats">
            <Stat label={`Новых броней · ${report.newPeople} чел.`} value={report.newBookings} />
            <Stat label="На сумму" value={formatSom(report.newBookingsSum)} />
            <Stat label={`Получено оплат · ${report.payments}`} value={formatSom(report.paymentsSum)} />
            <Stat label="Отказов" value={report.cancelled} />
            <Stat label="Не оплатили вовремя" value={report.expired} />
            <Stat label={`Возвраты · ${report.refunds}`} value={formatSom(report.refundsSum)} warn={report.refundsSum > 0} />
          </div>

          <div className="report-grid">
            <section className="report-card">
              <h2>По сотрудникам</h2>
              {report.byStaff.length === 0 ? <p className="muted small">За этот период сотрудники ничего не отмечали.</p> : (
                <table>
                  <thead><tr><th>Сотрудник</th><th>Оплат</th><th>Сумма</th><th>Действий</th></tr></thead>
                  <tbody>
                    {report.byStaff.map((s) => (
                      <tr key={s.name}><td>{s.name}</td><td>{s.payments}</td><td>{formatSom(s.paymentsSum)}</td><td>{s.actions}</td></tr>
                    ))}
                  </tbody>
                </table>
              )}
            </section>
            <section className="report-card">
              <h2>Новые брони по турам</h2>
              {report.byTour.length === 0 ? <p className="muted small">Новых броней нет.</p> : (
                <table>
                  <thead><tr><th>Тур</th><th>Броней</th><th>Чел.</th><th>Сумма</th></tr></thead>
                  <tbody>
                    {report.byTour.map((t) => (
                      <tr key={t.tourName}><td>{t.tourName}</td><td>{t.bookings}</td><td>{t.people}</td><td>{formatSom(t.sum)}</td></tr>
                    ))}
                  </tbody>
                </table>
              )}
            </section>
          </div>
          <p className="muted small">
            Оплаты, отказы и возвраты считаются по истории броней – она ведётся с 15 декабря 2026, более ранних действий в отчёте нет.
          </p>
        </>
      )}
    </div>
  );
}

function Stat({ label, value, warn }: { label: string; value: number | string; warn?: boolean }) {
  return (
    <div className={`stat ${warn ? 'stat-warn' : ''}`}>
      <div className="muted small">{label}</div>
      <div className="n">{value}</div>
    </div>
  );
}

function periodLabel(r: Report): string {
  return r.from === r.to ? `За ${formatDay(r.from)}` : `С ${formatDay(r.from)} по ${formatDay(r.to)}`;
}

/** Короткий текст для шефа – вставить в WhatsApp или Telegram. */
export function reportText(r: Report): string {
  const lines = [
    `Отчёт Kettik – ${periodLabel(r).toLowerCase()}`,
    `Новых броней: ${r.newBookings} (${r.newPeople} чел.) на ${formatSom(r.newBookingsSum)}`,
    `Получено оплат: ${r.payments} на ${formatSom(r.paymentsSum)}`,
    `Отказов: ${r.cancelled}, не оплатили вовремя: ${r.expired}`,
  ];
  if (r.refundsSum > 0) lines.push(`Возвраты: ${r.refunds} на ${formatSom(r.refundsSum)}`);
  if (r.tripCancelledBookings > 0) lines.push(`Броней на отменённых выездах: ${r.tripCancelledBookings}`);
  if (r.byTour.length > 0) {
    lines.push('', 'По турам:');
    r.byTour.forEach((t) => lines.push(`– ${t.tourName}: ${t.bookings} бр., ${t.people} чел., ${formatSom(t.sum)}`));
  }
  if (r.byStaff.length > 0) {
    lines.push('', 'По сотрудникам:');
    r.byStaff.forEach((s) => lines.push(`– ${s.name}: оплат ${s.payments} на ${formatSom(s.paymentsSum)}`));
  }
  return lines.join('\n');
}
