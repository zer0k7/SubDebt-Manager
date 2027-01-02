import * as LocalAuthentication from 'expo-local-authentication';

export interface BiometricStatus {
  hasHardware: boolean;
  isEnrolled: boolean;
  available: boolean;
}

export async function getBiometricStatus(): Promise<BiometricStatus> {
  try {
    const [hasHardware, isEnrolled] = await Promise.all([
      LocalAuthentication.hasHardwareAsync(),
      LocalAuthentication.isEnrolledAsync(),
    ]);
    return {
      hasHardware,
      isEnrolled,
      available: hasHardware && isEnrolled,
    };
  } catch {
    return { hasHardware: false, isEnrolled: false, available: false };
  }
}

export async function hasBiometrics(): Promise<boolean> {
  const status = await getBiometricStatus();
  return status.available;
}

export async function promptBiometricAuth(options: {
  promptMessage: string;
  cancelLabel?: string;
  fallbackLabel?: string;
  disableDeviceFallback?: boolean;
}): Promise<boolean> {
  try {
    const status = await getBiometricStatus();
    if (!status.available && options.disableDeviceFallback) {
      return false;
    }
    const result = await LocalAuthentication.authenticateAsync({
      promptMessage: options.promptMessage,
      cancelLabel: options.cancelLabel || 'Cancel',
      fallbackLabel: options.fallbackLabel || 'Use PIN',
      disableDeviceFallback: options.disableDeviceFallback ?? false,
    });
    return result.success;
  } catch {
    return false;
  }
}
