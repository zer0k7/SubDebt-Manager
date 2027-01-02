import { brandKeys, IconKey, subscriptionBrands } from '../constants/subscriptionIconMap';
import { avatarColors } from '../constants/colors';

export type { IconKey };

export type SubscriptionIconResult =
  | { type: 'brand'; iconKey: IconKey; color?: undefined }
  | { type: 'fallback'; letter: string; color: string };

function normalize(value: string) {
  return value.toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
}

const aliases = brandKeys.flatMap(key => {
  const names = new Set([key, ...subscriptionBrands[key]].map(normalize));
  return Array.from(names, name => ({ key, name }));
}).sort((a, b) => b.name.length - a.name.length);

export function isIconKey(value: unknown): value is IconKey {
  return typeof value === 'string' && Object.prototype.hasOwnProperty.call(subscriptionBrands, value);
}

export function getIconKeyFromName(name: string): IconKey | undefined {
  if (!name || typeof name !== 'string') return;
  const normalized = normalize(name);
  if (isIconKey(normalized)) return normalized;
  const words = ` ${normalized} `;
  return aliases.find(alias => words.includes(` ${alias.name} `))?.key;
}

export function searchBrands(query: string): IconKey[] {
  const term = normalize(query).replace(/ /g, '');
  if (!term) return brandKeys;
  const matches = new Set(aliases.filter(alias => alias.name.replace(/ /g, '').includes(term)).map(alias => alias.key));
  return brandKeys.filter(key => matches.has(key));
}

export function getSubscriptionIcon(name: string, selectedKey?: string): SubscriptionIconResult {
  const iconKey = isIconKey(selectedKey) ? selectedKey : getIconKeyFromName(name);
  if (iconKey) return { type: 'brand', iconKey };

  const label = typeof name === 'string' ? name.trim() : '';
  const hash = Array.from(label.toLowerCase()).reduce((sum, char) => sum + char.charCodeAt(0), 0);
  return {
    type: 'fallback',
    letter: Array.from(label)[0]?.toUpperCase() || '?',
    color: avatarColors[hash % avatarColors.length],
  };
}
