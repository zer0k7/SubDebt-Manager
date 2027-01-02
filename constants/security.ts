export type AppLockTimeout = 'immediate' | '1m' | '5m' | '15m' | '30m' | 'restart';

export interface LockTimeoutOption {
  value: AppLockTimeout;
  label: string;
  ms: number | null;
}

export const LOCK_TIMEOUT_OPTIONS: readonly LockTimeoutOption[] = [
  { value: 'immediate', label: 'Immediately', ms: 0 },
  { value: '1m', label: '1 min', ms: 60_000 },
  { value: '5m', label: '5 min', ms: 300_000 },
  { value: '15m', label: '15 min', ms: 900_000 },
  { value: '30m', label: '30 min', ms: 1_800_000 },
  { value: 'restart', label: 'On restart', ms: null },
];

export const DEFAULT_LOCK_TIMEOUT: AppLockTimeout = '1m';
export const PIN_LENGTH = 4;
export const MAX_PIN_ATTEMPTS = 5;
export const PIN_COOLDOWN_MS = 30_000;

export function getTimeoutDurationMs(timeout: AppLockTimeout): number | null {
  const match = LOCK_TIMEOUT_OPTIONS.find((item) => item.value === timeout);
  return match ? match.ms : 60_000;
}

export function isValidLockTimeout(raw: string | null | undefined): raw is AppLockTimeout {
  return LOCK_TIMEOUT_OPTIONS.some((item) => item.value === raw);
}

export function getTimeoutLabel(timeout: AppLockTimeout): string {
  const match = LOCK_TIMEOUT_OPTIONS.find((item) => item.value === timeout);
  return match ? match.label : '1 min';
}
