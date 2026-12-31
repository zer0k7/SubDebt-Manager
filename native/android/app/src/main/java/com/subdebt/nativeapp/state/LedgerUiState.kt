package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.ActivityFilter
import com.subdebt.nativeapp.data.DomainAccountCurrencyTotal
import com.subdebt.nativeapp.data.DomainAccountPassbook
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.data.DomainActivitySnapshot
import com.subdebt.nativeapp.data.DomainAdjustmentDirection
import com.subdebt.nativeapp.data.DomainCurrencyTotal
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainEvenSplitPreview
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.data.DomainOverpaymentChoice
import com.subdebt.nativeapp.data.DomainOverviewSnapshot
import com.subdebt.nativeapp.data.DomainPeopleFilter
import com.subdebt.nativeapp.data.DomainPersonDetail
import com.subdebt.nativeapp.data.DomainPersonListItem
import com.subdebt.nativeapp.data.DomainSettlementMode
import com.subdebt.nativeapp.data.DomainSettlementPreview
import com.subdebt.nativeapp.data.DomainTimelineItem
import com.subdebt.nativeapp.data.OnboardingGoal
import com.subdebt.nativeapp.data.OperationIds

enum class AppPhase {
    STARTING,
    LOADING_PREFS,
    OPENING_DB,
    ONBOARDING,
    READY,
    RECOVERABLE_ERROR,
}

enum class AppDestination(
    val label: String,
) {
    OVERVIEW("Home"),
    ACCOUNTS("Accounts"),
    ACTIVITY("Spend"),
    PEOPLE("People"),
    PLANS("Plans"),
}

enum class MoneyEntryTab(
    val label: String,
) {
    EXPENSE("Spending"),
    INCOME("Income"),
    TRANSFER("Transfer"),
    SHARED_BILL("Split bill"),
    ADJUSTMENT("Adjust"),
}

data class OverviewUiState(
    val isLoading: Boolean = true,
    val snapshot: DomainOverviewSnapshot? = null,
    val todaySpentMinor: Long? = null,
    val todayExpenseCount: Int? = null,
    val errorMessage: String? = null,
)

data class AccountsUiState(
    val isLoading: Boolean = true,
    val accounts: List<DomainAccountSummary> = emptyList(),
    val totals: List<DomainAccountCurrencyTotal> = emptyList(),
    val selectedAccountId: String? = null,
    val passbook: DomainAccountPassbook? = null,
    val passbookSearch: String = "",
    val errorMessage: String? = null,
    val importedCategories: List<String> = emptyList(),
)

data class ActivityUiState(
    val isLoading: Boolean = true,
    val filter: ActivityFilter = ActivityFilter(),
    val snapshot: DomainActivitySnapshot? = null,
    val errorMessage: String? = null,
)

data class PeopleUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val filter: DomainPeopleFilter = DomainPeopleFilter.ALL,
    val totals: List<DomainCurrencyTotal> = emptyList(),
    val people: List<DomainPersonListItem> = emptyList(),
    val totalPeopleCount: Int = 0,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
)

enum class EntryAccountSlot { SOURCE, DESTINATION }

data class AccountFormState(
    val brandId: String? = null,
    val returnTo: EntryAccountSlot? = null,
    val currency: String = DEFAULT_CURRENCY,
    val isOpen: Boolean = false,
    val editingAccountId: String? = null,
    val name: String = "",
    val accountType: DomainAccountType = DomainAccountType.BANK,
    val maskedIdentifier: String = "",
    val openingBalanceInput: String = "",
    val allowOverdraft: Boolean = false,
    val operationId: String = OperationIds.generate(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

data class MoneyEventFormState(
    val currency: String = DEFAULT_CURRENCY,
    val isOpen: Boolean = false,
    val activeTab: MoneyEntryTab = MoneyEntryTab.EXPENSE,
    val amountInput: String = "",
    val feeInput: String = "",
    val accountId: String = "",
    val toAccountId: String = "",
    val category: String = "General",
    val effectiveDate: String = "",
    val note: String = "",
    val adjustmentDirection: DomainAdjustmentDirection = DomainAdjustmentDirection.INCREASE,
    val enableCategorySplit: Boolean = false,
    val secondSplitCategory: String = "Household",
    val firstSplitAmount: String = "",
    val secondSplitAmount: String = "",
    val userShareInput: String = "",
    val selectedParticipantIds: List<String> = emptyList(),
    val participantAmounts: Map<String, String> = emptyMap(),
    val evenSplitPreview: DomainEvenSplitPreview? = null,
    val operationId: String = OperationIds.generate(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val merchant: String = "",
    val paymentMethod: String? = null,
    val localTime: String? = null,
    val unlinked: Boolean = false,
    val editingId: String? = null,
    val receipt: com.subdebt.nativeapp.export.StoredReceiptFile? = null,
)

data class RefundFormState(
    val isOpen: Boolean = false,
    val originalEvent: DomainFinancialEvent? = null,
    val amountInput: String = "",
    val targetAccountId: String = "",
    val effectiveDate: String = "",
    val note: String = "",
    val categoryAllocations: Map<String, String> = emptyMap(),
    val operationId: String = OperationIds.generate(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

data class BudgetFormState(
    val isOpen: Boolean = false,
    val monthKey: String = "",
    val category: String? = null,
    val capInput: String = "",
    val operationId: String = OperationIds.generate(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

data class EventDetailSheetState(
    val isOpen: Boolean = false,
    val event: DomainFinancialEvent? = null,
    val reverseReason: String = "",
    val showConfirmReverse: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

data class NewPersonFormState(
    val isOpen: Boolean = false,
    val name: String = "",
    val phone: String = "",
    val operationId: String = OperationIds.generate(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

data class EntryFormState(
    val isOpen: Boolean = false,
    val personId: String = "",
    val personName: String = "",
    val direction: DomainDirection = DomainDirection.GAVE,
    val currency: String = DEFAULT_CURRENCY_CODE,
    val amountInput: String = "",
    val linkedAccountId: String? = null,
    val effectiveDate: String = "",
    val dueDate: String = "",
    val note: String = "",
    val isOpeningBalance: Boolean = false,
    val settlementMode: DomainSettlementMode = DomainSettlementMode.NEW_OBLIGATION,
    val targetObligationId: String? = null,
    val preview: DomainSettlementPreview? = null,
    val pendingOverpaymentExcessMinor: Long? = null,
    val operationId: String = OperationIds.generate(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
) {
    companion object {
        const val DEFAULT_CURRENCY_CODE = "INR"
    }
}

data class CorrectionFormState(
    val isOpen: Boolean = false,
    val item: DomainTimelineItem? = null,
    val newAmountInput: String = "",
    val newEffectiveDate: String = "",
    val newDueDate: String = "",
    val newNote: String = "",
    val reverseReason: String = "",
    val showConfirmReverse: Boolean = false,
    val operationId: String = OperationIds.generate(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

data class PersonDetailUiState(
    val isLoading: Boolean = false,
    val detail: DomainPersonDetail? = null,
    val showOpenBreakdown: Boolean = true,
    val hasMoreTimeline: Boolean = false,
    val errorMessage: String? = null,
)

data class OnboardingUiState(
    val selectedGoal: OnboardingGoal? = null,
    val isInterrupted: Boolean = false,
)

data class RootUiState(
    val appPhase: AppPhase = AppPhase.STARTING,
    val startupErrorMessage: String? = null,
    val hasExistingData: Boolean = false,
    val activeDestination: AppDestination = AppDestination.OVERVIEW,
    val onboarding: OnboardingUiState = OnboardingUiState(),
    val overview: OverviewUiState = OverviewUiState(),
    val accounts: AccountsUiState = AccountsUiState(),
    val activity: ActivityUiState = ActivityUiState(),
    val spendDiary: SpendDiaryUiState = SpendDiaryUiState(),
    val tools: ToolsUiState = ToolsUiState(),
    val reports: ReportsExportUiState = ReportsExportUiState(),
    val receipts: ReceiptsUiState = ReceiptsUiState(),
    val plans: PlansUiState = PlansUiState(),
    val reminders: RemindersUiState = RemindersUiState(),
    val people: PeopleUiState = PeopleUiState(),
    val selectedPersonId: String? = null,
    val personDetail: PersonDetailUiState = PersonDetailUiState(),
    val accountForm: AccountFormState = AccountFormState(),
    val moneyEventForm: MoneyEventFormState = MoneyEventFormState(),
    val refundForm: RefundFormState = RefundFormState(),
    val budgetForm: BudgetFormState = BudgetFormState(),
    val eventDetail: EventDetailSheetState = EventDetailSheetState(),
    val planForm: PlanFormState = PlanFormState(),
    val planDetail: PlanDetailSheetState = PlanDetailSheetState(),
    val newPersonForm: NewPersonFormState = NewPersonFormState(),
    val entryForm: EntryFormState = EntryFormState(),
    val correctionForm: CorrectionFormState = CorrectionFormState(),
    val showCustomizeSheet: Boolean = false,
    val showRemindersSheet: Boolean = false,
    val showMoreSheet: Boolean = false,
    val showQuickAddChooser: Boolean = false,
    val bannerMessage: String? = null,
    val pendingOverpaymentChoice: DomainOverpaymentChoice = DomainOverpaymentChoice.REJECT,
)
