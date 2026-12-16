import React, { useRef } from 'react';
import { View, Text, StyleSheet, TouchableOpacity, Animated, StyleProp, ViewStyle } from 'react-native';
import { Swipeable } from 'react-native-gesture-handler';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useTheme } from '../hooks/useTheme';
import { spacing } from '../constants/typography';

interface SwipeableRowProps {
  children?: React.ReactNode;
  onEdit?: () => void;
  onDelete?: () => void;
  actionsContainerStyle?: StyleProp<ViewStyle>;
}

export const SwipeableRow: React.FC<SwipeableRowProps> = ({
  children,
  onEdit,
  onDelete,
  actionsContainerStyle,
}) => {
  const { colors } = useTheme();
  const styles = getStyles(colors);
  const swipeableRef = useRef<Swipeable>(null);

  const renderRightActions = (
    _progress: Animated.AnimatedInterpolation<number>,
    dragX: Animated.AnimatedInterpolation<number>
  ) => {
    const trans = dragX.interpolate({
      inputRange: [-160, 0],
      outputRange: [0, 160],
      extrapolate: 'clamp',
    });

    return (
      <View style={[styles.actionsContainer, actionsContainerStyle]}>
        {onEdit && (
          <Animated.View style={[styles.action, styles.editAction, { transform: [{ translateX: trans }] }]}>
            <TouchableOpacity
              style={styles.actionButton}
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
                swipeableRef.current?.close();
                onEdit();
              }}
            >
              <Ionicons name="create-outline" size={22} color={colors.accent.blue} />
              <Text style={[styles.actionText, { color: colors.accent.blue }]}>Edit</Text>
            </TouchableOpacity>
          </Animated.View>
        )}
        {onDelete && (
          <Animated.View style={[styles.action, styles.deleteAction, { transform: [{ translateX: trans }] }]}>
            <TouchableOpacity
              style={styles.actionButton}
              onPress={() => {
                Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
                swipeableRef.current?.close();
                onDelete();
              }}
            >
              <Ionicons name="trash-outline" size={22} color={colors.accent.red} />
              <Text style={[styles.actionText, { color: colors.accent.red }]}>Delete</Text>
            </TouchableOpacity>
          </Animated.View>
        )}
      </View>
    );
  };

  return (
    <Swipeable
      ref={swipeableRef}
      renderRightActions={renderRightActions}
      friction={2}
      rightThreshold={40}
      overshootRight={false}
    >
      {children}
    </Swipeable>
  );
};

const getStyles = (colors: any) => StyleSheet.create({
  actionsContainer: {
    flexDirection: 'row',
    width: 140,
    marginRight: spacing.base,
  },
  action: {
    flex: 1,
    justifyContent: 'center',
    alignItems: 'center',
    borderRadius: 14,
    marginLeft: spacing.xs,
  },
  editAction: {
    backgroundColor: `${colors.accent.blue}22`,
    borderWidth: 1,
    borderColor: `${colors.accent.blue}55`,
  },
  deleteAction: {
    backgroundColor: `${colors.accent.red}22`,
    borderWidth: 1,
    borderColor: `${colors.accent.red}55`,
  },
  actionButton: {
    flex: 1,
    justifyContent: 'center',
    alignItems: 'center',
    width: '100%',
    paddingVertical: 8,
  },
  actionText: {
    fontSize: 11.5,
    marginTop: 4,
    fontWeight: '700',
  },
});
