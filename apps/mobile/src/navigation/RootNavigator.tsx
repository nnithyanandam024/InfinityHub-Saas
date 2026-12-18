import React from 'react';
import { SafeAreaView, View, Text, StyleSheet } from 'react-native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { createBottomTabNavigator } from '@react-navigation/bottom-tabs';
import { theme } from '../theme';
import { Icon } from '../components/common/Icon';
import { Button } from '../components/common/Button';
import { useAuth } from '../context/AuthContext';
import { useApp } from '../context/AppContext';
import { PosNavigator } from './PosNavigator';
import { RestaurantNavigator } from './RestaurantNavigator';

// Screens
import { LoginScreen } from '../screens/auth/LoginScreen';
import { DashboardScreen } from '../screens/inventory/DashboardScreen';
import { ProductListScreen } from '../screens/inventory/ProductListScreen';
import { ProductDetailScreen } from '../screens/inventory/ProductDetailScreen';
import { NewProductScreen } from '../screens/inventory/NewProductScreen';
import { StockScreen } from '../screens/stock/StockScreen';
import { StockAdjustmentScreen } from '../screens/stock/StockAdjustmentScreen';
import { BarcodeScannerScreen } from '../screens/scanner/BarcodeScannerScreen';
import { ReportsScreen } from '../screens/reports/ReportsScreen';
import { ProfileScreen } from '../screens/settings/ProfileScreen';
import { PosReceiptScreen } from '../screens/pos/PosReceiptScreen';
import { RestaurantReceiptScreen } from '../screens/restaurant/RestaurantReceiptScreen';
import { FloatingTabBar } from '../components/navigation/FloatingTabBar';

const RootStack = createNativeStackNavigator();
const AuthStack = createNativeStackNavigator();
const InventoryNav = createNativeStackNavigator();
const StockNav = createNativeStackNavigator();
const Tab = createBottomTabNavigator();

function InventoryStackNavigator() {
  return (
    <InventoryNav.Navigator screenOptions={{ headerShown: false }}>
      <InventoryNav.Screen name="ProductList" component={ProductListScreen} />
      <InventoryNav.Screen name="ProductDetail" component={ProductDetailScreen} />
      <InventoryNav.Screen name="NewProduct" component={NewProductScreen} />
      <InventoryNav.Screen name="StockAdjustment" component={StockAdjustmentScreen} />
    </InventoryNav.Navigator>
  );
}

function StockStackNavigator() {
  return (
    <StockNav.Navigator screenOptions={{ headerShown: false }}>
      <StockNav.Screen name="StockOverview" component={StockScreen} />
      <StockNav.Screen name="StockAdjustment" component={StockAdjustmentScreen} />
      <StockNav.Screen name="ProductDetail" component={ProductDetailScreen} />
    </StockNav.Navigator>
  );
}

function HomeTabs() {
  const { user } = useAuth();
  const isStaff = user?.role === 'STAFF';

  return (
    <Tab.Navigator
      tabBar={(props: any) => <FloatingTabBar {...props} />}
      screenOptions={{
        headerShown: false
      }}
    >
      <Tab.Screen
        name="DashboardTab"
        component={DashboardScreen}
        options={{
          tabBarLabel: 'Home',
          tabBarIcon: ({ color }: { color: string }) => <Icon name="home" size={19} color={color} />
        }}
      />
      <Tab.Screen
        name="InventoryTab"
        component={InventoryStackNavigator}
        options={{
          tabBarLabel: 'Catalog',
          tabBarIcon: ({ color }: { color: string }) => <Icon name="package" size={19} color={color} />
        }}
      />
      <Tab.Screen
        name="StockTab"
        component={StockStackNavigator}
        options={{
          tabBarLabel: 'Stock',
          tabBarIcon: ({ color }: { color: string }) => <Icon name="stock" size={19} color={color} />
        }}
      />
      {!isStaff && (
        <Tab.Screen
          name="ReportsTab"
          component={ReportsScreen}
          options={{
            tabBarLabel: 'Reports',
            tabBarIcon: ({ color }: { color: string }) => <Icon name="reports" size={19} color={color} />
          }}
        />
      )}
      <Tab.Screen
        name="ProfileTab"
        component={ProfileScreen}
        options={{
          tabBarLabel: 'Account',
          tabBarIcon: ({ color }: { color: string }) => <Icon name="user" size={19} color={color} />
        }}
      />
    </Tab.Navigator>
  );
}

export function RootNavigator() {
  const { isAuthenticated, user, logout } = useAuth();
  const { activeAppId } = useApp();

  if (!isAuthenticated) {
    return (
      <AuthStack.Navigator screenOptions={{ headerShown: false }}>
        <AuthStack.Screen name="Login" component={LoginScreen} />
      </AuthStack.Navigator>
    );
  }

  if (user?.role === 'SUPER_ADMIN') {
    return (
      <SafeAreaView style={platformStyles.safeArea}>
        <View style={platformStyles.card}>
          <View style={platformStyles.iconWrap}>
            <Icon name="shield" size={28} color={theme.colors.primary} />
          </View>
          <Text style={platformStyles.title}>Platform Admin Console</Text>
          <Text style={platformStyles.subtitle}>
            Platform Admin Console is available on the Web Portal. Mobile access is reserved for store operations.
          </Text>
          <Button label="Sign Out" variant="danger" onPress={logout} style={{ width: '100%' }} />
        </View>
      </SafeAreaView>
    );
  }

  return (
    <RootStack.Navigator screenOptions={{ headerShown: false }}>
      {activeAppId === 'pos' ? (
        <RootStack.Screen name="PosSuite" component={PosNavigator} />
      ) : activeAppId === 'restaurant' ? (
        <RootStack.Screen name="RestaurantSuite" component={RestaurantNavigator} />
      ) : (
        <RootStack.Screen name="InventorySuite" component={HomeTabs} />
      )}
      <RootStack.Screen name="PosReceipt" component={PosReceiptScreen} />
      <RootStack.Screen name="RestaurantReceipt" component={RestaurantReceiptScreen} />
      <RootStack.Screen name="Scanner" component={BarcodeScannerScreen} />
      <RootStack.Screen name="NewProduct" component={NewProductScreen} />
      <RootStack.Screen name="ProductDetail" component={ProductDetailScreen} />
      <RootStack.Screen name="StockAdjustment" component={StockAdjustmentScreen} />
    </RootStack.Navigator>
  );
}

const platformStyles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: '#F8FAFC',
    justifyContent: 'center',
    padding: 24
  },
  card: {
    backgroundColor: '#FFFFFF',
    borderRadius: 18,
    borderWidth: 1,
    borderColor: theme.colors.border,
    padding: 24,
    alignItems: 'center'
  },
  iconWrap: {
    width: 56,
    height: 56,
    borderRadius: 16,
    backgroundColor: theme.colors.primaryTint,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 14
  },
  title: {
    fontSize: 18,
    fontWeight: '800',
    color: theme.colors.navy,
    marginBottom: 8,
    textAlign: 'center'
  },
  subtitle: {
    fontSize: 13,
    color: theme.colors.body,
    textAlign: 'center',
    lineHeight: 19,
    marginBottom: 20
  }
});
