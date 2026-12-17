import { CardNetwork, WalletItem, getWalletCategoryMeta } from '../constants/wallet';

export const detectCardNetwork = (rawNumber: string): CardNetwork => {
  const digits = rawNumber.replace(/\D/g, '');
  if (!digits) return 'other';
  if (/^(60|6521|6522|508|81|82|353|356)/.test(digits)) return 'rupay';
  if (/^4/.test(digits)) return 'visa';
  if (/^3[47]/.test(digits)) return 'amex';
  if (/^(5[1-5]|222[1-9]|22[3-9]|2[3-6]|27[01]|2720)/.test(digits)) return 'mastercard';
  if (/^(6011|64[4-9]|65)/.test(digits)) return 'discover';
  if (/^3(0[0-5]|[68])/.test(digits)) return 'diners';
  if (/^62/.test(digits)) return 'unionpay';
  return 'other';
};

export const formatCardNumberDisplay = (raw: string, network?: CardNetwork): string => {
  if (!raw) return '';
  const digits = raw.replace(/\s+/g, '');
  if (!/^\d+$/.test(digits)) return raw;
  if (network === 'amex' && digits.length <= 15) {
    const p1 = digits.slice(0, 4);
    const p2 = digits.slice(4, 10);
    const p3 = digits.slice(10, 15);
    return [p1, p2, p3].filter(Boolean).join(' ');
  }
  return digits.replace(/(.{4})/g, '$1 ').trim();
};

export const maskCardOrIdValue = (raw: string, isPaymentCard: boolean, network?: CardNetwork): string => {
  if (!raw) return '';
  const cleaned = raw.trim();
  const alnum = cleaned.replace(/\s+/g, '');
  if (alnum.length <= 4) {
    return isPaymentCard ? `•••• ${alnum}` : alnum;
  }
  const last4 = alnum.slice(-4);
  if (isPaymentCard) {
    if (network === 'amex') {
      return `•••• •••••• •${last4}`;
    }
    return `•••• •••• •••• ${last4}`;
  }
  const prefixLen = Math.min(8, Math.max(4, alnum.length - 4));
  return `${'•'.repeat(prefixLen)} ${last4}`;
};

export const formatExpiryInput = (value: string): string => {
  const digits = value.replace(/\D/g, '').slice(0, 4);
  if (digits.length <= 2) return digits;
  return `${digits.slice(0, 2)}/${digits.slice(2)}`;
};

export const getLastFourDigits = (raw?: string): string => {
  if (!raw) return '';
  const clean = raw.replace(/\s+/g, '');
  return clean.length >= 4 ? clean.slice(-4) : clean;
};

export const buildWalletShareText = (
  item: WalletItem,
  includeFullNumber: boolean,
  includeSecrets: boolean = false
): string => {
  const meta = getWalletCategoryMeta(item.category);
  const lines: string[] = [
    `${item.label} (${meta.label})`,
    `Issuer: ${item.issuerName}`,
  ];

  if (item.holderName) {
    lines.push(`Holder: ${item.holderName}`);
  }

  if (item.cardNumber) {
    const numValue =
      includeFullNumber || includeSecrets
        ? formatCardNumberDisplay(item.cardNumber, item.network)
        : maskCardOrIdValue(item.cardNumber, meta.isPaymentCard, item.network);
    lines.push(`${meta.numberLabel}: ${numValue}`);
  }

  if (item.network && item.network !== 'other') {
    lines.push(`Network: ${item.network.toUpperCase()}`);
  }

  if (item.expiryDate) {
    lines.push(`Valid Thru: ${item.expiryDate}`);
  }

  if (includeSecrets) {
    if (item.cvv) {
      lines.push(`CVV / CVC: ${item.cvv}`);
    }
    if (item.atmPin) {
      lines.push(`ATM PIN: ${item.atmPin}`);
    }
    if (item.secondarySecret) {
      lines.push(`${item.secondarySecretLabel || 'Passcode / PIN'}: ${item.secondarySecret}`);
    }
  }

  if (item.creditLimit) {
    lines.push(`Limit: ${item.creditLimit}`);
  }

  if (item.statementDay) {
    lines.push(`Statement Day: ${item.statementDay}`);
  }

  if (item.customFields && item.customFields.length > 0) {
    for (const field of item.customFields) {
      if (field.label && field.value && (!field.sensitive || includeSecrets)) {
        lines.push(`${field.label}: ${field.value}`);
      }
    }
  }

  if (item.notes) {
    lines.push(`Notes: ${item.notes}`);
  }

  return lines.join('\n');
};
