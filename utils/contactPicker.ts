import { Platform } from 'react-native';
import * as Contacts from 'expo-contacts';

export interface PickedContact {
  name: string;
  phoneNumber?: string;
}

export type PickContactResult =
  | { status: 'selected'; contact: PickedContact }
  | { status: 'cancelled' }
  | { status: 'denied'; message: string }
  | { status: 'unsupported'; message: string }
  | { status: 'error'; message: string };

const cleanPhone = (raw?: string): string | undefined => {
  if (!raw) return undefined;
  const trimmed = raw.replace(/\s+/g, ' ').trim();
  return trimmed.length > 0 ? trimmed : undefined;
};

const extractContactName = (contact: Contacts.ExistingContact): string => {
  if (contact.name && contact.name.trim()) {
    return contact.name.trim();
  }
  const joined = [contact.firstName, contact.middleName, contact.lastName]
    .filter((part): part is string => Boolean(part && part.trim()))
    .join(' ')
    .trim();
  if (joined) {
    return joined;
  }
  if (contact.company && contact.company.trim()) {
    return contact.company.trim();
  }
  return '';
};

export const pickDeviceContact = async (): Promise<PickContactResult> => {
  if (Platform.OS === 'web') {
    return {
      status: 'unsupported',
      message: 'Phonebook picker is available on Android and iOS devices.',
    };
  }

  try {
    if (Platform.OS === 'android') {
      const permission = await Contacts.requestPermissionsAsync();
      if (!permission.granted) {
        return {
          status: 'denied',
          message: permission.canAskAgain
            ? 'Contacts permission is needed to pick from your phonebook.'
            : 'Contacts permission is blocked. Enable it in Android Settings or enter manually.',
        };
      }
    }

    const picked = await Contacts.presentContactPickerAsync();
    if (!picked) {
      return { status: 'cancelled' };
    }

    const primaryPhone =
      cleanPhone(picked.phoneNumbers?.find((p) => p.isPrimary)?.number) ||
      cleanPhone(picked.phoneNumbers?.[0]?.number);

    const name = extractContactName(picked) || primaryPhone || '';
    if (!name) {
      return {
        status: 'error',
        message: 'Selected contact has no name or phone number.',
      };
    }

    return {
      status: 'selected',
      contact: {
        name,
        phoneNumber: primaryPhone,
      },
    };
  } catch {
    return {
      status: 'error',
      message: 'Unable to open phonebook right now. You can enter the contact manually.',
    };
  }
};
