// Чат с ИИ-помощником: плавающая кнопка в углу и окно переписки.
// Помощник подбирает туры по описанию обычными словами и показывает их карточками со ссылкой на бронь.
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { formatDay, formatSom, seatsWord } from '../lib/format';
import type { ChatMessage, TourSummary } from '../types';
import { Icon } from './Icon';

interface Bubble {
  role: 'user' | 'assistant';
  text: string;
  tours?: TourSummary[];
  aiPowered?: boolean;
  error?: boolean;
}

const MAX_HISTORY = 20; // столько сообщений принимает бэкенд
const MAX_LENGTH = 1000;
const EXAMPLES = ['Однодневный тур до 2000 сом', 'Нас трое, хотим в горы на пару дней', 'Тур в Узбекистан'];

/** Готовим историю для сервера: последние сообщения, и первым обязательно идёт вопрос клиента */
function toHistory(bubbles: Bubble[]): ChatMessage[] {
  const history = bubbles
    .filter((b) => !b.error)
    .map<ChatMessage>((b) => ({ role: b.role, content: b.text }))
    .slice(-MAX_HISTORY);
  while (history.length && history[0].role !== 'user') history.shift();
  return history;
}

export function AssistantWidget() {
  const [open, setOpen] = useState(false);
  const [bubbles, setBubbles] = useState<Bubble[]>([]);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const listRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  // Новые сообщения — прокручиваем чат вниз
  useEffect(() => {
    listRef.current?.scrollTo({ top: listRef.current.scrollHeight });
  }, [bubbles, sending]);

  useEffect(() => {
    if (open) inputRef.current?.focus();
  }, [open]);

  async function send(text: string) {
    const question = text.trim().slice(0, MAX_LENGTH);
    if (!question || sending) return;

    const next: Bubble[] = [...bubbles, { role: 'user', text: question }];
    setBubbles(next);
    setInput('');
    setSending(true);
    try {
      const response = await api.askAssistant(toHistory(next));
      setBubbles((b) => [...b, { role: 'assistant', text: response.reply, tours: response.tours, aiPowered: response.aiPowered }]);
    } catch (e) {
      setBubbles((b) => [...b, { role: 'assistant', text: (e as Error).message, error: true }]);
    } finally {
      setSending(false);
    }
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    send(input);
  }

  if (!open) {
    return (
      <button type="button" className="assistant-fab" onClick={() => setOpen(true)} aria-label="Открыть помощника по подбору туров">
        <Icon name="sparkle" size={20} />
        <span>Подобрать тур</span>
      </button>
    );
  }

  return (
    <section className="assistant" aria-label="Помощник по подбору туров">
      <header className="assistant-head">
        <span className="assistant-title"><Icon name="sparkle" size={18} /> Помощник Kettik</span>
        <button type="button" className="assistant-close" onClick={() => setOpen(false)} aria-label="Закрыть">
          <Icon name="close" size={18} />
        </button>
      </header>

      <div className="assistant-list" ref={listRef} aria-live="polite">
        <div className="bubble bot">
          Привет! Расскажите, какой отдых хотите: куда, на сколько дней, сколько вас и какой бюджет. Подберу туры со свободными местами.
        </div>
        {bubbles.length === 0 && (
          <div className="assistant-examples">
            {EXAMPLES.map((example) => (
              <button key={example} type="button" className="pill" onClick={() => send(example)}>{example}</button>
            ))}
          </div>
        )}

        {bubbles.map((b, i) => (
          <div key={i} className={`bubble-wrap ${b.role === 'user' ? 'me' : ''}`}>
            <div className={`bubble ${b.role === 'user' ? 'me' : 'bot'} ${b.error ? 'error' : ''}`}>{b.text}</div>
            {b.tours && b.tours.length > 0 && (
              <div className="assistant-tours">
                {b.tours.map((t) => (
                  <Link key={t.id} to={`/tours/${t.id}`} className="assistant-tour">
                    <span className="assistant-tour-name">{t.name}</span>
                    <span className="assistant-tour-meta">
                      {t.price ? formatSom(t.price) : 'Цена по запросу'}
                      {t.nextDeparture && t.nextAvailableSeats !== null &&
                        ` · ${formatDay(t.nextDeparture)}, ${seatsWord(t.nextAvailableSeats)}`}
                    </span>
                  </Link>
                ))}
              </div>
            )}
            {b.role === 'assistant' && b.aiPowered === false && !b.error && (
              <span className="assistant-note">Подбор по ключевым словам</span>
            )}
          </div>
        ))}
        {sending && <div className="bubble bot typing">Подбираю туры…</div>}
      </div>

      <form className="assistant-form" onSubmit={submit}>
        <input
          ref={inputRef}
          value={input}
          maxLength={MAX_LENGTH}
          onChange={(e) => setInput(e.target.value)}
          placeholder="Например: хочу на Иссык-Куль на выходные"
          aria-label="Сообщение помощнику"
        />
        <button type="submit" className="assistant-send" disabled={!input.trim() || sending} aria-label="Отправить">
          <Icon name="send" size={18} />
        </button>
      </form>
    </section>
  );
}
