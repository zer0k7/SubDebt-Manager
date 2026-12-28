package com.subdebt.nativeapp.backup

enum class BackupStepStatus(
    val label: String,
) {
    IDLE("Ready"),
    FINISH_SETUP("Finish backup setup"),
    PREPARING("Preparing"),
    ENCRYPTING("Encrypting"),
    WRITING_FILE("Writing file"),
    UPLOADING("Uploading"),
    CHECKING_COPY("Checking copy"),
    WAITING_WIFI("Waiting for Wi-Fi"),
    FOLDER_ACCESS_LOST("Folder access lost"),
    RECONNECT_GOOGLE("Reconnect Google"),
    QUOTA_FULL("Google Drive quota full"),
    PARTIAL("Partial — Unlock to refresh wallet backup"),
    RECOVERABLE("Recoverable on another phone"),
    DEVICE_ONLY("Only on this installation"),
    COMPLETE("Complete"),
    NO_CHANGES("Checked, no changes"),
    FAILED("Failed"),
}
