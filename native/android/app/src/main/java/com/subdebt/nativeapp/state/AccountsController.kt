package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.CreateAccountRequest
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.OperationIds
import com.subdebt.nativeapp.data.SetAccountArchivedRequest
import com.subdebt.nativeapp.data.UpdateAccountRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AccountsController(
    private val repository: LedgerRepository,
    private val uiState: MutableStateFlow<RootUiState>,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataChanged: () -> Unit,
) {
    fun refreshAccounts() {
        scope.launch {
            repository.loadAccounts().fold(
                onSuccess = { snap ->
                    uiState.update {
                        val selected =
                            it.accounts.selectedAccountId?.takeIf { id ->
                                snap.accounts.any { acc -> acc.id == id }
                            }
                        it.copy(
                            accounts =
                                it.accounts.copy(
                                    isLoading = false,
                                    accounts = snap.accounts,
                                    selectedAccountId = selected,
                                    errorMessage = null,
                                ),
                        )
                    }
                    uiState.value.accounts.selectedAccountId
                        ?.let { refreshAccountPassbook(it) }
                },
                onFailure = { err ->
                    uiState.update {
                        it.copy(accounts = it.accounts.copy(isLoading = false, errorMessage = err.toUserMessage()))
                    }
                },
            )
        }
    }

    fun openAccount(accountId: String) {
        uiState.update { it.copy(accounts = it.accounts.copy(selectedAccountId = accountId)) }
        refreshAccountPassbook(accountId)
    }

    fun closeAccountPassbook() {
        uiState.update {
            it.copy(accounts = it.accounts.copy(selectedAccountId = null, passbook = null, passbookSearch = ""))
        }
    }

    fun onPassbookSearchChanged(query: String) {
        uiState.update { it.copy(accounts = it.accounts.copy(passbookSearch = query)) }
        uiState.value.accounts.selectedAccountId
            ?.let { refreshAccountPassbook(it) }
    }

    fun refreshAccountPassbook(
        accountId: String,
        append: Boolean = false,
    ) {
        val current = uiState.value.accounts.passbook
        val offset = if (append && current != null && current.account.id == accountId) current.events.size else 0
        val search =
            uiState.value.accounts.passbookSearch
                .takeIf { it.isNotBlank() }
        scope.launch {
            repository.loadAccountPassbook(accountId, search, offset = offset).fold(
                onSuccess = { pb ->
                    val merged =
                        if (append && current != null && current.account.id == accountId) {
                            pb.copy(events = current.events + pb.events)
                        } else {
                            pb
                        }
                    uiState.update { it.copy(accounts = it.accounts.copy(passbook = merged, errorMessage = null)) }
                },
                onFailure = { err ->
                    uiState.update { it.copy(accounts = it.accounts.copy(errorMessage = err.toUserMessage())) }
                },
            )
        }
    }

    fun openNewAccountSheet() {
        uiState.update {
            it.copy(
                showQuickAddChooser = false,
                accountForm = AccountFormState(isOpen = true, operationId = OperationIds.generate()),
            )
        }
    }

    fun openEditAccountSheet(account: DomainAccountSummary) {
        uiState.update {
            it.copy(
                accountForm =
                    AccountFormState(
                        isOpen = true,
                        editingAccountId = account.id,
                        name = account.name,
                        accountType = account.accountType,
                        maskedIdentifier = account.maskedIdentifier.orEmpty(),
                        allowOverdraft = account.allowOverdraft,
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun dismissAccountForm() {
        uiState.update { it.copy(accountForm = AccountFormState()) }
    }

    fun onAccountFormChanged(
        name: String? = null,
        type: DomainAccountType? = null,
        maskedId: String? = null,
        openingBalance: String? = null,
        allowOverdraft: Boolean? = null,
    ) {
        uiState.update {
            val f = it.accountForm
            it.copy(
                accountForm =
                    f.copy(
                        name = name ?: f.name,
                        accountType = type ?: f.accountType,
                        maskedIdentifier = maskedId ?: f.maskedIdentifier,
                        openingBalanceInput = openingBalance ?: f.openingBalanceInput,
                        allowOverdraft = allowOverdraft ?: f.allowOverdraft,
                        errorMessage = null,
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun submitAccountForm() {
        val form = uiState.value.accountForm
        if (form.isSubmitting) return
        if (form.name.trim().isEmpty()) {
            uiState.update { it.copy(accountForm = it.accountForm.copy(errorMessage = "Enter an account name.")) }
            return
        }
        scope.launch {
            uiState.update { it.copy(accountForm = it.accountForm.copy(isSubmitting = true, errorMessage = null)) }
            val result =
                if (form.editingAccountId == null) {
                    repository.createAccount(
                        CreateAccountRequest(
                            form.operationId,
                            form.name,
                            form.accountType,
                            DEFAULT_CURRENCY,
                            form.maskedIdentifier.takeIf { it.isNotBlank() },
                            form.openingBalanceInput.ifBlank { "0" },
                            todayProvider(),
                            form.allowOverdraft,
                            nowProvider(),
                        ),
                    )
                } else {
                    repository.updateAccount(
                        UpdateAccountRequest(
                            form.operationId,
                            form.editingAccountId,
                            form.name,
                            form.maskedIdentifier.takeIf { it.isNotBlank() },
                            form.allowOverdraft,
                            nowProvider(),
                        ),
                    )
                }
            result.fold(
                onSuccess = {
                    uiState.update { it.copy(accountForm = AccountFormState(), bannerMessage = "Account saved.") }
                    onDataChanged()
                },
                onFailure = { err ->
                    uiState.update {
                        it.copy(accountForm = it.accountForm.copy(isSubmitting = false, errorMessage = err.toUserMessage()))
                    }
                },
            )
        }
    }

    fun toggleAccountArchived(account: DomainAccountSummary) {
        scope.launch {
            repository
                .setAccountArchived(
                    SetAccountArchivedRequest(OperationIds.generate(), account.id, !account.isArchived, nowProvider()),
                ).fold(
                    onSuccess = {
                        uiState.update {
                            it.copy(bannerMessage = if (account.isArchived) "Account reopened." else "Account archived. History preserved.")
                        }
                        onDataChanged()
                    },
                    onFailure = { err ->
                        uiState.update { it.copy(bannerMessage = err.toUserMessage()) }
                    },
                )
        }
    }
}
