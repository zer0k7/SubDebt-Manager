package com.subdebt.nativeapp.reminders

import com.subdebt.nativeapp.BuildConfig

object ReminderConstants {
    val ACTION_FIRE_SLOT: String = "${BuildConfig.APPLICATION_ID}.action.FIRE_REMINDER_SLOT"
    val ACTION_NOTIFICATION_TAP: String = "${BuildConfig.APPLICATION_ID}.action.NOTIFICATION_TAP"
    const val URI_SCHEME = "subdebt"
    const val URI_HOST = "reminder"

    const val EXTRA_SLOT_KEY = "slot_key"
    const val EXTRA_LOGICAL_KEYS = "logical_keys"
    const val EXTRA_CHANNEL = "channel"
    const val EXTRA_GENERATION = "generation"
    const val EXTRA_ROUTE_KIND = "route_kind"
    const val EXTRA_ITEM_ID = "item_id"

    const val CHANNEL_BILLS = "subdebt_bills_recharges"
    const val CHANNEL_SUBSCRIPTIONS = "subdebt_subscriptions_trials"
    const val CHANNEL_DEBTS_OWE = "subdebt_debts_i_owe"
    const val CHANNEL_CREDITS_OWED = "subdebt_credits_owed_to_me"
    const val CHANNEL_BUDGETS = "subdebt_budgets"
    const val CHANNEL_TEST = "subdebt_diagnostics"

    const val REPAIR_WORK_NAME = "subdebt_reminder_repair"
    const val NOTIFICATION_TAG = "subdebt_reminder"
    const val TEST_NOTIFICATION_ID = 99001
    const val MAX_SCHEDULED_SLOTS = 48
}
