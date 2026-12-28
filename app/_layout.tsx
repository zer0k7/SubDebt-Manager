import React, { useEffect, useState, useRef } from 'react';
import { View, StyleSheet, Text, ActivityIndicator, Animated, Image, TouchableOpacity, AppState } from 'react-native';
import { Stack, useRouter } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { hydrateStorage } from '../storage/mmkv';
import { storage } from '../storage/mmkv';
import { STORAGE_KEYS } from '../storage/keys';
import { Ionicons } from '@expo/vector-icons';

SplashScreen.preventAutoHideAsync();

import { StatusBar } from 'expo-status-bar';
import { ThemeProvider, useTheme } from '../hooks/useTheme';
import { AuthLockProvider } from '../context/AuthLockContext';
import * as Notifications from 'expo-notifications';
import { initNotificationSystem, syncNotifications } from '../utils/notificationHelpers';
import { resolveNotificationTap } from '../utils/notificationRouting';
import { authenticate } from '../utils/authHelpers';
import { checkForUpdate, UpdateInfo } from '../utils/updateChecker';
import { checkAndRunScheduledSnapshot } from '../utils/vaultSnapshots';
import { registerDailyBackupBackgroundTask } from '../utils/backgroundBackupTask';
import { UpdatePrompt } from '../components/UpdatePrompt';
import { PrivacyScreenShield } from '../components/PrivacyScreenShield';
import { initTelemetry, logEvent } from '../utils/telemetry';

function AppLayout() {
  const { colors, isDark } = useTheme();
  const [isAuthenticated, setIsAuthenticated] = useState(false);
  const [initialAuthDone, setInitialAuthDone] = useState(false);
  const [showLockOverlay, setShowLockOverlay] = useState(false);
  const [updateInfo, setUpdateInfo] = useState<UpdateInfo | null>(null);
  const [showUpdatePrompt, setShowUpdatePrompt] = useState(false);
  
  const handleAuth = async (isResume = false) => {
    if (isResume) {
      setShowLockOverlay(true);
    }
    const success = await authenticate();
    setIsAuthenticated(success);
    if (isResume) {
      setShowLockOverlay(!success);
    } else {
      setInitialAuthDone(true);
    }
  };

  const appStateRef = useRef<string>('active');
  const authReadyRef = useRef<boolean>(false);
  const showLockRef = useRef<boolean>(false);
  const pendingTapRef = useRef<{ responseKey: string; data: Record<string, unknown> | null } | null>(null);

  useEffect(() => {
    authReadyRef.current = initialAuthDone && isAuthenticated && !showLockOverlay;
    showLockRef.current = showLockOverlay;
  }, [initialAuthDone, isAuthenticated, showLockOverlay]);

  useEffect(() => {
    initTelemetry();
    logEvent('app_started');
    initNotificationSystem();
    handleAuth(false);
    registerDailyBackupBackgroundTask();
    checkAndRunScheduledSnapshot();

    Notifications.getLastNotificationResponseAsync()
      .then((response) => {
        if (response?.notification?.request) {
          const req = response.notification.request;
          pendingTapRef.current = {
            responseKey: `${req.identifier}:${response.notification.date || 0}`,
            data: (req.content?.data as Record<string, unknown> | undefined) ?? null,
          };
          Notifications.clearLastNotificationResponseAsync().catch(() => {});
        }
      })
      .catch(() => {});

    const responseSub = Notifications.addNotificationResponseReceivedListener((response) => {
      if (response?.notification?.request) {
        const req = response.notification.request;
        pendingTapRef.current = {
          responseKey: `${req.identifier}:${response.notification.date || 0}`,
          data: (req.content?.data as Record<string, unknown> | undefined) ?? null,
        };
        if (authReadyRef.current) {
          const pending = pendingTapRef.current;
          pendingTapRef.current = null;
          if (pending) {
            resolveNotificationTap(pending, storage)
              .then((dest) => {
                if (dest) {
                  router.push({ pathname: dest.pathname as any, params: dest.params });
                }
              })
              .catch(() => {});
          }
        }
      }
    });

    const subscription = AppState.addEventListener('change', (nextAppState) => {
      const prev = appStateRef.current;
      appStateRef.current = nextAppState;
      if (prev === 'background' && nextAppState === 'active') {
        handleAuth(true);
        checkAndRunScheduledSnapshot();
        syncNotifications('app_resume');
      }
    });

    return () => {
      responseSub.remove();
      subscription.remove();
    };
  }, []);

  const router = useRouter();

  useEffect(() => {
    if (!initialAuthDone || !isAuthenticated || showLockOverlay) return;
    if (!pendingTapRef.current) return;
    const pending = pendingTapRef.current;
    pendingTapRef.current = null;
    resolveNotificationTap(pending, storage)
      .then((dest) => {
        if (dest) {
          setTimeout(() => {
            router.push({ pathname: dest.pathname as any, params: dest.params });
          }, 120);
        }
      })
      .catch(() => {});
  }, [initialAuthDone, isAuthenticated, showLockOverlay]);

  useEffect(() => {
    if (!initialAuthDone || !isAuthenticated) return;

    const navigate = async () => {
      const hasSeen = await storage.getString(STORAGE_KEYS.HAS_SEEN_ONBOARDING);
      if (hasSeen === 'true') {
        const defaultTab = await storage.getString(STORAGE_KEYS.DEFAULT_LAUNCH_TAB);
        const tab = defaultTab && ['home', 'subscriptions', 'owed', 'spending'].includes(defaultTab)
          ? defaultTab
          : 'home';
        router.replace(`/(tabs)/${tab}` as any);
      }

      if (pendingTapRef.current && !showLockRef.current) {
        const pending = pendingTapRef.current;
        pendingTapRef.current = null;
        const dest = await resolveNotificationTap(pending, storage).catch(() => null);
        if (dest) {
          setTimeout(() => {
            router.push({ pathname: dest.pathname as any, params: dest.params });
          }, 120);
        }
      }

      const info = await checkForUpdate();
      if (info?.available) {
        setUpdateInfo(info);
        setShowUpdatePrompt(true);
      }
    };
    navigate();
  }, [initialAuthDone, isAuthenticated]);

  if (!initialAuthDone) {
    return (
      <View style={[styles.loadingContainer, { backgroundColor: colors.background.primary }]}>
        <ActivityIndicator size="large" color={colors.accent.blue} />
      </View>
    );
  }

  if (!isAuthenticated && !showLockOverlay) {
    return (
      <View style={[styles.loadingContainer, { backgroundColor: colors.background.primary }]}>
        <Ionicons name="lock-closed" size={64} color={colors.accent.blue} style={{ marginBottom: 20 }} />
        <Text style={{ color: colors.text.primary, fontSize: 18, marginBottom: 30 }}>App Locked</Text>
        <TouchableOpacity 
          onPress={() => handleAuth(false)}
          style={{ 
            backgroundColor: colors.accent.blue, 
            paddingHorizontal: 30, 
            paddingVertical: 12, 
            borderRadius: 25 
          }}
        >
          <Text style={{ color: '#fff', fontWeight: 'bold' }}>Unlock</Text>
        </TouchableOpacity>
      </View>
    );
  }

  return (
    <>
      <StatusBar style={isDark ? 'light' : 'dark'} />
      <Stack
      screenOptions={{
        headerShown: false,
        contentStyle: { backgroundColor: colors.background.primary },
        animation: 'slide_from_right',
      }}
    >
      <Stack.Screen name="onboarding" options={{ headerShown: false, animation: 'fade' }} />
      <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
      <Stack.Screen name="modals/add-subscription" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/edit-subscription" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/add-debt" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/edit-debt" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/settings" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/add-spending" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/edit-spending" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/add-credit" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/edit-credit" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/export-pdf" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/tool-health-audit" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/tool-reminder-generator" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/tool-debt-payoff" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/tool-currency-converter" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/spending-explorer" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/add-income" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/financial-snapshot" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/add-account" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/add-account-transaction" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/account-statement" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/cloud-backup" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/wallet" options={{ animation: 'slide_from_right' }} />
      <Stack.Screen name="modals/add-wallet-item" options={{ presentation: 'transparentModal', animation: 'slide_from_bottom' }} />
      <Stack.Screen name="modals/wallet-card-detail" options={{ animation: 'slide_from_right' }} />
      <Stack.Screen name="modals/person-ledger" options={{ animation: 'slide_from_right' }} />
    </Stack>

      {showLockOverlay && (
        <View style={[styles.lockOverlay, { backgroundColor: colors.background.primary }]}>
          <Ionicons name="lock-closed" size={64} color={colors.accent.blue} style={{ marginBottom: 20 }} />
          <Text style={{ color: colors.text.primary, fontSize: 18, marginBottom: 30 }}>App Locked</Text>
          <TouchableOpacity 
            onPress={() => handleAuth(true)}
            style={{ 
              backgroundColor: colors.accent.blue, 
              paddingHorizontal: 30, 
              paddingVertical: 12, 
              borderRadius: 25 
            }}
          >
            <Text style={{ color: '#fff', fontWeight: 'bold' }}>Unlock</Text>
          </TouchableOpacity>
        </View>
      )}

      {updateInfo && (
        <UpdatePrompt
          visible={showUpdatePrompt}
          updateInfo={updateInfo}
          onDismiss={() => setShowUpdatePrompt(false)}
        />
      )}

      <PrivacyScreenShield />
    </>
  );
}

import { CustomSplashScreen } from '../components/CustomSplashScreen';

import { SettingsProvider } from '../context/SettingsContext';
import { CategoryProvider } from '../context/CategoryContext';
import { KeyboardProvider } from 'react-native-keyboard-controller';
import { GestureHandlerRootView } from 'react-native-gesture-handler';

export default function RootLayout() {
  const [splashFinished, setSplashFinished] = useState(false);

  useEffect(() => {
    hydrateStorage();
  }, []);

  const handleSplashReady = () => {
    SplashScreen.hideAsync().catch(() => {});
  };

  return (
    <GestureHandlerRootView style={{ flex: 1 }}>
      <KeyboardProvider statusBarTranslucent navigationBarTranslucent>
        <ThemeProvider>
          <SettingsProvider>
            <CategoryProvider>
              <AuthLockProvider>
                {!splashFinished ? (
                  <CustomSplashScreen
                    onReady={handleSplashReady}
                    onFinish={() => setSplashFinished(true)}
                  />
                ) : (
                  <AppLayout />
                )}
              </AuthLockProvider>
            </CategoryProvider>
          </SettingsProvider>
        </ThemeProvider>
      </KeyboardProvider>
    </GestureHandlerRootView>
  );
}

const styles = StyleSheet.create({
  loadingContainer: {
    flex: 1,
    backgroundColor: '#000000',
    justifyContent: 'center',
    alignItems: 'center',
  },
  logoWrap: {
    marginBottom: 24,
    borderRadius: 24,
    overflow: 'hidden',
  },
  logoImage: {
    width: 80,
    height: 80,
  },
  appName: {
    color: 'rgba(255,255,255,0.95)',
    fontSize: 28,
    fontWeight: '700',
    textAlign: 'center',
    letterSpacing: -0.5,
  },
  tagline: {
    color: 'rgba(255,255,255,0.4)',
    fontSize: 13,
    fontWeight: '500',
    textAlign: 'center',
    marginTop: 6,
    letterSpacing: 0.3,
  },
  loader: {
    position: 'absolute',
    bottom: 60,
  },
  lockOverlay: {
    ...StyleSheet.absoluteFillObject,
    justifyContent: 'center',
    alignItems: 'center',
    zIndex: 999,
  },
});
