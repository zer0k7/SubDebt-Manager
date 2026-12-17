import React, { useEffect, useMemo, useState } from 'react';
import {
  View,
  Text,
  StyleSheet,
  TouchableOpacity,
  useWindowDimensions,
} from 'react-native';
import Svg, {
  Defs,
  LinearGradient as SvgLinearGradient,
  Stop,
  Path,
  Line,
  Circle,
} from 'react-native-svg';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { useSettings } from '../../context/SettingsContext';
import { PersonChartPoint } from '../../utils/personLedger';

interface PersonLedgerChartProps {
  points: PersonChartPoint[];
  totalYouGave: number;
  totalYouGot: number;
  netBalance: number;
  currencyCode: string;
}

const CHART_HEIGHT = 136;
const PAD_TOP = 16;
const PAD_BOTTOM = 16;
const PAD_H = 14;

export const PersonLedgerChart: React.FC<PersonLedgerChartProps> = ({
  points,
  totalYouGave,
  totalYouGot,
  netBalance,
  currencyCode,
}) => {
  const { colors, isDark } = useTheme();
  const { formatCurrency, formatDate } = useSettings();
  const { width: windowWidth } = useWindowDimensions();
  const chartWidth = Math.max(240, windowWidth - 64);

  const visiblePoints = useMemo(() => {
    if (points.length <= 14) return points;
    return points.slice(-14);
  }, [points]);

  const [selectedIdx, setSelectedIdx] = useState<number | null>(null);

  useEffect(() => {
    setSelectedIdx(null);
  }, [points.length]);

  const activeIndex =
    selectedIdx !== null && selectedIdx < visiblePoints.length
      ? selectedIdx
      : visiblePoints.length - 1;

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

    return { coords, zeroY, linePath, areaPath };
  }, [visiblePoints, chartWidth]);

  const styles = getStyles(colors, isDark);
  const activePoint = visiblePoints[activeIndex];
  const dominantColor =
    netBalance > 0
      ? colors.accent.green
      : netBalance < 0
      ? colors.accent.red
      : colors.accent.blue;

  const totalVolume = totalYouGave + totalYouGot;
  const gavePct = totalVolume > 0 ? Math.max(6, Math.round((totalYouGave / totalVolume) * 100)) : 50;
  const gotPct = totalVolume > 0 ? Math.max(6, 100 - gavePct) : 50;

  if (!geometry || visiblePoints.length === 0) {
    return null;
  }

  return (
    <View style={styles.card}>
      <View style={styles.headerRow}>
        <View style={{ flex: 1 }}>
          <Text style={styles.kicker}>BALANCE TIMELINE</Text>
          {activePoint ? (
            <Text style={styles.inspectText} numberOfLines={1}>
              {formatDate(activePoint.date)} · {activePoint.direction === 'gave' ? 'Gave' : 'Got'}{' '}
              {formatCurrency(Math.abs(activePoint.delta), currencyCode)} →{' '}
              <Text style={{ color: dominantColor, fontWeight: '800' }}>
                {activePoint.balance > 0
                  ? `+${formatCurrency(activePoint.balance, currencyCode)}`
                  : activePoint.balance < 0
                  ? `-${formatCurrency(Math.abs(activePoint.balance), currencyCode)}`
                  : formatCurrency(0, currencyCode)}
              </Text>
            </Text>
          ) : null}
        </View>
        <View style={styles.pointPill}>
          <Text style={styles.pointPillText}>
            {points.length > 14 ? `Last 14 of ${points.length}` : `${points.length} steps`}
          </Text>
        </View>
      </View>

      <View style={[styles.chartContainer, { width: chartWidth, height: CHART_HEIGHT }]}>
        <Svg width={chartWidth} height={CHART_HEIGHT}>
          <Defs>
            <SvgLinearGradient id="ledgerArea" x1="0%" y1="0%" x2="0%" y2="100%">
              <Stop offset="0%" stopColor={dominantColor} stopOpacity="0.28" />
              <Stop offset="100%" stopColor={dominantColor} stopOpacity="0.02" />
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

          {geometry.areaPath ? (
            <Path d={geometry.areaPath} fill="url(#ledgerArea)" />
          ) : null}

          {geometry.linePath ? (
            <Path
              d={geometry.linePath}
              fill="none"
              stroke={dominantColor}
              strokeWidth="2.5"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          ) : null}

          {geometry.coords.map(({ x, y, point }, idx) => {
            const isSelected = idx === activeIndex;
            const nodeColor = point.direction === 'gave' ? colors.accent.red : colors.accent.green;
            return (
              <React.Fragment key={point.id}>
                {isSelected && (
                  <Circle
                    cx={x}
                    cy={y}
                    r={8}
                    fill={`${nodeColor}2E`}
                  />
                )}
                <Circle
                  cx={x}
                  cy={y}
                  r={isSelected ? 4.8 : 3.4}
                  fill={nodeColor}
                  stroke={isDark ? '#0B1120' : '#FFFFFF'}
                  strokeWidth="1.5"
                />
              </React.Fragment>
            );
          })}
        </Svg>

        {geometry.coords.map(({ x, point }, idx) => (
          <TouchableOpacity
            key={`hit-${point.id}`}
            onPress={() => {
              Haptics.selectionAsync();
              setSelectedIdx(idx);
            }}
            style={[
              styles.hitTarget,
              { left: Math.max(0, x - 16) },
            ]}
            activeOpacity={0.7}
          />
        ))}
      </View>

      <View style={styles.ratioSection}>
        <View style={styles.ratioLabelsRow}>
          <Text style={[styles.ratioLabel, { color: colors.accent.red }]}>
            You Gave · {formatCurrency(totalYouGave, currencyCode)}
          </Text>
          <Text style={[styles.ratioLabel, { color: colors.accent.green }]}>
            You Got · {formatCurrency(totalYouGot, currencyCode)}
          </Text>
        </View>
        <View style={styles.ratioTrack}>
          <View style={[styles.ratioFillGave, { flex: gavePct, backgroundColor: colors.accent.red }]} />
          <View style={styles.ratioGap} />
          <View style={[styles.ratioFillGot, { flex: gotPct, backgroundColor: colors.accent.green }]} />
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
      alignItems: 'center',
      justifyContent: 'space-between',
      gap: 8,
    },
    kicker: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '800',
      letterSpacing: 0.7,
    },
    inspectText: {
      color: colors.text.secondary,
      fontSize: 11.5,
      fontWeight: '600',
      marginTop: 2,
    },
    pointPill: {
      paddingHorizontal: 8,
      paddingVertical: 3,
      borderRadius: 8,
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : 'rgba(15,23,42,0.05)',
    },
    pointPillText: {
      color: colors.text.muted,
      fontSize: 10,
      fontWeight: '700',
    },
    chartContainer: {
      position: 'relative',
      alignSelf: 'center',
    },
    hitTarget: {
      position: 'absolute',
      top: 0,
      bottom: 0,
      width: 32,
    },
    ratioSection: {
      gap: 6,
      paddingTop: 4,
    },
    ratioLabelsRow: {
      flexDirection: 'row',
      justifyContent: 'space-between',
      gap: 8,
    },
    ratioLabel: {
      fontSize: 11,
      fontWeight: '700',
    },
    ratioTrack: {
      height: 6,
      borderRadius: 3,
      flexDirection: 'row',
      overflow: 'hidden',
      backgroundColor: isDark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.05)',
    },
    ratioFillGave: {
      height: '100%',
      borderRadius: 3,
    },
    ratioGap: {
      width: 3,
    },
    ratioFillGot: {
      height: '100%',
      borderRadius: 3,
    },
  });
