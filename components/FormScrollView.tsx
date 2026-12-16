import React from 'react';
import { KeyboardAwareScrollView, KeyboardAwareScrollViewProps } from 'react-native-keyboard-controller';

export const FormScrollView: React.FC<KeyboardAwareScrollViewProps> = ({
  children,
  style,
  bottomOffset = 40,
  extraKeyboardSpace = 24,
  keyboardShouldPersistTaps = 'handled',
  showsVerticalScrollIndicator = false,
  ...rest
}) => {
  return (
    <KeyboardAwareScrollView
      style={[{ flex: 1 }, style]}
      bottomOffset={bottomOffset}
      extraKeyboardSpace={extraKeyboardSpace}
      keyboardShouldPersistTaps={keyboardShouldPersistTaps}
      showsVerticalScrollIndicator={showsVerticalScrollIndicator}
      {...rest}
    >
      {children}
    </KeyboardAwareScrollView>
  );
};
