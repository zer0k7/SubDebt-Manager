import { useState, useEffect, useCallback } from 'react';
import * as Crypto from 'expo-crypto';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { WalletItem } from '../constants/wallet';
import { subscribeVaultRestored } from '../utils/vaultEvents';
import { sealWalletItems, unsealWalletItems } from '../utils/walletSecurity';
import { deleteWalletPhotoFile } from '../utils/walletPhotos';
import { detectCardNetwork } from '../utils/walletHelpers';

export type CreateWalletItemInput = Omit<WalletItem, 'id' | 'createdAt' | 'updatedAt'>;

export function useWallet() {
  const [items, setItems] = useState<WalletItem[]>([]);
  const [isLoaded, setIsLoaded] = useState(false);

  const loadItems = useCallback(async () => {
    try {
      const raw = await storage.getString(STORAGE_KEYS.WALLET_ITEMS);
      if (raw) {
        const parsed = JSON.parse(raw);
        if (Array.isArray(parsed)) {
          const unsealed = await unsealWalletItems(parsed);
          setItems(unsealed);
        } else {
          setItems([]);
        }
      } else {
        setItems([]);
      }
    } catch {
      setItems([]);
    } finally {
      setIsLoaded(true);
    }
  }, []);

  useEffect(() => {
    loadItems();
    const unsub = subscribeVaultRestored(() => {
      loadItems();
    });
    return unsub;
  }, [loadItems]);

  const persistItems = useCallback(async (nextItems: WalletItem[]) => {
    setItems(nextItems);
    const sealed = await sealWalletItems(nextItems);
    await storage.set(STORAGE_KEYS.WALLET_ITEMS, JSON.stringify(sealed));
  }, []);

  const addItem = useCallback(
    async (input: CreateWalletItemInput): Promise<WalletItem> => {
      const now = new Date().toISOString();
      const detectedNetwork =
        input.network || (input.cardNumber ? detectCardNetwork(input.cardNumber) : undefined);

      const newItem: WalletItem = {
        ...input,
        id: Crypto.randomUUID(),
        label: input.label.trim(),
        issuerName: input.issuerName.trim(),
        holderName: input.holderName?.trim() || undefined,
        network: detectedNetwork,
        cardNumber: input.cardNumber?.trim() || undefined,
        expiryDate: input.expiryDate?.trim() || undefined,
        cvv: input.cvv?.trim() || undefined,
        atmPin: input.atmPin?.trim() || undefined,
        secondarySecretLabel: input.secondarySecretLabel?.trim() || undefined,
        secondarySecret: input.secondarySecret?.trim() || undefined,
        creditLimit: input.creditLimit?.trim() || undefined,
        statementDay: input.statementDay?.trim() || undefined,
        notes: input.notes?.trim() || undefined,
        customFields: input.customFields?.filter((f) => f.label.trim() && f.value.trim()),
        createdAt: now,
        updatedAt: now,
      };

      await persistItems([newItem, ...items]);
      return newItem;
    },
    [items, persistItems]
  );

  const editItem = useCallback(
    async (id: string, updates: Partial<CreateWalletItemInput>): Promise<WalletItem | null> => {
      const existing = items.find((i) => i.id === id);
      if (!existing) return null;

      if (updates.frontImageUri !== existing.frontImageUri && existing.frontImageUri) {
        await deleteWalletPhotoFile(existing.frontImageUri);
      }
      if (updates.backImageUri !== existing.backImageUri && existing.backImageUri) {
        await deleteWalletPhotoFile(existing.backImageUri);
      }

      const nextNumber = updates.cardNumber !== undefined ? updates.cardNumber : existing.cardNumber;
      const resolvedNetwork =
        updates.network !== undefined
          ? updates.network
          : nextNumber
          ? detectCardNetwork(nextNumber)
          : existing.network;

      const updated: WalletItem = {
        ...existing,
        ...updates,
        label: updates.label !== undefined ? updates.label.trim() : existing.label,
        issuerName: updates.issuerName !== undefined ? updates.issuerName.trim() : existing.issuerName,
        holderName: updates.holderName !== undefined ? updates.holderName?.trim() || undefined : existing.holderName,
        network: resolvedNetwork,
        cardNumber: nextNumber?.trim() || undefined,
        expiryDate: updates.expiryDate !== undefined ? updates.expiryDate?.trim() || undefined : existing.expiryDate,
        cvv: updates.cvv !== undefined ? updates.cvv?.trim() || undefined : existing.cvv,
        atmPin: updates.atmPin !== undefined ? updates.atmPin?.trim() || undefined : existing.atmPin,
        secondarySecretLabel:
          updates.secondarySecretLabel !== undefined
            ? updates.secondarySecretLabel?.trim() || undefined
            : existing.secondarySecretLabel,
        secondarySecret:
          updates.secondarySecret !== undefined
            ? updates.secondarySecret?.trim() || undefined
            : existing.secondarySecret,
        creditLimit:
          updates.creditLimit !== undefined ? updates.creditLimit?.trim() || undefined : existing.creditLimit,
        statementDay:
          updates.statementDay !== undefined ? updates.statementDay?.trim() || undefined : existing.statementDay,
        notes: updates.notes !== undefined ? updates.notes?.trim() || undefined : existing.notes,
        customFields:
          updates.customFields !== undefined
            ? updates.customFields.filter((f) => f.label.trim() && f.value.trim())
            : existing.customFields,
        updatedAt: new Date().toISOString(),
      };

      const nextItems = items.map((item) => (item.id === id ? updated : item));
      await persistItems(nextItems);
      return updated;
    },
    [items, persistItems]
  );

  const deleteItem = useCallback(
    async (id: string) => {
      const target = items.find((i) => i.id === id);
      if (target) {
        await deleteWalletPhotoFile(target.frontImageUri);
        await deleteWalletPhotoFile(target.backImageUri);
      }
      const nextItems = items.filter((i) => i.id !== id);
      await persistItems(nextItems);
    },
    [items, persistItems]
  );

  return {
    items,
    isLoaded,
    refresh: loadItems,
    addItem,
    editItem,
    deleteItem,
  };
}
