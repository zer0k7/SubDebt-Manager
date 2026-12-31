package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.DomainAccountSummary

internal fun MoneyEventFormState.selectAccount(
    id: String,
    currency: String,
    slot: EntryAccountSlot,
    accounts: List<DomainAccountSummary>,
): MoneyEventFormState {
    if (slot == EntryAccountSlot.DESTINATION) return copy(toAccountId = id)
    val candidates = accounts.filter { !it.isArchived && it.currency == currency && it.id != id }
    val target = candidates.firstOrNull { it.id == toAccountId } ?: candidates.firstOrNull()
    return copy(
        accountId = id,
        unlinked = false,
        currency = currency,
        toAccountId = target?.id.orEmpty(),
        evenSplitPreview = evenSplitPreview.takeIf { currency == this.currency },
    )
}

internal fun MoneyEventFormState.accountIssue(accounts: List<DomainAccountSummary>): String? {
    fun eligible(id: String) = accounts.any { !it.isArchived && it.id == id && it.currency == currency }
    if (activeTab == MoneyEntryTab.EXPENSE && unlinked) return null
    if (!eligible(accountId)) return "Create or select an account first."
    if (activeTab == MoneyEntryTab.TRANSFER && (accountId == toAccountId || !eligible(toAccountId))) {
        return "Select a different $currency account to receive the transfer."
    }
    return null
}
