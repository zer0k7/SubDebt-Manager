import React, { useState } from 'react';
import { View, Text, StyleSheet, TouchableOpacity, LayoutChangeEvent } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../../hooks/useTheme';
import { HOME_UTILITY_TOOLS, HomeToolItem } from '../../constants/home';
import { HomePalette } from '../../utils/homeFormat';

interface HomeToolsHubProps {
  palette: HomePalette;
  initialCardWidth: number;
  initialColumns: number;
  gap: number;
  isCompact: boolean;
  onPressTool: (tool: HomeToolItem) => void;
}

export const HomeToolsHub: React.FC<HomeToolsHubProps> = ({
  palette,
  initialCardWidth,
  initialColumns,
  gap,
  isCompact,
  onPressTool,
}) => {
  const { colors } = useTheme();
  const [measuredWidth, setMeasuredWidth] = useState<number>(0);

  const handleLayout = (event: LayoutChangeEvent) => {
    const nextWidth = Math.floor(event.nativeEvent.layout.width);
    if (nextWidth > 0 && Math.abs(nextWidth - measuredWidth) > 1) {
      setMeasuredWidth(nextWidth);
    }
  };

  const columns = measuredWidth > 0 ? (measuredWidth >= 520 ? 3 : 2) : initialColumns;
  const cardWidth =
    measuredWidth > 0
      ? Math.floor((measuredWidth - gap * (columns - 1)) / columns)
      : initialCardWidth;
  const iconBoxSize = isCompact ? 34 : 38;

  return (
    <View style={styles.section}>
      <View style={styles.headerRow}>
        <Text style={[styles.sectionTitle, { color: colors.text.primary }]}>Tools</Text>
        <Text style={[styles.sectionMeta, { color: colors.text.muted }]}>
          {HOME_UTILITY_TOOLS.length} utilities
        </Text>
      </View>

      <View style={[styles.grid, { gap }]} onLayout={handleLayout}>
        {HOME_UTILITY_TOOLS.map((tool) => (
          <TouchableOpacity
            key={tool.id}
            style={[
              styles.card,
              {
                width: cardWidth,
                backgroundColor: palette.surface,
                borderColor: palette.border,
                padding: isCompact ? 10 : 12,
                gap: isCompact ? 8 : 10,
              },
            ]}
            onPress={() => {
              Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
              onPressTool(tool);
            }}
            activeOpacity={0.78}
            accessibilityRole="button"
            accessibilityLabel={`${tool.title}, ${tool.subtitle}`}
          >
            <View
              style={[
                styles.iconBox,
                {
                  width: iconBoxSize,
                  height: iconBoxSize,
                  borderRadius: isCompact ? 11 : 13,
                  backgroundColor: palette.accentSoft,
                },
              ]}
            >
              <Ionicons
                name={tool.icon}
                size={isCompact ? 17 : 19}
                color={palette.accent}
              />
            </View>
            <View style={styles.textWrap}>
              <Text
                style={[
                  styles.title,
                  { color: colors.text.primary, fontSize: isCompact ? 12 : 13 },
                ]}
                numberOfLines={1}
                adjustsFontSizeToFit
                minimumFontScale={0.82}
              >
                {tool.title}
              </Text>
              <Text
                style={[styles.subtitle, { color: colors.text.muted }]}
                numberOfLines={1}
              >
                {tool.subtitle}
              </Text>
            </View>
          </TouchableOpacity>
        ))}
      </View>
    </View>
  );
};

const styles = StyleSheet.create({
  section: {
    gap: 10,
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 4,
  },
  sectionTitle: {
    fontSize: 16,
    fontWeight: '700',
    letterSpacing: -0.2,
  },
  sectionMeta: {
    fontSize: 12,
    fontWeight: '500',
  },
  grid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
  },
  card: {
    flexDirection: 'row',
    alignItems: 'center',
    borderRadius: 20,
    borderWidth: 1,
    overflow: 'hidden',
  },
  iconBox: {
    flexShrink: 0,
    alignItems: 'center',
    justifyContent: 'center',
  },
  textWrap: {
    flex: 1,
    minWidth: 0,
    gap: 1,
  },
  title: {
    fontWeight: '700',
  },
  subtitle: {
    fontSize: 11.5,
    fontWeight: '500',
  },
});
