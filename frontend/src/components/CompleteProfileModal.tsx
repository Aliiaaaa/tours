// «Почти готово»: после входа через Google или Telegram просим ФИО и номер WhatsApp.
// Google не даёт номер, а Telegram часто даёт только имя. Без ФИО и номера менеджер не оформит бронь.
// Окно можно закрыть – тогда спросим снова в следующий раз (и при оформлении брони поля всё равно обязательны).
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { api } from '../api/client';
import type { Account } from '../types';
import { Icon } from './Icon';

const DISMISS_KEY = 'kettik.profileAsked';

/** Окно уже закрывали в этой вкладке – не надоедаем до следующего захода на сайт */
export function profileDismissed(accountId: number): boolean {
  try {
    return sessionStorage.getItem(DISMISS_KEY) === String(accountId);
  } catch {
    return false;
  }
}

function dismiss(accountId: number) {
  try {
    sessionStorage.setItem(DISMISS_KEY, String(accountId));
  } catch {
    // хранилище недоступно – просто закроем окно
  }
}

export function CompleteProfileModal({ account, onSaved, onClose }: {
  account: Account;
  onSaved: (account: Account) => void;
  onClose: () => void;
}) {
  const [name, setName] = useState(account.name ?? '');
  const [phone, setPhone] = useState(account.phone ?? '+996 ');
  const [errors, setErrors] = useState<{ name?: string; phone?: string }>({});
  const [serverError, setServerError] = useState('');
  const [saving, setSaving] = useState(false);
  const dialogRef = useRef<HTMLDivElement>(null);
  const closeRef = useRef(onClose);
  closeRef.current = onClose;

  function close() {
    dismiss(account.id);
    closeRef.current();
  }

  useEffect(() => {
    dialogRef.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        dismiss(account.id);
        closeRef.current();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [account.id]);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setServerError('');
    const found: typeof errors = {};
    if (name.trim().split(/\s+/).filter(Boolean).length < 2) found.name = 'Укажите хотя бы фамилию и имя';
    if (!account.phoneVerified && phone.replace(/\D/g, '').length < 9) found.phone = 'Укажите номер полностью';
    setErrors(found);
    if (found.name || found.phone) return;
    setSaving(true);
    try {
      const patch: { name: string; phone?: string } = { name: name.trim() };
      if (!account.phoneVerified) patch.phone = phone.trim();
      const saved = await api.updateAccount(patch);
      onSaved(saved);
      closeRef.current();
    } catch (e) {
      setServerError((e as Error).message);
      setSaving(false);
    }
  }

  return (
    <div className="modal-backdrop" onMouseDown={(e) => e.target === e.currentTarget && close()}>
      <div className="modal login-modal" role="dialog" aria-modal="true" aria-labelledby="profile-title" tabIndex={-1} ref={dialogRef}>
        <button type="button" className="modal-close" aria-label="Закрыть" onClick={close}><Icon name="close" /></button>
        <h2 id="profile-title">Почти готово</h2>
        <p className="muted" style={{ margin: 0 }}>
          Укажите ФИО и номер WhatsApp – без них менеджер не сможет оформить бронь и связаться с вами.
        </p>
        <form className="form" onSubmit={submit} noValidate>
          <div className="field">
            <label className="label" htmlFor="cp-name">ФИО</label>
            <input id="cp-name" autoComplete="name" placeholder="Садыкова Айгерим Бакытовна" value={name}
              onChange={(e) => setName(e.target.value)} className={errors.name ? 'invalid' : ''} aria-invalid={!!errors.name} />
            <span className="error">{errors.name ?? ''}</span>
          </div>
          <div className="field">
            <label className="label" htmlFor="cp-phone">Номер WhatsApp</label>
            <input id="cp-phone" type="tel" autoComplete="tel" value={phone} disabled={account.phoneVerified}
              onChange={(e) => setPhone(e.target.value)} className={errors.phone ? 'invalid' : ''} aria-invalid={!!errors.phone} />
            <span className={errors.phone ? 'error' : 'muted small'}>
              {errors.phone ?? (account.phoneVerified ? 'Номер подтверждён через Telegram. Если WhatsApp на другом номере – напишите менеджеру.' : '')}
            </span>
          </div>
          {serverError && <p className="alert" role="alert">{serverError}</p>}
          <button type="submit" className="btn" disabled={saving}>{saving ? 'Сохраняем…' : 'Сохранить и продолжить'}</button>
        </form>
        <p className="muted small" style={{ margin: 0, textAlign: 'center' }}>
          Можно заполнить позже – при бронировании спросим снова.
        </p>
      </div>
    </div>
  );
}
