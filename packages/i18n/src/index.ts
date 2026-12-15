import en from './locales/en.json' with { type: 'json' };
import uzLatn from './locales/uz-Latn.json' with { type: 'json' };
import uzCyrl from './locales/uz-Cyrl.json' with { type: 'json' };
import ru from './locales/ru.json' with { type: 'json' };

export type Locale = 'en' | 'uz-Latn' | 'uz-Cyrl' | 'ru';
export type TranslationKey = keyof typeof en;

export interface LocaleMeta {
  code: Locale;
  nativeName: string;
  dir: 'ltr' | 'rtl';
}

export const SUPPORTED_LOCALES: LocaleMeta[] = [
  { code: 'uz-Latn', nativeName: 'Oʻzbekcha', dir: 'ltr' },
  { code: 'uz-Cyrl', nativeName: 'Ўзбекча', dir: 'ltr' },
  { code: 'ru', nativeName: 'Русский', dir: 'ltr' },
  { code: 'en', nativeName: 'English', dir: 'ltr' }
];

const DICTS: Record<Locale, Record<TranslationKey, string>> = {
  en,
  'uz-Latn': uzLatn,
  'uz-Cyrl': uzCyrl,
  ru
};

export function normalizeLocale(input?: string | null): Locale {
  if (!input) return 'en';
  if (input in DICTS) return input as Locale;
  const lower = input.toLowerCase();
  if (lower.startsWith('uz-cyrl') || lower === 'uz_cyrl') return 'uz-Cyrl';
  if (lower.startsWith('uz')) return 'uz-Latn';
  if (lower.startsWith('ru')) return 'ru';
  return 'en';
}

export function t(locale: Locale, key: TranslationKey): string {
  return DICTS[locale]?.[key] ?? en[key] ?? key;
}

export function getDictionary(locale: Locale): Record<TranslationKey, string> {
  return DICTS[locale] ?? en;
}
