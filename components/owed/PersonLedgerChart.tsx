import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { StyleSheet, Text, TouchableOpacity, View, useWindowDimensions } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  runOnJS,
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import Svg, {
  Circle,
  Defs,
  Line,
  LinearGradient as SvgLinearGradient,
  Path,
  Stop,
} from 'react-native-svg';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { MOTION_DURATIONS, MOTION_SPRINGS } from '../../constants/motion';
import { useSettings } from '../../context/SettingsContext';
import { useMotionConfig } from '../../hooks/useMotionConfig';
import { useTheme } from '../../hooks/useTheme';
import { PersonChartPoint } from '../../utils/personLedger';

interface PersonLedgerChartProps {
  points: PersonChartPoint[];
  totalYouGave: number;
  totalYouGot: number;
  netBalance: number;
  currencyCode: string;
}

const CHART_HEIGHT = 142;
const PAD_TOP = 18;
const PAD_BOTTOM = 18;
const PAD_H = 14;
const MAX_VISIBLE_POINTS = 14;

export const PersonLedgerChart: React.FC<PersonLedgerChartProps> = ({
  points,
  totalYouGave,
  totalYouGot,
  netBalance,
  currencyCode,
}) => {
  const { colors, isDark } = useTheme();
  const { formatCurrency, formatDate } = useSettings();
  const { reduceMotion } = useMotionConfig();
  const { width: windowWidth } = useWindowDimensions();
  const chartWidth = Math.max(240, windowWidth - 64);

  const visiblePoints = useMemo(() => {
    if (points.length <= MAX_VISIBLE_POINTS) return points;
    return points.slice(-MAX_VISIBLE_POINTS);
  }, [points]);

  const [pinnedIdx, setPinnedIdx] = useState<number | null>(null);
  const [scrubIdx, setScrubIdx] = useState<number | null>(null);
  const [isScrubbing, setIsScrubbing] = useState(false);
  const lastHapticIdx = useRef<number | null>(null);

  const cursorX = useSharedValue(0);
  const cursorY = useSharedValue(CHART_HEIGHT / 2);
  const cursorOpacity = useSharedValue(0);

  useEffect(() => {
    setPinnedIdx(null);
    setScrubIdx(null);
    setIsScrubbing(false);
    cursorOpacity.value = 0;
  }, [cursorOpacity, points.length]);

  const activeIndex =
    scrubIdx !== null && scrubIdx < visiblePoints.length
      ? scrubIdx
      : pinnedIdx !== null && pinnedIdx < visiblePoints.length
      ? pinnedIdx
      : visiblePoints.length - 1;

  const showingInspection = scrubIdx !== null || pinnedIdx !== null;

  const geometry = useMemo(() => {
    if (visiblePoints.length === 0) return null;

    const values = [...visiblePoints.map((p) => p.balance), 0];
    let minVal = Math.min(...values);
    let maxVal = Math.max(...values);
    if (maxVal === minVal) {
      maxVal += 100;
      minVal -= 100;
    }
    const span = maxVal - minVal;
    const innerH = CHART_HEIGHT - PAD_TOP - PAD_BOTTOM;
    const innerW = chartWidth - PAD_H * 2;

    const yFor = (val: number) => PAD_TOP + ((maxVal - val) / span) * innerH;
    const zeroY = yFor(0);

    const coords = visiblePoints.map((pt, idx) => {
      const x =
        visiblePoints.length === 1
          ? chartWidth - PAD_H
          : PAD_H + (idx / (visiblePoints.length - 1)) * innerW;
      const y = yFor(pt.balance);
      return { x, y, point: pt };
    });

    const linePath =
      coords.length === 1
        ? `M ${PAD_H.toFixed(1)} ${zeroY.toFixed(1)} L ${coords[0].x.toFixed(1)} ${coords[0].y.toFixed(1)}`
        : coords
            .map((c, idx) => `${idx === 0 ? 'M' : 'L'} ${c.x.toFixed(1)} ${c.y.toFixed(1)}`)
            .join(' ');

    const areaPath =
      coords.length === 1
        ? `M ${PAD_H.toFixed(1)} ${zeroY.toFixed(1)} L ${coords[0].x.toFixed(1)} ${coords[0].y.toFixed(1)} L ${coords[0].x.toFixed(1)} ${zeroY.toFixed(1)} Z`
        : `${linePath} L ${coords[coords.length - 1].x.toFixed(1)} ${zeroY.toFixed(1)} L ${coords[0].x.toFixed(1)} ${zeroY.toFixed(1)} Z`;

    return { coords, zeroY, linePath, areaPath, innerW };
  }, [visiblePoints, chartWidth]);

  useEffect(() => {
    if (!geometry || geometry.coords.length === 0) return;
    const coord = geometry.coords[activeIndex];
    if (!coord) return;

    if (showingInspection) {
      if (reduceMotion || isScrubbing) {
        cursorX.value = coord.x;
        cursorY.value = coord.y;
      } else {
        cursorX.value = withSpring(coord.x, MOTION_SPRINGS.scrubber);
        cursorY.value = withSpring(coord.y, MOTION_SPRINGS.scrubber);
      }
      cursorOpacity.value = withTiming(1, {
        duration: reduceMotion ? MOTION_DURATIONS.reducedFade : MOTION_DURATIONS.scrubIn,
      });
    } else {
      cursorOpacity.value = withTiming(0, {
        duration: reduceMotion ? MOTION_DURATIONS.reducedFade : MOTION_DURATIONS.scrubOut,
      });
    }
  }, [activeIndex, cursorOpacity, cursorX, cursorY, geometry, isScrubbing, reduceMotion, showingInspection]);

  const updateScrubFromX = useCallback(
    (rawX: number) => {
      if (!geometry || geometry.coords.length === 0) return;
      const clampedX = Math.max(PAD_H, Math.min(chartWidth - PAD_H, rawX));
      let nearestIdx = 0;
      let nearestDist = Infinity;
      for (let i = 0; i < geometry.coords.length; i += 1) {
        const dist = Math.abs(geometry.coords[i].x - clampedX);
        if (dist < nearestDist) {
          nearestDist = dist;
          nearestIdx = i;
        }
      }
      if (lastHapticIdx.current !== nearestIdx) {
        lastHapticIdx.current = nearestIdx;
        Haptics.selectionAsync();
      }
      setScrubIdx(nearestIdx);
    },
    [chartWidth, geometry]
  );

  const beginScrub = useCallback(
    (rawX: number) => {
      setIsScrubbing(true);
      lastHapticIdx.current = null;
      updateScrubFromX(rawX);
    },
    [updateScrubFromX]
  );

  const endScrub = useCallback(() => {
    setIsScrubbing(false);
    setScrubIdx(null);
    lastHapticIdx.current = null;
  }, []);

  const handleTap = useCallback(
    (rawX: number) => {
      if (!geometry || geometry.coords.length === 0) return;
      const clampedX = Math.max(PAD_H, Math.min(chartWidth - PAD_H, rawX));
      let nearestIdx = 0;
      let nearestDist = Infinity;
      for (let i = 0; i < geometry.coords.length; i += 1) {
        const dist = Math.abs(geometry.coords[i].x - clampedX);
        if (dist < nearestDist) {
          nearestDist = dist;
          nearestIdx = i;
        }
      }
      Haptics.selectionAsync();
      setPinnedIdx((prev) => (prev === nearestIdx ? null : nearestIdx));
    },
    [chartWidth, geometry]
  );

  const scrubGesture = Gesture.Pan()
    .activeOffsetX([-6, 6])
    .failOffsetY([-14, 14])
    .onStart((event) => {
      runOnJS(beginScrub)(event.x);
    })
    .onUpdate((event) => {
      runOnJS(updateScrubFromX)(event.x);
    })
    .onFinalize(() => {
      runOnJS(endScrub)();
    });

  const tapGesture = Gesture.Tap().onEnd((event) => {
    runOnJS(handleTap)(event.x);
  });

  const composedGesture = Gesture.Race(scrubGesture, tapGesture);

  const styles = getStyles(colors, isDark);
  const activePoint = visiblePoints[activeIndex];

  const activeBalance = activePoint ? activePoint.balance : netBalance;
  const activeColor =
    activeBalance > 0
      ? colors.accent.green
      : activeBalance < 0
      ? colors.accent.red
      : colors.accent.blue;

  const activeNodeColor = activePoint
    ? activePoint.direction === 'gave'
      ? colors.accent.red
      : colors.accent.green
    : activeColor;

  const hairlineStyle = useAnimatedStyle(() => ({
    opacity: cursorOpacity.value,
    transform: [{ translateX: cursorX.value }],
  }));

  const glowDotStyle = useAnimatedStyle(() => ({
    opacity: cursorOpacity.value,
    transform: [{ translateX: cursorX.value - 11 }, { translateY: cursorY.value - 11 }],
  }));

  const totalVolume = totalYouGave + totalYouGot;
  const gavePct = totalVolume > 0 ? Math.max(6, Math.round((totalYouGave / totalVolume) * 100)) : 50;
  const gotPct = totalVolume > 0 ? Math.max(6, 100 - gavePct) : 50;

  if (!geometry || visiblePoints.length === 0) {
    return null;
  }

  const directionSymbol = activeBalance > 0 ? '▲' : activeBalance < 0 ? '▼' : '●';
  const formattedBalance =
    activeBalance > 0
      ? `+${formatCurrency(activeBalance, currencyCode)}`
      : activeBalance < 0
      ? `-${formatCurrency(Math.abs(activeBalance), currencyCode)}`
      : formatCurrency(0, currencyCode);

  const canStepPrev = activeIndex > 0;
  const canStepNext = activeIndex < visiblePoints.length - 1;

  return (
    <View style={styles.card}>
      <View style={styles.headerRow}>
        <View style={styles.headerMain}>
          <Text style={styles.kicker}>
            {showingInspection ? 'SELECTED ENTRY' : 'BALANCE TIMELINE'}
          </Text>
          {activePoint ? (
            <View style={styles.readoutRow} accessibilityLiveRegion="polite">
              <Text style={[styles.balanceValue, { color: activeColor }]} numberOfLines={1}>
                {directionSymbol} {formattedBalance}
              </Text>
              <Text style={styles.inspectText} numberOfLines={1}>
                {formatDate(activePoint.date)} · {activePoint.direction === 'gave' ? 'Gave' : 'Got'}{' '}
                {formatCurrency(Math.abs(activePoint.delta), currencyCode)}
              </Text>
            </View>
          ) : null}
        </View>
        <View style={[styles.pointPill, showingInspection && { borderColor: `${activeColor}55` }]}>
          <Text style={[styles.pointPillText, showingInspection && { color: activeColor }]}>
            {showingInspection
              ? `${activeIndex + 1}/${visiblePoints.length}`
              : points.length > MAX_VISIBLE_POINTS
              ? `Last ${MAX_VISIBLE_POINTS} of ${points.length}`
              : `${points.length} steps`}
          </Text>
        </View>
      </View>

      <GestureDetector gesture={composedGesture}>
        <View
          style={[styles.chartContainer, { width: chartWidth, height: CHART_HEIGHT }]}
          accessible
          accessibilityRole="adjustable"
          accessibilityLabel={`Balance timeline chart. ${activePoint ? `${formatDate(activePoint.date)}, ${formattedBalance}` : ''}`}
          accessibilityHint="Swipe or use step controls below to inspect entries"
        >
          <Svg width={chartWidth} height={CHART_HEIGHT}>
            <Defs>
              <SvgLinearGradient id="ledgerArea" x1="0%" y1="0%" x2="0%" y2="100%">
                <Stop offset="0%" stopColor={activeColor} stopOpacity="0.28" />
                <Stop offset="100%" stopColor={activeColor} stopOpacity="0.02" />
              </SvgLinearGradient>
            </Defs>

            <Line
              x1={PAD_H}
              y1={geometry.zeroY}
              x2={chartWidth - PAD_H}
              y2={geometry.zeroY}
              stroke={isDark ? 'rgba(255,255,255,0.16)' : 'rgba(15,23,42,0.16)'}
              strokeWidth="1"
              strokeDasharray="4,4"
            />

            <Path d={geometry.areaPath} fill="url(#ledgerArea)" />
            <Path
              d={geometry.linePath}
              fill="none"
              stroke={activeColor}
              strokeWidth="2.5"
              strokeLinecap="round"
              strokeLinejoin="round"
            />

            {geometry.coords.map(({ x, y, point }, idx) => {
              const isSelected = idx === activeIndex && showingInspection;
              const nodeColor = point.direction === 'gave' ? colors.accent.red : colors.accent.green;
              return (
                <Circle
                  key={point.id}
                  cx={x}
                  cy={y}
                  r={isSelected ? 4.8 : 3.2}
                  fill={nodeColor}
                  stroke={isDark ? colors.background.primary : '#FFFFFF'}
                  strokeWidth="1.5"
                />
              );
            })}
          </Svg>

          <Animated.View
            pointerEvents="none"
            style={[
              styles.scrubHairline,
              {
                backgroundColor: isDark ? 'rgba(255,255,255,0.34)' : 'rgba(15,23,42,0.28)',
              },
              hairlineStyle,
            ]}
          />
          <Animated.View
            pointerEvents="none"
            style={[
              styles.scrubGlowRing,
              {
                backgroundColor: `${activeNodeColor}30`,
                borderColor: activeNodeColor,
              },
              glowDotStyle,
            ]}
          >
            <View style={[styles.scrubCoreDot, { backgroundColor: activeNodeColor }]} />
          </Animated.View>
        </View>
      </GestureDetector>

      {visiblePoints.length > 1 ? (
        <View style={styles.stepperRow}>
          <TouchableOpacity
            style={[styles.stepBtn, !canStepPrev && styles.stepBtnDisabled]}
            disabled={!canStepPrev}
            onPress={() => {
              Haptics.selectionAsync();
              setPinnedIdx(Math.max(0, activeIndex - 1));
            }}
            accessibilityRole="button"
            accessibilityLabel="Inspect previous entry"
          >
            <Ionicons name="chevron-back" size={14} color={colors.text.secondary} />
            <Text style={styles.stepBtnText}>Prev</Text>
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.stepResetBtn}
            onPress={() => {
              Haptics.selectionAsync();
              setPinnedIdx(null);
            }}
            accessibilityRole="button"
            accessibilityLabel="Reset chart to latest balance"
          >
            <Text style={[styles.stepResetText, showingInspection && { color: activeColor }]}>
              {showingInspection ? 'Reset to latest' : 'Drag chart to scrub'}
            </Text>
          </TouchableOpacity>

          <TouchableOpacity
            style={[styles.stepBtn, !canStepNext && styles.stepBtnDisabled]}
            disabled={!canStepNext}
            onPress={() => {
              Haptics.selectionAsync();
              setPinnedIdx(Math.min(visiblePoints.length - 1, activeIndex + 1));
            }}
            accessibilityRole="button"
            accessibilityLabel="Inspect next entry"
          >
            <Text style={styles.stepBtnText}>Next</Text>
            <Ionicons name="chevron-forward" size={14} color={colors.text.secondary} />
          </TouchableOpacity>
        </View>
      ) : null}

      <View style={styles.ratioSection}>
        <View style={styles.ratioLabelsRow}>
          <Text style={[styles.ratioLabel, { color: colors.accent.red }]}>
            ▼ You Gave · {formatCurrency(totalYouGave, currencyCode)}
          </Text>
          <Text style={[styles.ratioLabel, { color: colors.accent.green }]}>
            ▲ You Got · {formatCurrency(totalYouGot, currencyCode)}
          </Text>
        </View>
        <View style={styles.ratioTrack}>
          <View style={[styles.ratioFill, { flex: gavePct, backgroundColor: colors.accent.red }]} />
          <View style={styles.ratioGap} />
          <View style={[styles.ratioFill, { flex: gotPct, backgroundColor: colors.accent.green }]} />
        </View>
      </View>
    </View>
  );
};

const getStyles = (colors: any, isDark: boolean) =>
  StyleSheet.create({
    card: {
      backgroundColor: isDark ? colors.glass.card : '#FFFFFF',
      borderRadius: 20,
      padding: 15,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
      gap: 10,
    },
    headerRow: {
      flexDirection: 'row',
      alignItems: 'flex-start',
      justifyContent: 'space-between',
      gap: 8,
      minHeight: 46,
    },
    headerMain: {
      flex: 1,
    },
    kicker: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '800',
      letterSpacing: 0.7,
    },
    readoutRow: {
      marginTop: 2,
      gap: 1,
    },
    balanceValue: {
      fontSize: 16,
      fontWeight: '800',
      fontVariant: ['tabular-nums'],
    },
    inspectText: {
      color: colors.text.secondary,
      fontSize: 11.5,
      fontWeight: '600',
      fontVariant: ['tabular-nums'],
    },
    pointPill: {
      paddingHorizontal: 8,
      paddingVertical: 3,
      borderRadius: 8,
      borderWidth: 1,
      borderColor: 'transparent',
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
    },
    pointPillText: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '700',
      fontVariant: ['tabular-nums'],
    },
    chartContainer: {
      position: 'relative',
      alignSelf: 'center',
    },
    scrubHairline: {
      position: 'absolute',
      top: 6,
      bottom: 6,
      left: 0,
      width: 1.25,
    },
    scrubGlowRing: {
      position: 'absolute',
      top: 0,
      left: 0,
      width: 22,
      height: 22,
      borderRadius: 11,
      borderWidth: 1,
      alignItems: 'center',
      justifyContent: 'center',
    },
    scrubCoreDot: {
      width: 9,
      height: 9,
      borderRadius: 4.5,
    },
    stepperRow: {
      flexDirection: 'row',
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 8,
    },
    stepBtn: {
      flexDirection: 'row',
      alignItems: 'center',
      gap: 2,
      paddingHorizontal: 10,
      paddingVertical: 5,
      borderRadius: 8,
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
      borderWidth: 1,
      borderColor: colors.glass.cardBorder,
    },
    stepBtnDisabled: {
      opacity: 0.4,
    },
    stepBtnText: {
      color: colors.text.secondary,
      fontSize: 11,
      fontWeight: '700',
    },
    stepResetBtn: {
      flex: 1,
      alignItems: 'center',
      paddingVertical: 4,
    },
    stepResetText: {
      color: colors.text.muted,
      fontSize: 10.5,
      fontWeight: '700',
    },
    ratioSection: {
      gap: 6,
      paddingTop: 2,
    },
    ratioLabelsRow: {
      flexDirection: 'row',
      justifyContent: 'space-between',
      gap: 8,
    },
    ratioLabel: {
      fontSize: 11,
      fontWeight: '700',
      fontVariant: ['tabular-nums'],
    },
    ratioTrack: {
      height: 6,
      borderRadius: 3,
      flexDirection: 'row',
      overflow: 'hidden',
      backgroundColor: isDark ? colors.badge.glass : colors.background.secondary,
    },
    ratioFill: {
      height: '100%',
      borderRadius: 3,
    },
    ratioGap: {
      width: 3,
    },
  });
