import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ScrollView,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
  useWindowDimensions,
} from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import { runOnJS } from 'react-native-reanimated';
import Svg, { Defs, Line, LinearGradient, Rect, Stop, Text as SvgText } from 'react-native-svg';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import {
  MonthlyDayData,
  TimeRange,
  WeeklyDayData,
  YearlyMonthData,
} from '../hooks/useDailySpending';
import { useTheme } from '../hooks/useTheme';
import { formatCurrency } from '../utils/dateHelpers';

interface SpendingTrendChartProps {
  timeRange: TimeRange;
  weeklyData: WeeklyDayData[];
  dailyData30: MonthlyDayData[];
  dailyData90: MonthlyDayData[];
  yearlyData: YearlyMonthData[];
  rangeTotal: number;
  previousTotal: number;
  changePercent: number;
  currencyCode: string;
  dailyAvg: number;
}

interface BarItem {
  label: string;
  value: number;
  isHighlighted: boolean;
  hasData: boolean;
}

const CHART_HEIGHT = 140;
const BAR_MAX_HEIGHT = CHART_HEIGHT - 28;

export const SpendingTrendChart: React.FC<SpendingTrendChartProps> = ({
  timeRange,
  weeklyData,
  dailyData30,
  dailyData90,
  yearlyData,
  rangeTotal,
  previousTotal,
  changePercent,
  currencyCode,
  dailyAvg,
}) => {
  const { colors, isDark } = useTheme();
  const { width: screenWidth } = useWindowDimensions();
  const styles = getStyles(colors, isDark);
  const scrollRef = useRef<ScrollView>(null);
  const lastHapticIdx = useRef<number | null>(null);
  const [activeIndex, setActiveIndex] = useState<number | null>(null);

  useEffect(() => {
    setActiveIndex(null);
    lastHapticIdx.current = null;
  }, [timeRange]);

  const rangeLabel = useMemo(() => {
    switch (timeRange) {
      case '7d':
        return 'LAST 7 DAYS';
      case '30d':
        return 'LAST 30 DAYS';
      case '90d':
        return 'LAST 3 MONTHS';
      case '1y':
        return 'THIS YEAR';
      case 'all':
        return 'ALL TIME';
      default:
        return 'LAST 7 DAYS';
    }
  }, [timeRange]);

  const items: BarItem[] = useMemo(() => {
    switch (timeRange) {
      case '7d':
        return weeklyData.map((d) => ({
          label: d.isToday ? 'Today' : d.dayLabel,
          value: d.total,
          isHighlighted: d.isToday,
          hasData: d.hasEntries,
        }));
      case '30d':
        return dailyData30.map((d) => ({
          label: d.dayLabel,
          value: d.total,
          isHighlighted: d.isToday,
          hasData: d.hasEntries,
        }));
      case '90d':
        return dailyData90.map((d) => ({
          label: d.dayLabel,
          value: d.total,
          isHighlighted: d.isToday,
          hasData: d.hasEntries,
        }));
      case '1y':
      case 'all':
        return yearlyData.map((d) => ({
          label: d.monthLabel,
          value: d.total,
          isHighlighted: d.isCurrent,
          hasData: d.hasEntries,
        }));
      default:
        return [];
    }
  }, [dailyData30, dailyData90, timeRange, weeklyData, yearlyData]);

  const scrollable = timeRange === '30d' || timeRange === '90d';
  const barCount = items.length;
  const maxValue = Math.max(...items.map((d) => d.value), 1);

  const layout = useMemo(() => {
    if (scrollable) {
      const barWidth = barCount > 60 ? 8 : barCount > 30 ? 12 : 14;
      const barGap = barCount > 60 ? 3 : barCount > 30 ? 4 : 6;
      const chartWidth = barCount * (barWidth + barGap) + 40;
      const startX = 20;
      return { barWidth, barGap, chartWidth, startX };
    }
    const containerWidth = Math.max(240, screenWidth - 72);
    const barGap = barCount > 10 ? 6 : 10;
    const barWidth = Math.min((containerWidth - 20 - (barCount - 1) * barGap) / Math.max(1, barCount), 48);
    const totalBarsWidth = barCount * barWidth + Math.max(0, barCount - 1) * barGap;
    const startX = Math.max(10, (containerWidth - totalBarsWidth) / 2);
    return { barWidth, barGap, chartWidth: containerWidth, startX };
  }, [barCount, screenWidth, scrollable]);

  const updateIndexFromX = useCallback(
    (rawX: number) => {
      if (barCount === 0) return;
      const step = layout.barWidth + layout.barGap;
      const relative = rawX - layout.startX;
      const rawIdx = Math.floor(relative / step);
      const clamped = Math.max(0, Math.min(barCount - 1, rawIdx));
      if (lastHapticIdx.current !== clamped) {
        lastHapticIdx.current = clamped;
        Haptics.selectionAsync();
      }
      setActiveIndex(clamped);
    },
    [barCount, layout.barGap, layout.barWidth, layout.startX]
  );

  const panGesture = Gesture.Pan()
    .enabled(!scrollable && barCount > 0)
    .activeOffsetX([-6, 6])
    .failOffsetY([-14, 14])
    .onStart((event) => {
      runOnJS(updateIndexFromX)(event.x);
    })
    .onUpdate((event) => {
      runOnJS(updateIndexFromX)(event.x);
    });

  const tapGesture = Gesture.Tap()
    .enabled(!scrollable && barCount > 0)
    .onEnd((event) => {
      runOnJS(updateIndexFromX)(event.x);
    });

  const composedGesture = Gesture.Race(panGesture, tapGesture);

  const trendIsUp = changePercent > 0;
  const trendIsDown = changePercent < 0;
  const showTrend = previousTotal > 0 || rangeTotal > 0;
  const selectedItem = activeIndex !== null && activeIndex < items.length ? items[activeIndex] : null;
  const labelEveryN = barCount > 60 ? 14 : barCount > 30 ? 5 : barCount > 14 ? 3 : 1;

  const avgLineY =
    BAR_MAX_HEIGHT - Math.min((dailyAvg / maxValue) * BAR_MAX_HEIGHT, BAR_MAX_HEIGHT - 2);

  const svgContent = (
    <View style={{ width: layout.chartWidth, height: CHART_HEIGHT, position: 'relative' }}>
      <Svg
        width={layout.chartWidth}
        height={CHART_HEIGHT}
        viewBox={`0 0 ${layout.chartWidth} ${CHART_HEIGHT}`}
      >
        <Defs>
          <LinearGradient id="barGradPrimary" x1="0" y1="0" x2="0" y2="1">
            <Stop offset="0%" stopColor={colors.accent.purple} stopOpacity="1" />
            <Stop offset="100%" stopColor={colors.accent.purple} stopOpacity="0.3" />
          </LinearGradient>
          <LinearGradient id="barGradHighlight" x1="0" y1="0" x2="0" y2="1">
            <Stop offset="0%" stopColor={colors.accent.amber} stopOpacity="1" />
            <Stop offset="100%" stopColor={colors.accent.amber} stopOpacity="0.4" />
          </LinearGradient>
          <LinearGradient id="barGradSelected" x1="0" y1="0" x2="0" y2="1">
            <Stop offset="0%" stopColor={colors.accent.blue} stopOpacity="1" />
            <Stop offset="100%" stopColor={colors.accent.blue} stopOpacity="0.45" />
          </LinearGradient>
          <LinearGradient id="barGradInactive" x1="0" y1="0" x2="0" y2="1">
            <Stop
              offset="0%"
              stopColor={isDark ? 'rgba(255,255,255,0.08)' : 'rgba(0,0,0,0.06)'}
              stopOpacity="1"
            />
            <Stop
              offset="100%"
              stopColor={isDark ? 'rgba(255,255,255,0.03)' : 'rgba(0,0,0,0.02)'}
              stopOpacity="1"
            />
          </LinearGradient>
        </Defs>

        {dailyAvg > 0 && barCount <= 31 ? (
          <>
            <Line
              x1={0}
              y1={avgLineY}
              x2={layout.chartWidth}
              y2={avgLineY}
              stroke={colors.accent.amber}
              strokeWidth="0.8"
              strokeDasharray="4,4"
              opacity={0.5}
            />
            <SvgText
              x={layout.chartWidth - 4}
              y={avgLineY - 4}
              fontSize="8"
              fill={colors.accent.amber}
              textAnchor="end"
              fontWeight="600"
              opacity={0.75}
            >
              avg
            </SvgText>
          </>
        ) : null}

        {items.map((item, i) => {
          const isSelected = activeIndex === i;
          const barHeight =
            item.value > 0 ? Math.max((item.value / maxValue) * BAR_MAX_HEIGHT, 4) : 4;
          const x = layout.startX + i * (layout.barWidth + layout.barGap);
          const y = BAR_MAX_HEIGHT - barHeight;
          const fillId = isSelected
            ? 'url(#barGradSelected)'
            : item.value <= 0
            ? 'url(#barGradInactive)'
            : item.isHighlighted
            ? 'url(#barGradHighlight)'
            : 'url(#barGradPrimary)';

          const rx = Math.min(layout.barWidth / 2, 6);
          const showLabel = i % labelEveryN === 0 || item.isHighlighted || isSelected;

          return (
            <React.Fragment key={`${item.label}-${i}`}>
              <Rect
                x={x}
                y={y}
                width={layout.barWidth}
                height={barHeight}
                rx={rx}
                ry={rx}
                fill={fillId}
                opacity={activeIndex !== null && !isSelected ? 0.52 : 1}
              />
              {showLabel ? (
                <SvgText
                  x={x + layout.barWidth / 2}
                  y={CHART_HEIGHT - 2}
                  fontSize={barCount > 30 ? '8' : '10'}
                  fill={
                    isSelected
                      ? colors.accent.blue
                      : item.isHighlighted
                      ? colors.accent.amber
                      : item.hasData
                      ? colors.text.secondary
                      : colors.text.muted
                  }
                  textAnchor="middle"
                  fontWeight={isSelected || item.isHighlighted ? '700' : '500'}
                >
                  {item.label}
                </SvgText>
              ) : null}
            </React.Fragment>
          );
        })}
      </Svg>

      {scrollable
        ? items.map((item, i) => {
            const x = layout.startX + i * (layout.barWidth + layout.barGap);
            return (
              <TouchableOpacity
                key={`hit-${item.label}-${i}`}
                style={{
                  position: 'absolute',
                  top: 0,
                  bottom: 0,
                  left: Math.max(0, x - 3),
                  width: layout.barWidth + 6,
                }}
                onPress={() => {
                  Haptics.selectionAsync();
                  setActiveIndex((prev) => (prev === i ? null : i));
                }}
                accessibilityRole="button"
                accessibilityLabel={`${item.label}: ${formatCurrency(item.value, currencyCode)}`}
              />
            );
          })
        : null}
    </View>
  );

  const canStepPrev = barCount > 0 && (activeIndex === null ? barCount > 1 : activeIndex > 0);
  const canStepNext = barCount > 0 && (activeIndex === null ? false : activeIndex < barCount - 1);

  return (
    <View style={styles.card}>
      <View style={styles.header}>
        <View style={styles.headerTopRow}>
          <Text style={styles.headerLabel}>
            {selectedItem ? `${rangeLabel} · ${selectedItem.label.toUpperCase()}` : rangeLabel}
          </Text>
          {showTrend && timeRange !== 'all' ? (
            <View
              style={[
                styles.trendBadge,
                trendIsDown && styles.trendBadgeGreen,
                trendIsUp && styles.trendBadgeRed,
                changePercent === 0 && styles.trendBadgeNeutral,
              ]}
            >
              <Ionicons
                name={
                  trendIsDown
                    ? 'trending-down'
                    : trendIsUp
                    ? 'trending-up'
                    : 'remove-outline'
                }
                size={13}
                color={
                  trendIsDown
                    ? colors.accent.green
                    : trendIsUp
                    ? colors.accent.red
                    : colors.text.muted
                }
              />
              <Text
                style={[
                  styles.trendText,
                  trendIsDown && { color: colors.accent.green },
                  trendIsUp && { color: colors.accent.red },
                ]}
              >
                {trendIsDown ? '▼ ' : trendIsUp ? '▲ ' : ''}
                {Math.abs(changePercent)}%
              </Text>
            </View>
          ) : null}
        </View>

        <View style={styles.headerMainRow}>
          <View style={styles.totalWrap} accessibilityLiveRegion="polite">
            <Text
              style={[styles.totalAmount, selectedItem && { color: colors.accent.blue }]}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.55}
            >
              {formatCurrency(selectedItem ? selectedItem.value : rangeTotal, currencyCode)}
            </Text>
          </View>
          <View style={styles.avgBadge}>
            <Text style={styles.avgLabel}>{selectedItem ? 'range total' : 'avg/day'}</Text>
            <Text
              style={styles.avgValue}
              numberOfLines={1}
              adjustsFontSizeToFit
              minimumFontScale={0.65}
            >
              {formatCurrency(selectedItem ? rangeTotal : dailyAvg, currencyCode)}
            </Text>
          </View>
        </View>
      </View>

      {scrollable ? (
        <ScrollView
          ref={scrollRef}
          horizontal
          showsHorizontalScrollIndicator={false}
          style={styles.scrollChart}
          contentContainerStyle={{ paddingRight: 10 }}
          onContentSizeChange={() => {
            scrollRef.current?.scrollToEnd({ animated: false });
          }}
        >
          {svgContent}
        </ScrollView>
      ) : (
        <GestureDetector gesture={composedGesture}>
          <View
            style={styles.chartWrap}
            accessible
            accessibilityRole="adjustable"
            accessibilityLabel={`${rangeLabel} spending chart`}
          >
            {svgContent}
          </View>
        </GestureDetector>
      )}

      {barCount > 1 ? (
        <View style={styles.stepperRow}>
          <TouchableOpacity
            style={[styles.stepBtn, !canStepPrev && styles.stepBtnDisabled]}
            disabled={!canStepPrev}
            onPress={() => {
              Haptics.selectionAsync();
              setActiveIndex((prev) =>
                prev === null ? Math.max(0, barCount - 1) : Math.max(0, prev - 1)
              );
            }}
            accessibilityRole="button"
            accessibilityLabel="Inspect previous period"
          >
            <Ionicons name="chevron-back" size={13} color={colors.text.secondary} />
            <Text style={styles.stepBtnText}>Prev</Text>
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.stepCenter}
            onPress={() => {
              Haptics.selectionAsync();
              setActiveIndex(null);
            }}
            accessibilityRole="button"
            accessibilityLabel="Clear selected bar"
          >
            <Text style={[styles.scrollHintText, selectedItem && { color: colors.accent.blue }]}>
              {selectedItem
                ? 'Tap to clear selection'
                : scrollable
                ? 'Scroll or tap bars to inspect'
                : 'Drag chart to inspect'}
            </Text>
          </TouchableOpacity>

          <TouchableOpacity
            style={[styles.stepBtn, !canStepNext && styles.stepBtnDisabled]}
            disabled={!canStepNext}
            onPress={() => {
              Haptics.selectionAsync();
              setActiveIndex((prev) =>
                prev === null ? null : Math.min(barCount - 1, prev + 1)
              );
            }}
            accessibilityRole="button"
            accessibilityLabel="Inspect next period"
          >
            <Text style={styles.stepBtnText}>Next</Text>
            <Ionicons name="chevron-forward" size={13} color={colors.text.secondary} />
          </TouchableOpacity>
        </View>
      ) : null}
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    card: {
      marginHorizontal: 20,
      marginBottom: 14,
      padding: 16,
      borderRadius: 22,
      backgroundColor: colors.glass.card,
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
      overflow: 'hidden',
    },
    header: {
      marginBottom: 14,
      minHeight: 54,
    },
    headerTopRow: {
      flexDirection: 'row',
      justifyContent: 'space-between',
      alignItems: 'center',
      marginBottom: 6,
    },
    headerLabel: {
      color: colors.text.tertiary,
      fontSize: 11,
      fontWeight: '600',
      letterSpacing: 0.8,
    },
    headerMainRow: {
      flexDirection: 'row',
      justifyContent: 'space-between',
      alignItems: 'flex-end',
      gap: 12,
    },
    totalWrap: {
      flex: 1,
      minWidth: 0,
      justifyContent: 'flex-end',
    },
    totalAmount: {
      color: colors.text.primary,
      fontSize: 24,
      fontWeight: '800',
      letterSpacing: -0.5,
      fontVariant: ['tabular-nums'],
    },
    avgBadge: {
      alignItems: 'flex-end',
      maxWidth: '45%',
      flexShrink: 0,
      justifyContent: 'flex-end',
    },
    avgLabel: {
      color: colors.text.muted,
      fontSize: 9,
      fontWeight: '600',
      letterSpacing: 0.4,
      textTransform: 'uppercase',
      marginBottom: 1,
    },
    avgValue: {
      color: colors.accent.amber,
      fontSize: 13,
      fontWeight: '700',
      fontVariant: ['tabular-nums'],
    },
    trendBadge: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 3,
      paddingHorizontal: 8,
      paddingVertical: 3,
      borderRadius: 10,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
    },
    trendBadgeGreen: {
      backgroundColor: colors.status.active.bg,
      borderWidth: 0.5,
      borderColor: colors.status.active.border,
    },
    trendBadgeRed: {
      backgroundColor: colors.status.expired.bg,
      borderWidth: 0.5,
      borderColor: colors.status.expired.border,
    },
    trendBadgeNeutral: {
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
    },
    trendText: {
      color: colors.text.muted,
      fontSize: 11,
      fontWeight: '700',
      fontVariant: ['tabular-nums'],
    },
    chartWrap: {
      alignItems: 'center',
    },
    scrollChart: {
      marginHorizontal: -8,
    },
    stepperRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      marginTop: 10,
      gap: 8,
    },
    stepBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 2,
      paddingHorizontal: 9,
      paddingVertical: 4,
      borderRadius: 8,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
      borderWidth: 0.5,
      borderColor: colors.glass.cardBorder,
    },
    stepBtnDisabled: {
      opacity: 0.38,
    },
    stepBtnText: {
      color: colors.text.secondary,
      fontSize: 10.5,
      fontWeight: '700',
    },
    stepCenter: {
      flex: 1,
      alignItems: 'center',
      paddingVertical: 3,
    },
    scrollHintText: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '600',
    },
  });
