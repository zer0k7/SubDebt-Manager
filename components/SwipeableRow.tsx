import React, { useRef } from 'react';
import {
  AccessibilityActionEvent,
  StyleProp,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
  ViewStyle,
} from 'react-native';
import ReanimatedSwipeable, {
  SwipeableMethods,
} from 'react-native-gesture-handler/ReanimatedSwipeable';
import Animated, {
  Extrapolation,
  SharedValue,
  interpolate,
  useAnimatedStyle,
} from 'react-native-reanimated';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { MOTION_DISTANCES } from '../constants/motion';
import { spacing } from '../constants/typography';
import { useMotionConfig } from '../hooks/useMotionConfig';
import { useTheme } from '../hooks/useTheme';

interface SwipeableRowProps {
  children?: React.ReactNode;
  onEdit?: () => void;
  onDelete?: () => void;
  actionsContainerStyle?: StyleProp<ViewStyle>;
}

interface AnimatedActionTileProps {
  progress: SharedValue<number>;
  initialOffset: number;
  reduceMotion: boolean;
  style: StyleProp<ViewStyle>;
  icon: keyof typeof Ionicons.glyphMap;
  label: string;
  color: string;
  onPress: () => void;
}

const AnimatedActionTile: React.FC<AnimatedActionTileProps> = ({
  progress,
  initialOffset,
  reduceMotion,
  style,
  icon,
  label,
  color,
  onPress,
}) => {
  const animatedStyle = useAnimatedStyle(() => {
    if (reduceMotion) {
      const opacity = interpolate(progress.value, [0, 0.15, 1], [0, 1, 1], Extrapolation.CLAMP);
      return { opacity };
    }
    const translateX = interpolate(progress.value, [0, 1], [initialOffset, 0], Extrapolation.CLAMP);
    const scale = interpolate(progress.value, [0, 0.4, 1], [0.88, 0.96, 1], Extrapolation.CLAMP);
    const opacity = interpolate(progress.value, [0, 0.25, 1], [0.2, 0.85, 1], Extrapolation.CLAMP);
    return {
      transform: [{ translateX }, { scale }],
      opacity,
    };
  });

  return (
    <Animated.View style={[style, animatedStyle]}>
      <TouchableOpacity
        style={tileStyles.actionButton}
        onPress={onPress}
        activeOpacity={0.78}
        accessibilityRole="button"
        accessibilityLabel={label}
      >
        <Ionicons name={icon} size={20} color={color} />
        <Text style={[tileStyles.actionText, { color }]} numberOfLines={1}>
          {label}
        </Text>
      </TouchableOpacity>
    </Animated.View>
  );
};

export const SwipeableRow: React.FC<SwipeableRowProps> = ({
  children,
  onEdit,
  onDelete,
  actionsContainerStyle,
}) => {
  const { colors } = useTheme();
  const { reduceMotion } = useMotionConfig();
  const styles = getStyles(colors);
  const swipeableRef = useRef<SwipeableMethods>(null);
  const actionCount = (onEdit ? 1 : 0) + (onDelete ? 1 : 0);

  if (actionCount === 0) {
    return <>{children}</>;
  }

  const panelWidth = actionCount === 2 ? 152 : 76;

  const accessibilityActions = [
    ...(onEdit ? [{ name: 'edit', label: 'Edit item' }] : []),
    ...(onDelete ? [{ name: 'delete', label: 'Delete item' }] : []),
  ];

  const handleAccessibilityAction = (event: AccessibilityActionEvent) => {
    if (event.nativeEvent.actionName === 'edit' && onEdit) {
      Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
      onEdit();
    } else if (event.nativeEvent.actionName === 'delete' && onDelete) {
      Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
      onDelete();
    }
  };

  const renderRightActions = (progress: SharedValue<number>) => (
    <View style={[styles.actionsContainer, { width: panelWidth }, actionsContainerStyle]}>
      {onEdit ? (
        <AnimatedActionTile
          progress={progress}
          initialOffset={
            actionCount === 2
              ? MOTION_DISTANCES.swipeEditOffsetLong
              : MOTION_DISTANCES.swipeActionOffsetShort
          }
          reduceMotion={reduceMotion}
          style={[styles.action, styles.editAction]}
          icon="create-outline"
          label="Edit"
          color={colors.accent.blue}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
            swipeableRef.current?.close();
            onEdit();
          }}
        />
      ) : null}
      {onDelete ? (
        <AnimatedActionTile
          progress={progress}
          initialOffset={MOTION_DISTANCES.swipeActionOffsetShort}
          reduceMotion={reduceMotion}
          style={[styles.action, styles.deleteAction]}
          icon="trash-outline"
          label="Delete"
          color={colors.accent.red}
          onPress={() => {
            Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
            swipeableRef.current?.close();
            onDelete();
          }}
        />
      ) : null}
    </View>
  );

  return (
    <View
      accessibilityActions={accessibilityActions}
      onAccessibilityAction={handleAccessibilityAction}
    >
      <ReanimatedSwipeable
        ref={swipeableRef}
        renderRightActions={renderRightActions}
        friction={1}
        rightThreshold={38}
        overshootRight={!reduceMotion}
        overshootFriction={8}
        dragOffsetFromRightEdge={14}
        activeOffsetX={[-14, 14]}
        failOffsetY={[-12, 12]}
        onSwipeableWillOpen={() => {
          Haptics.selectionAsync();
        }}
      >
        {children}
      </ReanimatedSwipeable>
    </View>
  );
};

const tileStyles = StyleSheet.create({
  actionButton: {
    flex: 1,
    justifyContent: 'center',
    alignItems: 'center',
    width: '100%',
    paddingVertical: 8,
    paddingHorizontal: 4,
  },
  actionText: {
    fontSize: 11,
    fontWeight: '700',
    marginTop: 4,
  },
});

const getStyles = (colors: any) =>
  StyleSheet.create({
    actionsContainer: {
      flexDirection: 'row',
      marginRight: spacing.base,
      marginBottom: 2,
    },
    action: {
      flex: 1,
      justifyContent: 'center',
      alignItems: 'center',
      borderRadius: 14,
      marginLeft: spacing.xs,
    },
    editAction: {
      backgroundColor: `${colors.accent.blue}1F`,
      borderWidth: 1,
      borderColor: `${colors.accent.blue}4D`,
    },
    deleteAction: {
      backgroundColor: `${colors.accent.red}1F`,
      borderWidth: 1,
      borderColor: `${colors.accent.red}4D`,
    },
  });
