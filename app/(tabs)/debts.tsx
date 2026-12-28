import React from 'react';
import { Redirect } from 'expo-router';

export default function DebtsRedirectScreen() {
  return <Redirect href={'/(tabs)/owed?mode=people&filter=give' as any} />;
}
