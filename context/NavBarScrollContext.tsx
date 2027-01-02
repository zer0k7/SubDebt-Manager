import React, { createContext, useCallback, useContext, useMemo, useRef, useState } from 'react';
import { NativeScrollEvent, NativeSyntheticEvent } from 'react-native';
import { FLOATING_NAV_METRICS } from '../constants/navigation';

export type NavCollapseState = 'expanded' | 'compact' | 'mini';

interface NavBarScrollContextValue {
  collapseState: NavCollapseState;
  expandNav: () => void;
  resetForTabChange: () => void;
  setCollapseState: (next: NavCollapseState) => void;
  handleScrollOffset: (offsetY: number) => void;
  onScroll: (event: NativeSyntheticEvent<NativeScrollEvent>) => void;
}

const defaultContext: NavBarScrollContextValue = {
  collapseState: 'expanded',
  expandNav: () => {},
  resetForTabChange: () => {},
  setCollapseState: () => {},
  handleScrollOffset: () => {},
  onScroll: () => {},
};

const NavBarScrollContext = createContext<NavBarScrollContextValue>(defaultContext);

export const NavBarScrollProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [collapseState, setCollapseStateRaw] = useState<NavCollapseState>('expanded');
  const stateRef = useRef<NavCollapseState>('expanded');
  const lastYRef = useRef(0);

  const commitState = useCallback((next: NavCollapseState) => {
    if (stateRef.current !== next) {
      stateRef.current = next;
      setCollapseStateRaw(next);
    }
  }, []);

  const expandNav = useCallback(() => {
    commitState('expanded');
  }, [commitState]);

  const resetForTabChange = useCallback(() => {
    lastYRef.current = 0;
    commitState('expanded');
  }, [commitState]);

  const handleScrollOffset = useCallback(
    (offsetY: number) => {
      const y = Math.max(0, offsetY);
      const delta = y - lastYRef.current;
      lastYRef.current = y;

      if (y <= FLOATING_NAV_METRICS.topResetOffset) {
        commitState('expanded');
        return;
      }

      if (delta <= -FLOATING_NAV_METRICS.upDeltaToExpand) {
        commitState('expanded');
        return;
      }

      if (delta >= FLOATING_NAV_METRICS.downDeltaToCollapse) {
        if (y >= FLOATING_NAV_METRICS.miniThreshold) {
          commitState('mini');
        } else if (y >= FLOATING_NAV_METRICS.compactThreshold) {
          commitState('compact');
        }
      }
    },
    [commitState]
  );

  const onScroll = useCallback(
    (event: NativeSyntheticEvent<NativeScrollEvent>) => {
      handleScrollOffset(event.nativeEvent.contentOffset.y);
    },
    [handleScrollOffset]
  );

  const value = useMemo(
    () => ({
      collapseState,
      expandNav,
      resetForTabChange,
      setCollapseState: commitState,
      handleScrollOffset,
      onScroll,
    }),
    [collapseState, commitState, expandNav, handleScrollOffset, onScroll, resetForTabChange]
  );

  return <NavBarScrollContext.Provider value={value}>{children}</NavBarScrollContext.Provider>;
};

export function useNavBarScroll(): NavBarScrollContextValue {
  return useContext(NavBarScrollContext);
}
