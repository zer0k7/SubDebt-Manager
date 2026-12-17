import { Platform } from 'react-native';
import * as TaskManager from 'expo-task-manager';
import * as BackgroundTask from 'expo-background-task';
import { checkAndRunScheduledSnapshot } from './vaultSnapshots';

export const DAILY_BACKUP_BACKGROUND_TASK = 'SUBDEBT_DAILY_BACKUP_TASK_V1';

if (!TaskManager.isTaskDefined(DAILY_BACKUP_BACKGROUND_TASK)) {
  TaskManager.defineTask(DAILY_BACKUP_BACKGROUND_TASK, async () => {
    try {
      await checkAndRunScheduledSnapshot();
      return BackgroundTask.BackgroundTaskResult.Success;
    } catch {
      return BackgroundTask.BackgroundTaskResult.Failed;
    }
  });
}

export const registerDailyBackupBackgroundTask = async (): Promise<void> => {
  if (Platform.OS === 'web') return;
  try {
    const status = await BackgroundTask.getStatusAsync();
    if (status !== BackgroundTask.BackgroundTaskStatus.Available) {
      return;
    }
    const alreadyRegistered = await TaskManager.isTaskRegisteredAsync(DAILY_BACKUP_BACKGROUND_TASK);
    if (!alreadyRegistered) {
      await BackgroundTask.registerTaskAsync(DAILY_BACKUP_BACKGROUND_TASK, {
        minimumInterval: 360,
      });
    }
  } catch {}
};
