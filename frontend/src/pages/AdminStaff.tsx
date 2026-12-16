// Вкладка «Сотрудники» (только для админа): у каждого менеджера свой вход – почта и пароль.
// Админ добавляет сотрудника с временным паролем, при первом входе тот придумывает свой.
import { useEffect, useState, type FormEvent } from 'react';
import { api } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { formatDateTime } from '../lib/format';
import type { StaffMember, StaffRole } from '../types';
import { ErrorBox, Loading } from '../components/States';

const ROLE_LABEL: Record<StaffRole, string> = { MANAGER: 'Менеджер', ADMIN: 'Админ' };

/** Временный пароль без похожих символов (0/O, 1/l/I), чтобы его было легко продиктовать. */
export function generatePassword(length = 10): string {
  const alphabet = 'abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789';
  const random = new Uint32Array(length);
  crypto.getRandomValues(random);
  return Array.from(random, (n) => alphabet[n % alphabet.length]).join('');
}

/** Что показать админу один раз: почту и временный пароль, чтобы передать сотруднику. */
interface Handover {
  name: string;
  email: string;
  password: string;
}

export function StaffPanel({ currentLogin, onError, onToast }: {
  currentLogin: string; onError: (e: Error) => void; onToast: (text: string) => void;
}) {
  const { data: staff, error, loading, reload } = useAsync(() => api.admin.staff(), []);
  const [adding, setAdding] = useState(false);
  const [handover, setHandover] = useState<Handover | null>(null);

  useEffect(() => {
    if (error) onError(error);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [error]);

  async function act(action: () => Promise<StaffMember>, message: string) {
    try {
      await action();
      onToast(message);
      reload();
    } catch (e) {
      onError(e as Error);
    }
  }

  async function resetPassword(member: StaffMember) {
    const password = generatePassword();
    try {
      await api.admin.resetStaffPassword(member.id, password);
      setHandover({ name: member.name, email: member.email, password });
      reload();
    } catch (e) {
      onError(e as Error);
    }
  }

  return (
    <div>
      <div className="between" style={{ flexWrap: 'wrap', alignItems: 'center' }}>
        <h1 className="h-page">Сотрудники</h1>
        {!adding && <button type="button" className="btn" onClick={() => { setAdding(true); setHandover(null); }}>+ Добавить сотрудника</button>}
      </div>
      <p className="sublead" style={{ marginTop: 4 }}>
        У каждого сотрудника свой вход: почта и пароль. Вы задаёте временный пароль, при первом входе сотрудник придумает свой.
        Уволился – нажмите «Отключить», и он сразу потеряет доступ.
      </p>

      {handover && <HandoverCard handover={handover} onClose={() => setHandover(null)} />}

      {adding && (
        <AddStaffForm
          onCancel={() => setAdding(false)}
          onCreated={(created, password) => {
            setAdding(false);
            setHandover({ name: created.name, email: created.email, password });
            onToast(`${created.name} добавлен(а)`);
            reload();
          }}
          onError={onError}
        />
      )}

      {loading && !staff && <Loading text="Загружаем сотрудников…" />}
      {error && <ErrorBox error={error} />}
      {staff && staff.length === 0 && !adding && (
        <p className="hint-box">Пока никого нет. Добавьте менеджеров – и у каждого будет свой вход вместо общего пароля.</p>
      )}
      {staff && staff.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr><th>Сотрудник</th><th>Роль</th><th>Статус</th><th>Последний вход</th><th /></tr>
            </thead>
            <tbody>
              {staff.map((m) => {
                const itsMe = m.email === currentLogin.toLowerCase();
                return (
                  <tr key={m.id} className={m.active ? '' : 'row-off'}>
                    <td>
                      <strong>{m.name}</strong>{itsMe && <span className="muted small"> (это вы)</span>}<br />
                      <span className="muted small">{m.email}</span>
                    </td>
                    <td>{ROLE_LABEL[m.role]}</td>
                    <td>
                      {!m.active
                        ? <span className="chip chip-CANCELLED">Отключён</span>
                        : m.mustChangePassword
                          ? <span className="chip chip-NEW" title="Ещё не придумал свой пароль">Временный пароль</span>
                          : <span className="chip chip-PAID">Активен</span>}
                    </td>
                    <td className="small">{m.lastLoginAt ? formatDateTime(m.lastLoginAt) : 'ещё не входил'}</td>
                    <td>
                      <div className="staff-actions">
                        <button type="button" className="btn btn-outline btn-small" onClick={() => resetPassword(m)}>Сбросить пароль</button>
                        {!itsMe && (
                          <button type="button" className="btn btn-outline btn-small"
                            onClick={() => act(() => api.admin.updateStaff(m.id, { role: m.role === 'ADMIN' ? 'MANAGER' : 'ADMIN' }),
                              m.role === 'ADMIN' ? `${m.name} теперь менеджер` : `${m.name} теперь админ`)}>
                            {m.role === 'ADMIN' ? 'Сделать менеджером' : 'Сделать админом'}
                          </button>
                        )}
                        {!itsMe && (m.active
                          ? <button type="button" className="btn btn-danger-outline btn-small"
                              onClick={() => act(() => api.admin.updateStaff(m.id, { active: false }), `${m.name} отключён(а)`)}>Отключить</button>
                          : <button type="button" className="btn btn-outline btn-small"
                              onClick={() => act(() => api.admin.updateStaff(m.id, { active: true }), `${m.name} снова может входить`)}>Включить</button>)}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      <p className="muted small" style={{ marginTop: 16 }}>
        Вход <strong>admin</strong> – запасной: его пароль задаётся на сервере (переменная KETTIK_ADMIN_PASSWORD) и в этом списке его нет.
        Новая роль начинает действовать, когда сотрудник заново войдёт в кабинет.
      </p>
    </div>
  );
}

function AddStaffForm({ onCancel, onCreated, onError }: {
  onCancel: () => void; onCreated: (s: StaffMember, password: string) => void; onError: (e: Error) => void;
}) {
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [role, setRole] = useState<StaffRole>('MANAGER');
  const [password, setPassword] = useState(() => generatePassword());
  const [saving, setSaving] = useState(false);
  const [problem, setProblem] = useState('');

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!name.trim() || !email.trim()) {
      setProblem('Укажите имя и почту');
      return;
    }
    if (password.length < 8) {
      setProblem('Пароль – от 8 символов');
      return;
    }
    setSaving(true);
    setProblem('');
    try {
      onCreated(await api.admin.createStaff({ name: name.trim(), email: email.trim(), role, password }), password);
    } catch (e) {
      setProblem((e as Error).message);
      onError(e as Error);
      setSaving(false);
    }
  }

  return (
    <form className="editor-section form" onSubmit={submit} noValidate style={{ marginBottom: 20 }}>
      <h2>Новый сотрудник</h2>
      <div className="form-row">
        <div className="field">
          <label className="label" htmlFor="s-name">Имя</label>
          <input id="s-name" value={name} onChange={(e) => setName(e.target.value)} placeholder="Айгерим" autoComplete="off" />
        </div>
        <div className="field">
          <label className="label" htmlFor="s-email">Почта (это логин)</label>
          <input id="s-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)}
            placeholder="name@gmail.com" autoComplete="off" />
        </div>
      </div>
      <div className="form-row">
        <div className="field">
          <label className="label" htmlFor="s-role">Роль</label>
          <select id="s-role" value={role} onChange={(e) => setRole(e.target.value as StaffRole)}>
            <option value="MANAGER">Менеджер – заявки, оплата, выезды</option>
            <option value="ADMIN">Админ – ещё туры, сотрудники, отмена выездов</option>
          </select>
        </div>
        <div className="field">
          <label className="label" htmlFor="s-pass">Временный пароль</label>
          <div style={{ display: 'flex', gap: 8 }}>
            <input id="s-pass" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="new-password" />
            <button type="button" className="btn btn-outline btn-small" onClick={() => setPassword(generatePassword())}>Другой</button>
          </div>
        </div>
      </div>
      {problem && <p className="alert" role="alert" style={{ margin: 0 }}>{problem}</p>}
      <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
        <button type="submit" className="btn" disabled={saving}>{saving ? 'Добавляем…' : 'Добавить'}</button>
        <button type="button" className="btn btn-outline" onClick={onCancel}>Отмена</button>
      </div>
    </form>
  );
}

/** Карточка «передайте сотруднику»: пароль показываем только сейчас, потом его не увидеть. */
function HandoverCard({ handover, onClose }: { handover: Handover; onClose: () => void }) {
  const [copied, setCopied] = useState(false);
  const text = `Вход в кабинет менеджера: ${window.location.origin}/manager\nПочта: ${handover.email}\n`
    + `Временный пароль: ${handover.password}\nПри первом входе сайт попросит придумать свой пароль.`;

  async function copy() {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  }

  return (
    <div className="handover" role="status">
      <strong>Передайте {handover.name} данные для входа</strong>
      <pre>{text}</pre>
      <p className="muted small" style={{ margin: 0 }}>
        Пароль показывается только сейчас. Отправьте его лично (в Telegram или WhatsApp), не в общий чат.
      </p>
      <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
        <button type="button" className="btn btn-small" onClick={copy}>{copied ? 'Скопировано ✓' : 'Скопировать'}</button>
        <button type="button" className="btn btn-outline btn-small" onClick={onClose}>Готово</button>
      </div>
    </div>
  );
}

/** Смена своего пароля. required – первый вход по временному паролю: пока не сменит, дальше не пустим. */
export function ChangePasswordForm({ required, onDone, onCancel }: {
  required: boolean; onDone: () => void; onCancel?: () => void;
}) {
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [repeat, setRepeat] = useState('');
  const [problem, setProblem] = useState('');
  const [saving, setSaving] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (next.length < 8) {
      setProblem('Новый пароль – от 8 символов');
      return;
    }
    if (next !== repeat) {
      setProblem('Пароли не совпадают');
      return;
    }
    setSaving(true);
    setProblem('');
    try {
      await api.changePassword(current, next);
      onDone();
    } catch (e) {
      setProblem((e as Error).message);
      setSaving(false);
    }
  }

  return (
    <div className="login-card">
      <h1 className="h-page">{required ? 'Придумайте свой пароль' : 'Сменить пароль'}</h1>
      <p className="sublead">
        {required
          ? 'Вы вошли по временному паролю от администратора. Придумайте свой – его будете знать только вы.'
          : 'Не меньше 8 символов. Лучше несколько слов или буквы вместе с цифрами.'}
      </p>
      <form className="form" onSubmit={submit} noValidate>
        <div className="field">
          <label className="label" htmlFor="pw-current">{required ? 'Временный пароль' : 'Текущий пароль'}</label>
          <input id="pw-current" type="password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} />
        </div>
        <div className="field">
          <label className="label" htmlFor="pw-new">Новый пароль</label>
          <input id="pw-new" type="password" autoComplete="new-password" value={next} onChange={(e) => setNext(e.target.value)} />
        </div>
        <div className="field">
          <label className="label" htmlFor="pw-repeat">Повторите новый пароль</label>
          <input id="pw-repeat" type="password" autoComplete="new-password" value={repeat} onChange={(e) => setRepeat(e.target.value)} />
        </div>
        {problem && <p className="alert" role="alert">{problem}</p>}
        <button type="submit" className="btn btn-block" disabled={saving}>{saving ? 'Сохраняем…' : 'Сохранить пароль'}</button>
        {onCancel && <button type="button" className="btn btn-link" onClick={onCancel}>Отмена</button>}
      </form>
    </div>
  );
}
