type VaultListener = () => void;

const listeners = new Set<VaultListener>();

export const subscribeVaultRestored = (listener: VaultListener): (() => void) => {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
};

export const emitVaultRestored = (): void => {
  listeners.forEach((listener) => {
    try {
      listener();
    } catch {}
  });
};
