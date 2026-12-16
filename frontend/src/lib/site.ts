// Название и контакты сайта – в одном месте. Чтобы переименовать сайт или сменить номер, правь только этот файл.
export const SITE = {
  /** Название-логотип. Временное, пока нет разрешения использовать настоящий бренд */
  name: 'TourKG',
  city: 'Бишкек',
  /** Номер WhatsApp: цифрами для ссылки и красиво для текста */
  whatsappDigits: '996501180605',
  whatsappDisplay: '+996 501 180 605',
  /** ИИ-помощник «Подобрать тур». Пока выключен */
  assistantEnabled: false
};

/** Ссылка «написать в WhatsApp», можно сразу с готовым текстом сообщения */
export function whatsappUrl(text?: string): string {
  return `https://wa.me/${SITE.whatsappDigits}${text ? `?text=${encodeURIComponent(text)}` : ''}`;
}
