import * as ImagePicker from 'expo-image-picker';
import * as FileSystem from 'expo-file-system/legacy';
import { Platform } from 'react-native';

export const WALLET_PHOTOS_DIR = `${FileSystem.documentDirectory}wallet_cards/`;

export const ensureWalletPhotoDirectoryExists = async (): Promise<void> => {
  try {
    const dirInfo = await FileSystem.getInfoAsync(WALLET_PHOTOS_DIR);
    if (!dirInfo.exists) {
      await FileSystem.makeDirectoryAsync(WALLET_PHOTOS_DIR, { intermediates: true });
    }
  } catch {}
};

export const saveWalletPhotoPermanently = async (sourceUri: string): Promise<string> => {
  try {
    await ensureWalletPhotoDirectoryExists();
    const rawExt = sourceUri.split('.').pop()?.split('?')[0] || 'jpg';
    const extension = rawExt.length <= 5 ? rawExt : 'jpg';
    const fileName = `wallet_${Date.now()}_${Math.random().toString(36).substring(2, 7)}.${extension}`;
    const destinationUri = `${WALLET_PHOTOS_DIR}${fileName}`;
    await FileSystem.copyAsync({
      from: sourceUri,
      to: destinationUri,
    });
    return destinationUri;
  } catch {
    return sourceUri;
  }
};

export const pickWalletPhotoFromGallery = async (): Promise<{ uri?: string; error?: string }> => {
  try {
    if (Platform.OS === 'ios') {
      const permission = await ImagePicker.requestMediaLibraryPermissionsAsync();
      if (!permission.granted) {
        return { error: 'Photo library permission is required to attach a card image.' };
      }
    }

    const result = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ['images'],
      allowsEditing: true,
      quality: 0.85,
    });

    if (result.canceled || !result.assets || result.assets.length === 0) {
      return {};
    }

    const uri = await saveWalletPhotoPermanently(result.assets[0].uri);
    return { uri };
  } catch {
    return { error: 'Unable to select image from gallery.' };
  }
};

export const takeWalletPhoto = async (): Promise<{ uri?: string; error?: string }> => {
  try {
    const permission = await ImagePicker.requestCameraPermissionsAsync();
    if (!permission.granted) {
      return { error: 'Camera permission is required to photograph your card.' };
    }

    const result = await ImagePicker.launchCameraAsync({
      allowsEditing: true,
      quality: 0.85,
    });

    if (result.canceled || !result.assets || result.assets.length === 0) {
      return {};
    }

    const uri = await saveWalletPhotoPermanently(result.assets[0].uri);
    return { uri };
  } catch {
    return { error: 'Unable to capture photo with camera.' };
  }
};

export const deleteWalletPhotoFile = async (uri?: string): Promise<void> => {
  if (!uri || !uri.startsWith(WALLET_PHOTOS_DIR)) return;
  try {
    const info = await FileSystem.getInfoAsync(uri);
    if (info.exists) {
      await FileSystem.deleteAsync(uri, { idempotent: true });
    }
  } catch {}
};
