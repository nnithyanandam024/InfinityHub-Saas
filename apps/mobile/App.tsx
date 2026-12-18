import React from 'react';
import { NavigationContainer } from '@react-navigation/native';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { setApiBaseUrl } from '@infinityhub/api-client';
import { AuthProvider } from './src/context/AuthContext';
import { TenantProvider } from './src/context/TenantContext';
import { AppProvider } from './src/context/AppContext';
import { PosProvider } from './src/context/PosContext';
import { RestaurantProvider } from './src/context/RestaurantContext';
import { RootNavigator } from './src/navigation/RootNavigator';

// Route mobile requests through localhost:4000 (forwarded over USB via `adb reverse tcp:4000 tcp:4000`)
setApiBaseUrl('http://localhost:4000');

export default function App() {
  return (
    <SafeAreaProvider>
      <AuthProvider>
        <TenantProvider>
          <AppProvider>
            <PosProvider>
              <RestaurantProvider>
                <NavigationContainer>
                  <RootNavigator />
                </NavigationContainer>
              </RestaurantProvider>
            </PosProvider>
          </AppProvider>
        </TenantProvider>
      </AuthProvider>
    </SafeAreaProvider>
  );
}
