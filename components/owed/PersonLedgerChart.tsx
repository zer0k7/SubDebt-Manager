import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { LayoutChangeEvent, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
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
import { getHomePalette } from '../../utils/homeFormat';
import { PersonChartPoint } from '../../utils/personLedger';

interface PersonLedgerChartProps {
  points: PersonChartPoint[];
  totalYouGave: number;
  totalYouGot: number;
  netBalance: number;
  currencyCode: string;
}

const CHART_HEIGHT = 96;
const PAD_TOP = 12;
const PAD_BOTTOM = 12;
const PAD_H = 10;
const MAX_VISIBLE_POINTS = 14;

export const PersonLedgerChart: React.FC<PersonLedgerChartProps> = ({
  points,
  netBalance,
  currencyCode,
}) => {
  const { colors, isDark } = useTheme();
  const palette = useMemo(() => getHomePalette(colors, isDark), [colors, isDark]);
  const { formatCurrency, formatDate } = useSettings();
  const { reduceMotion } = useMotionConfig();
  const [measuredWidth, setMeasuredWidth] = useState(304);
  const chartWidth = Math.max(120, measuredWidth - 24);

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

  const handleLayout = (event: LayoutChangeEvent) => {
    const nextW = Math.floor(event.nativeEvent.layout.width);
    if (nextW > 120 && Math.abs(nextW - measuredWidth) > 2) {
      setMeasuredWidth(nextW);
    }
  };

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
    const innerW = Math.max(80, chartWidth - PAD_H * 2);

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
        : `${linePath} L ${coords[coords.length - 1].x.toFixed(1)} ${CHART_HEIGHT - PAD_BOTTOM} L ${coords[0].x.toFixed(1)} ${CHART_HEIGHT - PAD_BOTTOM} Z`;

    return { coords, zeroY, linePath, areaPath };
  }, [visiblePoints, measuredWidth]);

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
  }, [
    activeIndex,
    cursorOpacity,
    cursorX,
    cursorY,
    geometry,
    isScrubbing,
    reduceMotion,
    showingInspection,
  ]);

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
  const activePoint = visiblePoints[activeIndex];
  const activeBalance = activePoint ? activePoint.balance : netBalance;
  const activeColor =
    activeBalance > 0 ? palette.pos : activeBalance < 0 ? palette.neg : palette.accent;
  const activeNodeColor = activePoint
    ? activePoint.direction === 'gave'
      ? palette.neg
      : palette.pos
    : activeColor;

  const hairlineStyle = useAnimatedStyle(() => ({
    opacity: cursorOpacity.value,
    transform: [{ translateX: cursorX.value }],
  }));

  const glowDotStyle = useAnimatedStyle(() => ({
    opacity: cursorOpacity.value,
    transform: [{ translateX: cursorX.value - 9 }, { translateY: cursorY.value - 9 }],
  }));

  if (!geometry || visiblePoints.length === 0) {
    return null;
  }

  const formattedBalance =
    activeBalance > 0
      ? `+${formatCurrency(activeBalance, currencyCode)}`
      : activeBalance < 0
      ? `−${formatCurrency(Math.abs(activeBalance), currencyCode)}`
      : formatCurrency(0, currencyCode);

  const canStepPrev = activeIndex > 0;
  const canStepNext = activeIndex < visiblePoints.length - 1;

  return (
    <View
      style={[
        styles.card,
        { backgroundColor: palette.surface, borderColor: palette.border },
      ]}
      onLayout={handleLayout}
    >
      <View style={styles.headerRow}>
        <View style={styles.headerMain}>
          <Text style={[styles.title, { color: colors.text.primary }]} numberOfLines={1}>
            Balance trend
          </Text>
          {activePoint ? (
            <Text style={[styles.subtitle, { color: colors.text.muted }]} numberOfLines={1}>
              <Text style={{ color: activeColor, fontWeight: '700' }}>{formattedBalance}</Text>
              {' · '}
              {formatDate(activePoint.date)} · {activePoint.direction === 'gave' ? 'Gave' : 'Got'}{' '}
              {formatCurrency(Math.abs(activePoint.delta), currencyCode)}
            </Text>
          ) : null}
        </View>

        {visiblePoints.length > 1 ? (
          <View style={styles.stepControls}>
            <TouchableOpacity
              style={[
                styles.miniIconBtn,
                { backgroundColor: palette.surfaceMuted },
                !canStepPrev && styles.disabled,
              ]}
              disabled={!canStepPrev}
              onPress={() => {
                Haptics.selectionAsync();
                setPinnedIdx(Math.max(0, activeIndex - 1));
              }}
              accessibilityRole="button"
              accessibilityLabel="Previous entry"
            >
              <Ionicons name="chevron-back" size={14} color={colors.text.secondary} />
            </TouchableOpacity>
            <TouchableOpacity
              style={[
                styles.miniIconBtn,
                { backgroundColor: palette.surfaceMuted },
                !canStepNext && styles.disabled,
              ]}
              disabled={!canStepNext}
              onPress={() => {
                Haptics.selectionAsync();
                setPinnedIdx(Math.min(visiblePoints.length - 1, activeIndex + 1));
              }}
              accessibilityRole="button"
              accessibilityLabel="Next entry"
            >
              <Ionicons name="chevron-forward" size={14} color={colors.text.secondary} />
            </TouchableOpacity>
          </View>
        ) : null}
      </View>

      <GestureDetector gesture={composedGesture}>
        <View
          style={[styles.chartContainer, { width: chartWidth, height: CHART_HEIGHT }]}
          accessible
          accessibilityRole="adjustable"
          accessibilityLabel={`Balance trend chart. ${formattedBalance}`}
        >
          <Svg width={chartWidth} height={CHART_HEIGHT}>
            <Defs>
              <SvgLinearGradient id="ledgerAreaClean" x1="0%" y1="0%" x2="0%" y2="100%">
                <Stop offset="0%" stopColor={activeColor} stopOpacity="0.16" />
                <Stop offset="100%" stopColor={activeColor} stopOpacity="0.0" />
              </SvgLinearGradient>
            </Defs>

            <Line
              x1={PAD_H}
              y1={geometry.zeroY}
              x2={chartWidth - PAD_H}
              y2={geometry.zeroY}
              stroke={palette.divider}
              strokeWidth="1"
              strokeDasharray="3,3"
            />

            <Path d={geometry.areaPath} fill="url(#ledgerAreaClean)" />
            <Path
              d={geometry.linePath}
              fill="none"
              stroke={activeColor}
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
            />

            {geometry.coords.map(({ x, y, point }, idx) => {
              const isSelected = idx === activeIndex && showingInspection;
              const nodeColor = point.direction === 'gave' ? palette.neg : palette.pos;
              return (
                <Circle
                  key={point.id}
                  cx={x}
                  cy={y}
                  r={isSelected ? 4 : 2.6}
                  fill={nodeColor}
                  stroke={palette.surface}
                  strokeWidth="1.2"
                />
              );
            })}
          </Svg>

          <Animated.View
            pointerEvents="none"
            style={[
              styles.scrubHairline,
              {
                backgroundColor: isDark ? 'rgba(255,255,255,0.28)' : 'rgba(15,23,42,0.22)',
              },
              hairlineStyle,
            ]}
          />
          <Animated.View
            pointerEvents="none"
            style={[
              styles.scrubGlowRing,
              {
                backgroundColor: `${activeNodeColor}28`,
                borderColor: activeNodeColor,
              },
              glowDotStyle,
            ]}
          >
            <View style={[styles.scrubCoreDot, { backgroundColor: activeNodeColor }]} />
          </Animated.View>
        </View>
      </GestureDetector>
    </View>
  );
};

const styles = StyleSheet.create({
  card: {
    borderRadius: 18,
    paddingHorizontal: 12,
    paddingTop: 11,
    paddingBottom: 6,
    borderWidth: 1,
    gap: 4,
    overflow: 'hidden',
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  headerMain: {
    flex: 1,
    minWidth: 0,
    gap: 1,
  },
  title: {
    fontSize: 13.5,
    fontWeight: '700',
  },
  subtitle: {
    fontSize: 11.5,
    fontWeight: '500',
    fontVariant: ['tabular-nums'],
  },
  stepControls: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    flexShrink: 0,
  },
  miniIconBtn: {
    width: 26,
    height: 26,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  disabled: {
    opacity: 0.35,
  },
  chartContainer: {
    position: 'relative',
    alignSelf: 'center',
  },
  scrubHairline: {
    position: 'absolute',
    top: 8,
    bottom: 8,
    left: 0,
    width: 1,
  },
  scrubGlowRing: {
    position: 'absolute',
    top: 0,
    left: 0,
    width: 18,
    height: 18,
    borderRadius: 9,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  scrubCoreDot: {
    width: 7,
    height: 7,
    borderRadius: 3.5,
  },
});
