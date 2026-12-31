package com.subdebt.nativeapp.data

import com.subdebt.core.LedgerException

sealed class LedgerFailure(
    val userMessage: String,
) : Exception(userMessage) {
    class Validation(
        message: String,
    ) : LedgerFailure(message)

    class InvalidAmount(
        message: String,
    ) : LedgerFailure(message)

    data object Overflow : LedgerFailure("Amount is too large to record safely.")

    data object CurrencyMismatch : LedgerFailure("Currencies do not match. Use matching currency accounts.")

    data object NotFound : LedgerFailure("The requested record could not be found.")

    data object OperationConflict : LedgerFailure("This save attempt conflicted with an earlier request. Try again.")

    class ReallocationRequired(
        val allocatedMinor: Long,
        message: String,
    ) : LedgerFailure(message)

    class OverpaymentRequired(
        val excessMinor: Long,
        message: String,
    ) : LedgerFailure(message)

    class InsufficientFunds(
        val availableMinor: Long,
        message: String,
    ) : LedgerFailure(message)

    class RefundLimitExceeded(
        val refundableMinor: Long,
        message: String,
    ) : LedgerFailure(message)

    data object SplitSumMismatch : LedgerFailure("Split amounts must add up exactly to the total.")

    data object SameAccountTransfer : LedgerFailure("Choose two different accounts for a transfer.")

    data object AccountArchived : LedgerFailure("This account is archived. Reopen it before adding transactions.")

    class Storage(
        message: String,
    ) : LedgerFailure(message)

    data object Unexpected : LedgerFailure("Could not complete this action. Your input was kept.")
}

internal inline fun <T> runCoreSafe(block: () -> T): T {
    try {
        return block()
    } catch (ex: LedgerException) {
        throw mapCoreException(ex)
    } catch (_: UnsatisfiedLinkError) {
        throw LedgerFailure.Storage("Native ledger library failed to load on this device.")
    } catch (_: Throwable) {
        throw LedgerFailure.Unexpected
    }
}

private fun mapCoreException(ex: LedgerException): LedgerFailure =
    when (ex) {
        is LedgerException.ValidationFailed -> LedgerFailure.Validation(mapValidationCode(ex.code))
        is LedgerException.InvalidAmount -> LedgerFailure.InvalidAmount(mapAmountCode(ex.code))
        is LedgerException.AmountOverflow -> LedgerFailure.Overflow
        is LedgerException.CurrencyMismatch -> LedgerFailure.CurrencyMismatch
        is LedgerException.NotFound -> LedgerFailure.NotFound
        is LedgerException.OperationIdConflict -> LedgerFailure.OperationConflict
        is LedgerException.ReallocationRequired ->
            LedgerFailure.ReallocationRequired(
                ex.allocatedMinor,
                "This entry has linked repayments. Reverse those repayments before lowering or reversing it.",
            )
        is LedgerException.OverpaymentRequiresChoice ->
            LedgerFailure.OverpaymentRequired(
                ex.excessMinor,
                "This amount exceeds what is open. Confirm starting a separate entry in the opposite direction or lower the amount.",
            )
        is LedgerException.InsufficientFunds ->
            LedgerFailure.InsufficientFunds(
                ex.availableMinor,
                "Not enough funds in this account. Choose another account or enable overdraft in account settings.",
            )
        is LedgerException.RefundLimitExceeded ->
            LedgerFailure.RefundLimitExceeded(
                ex.refundableMinor,
                "Refund exceeds the remaining refundable amount for this entry or category.",
            )
        is LedgerException.SplitSumMismatch -> LedgerFailure.SplitSumMismatch
        is LedgerException.SameAccountTransfer -> LedgerFailure.SameAccountTransfer
        is LedgerException.AccountArchived -> LedgerFailure.AccountArchived
        is LedgerException.InvalidState ->
            LedgerFailure.Validation(
                when (ex.code) {
                    "has_linked_refunds" -> "Reverse linked refunds before reversing this entry."
                    "event_linked_to_plan" -> "Unlink this payment from its plan before reversing it."
                    "event_already_linked" -> "This expense is already linked to another plan occurrence."
                    "occurrence_closed" -> "This occurrence is already closed or settled."
                    "occurrence_has_payments" -> "Reverse or unlink payments before skipping this occurrence."
                    "original_event_reversed", "event_reversed", "event_already_reversed" -> "This entry was already reversed."
                    "event_not_refundable" -> "Only spending and shared bill entries can be refunded."
                    else -> "This action is not valid for the current entry state."
                },
            )
        is LedgerException.MigrationFailed -> LedgerFailure.Storage("Database schema upgrade could not complete safely.")
        is LedgerException.StorageException -> LedgerFailure.Storage("Could not save to local storage. Try again.")
        is LedgerException.InternalException -> LedgerFailure.Unexpected
    }

private fun mapValidationCode(code: String): String =
    when (code) {
        "person_name_required" -> "Enter a name for this person."
        "person_name_too_long" -> "Keep the name under 120 characters."
        "account_name_required" -> "Enter an account name."
        "account_name_too_long" -> "Keep the account name under 80 characters."
        "plan_name_required" -> "Enter a name for this plan or bill."
        "custom_interval_required" -> "Enter a valid day interval greater than zero."
        "my_share_exceeds_total" -> "Your share cannot exceed the total plan amount."
        "payment_exceeds_due" -> "Payment exceeds the remaining due amount."
        "invalid_reminder_time" -> "Choose a valid reminder time."
        "category_required", "split_category_required" -> "Enter a category."
        "participants_required" -> "Add at least one person for a shared bill."
        "invalid_date_format", "invalid_date_year", "invalid_date_month", "invalid_date_day", "invalid_calendar_day", "date_out_of_range" ->
            "Enter a valid calendar date."
        "invalid_month_key" -> "Enter a valid month (YYYY-MM)."
        "invalid_currency_code" -> "Use a valid 3-letter currency code."
        "target_obligation_required" -> "Select an open entry to apply this payment."
        "target_direction_mismatch" -> "Select an open entry in the opposite direction."
        "field_too_long" -> "This field is too long."
        "unsupported_legacy_format", "invalid_schema" -> "Use a supported Expo JSON export or the original encrypted backup."
        "invalid_legacy_json" -> "Invalid JSON. Select an intact export."
        "ledger_changed_preview_again" -> "Your ledger changed. Review the backup again before restoring."
        "empty_replace_blocked" -> "This file has no financial records. Use Merge to keep existing records."
        "previous_partial_import_use_replace_after_review" -> "An earlier import overlaps this file. Check the snapshot before replacing."
        "passbook_missing_account_restore_full_backup", "missing_transfer_destination" -> "Missing account. Choose a complete export."
        "repayments_exceed_principal" -> "A repayment exceeds the original balance. Check the payments in the export."
        "missing_activity_date", "missing_payment_date", "missing_plan_expiry", "invalid_export_date" -> "Check the dates in the export."
        else ->
            when {
                code.startsWith("balance_mismatch_account_") ->
                    "Passbook balance mismatch for ${code.removePrefix("balance_mismatch_account_")}. Check the export."
                code.startsWith("changed_record_") ->
                    "Conflicting record ${code.removePrefix("changed_record_").removeSuffix("_merge_blocked")}. Review before replacing."
                code.startsWith("duplicate_") || code.startsWith("missing_") || code.startsWith("incomplete_") ->
                    "Check the export for ${code.replace('_',' ')}."
                else -> "Check your input and try again."
            }
    }

private fun mapAmountCode(code: String): String =
    when (code) {
        "empty" -> "Enter an amount."
        "must_be_positive" -> "Enter an amount greater than zero."
        "negative_not_allowed" -> "Do not use a negative sign."
        "excess_precision" -> "Too many decimal places for this currency."
        else -> "Enter a valid amount."
    }
