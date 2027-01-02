import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { AppState, AppStateStatus } from 'react-native';
import {
  AppLockTimeout,
  DEFAULT_LOCK_TIMEOUT,
  getTimeoutDurationMs,
  isValidLockTimeout,
} from '../constants/security';
import { STORAGE_KEYS } from '../storage/keys';
import { storage } from '../storage/mmkv';
import { getBiometricStatus, promptBiometricAuth } from '../utils/authHelpers';
import {
  clearStoredPin,
  migrateLegacyPlainPin,
  savePinHash,
  verifyPinHash,
} from '../utils/pinStorage';
import { subscribeVaultRestored } from '../utils/vaultEvents';
import { SecurityLockOverlay } from '../components/SecurityLockOverlay';

interface AuthLockContextType {
  isLoaded: boolean;
  isLockEnabled: boolean;
  biometricEnabled: boolean;
  biometricAvailable: boolean;
  hasPin: boolean;
  lockTimeout: AppLockTimeout;
  isLocked: boolean;
  lockApp: () => void;
  unlockApp: () => void;
  suppressNextLock: () => void;
  enableWithPin: (pin: string, alsoEnableBiometric?: boolean) => Promise<void>;
  enableWithBiometric: () => Promise<boolean>;
  setBiometricEnabled: (enabled: boolean) => Promise<{ ok: boolean; error?: string }>;
  updatePin: (pin: string) => Promise<void>;
  removePin: () => Promise<{ ok: boolean; error?: string }>;
  setLockTimeout: (timeout: AppLockTimeout) => Promise<void>;
  disableLock: () => Promise<void>;
  verifyPin: (pin: string) => Promise<boolean>;
  verifyBiometric: (promptMessage: string) => Promise<boolean>;
  refreshBiometricStatus: () => Promise<void>;
}

const AuthLockContext = createContext<AuthLockContextType | undefined>(undefined);

interface AuthLockProviderProps {
  children: React.ReactNode;
  isAppReady?: boolean;
}

export const AuthLockProvider: React.FC<AuthLockProviderProps> = ({
  children,
  isAppReady = true,
}) => {
  const [isLoaded, setIsLoaded] = useState(false);
  const [isLockEnabled, setIsLockEnabled] = useState(false);
  const [biometricEnabled, setBiometricEnabledState] = useState(false);
  const [biometricAvailable, setBiometricAvailable] = useState(false);
  const [hasPin, setHasPin] = useState(false);
  const [lockTimeout, setLockTimeoutState] = useState<AppLockTimeout>(DEFAULT_LOCK_TIMEOUT);
  const [isLocked, setIsLocked] = useState(false);

  const lastBackgroundAtRef = useRef<number | null>(null);
  const isAuthenticatingRef = useRef(false);
  const suppressNextLockRef = useRef(false);
  const appStateRef = useRef<AppStateStatus>(AppState.currentState);

  const refreshBiometricStatus = useCallback(async () => {
    const status = await getBiometricStatus();
    setBiometricAvailable(status.available);
  }, []);

  const loadLockSettings = useCallback(async (lockIfEnabled: boolean) => {
    try {
      const [explicitRaw, bioRaw, timeoutRaw, pinExists, bioStatus] = await Promise.all([
        storage.getString(STORAGE_KEYS.APP_LOCK_ENABLED),
        storage.getString(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED),
        storage.getString(STORAGE_KEYS.APP_LOCK_TIMEOUT),
        migrateLegacyPlainPin(),
        getBiometricStatus(),
      ]);

      const timeout = isValidLockTimeout(timeoutRaw) ? timeoutRaw : DEFAULT_LOCK_TIMEOUT;
      const bioOn = bioRaw === 'true';

      const derivedEnabled =
        explicitRaw === 'true'
          ? true
          : explicitRaw === 'false'
          ? false
          : bioOn || pinExists;

      const usable = derivedEnabled && (pinExists || bioOn);

      setBiometricAvailable(bioStatus.available);
      setLockTimeoutState(timeout);
      setHasPin(pinExists);
      setBiometricEnabledState(usable ? bioOn : false);
      setIsLockEnabled(usable);

      if (lockIfEnabled) {
        setIsLocked(usable);
      } else if (!usable) {
        setIsLocked(false);
      }
    } catch {
      setIsLocked(false);
    } finally {
      setIsLoaded(true);
    }
  }, []);

  useEffect(() => {
    loadLockSettings(true);
    return subscribeVaultRestored(() => {
      loadLockSettings(false);
    });
  }, [loadLockSettings]);

  useEffect(() => {
    const handleAppStateChange = (nextState: AppStateStatus) => {
      const prevState = appStateRef.current;
      appStateRef.current = nextState;

      if (nextState === 'background' && isLockEnabled) {
        if (isAuthenticatingRef.current || suppressNextLockRef.current) {
          suppressNextLockRef.current = false;
          return;
        }
        lastBackgroundAtRef.current = Date.now();
        return;
      }

      if (nextState === 'active') {
        refreshBiometricStatus();

        if (isLockEnabled && lastBackgroundAtRef.current !== null) {
          const elapsed = Date.now() - lastBackgroundAtRef.current;
          lastBackgroundAtRef.current = null;
          const threshold = getTimeoutDurationMs(lockTimeout);
          if (threshold !== null && elapsed >= threshold) {
            setIsLocked(true);
          }
        }
      }
    };

    const sub = AppState.addEventListener('change', handleAppStateChange);
    return () => sub.remove();
  }, [isLockEnabled, lockTimeout, refreshBiometricStatus]);

  const lockApp = useCallback(() => {
    if (isLockEnabled) {
      lastBackgroundAtRef.current = null;
      setIsLocked(true);
    }
  }, [isLockEnabled]);

  const unlockApp = useCallback(() => {
    lastBackgroundAtRef.current = null;
    setIsLocked(false);
  }, []);

  const suppressNextLock = useCallback(() => {
    suppressNextLockRef.current = true;
  }, []);

  const verifyPin = useCallback(async (pin: string) => verifyPinHash(pin), []);

  const verifyBiometric = useCallback(
    async (promptMessage: string) => {
      isAuthenticatingRef.current = true;
      try {
        return await promptBiometricAuth({
          promptMessage,
          cancelLabel: 'Cancel',
          fallbackLabel: hasPin ? 'Use PIN' : 'Use device lock',
          disableDeviceFallback: hasPin,
        });
      } finally {
        isAuthenticatingRef.current = false;
      }
    },
    [hasPin]
  );

  const enableWithPin = useCallback(async (pin: string, alsoEnableBiometric = false) => {
    await savePinHash(pin);
    await storage.set(STORAGE_KEYS.APP_LOCK_ENABLED, 'true');
    setHasPin(true);
    setIsLockEnabled(true);
    setIsLocked(false);

    if (alsoEnableBiometric) {
      const bioStatus = await getBiometricStatus();
      setBiometricAvailable(bioStatus.available);
      if (bioStatus.available) {
        await storage.set(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED, 'true');
        setBiometricEnabledState(true);
        return;
      }
    }

    await storage.set(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED, 'false');
    setBiometricEnabledState(false);
  }, []);

  const enableWithBiometric = useCallback(async (): Promise<boolean> => {
    const bioStatus = await getBiometricStatus();
    setBiometricAvailable(bioStatus.available);
    if (!bioStatus.available) {
      return false;
    }

    isAuthenticatingRef.current = true;
    let ok = false;
    try {
      ok = await promptBiometricAuth({
        promptMessage: 'Confirm biometric to lock SubDebt',
        cancelLabel: 'Cancel',
        disableDeviceFallback: true,
      });
    } finally {
      isAuthenticatingRef.current = false;
    }

    if (!ok) return false;

    await storage.set(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED, 'true');
    await storage.set(STORAGE_KEYS.APP_LOCK_ENABLED, 'true');
    setBiometricEnabledState(true);
    setIsLockEnabled(true);
    setIsLocked(false);
    return true;
  }, []);

  const setBiometricEnabled = useCallback(
    async (enabled: boolean): Promise<{ ok: boolean; error?: string }> => {
      if (!enabled) {
        if (!hasPin) {
          return {
            ok: false,
            error: 'Set a 4-digit PIN first before turning off biometric unlock, or turn off App lock.',
          };
        }
        await storage.set(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED, 'false');
        setBiometricEnabledState(false);
        return { ok: true };
      }

      const bioStatus = await getBiometricStatus();
      setBiometricAvailable(bioStatus.available);
      if (!bioStatus.available) {
        return {
          ok: false,
          error: 'No fingerprint or face unlock is enrolled on this device.',
        };
      }

      isAuthenticatingRef.current = true;
      let verified = false;
      try {
        verified = await promptBiometricAuth({
          promptMessage: 'Confirm biometric unlock',
          cancelLabel: 'Cancel',
          disableDeviceFallback: true,
        });
      } finally {
        isAuthenticatingRef.current = false;
      }

      if (!verified) {
        return { ok: false };
      }

      await storage.set(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED, 'true');
      await storage.set(STORAGE_KEYS.APP_LOCK_ENABLED, 'true');
      setBiometricEnabledState(true);
      setIsLockEnabled(true);
      return { ok: true };
    },
    [hasPin]
  );

  const updatePin = useCallback(async (pin: string) => {
    await savePinHash(pin);
    await storage.set(STORAGE_KEYS.APP_LOCK_ENABLED, 'true');
    setHasPin(true);
    setIsLockEnabled(true);
  }, []);

  const removePin = useCallback(async (): Promise<{ ok: boolean; error?: string }> => {
    if (!biometricEnabled || !biometricAvailable) {
      return {
        ok: false,
        error: 'Enable biometric unlock first before removing your PIN, or turn off App lock.',
      };
    }
    await clearStoredPin();
    setHasPin(false);
    return { ok: true };
  }, [biometricAvailable, biometricEnabled]);

  const setLockTimeout = useCallback(async (timeout: AppLockTimeout) => {
    setLockTimeoutState(timeout);
    await storage.set(STORAGE_KEYS.APP_LOCK_TIMEOUT, timeout);
  }, []);

  const disableLock = useCallback(async () => {
    await Promise.all([
      storage.set(STORAGE_KEYS.APP_LOCK_ENABLED, 'false'),
      storage.set(STORAGE_KEYS.IS_BIOMETRIC_AUTH_ENABLED, 'false'),
      clearStoredPin(),
    ]);
    lastBackgroundAtRef.current = null;
    setIsLockEnabled(false);
    setBiometricEnabledState(false);
    setHasPin(false);
    setIsLocked(false);
  }, []);

  const value = useMemo(
    () => ({
      isLoaded,
      isLockEnabled,
      biometricEnabled,
      biometricAvailable,
      hasPin,
      lockTimeout,
      isLocked,
      lockApp,
      unlockApp,
      suppressNextLock,
      enableWithPin,
      enableWithBiometric,
      setBiometricEnabled,
      updatePin,
      removePin,
      setLockTimeout,
      disableLock,
      verifyPin,
      verifyBiometric,
      refreshBiometricStatus,
    }),
    [
      biometricAvailable,
      biometricEnabled,
      disableLock,
      enableWithBiometric,
      enableWithPin,
      hasPin,
      isLoaded,
      isLockEnabled,
      isLocked,
      lockApp,
      lockTimeout,
      refreshBiometricStatus,
      removePin,
      setBiometricEnabled,
      setLockTimeout,
      suppressNextLock,
      unlockApp,
      updatePin,
      verifyBiometric,
      verifyPin,
    ]
  );

  const showOverlay = isLoaded && isAppReady && isLockEnabled && isLocked;

  return (
    <AuthLockContext.Provider value={value}>
      {children}
      <SecurityLockOverlay
        visible={showOverlay}
        hasPin={hasPin}
        allowBiometric={biometricEnabled}
        biometricAvailable={biometricAvailable}
        onVerifyPin={verifyPin}
        onRequestBiometric={() => verifyBiometric('Unlock SubDebt')}
        onUnlockSuccess={unlockApp}
      />
    </AuthLockContext.Provider>
  );
};

export const useAuthLock = () => {
  const ctx = useContext(AuthLockContext);
  if (!ctx) throw new Error('useAuthLock must be used within AuthLockProvider');
  return ctx;
};
