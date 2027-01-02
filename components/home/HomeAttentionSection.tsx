import React from 'react';
import { View, Text, StyleSheet, TouchableOpacity } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { useTheme } from '../../hooks/useTheme';
import { HomePalette } from '../../utils/homeFormat';

export interface HomeUpcomingAlert {
  id: string;
  title: string;
  subtitle: string;
  amount: number;
  type: 'debt' | 'sub';
}

export interface HomePriceHikeAlert {
  subscriptionId: string;
  name: string;
  difference: number;
  percentIncrease: number;
}

interface HomeAttentionSectionProps {
  palette: HomePalette;
  priceHikes: HomePriceHikeAlert[];
  upcomingAlerts: HomeUpcomingAlert[];
  isCompact: boolean;
  formatValue: (val: number) => string;
  onDismissHikes: () => void;
  onPressAlert: (alert: HomeUpcomingAlert) => void;
}

export const HomeAttentionSection: React.FC<HomeAttentionSectionProps> = ({
  palette,
  priceHikes,
  upcomingAlerts,
  isCompact,
  formatValue,
  onDismissHikes,
  onPressAlert,
}) => {
  const { colors } = useTheme();

  if (priceHikes.length === 0 && upcomingAlerts.length === 0) {
    return null;
  }

  return (
    <View style={styles.container}>
      {priceHikes.length > 0 && (
        <View style={[styles.hikeBanner, { backgroundColor: palette.warnBg }]}>
          <View style={styles.hikeHeader}>
            <View style={styles.hikeTitleWrap}>
              <Ionicons name="trending-up-outline" size={16} color={palette.warn} />
              <Text style={[styles.hikeTitle, { color: colors.text.primary }]} numberOfLines={1}>
                Subscription price increase
              </Text>
            </View>
            <TouchableOpacity
              onPress={onDismissHikes}
              hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}
              accessibilityRole="button"
              accessibilityLabel="Dismiss price increase alerts"
            >
              <Ionicons name="close" size={17} color={colors.text.secondary} />
            </TouchableOpacity>
          </View>
          {priceHikes.map((hike) => (
            <View key={hike.subscriptionId} style={styles.hikeRow}>
              <Text style={[styles.hikeName, { color: colors.text.primary }]} numberOfLines={1}>
                {hike.name}
              </Text>
              <Text style={[styles.hikeDiff, { color: palette.warn }]}>
                +{formatValue(hike.difference)} (+{hike.percentIncrease}%)
              </Text>
            </View>
          ))}
        </View>
      )}

      {upcomingAlerts.length > 0 && (
        <View
          style={[
            styles.upcomingCard,
            {
              backgroundColor: palette.surface,
              borderColor: palette.border,
              padding: isCompact ? 14 : 17,
            },
          ]}
        >
          <View style={styles.upcomingHeader}>
            <View style={styles.upcomingTitleWrap}>
              <Ionicons name="notifications-outline" size={16} color={palette.warn} />
              <Text style={[styles.upcomingTitle, { color: colors.text.primary }]}>Upcoming</Text>
            </View>
            <Text style={[styles.upcomingMeta, { color: colors.text.muted }]}>Next 7 days</Text>
          </View>

          <View>
            {upcomingAlerts.map((item, idx) => (
              <TouchableOpacity
                key={item.id}
                style={[
                  styles.alertRow,
                  idx > 0 && { borderTopWidth: 1, borderTopColor: palette.divider },
                ]}
                onPress={() => onPressAlert(item)}
                activeOpacity={0.76}
              >
                <View style={styles.alertInfo}>
                  <Text
                    style={[styles.alertTitle, { color: colors.text.primary }]}
                    numberOfLines={1}
                  >
                    {item.title}
                  </Text>
                  <Text
                    style={[styles.alertSub, { color: colors.text.muted }]}
                    numberOfLines={1}
                  >
                    {item.subtitle}
                  </Text>
                </View>
                <Text
                  style={[
                    styles.alertVal,
                    { color: item.type === 'debt' ? palette.neg : palette.accent },
                  ]}
                  numberOfLines={1}
                  adjustsFontSizeToFit
                  minimumFontScale={0.7}
                >
                  {formatValue(item.amount)}
                </Text>
              </TouchableOpacity>
            ))}
          </View>
        </View>
      )}
    </View>
  );
};

const styles = StyleSheet.create({
  container: {
    gap: 10,
  },
  hikeBanner: {
    borderRadius: 18,
    paddingHorizontal: 14,
    paddingVertical: 12,
    gap: 8,
  },
  hikeHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  hikeTitleWrap: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 7,
    flex: 1,
    minWidth: 0,
  },
  hikeTitle: {
    fontSize: 13,
    fontWeight: '700',
  },
  hikeRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  hikeName: {
    fontSize: 12.5,
    fontWeight: '600',
    flex: 1,
  },
  hikeDiff: {
    fontSize: 12.5,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
  },
  upcomingCard: {
    borderRadius: 24,
    borderWidth: 1,
    gap: 6,
  },
  upcomingHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 4,
  },
  upcomingTitleWrap: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 7,
  },
  upcomingTitle: {
    fontSize: 16,
    fontWeight: '700',
    letterSpacing: -0.2,
  },
  upcomingMeta: {
    fontSize: 12,
    fontWeight: '500',
  },
  alertRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 12,
    paddingVertical: 11,
  },
  alertInfo: {
    flex: 1,
    minWidth: 0,
    gap: 2,
  },
  alertTitle: {
    fontSize: 13.5,
    fontWeight: '600',
  },
  alertSub: {
    fontSize: 12,
    fontWeight: '500',
  },
  alertVal: {
    fontSize: 14,
    fontWeight: '800',
    fontVariant: ['tabular-nums'],
    flexShrink: 0,
    textAlign: 'right',
  },
});
