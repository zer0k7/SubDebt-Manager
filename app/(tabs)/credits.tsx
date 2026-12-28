import React from 'react';
import { Redirect } from 'expo-router';

export default function CreditsRedirectScreen() {
  return <Redirect href={'/(tabs)/owed?mode=people&filter=get' as any} />;
}
