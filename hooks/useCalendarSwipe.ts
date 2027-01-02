import { useRef } from 'react';
import { Animated, PanResponder } from 'react-native';
import { CALENDAR_SWIPE } from '../constants/calendar';
import { MOTION_SPRINGS } from '../constants/motion';
import { swipeDirection } from '../utils/calendar';

export function useCalendarSwipe(reduced: boolean, canMove: (step: number) => boolean, move: (step: number) => void) {
  const x = useRef(new Animated.Value(0)).current;
  const settle = () => {
    if (reduced) x.setValue(0);
    else Animated.spring(x, { ...MOTION_SPRINGS.sheetSnapBack, toValue: 0, useNativeDriver: true }).start();
  };
  const navigate = (step: number) => {
    if (step && canMove(step)) {
      move(step);
      if (!reduced) x.setValue(step * CALENDAR_SWIPE.travel);
    }
    settle();
  };
  const responder = PanResponder.create({
    onMoveShouldSetPanResponderCapture: (_, { dx, dy }) =>
      Math.abs(dx) > CALENDAR_SWIPE.capture && Math.abs(dx) > Math.abs(dy) * 1.4,
    onPanResponderMove: (_, { dx }) => {
      if (reduced) return;
      const limit = CALENDAR_SWIPE.travel;
      x.setValue(Math.min(limit, Math.max(-limit, dx * (canMove(dx < 0 ? 1 : -1) ? 0.65 : 0.14))));
    },
    onPanResponderRelease: (_, { dx, dy, vx }) => navigate(swipeDirection(dx, dy, vx)),
    onPanResponderTerminate: settle,
  });
  return { handlers: responder.panHandlers, navigate, transform: [{ translateX: x }] };
}
