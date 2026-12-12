import { useState, type FormEvent } from 'react';
import { bookingsWord, initialsOf } from '../lib/format';
import { useGuest } from '../store/GuestContext';

export function ProfilePage() {
  const guest = useGuest();
  const [name, setName] = useState(guest.name);
  const [phone, setPhone] = useState(guest.phone);
  const [saved, setSaved] = useState(false);

  function submit(event: FormEvent) {
    event.preventDefault();
    guest.saveProfile(name.trim(), phone.trim());
    setSaved(true);
  }

  return (
    <div className="page slim">
      <h1 className="h-page">Профиль</h1>
      <p className="sublead">Эти данные подставятся при бронировании.</p>

      <div className="profile-card">
        <span className="avatar big">{initialsOf(guest.name)}</span>
        <span style={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
          <span style={{ fontSize: 18, fontWeight: 700 }}>{guest.name.trim() || 'Гость'}</span>
          <span className="muted" style={{ fontSize: 14 }}>
            {bookingsWord(guest.bookings.length)} · {guest.favs.length} в избранном
          </span>
        </span>
      </div>

      <form className="form" onSubmit={submit} noValidate>
        <div className="field">
          <label htmlFor="p-name" className="label">Имя и фамилия</label>
          <input id="p-name" autoComplete="name" placeholder="Как к вам обращаться" value={name}
            onChange={(e) => { setName(e.target.value); setSaved(false); }} />
        </div>
        <div className="field">
          <label htmlFor="p-phone" className="label">Телефон (WhatsApp)</label>
          <input id="p-phone" type="tel" autoComplete="tel" placeholder="+996 ___ ___ ___" value={phone}
            onChange={(e) => { setPhone(e.target.value); setSaved(false); }} />
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
          <button type="submit" className="btn">Сохранить</button>
          {saved && <span className="saved" role="status">Сохранено</span>}
        </div>
      </form>
    </div>
  );
}
