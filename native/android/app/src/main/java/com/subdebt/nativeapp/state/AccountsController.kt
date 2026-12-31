package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.brands.BrandCatalog
import com.subdebt.nativeapp.brands.BrandRole
import com.subdebt.nativeapp.data.CreateAccountRequest
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.data.LedgerRepository
import com.subdebt.nativeapp.data.OperationIds
import com.subdebt.nativeapp.data.PreferencesRepository
import com.subdebt.nativeapp.data.SetAccountArchivedRequest
import com.subdebt.nativeapp.data.UpdateAccountRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    private val preferences: PreferencesRepository,
) {
    private var listJob: Job? = null
    private var passbookJob: Job? = null

    fun refreshAccounts() {
        listJob?.cancel()
        listJob =
            scope.launch {
                repository.loadAccounts().fold(
                    onSuccess = { snap ->
                        preferences.showImportedDefaults(snap.importedPreferences)
                        uiState.update {
                            val selected =
                                it.accounts.selectedAccountId?.takeIf { id ->
                                    snap.accounts.any { acc -> acc.id == id }
                                }
                            val entry = it.moneyEventForm
                            val first = snap.accounts.firstOrNull { account -> !account.isArchived }
                            val draft =
                                if (entry.isOpen &&
                                    entry.activeTab != MoneyEntryTab.EXPENSE &&
                                    !entry.unlinked &&
                                    entry.accountId.isEmpty() &&
                                    first != null &&
                                    !entry.isSubmitting
                                ) {
                                    entry.selectAccount(first.id, first.currency, EntryAccountSlot.SOURCE, snap.accounts)
                                } else {
                                    entry
                                }
                            it.copy(
                                moneyEventForm = draft,
                                accounts =
                                    it.accounts.copy(
                                        isLoading = false,
                                        accounts = snap.accounts,
                                        importedCategories = snap.importedCategories,
                                        totals = snap.totalsByCurrency,
                                        passbook = it.accounts.passbook?.takeIf { book -> book.account.id == selected },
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
        uiState.update {
            it.copy(accounts = it.accounts.copy(selectedAccountId = accountId, passbook = null, passbookSearch = "", errorMessage = null))
        }
        refreshAccountPassbook(accountId)
    }

    fun closeAccountPassbook() {
        passbookJob?.cancel()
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
        passbookJob?.cancel()
        passbookJob =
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

    fun createForEntry(slot: EntryAccountSlot) {
        uiState.update {
            val entry = it.moneyEventForm
            if (!entry.isOpen || entry.isSubmitting || it.accountForm.isOpen) return@update it
            it.copy(accountForm = AccountFormState(isOpen = true, returnTo = slot, currency = entry.currency))
        }
    }

    fun chooseBrand(id: String?) {
        uiState.update {
            val form = it.accountForm
            if (form.isSubmitting) return@update it
            val previous = form.brandId?.let { key -> BrandCatalog.byId[key] }
            val next = id?.let { key -> BrandCatalog.byId[key] }
            val autoName = form.name.isBlank() || form.name == previous?.displayName
            val name = if (autoName && next != null && next.role != BrandRole.GENERIC) next.displayName else form.name
            it.copy(accountForm = form.copy(brandId = id, name = name, errorMessage = null, operationId = OperationIds.generate()))
        }
    }

    fun openEditAccountSheet(
        account: DomainAccountSummary,
        brandId: String? = null,
    ) {
        uiState.update {
            it.copy(
                accountForm =
                    AccountFormState(
                        isOpen = true,
                        editingAccountId = account.id,
                        brandId = brandId,
                        currency = account.currency,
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
        uiState.update { if (it.accountForm.isSubmitting) it else it.copy(accountForm = AccountFormState()) }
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
            if (f.isSubmitting) return@update it
            it.copy(
                accountForm =
                    f.copy(
                        name = name ?: f.name,
                        accountType = type ?: f.accountType,
                        maskedIdentifier = maskedId?.filter(Char::isDigit)?.takeLast(4) ?: f.maskedIdentifier,
                        openingBalanceInput = openingBalance ?: f.openingBalanceInput,
                        allowOverdraft = allowOverdraft ?: f.allowOverdraft,
                        errorMessage = null,
                        operationId = OperationIds.generate(),
                    ),
            )
        }
    }

    fun submitAccountForm() {
        val state = uiState.value
        val form = state.accountForm
        if (!form.isOpen || form.isSubmitting) return
        if (form.name.trim().isEmpty()) {
            uiState.update { it.copy(accountForm = it.accountForm.copy(errorMessage = "Enter an account name.")) }
            return
        }
        val saving = state.copy(accountForm = form.copy(isSubmitting = true, errorMessage = null))
        if (!uiState.compareAndSet(state, saving)) return
        scope.launch {
            val result =
                if (form.editingAccountId == null) {
                    repository.createAccount(
                        CreateAccountRequest(
                            form.operationId,
                            form.name,
                            form.accountType,
                            form.currency,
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
                onSuccess = { result ->
                    val id = form.editingAccountId ?: result.createdEntityId
                    val brandSaved =
                        try {
                            if (id != null && (form.brandId != null || form.editingAccountId != null)) {
                                preferences.setAccountBrand(id, form.brandId)
                            }
                            true
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            false
                        }
                    uiState.update {
                        val draft = it.moneyEventForm
                        val resume = form.returnTo
                        val next =
                            if (resume != null && id != null && draft.isOpen) {
                                draft
                                    .selectAccount(id, form.currency, resume, it.accounts.accounts)
                                    .copy(operationId = OperationIds.generate(), errorMessage = null)
                            } else {
                                draft
                            }
                        it.copy(
                            accountForm = AccountFormState(),
                            moneyEventForm = next,
                            bannerMessage = if (brandSaved) "Account saved." else "Account saved. Could not save the logo.",
                        )
                    }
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
