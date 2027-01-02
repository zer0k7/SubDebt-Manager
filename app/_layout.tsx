import React, { useCallback, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { Stack, useSegments } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { KeyboardProvider } from 'react-native-keyboard-controller';
import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { AuthLockProvider, useAuthLock } from '../context/AuthLockContext';
import { SettingsProvider } from '../context/SettingsContext';
import { CategoryProvider } from '../context/CategoryContext';
import { ThemeProvider, useTheme } from '../hooks/useTheme';
import { useAppStartup } from '../hooks/useAppStartup';
import { MOTION_DURATIONS } from '../constants/motion';
import { WhatsNewModal } from '../components/WhatsNewModal';
import { useReleaseHighlights } from '../hooks/useReleaseHighlights';
import { UpdatePrompt } from '../components/UpdatePrompt';
import { PrivacyScreenShield } from '../components/PrivacyScreenShield';

SplashScreen.preventAutoHideAsync().catch(() => {});
SplashScreen.setOptions({ fade: true, duration: MOTION_DURATIONS.fadeIn });

function AppLayout() {
  const { colors, isDark } = useTheme();
  const { isLoaded, isLocked } = useAuthLock();
  const [section] = useSegments();
  const [firstScreenReady, setFirstScreenReady] = useState(false);
  const { update, dismissUpdate } = useAppStartup(firstScreenReady && !isLocked && section !== 'onboarding');
  const highlights = useReleaseHighlights(firstScreenReady && isLoaded && !isLocked && !update && section === '(tabs)');
  const revealScreen = useCallback(() => {
    setFirstScreenReady(true);
    SplashScreen.hide();
  }, []);

  if (!isLoaded || (isLocked && !firstScreenReady)) return null;

  return (
    <>
      <StatusBar style={isDark ? 'light' : 'dark'} />
      <Stack
        screenLayout={({ route, children }) =>
          route.name === 'index' ? (
            <>{children}</>
          ) : (
            <View style={styles.fill} onLayout={firstScreenReady ? undefined : revealScreen}>
              {children}
            </View>
          )
        }
        screenOptions={{
          headerShown: false,
          contentStyle: { backgroundColor: colors.background.primary },
          animation: 'slide_from_right',
        }}
      >
        <Stack.Screen name="index" options={{ animation: 'none' }} />
        <Stack.Screen name="onboarding" options={{ animation: 'none' }} />
        <Stack.Screen name="(tabs)" options={{ animation: firstScreenReady ? 'fade' : 'none' }} />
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
      {highlights.visible && <WhatsNewModal visible onDismiss={highlights.dismiss} />}
      {update && !isLocked && <UpdatePrompt visible updateInfo={update} onDismiss={dismissUpdate} />}
      <PrivacyScreenShield />
    </>
  );
}

export default function RootLayout() {
  return (
    <GestureHandlerRootView style={styles.fill}>
      <KeyboardProvider statusBarTranslucent navigationBarTranslucent>
        <ThemeProvider>
          <SettingsProvider>
            <CategoryProvider>
              <AuthLockProvider>
                <AppLayout />
              </AuthLockProvider>
            </CategoryProvider>
          </SettingsProvider>
        </ThemeProvider>
      </KeyboardProvider>
    </GestureHandlerRootView>
  );
}

const styles = StyleSheet.create({
  fill: { flex: 1 },
});
