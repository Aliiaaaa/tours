// Готовые сообщения клиенту в WhatsApp: менеджер выбирает шаблон – открывается чат с уже набранным текстом.
// Текст можно поправить перед отправкой прямо в WhatsApp.
import type { Booking } from '../types';
import { formatDay, formatDeadline, formatSom, onlyDigits } from './format';

export interface MessageTemplate {
  id: string;
  label: string;
  text: string;
}

const firstName = (b: Booking) => b.customerName.trim().split(/\s+/)[0] || '';

/** Какие шаблоны подходят к брони сейчас. paymentDetails – реквизиты (пусто, если админ их не задал). */
export function templatesFor(b: Booking, paymentDetails: string): MessageTemplate[] {
  const hello = `Здравствуйте, ${firstName(b)}!`;
  const what = `«${b.tourName}», ${formatDay(b.departureDate)} (${b.people} чел.)`;
  const left = b.totalPrice - b.paidAmount;
  const toPay = b.paidAmount === 0 && b.paymentPlan === 'PREPAYMENT'
    ? `предоплату от ${formatSom(b.minimumPayment)}`
    : formatSom(left);
  const details = paymentDetails || '[реквизиты]';
  const deadline = b.paymentDeadline ? ` до ${formatDeadline(b.paymentDeadline)}` : '';
  const active = b.status === 'NEW' || b.status === 'CONFIRMED' || b.status === 'PREPAID' || b.status === 'PAID';

  const list: MessageTemplate[] = [];
  if (active) {
    list.push({
      id: 'confirm', label: 'Подтверждение брони',
      text: `${hello} Это Kettik. Ваша бронь №${b.id} на тур ${what} подтверждена. Сумма: ${formatSom(b.totalPrice)}. `
        + 'Если будут вопросы – пишите сюда, мы на связи.',
    });
  }
  if (active && left > 0) {
    list.push({
      id: 'pay', label: 'Реквизиты для оплаты',
      text: `${hello} Бронь №${b.id}: тур ${what}. Чтобы сохранить места, внесите ${toPay}${deadline}.\n`
        + `Реквизиты: ${details}\nПосле оплаты, пожалуйста, пришлите сюда чек.`,
    });
  }
  if ((b.status === 'NEW' || b.status === 'CONFIRMED') && b.paymentDeadline) {
    list.push({
      id: 'remind', label: 'Напоминание об оплате',
      text: `${hello} Напоминаем про бронь №${b.id} на тур ${what}. Оплата ещё не поступила – без неё бронь `
        + `отменится${deadline}. Реквизиты: ${details}`,
    });
  }
  if (b.status === 'PREPAID' || b.status === 'PAID') {
    list.push({
      id: 'thanks', label: 'Оплата получена',
      text: b.status === 'PAID'
        ? `${hello} Оплату по брони №${b.id} получили, спасибо! Тур ${what} полностью оплачен. Накануне выезда напишем время и место сбора.`
        : `${hello} Предоплату ${formatSom(b.paidAmount)} по брони №${b.id} получили, спасибо! Осталось доплатить ${formatSom(left)} до выезда.`,
    });
  }
  list.push({ id: 'empty', label: 'Без шаблона', text: `${hello} ` });
  return list;
}

/** Ссылка, которая открывает WhatsApp с этим клиентом и готовым текстом. */
export function whatsappLink(phone: string, text: string): string {
  return `https://wa.me/${onlyDigits(phone)}?text=${encodeURIComponent(text)}`;
}
