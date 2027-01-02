import React, { useState } from 'react';
import { Tabs } from 'expo-router';
import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { FloatingNavBar } from '../../components/FloatingNavBar';
import { QuickAddMenu } from '../../components/QuickAddMenu';
import { NavBarScrollProvider } from '../../context/NavBarScrollContext';
import { useTheme } from '../../hooks/useTheme';

export default function TabsLayout() {
  const { colors } = useTheme();
  const [isMenuOpen, setIsMenuOpen] = useState(false);

  return (
    <GestureHandlerRootView style={{ flex: 1, backgroundColor: colors.background.primary }}>
      <NavBarScrollProvider>
        <Tabs
          initialRouteName="home"
          screenOptions={{ headerShown: false, lazy: false }}
          tabBar={(props) => (
            <FloatingNavBar
              {...props}
              isMenuOpen={isMenuOpen}
              onAddPress={() => setIsMenuOpen((prev) => !prev)}
            />
          )}
        >
          <Tabs.Screen name="home" />
          <Tabs.Screen name="accounts" />
          <Tabs.Screen name="subscriptions" />
          <Tabs.Screen name="owed" />
          <Tabs.Screen name="spending" />
        </Tabs>

        <QuickAddMenu visible={isMenuOpen} onClose={() => setIsMenuOpen(false)} />
      </NavBarScrollProvider>
    </GestureHandlerRootView>
  );
}
