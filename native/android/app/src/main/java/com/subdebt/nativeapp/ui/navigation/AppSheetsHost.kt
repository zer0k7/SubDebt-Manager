package com.subdebt.nativeapp.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.export.PdfReportGenerator
import com.subdebt.nativeapp.export.ReceiptStorageHelper
import com.subdebt.nativeapp.state.AppDestination
import com.subdebt.nativeapp.state.AppShellViewModel
import com.subdebt.nativeapp.state.RootUiState
import com.subdebt.nativeapp.ui.screens.AccountFormSheet
import com.subdebt.nativeapp.ui.screens.BudgetSheet
import com.subdebt.nativeapp.ui.screens.CustomizeSheet
import com.subdebt.nativeapp.ui.screens.EntryDetailSheet
import com.subdebt.nativeapp.ui.screens.EntrySheet
import com.subdebt.nativeapp.ui.screens.EventDetailSheet
import com.subdebt.nativeapp.ui.screens.MoneyEventSheet
import com.subdebt.nativeapp.ui.screens.MoreNavigationSheet
import com.subdebt.nativeapp.ui.screens.NewPersonSheet
import com.subdebt.nativeapp.ui.screens.PlanDetailSheet
import com.subdebt.nativeapp.ui.screens.PlanFormSheet
import com.subdebt.nativeapp.ui.screens.QuickAddChooserSheet
import com.subdebt.nativeapp.ui.screens.RefundSheet
import com.subdebt.nativeapp.ui.screens.RemindersSettingsSheet
import com.subdebt.nativeapp.ui.screens.ReportsExportSheet
import com.subdebt.nativeapp.ui.screens.ToolsSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AppSheetsHost(
    state: RootUiState,
    preferences: AppPreferences,
    viewModel: AppShellViewModel,
    onOpenAboutUpdates: () -> Unit,
) {
    val context = LocalContext.current
    val ioScope = rememberCoroutineScope()
    val pdfLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
            val snap = state.reports.preview ?: return@rememberLauncherForActivityResult
            val mask = state.reports.includeMasked
            if (uri != null) {
                viewModel.reports.onReportsChanged { it.copy(isBusy = true, errorMessage = null) }
                ioScope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val out =
                                    context.contentResolver.openOutputStream(uri)
                                        ?: error("Could not open selected location.")
                                out.use { PdfReportGenerator.writeReportPdf(snap, mask, it) }
                            }
                        }
                    result
                        .onSuccess {
                            viewModel.reports.onReportsChanged {
                                it.copy(isBusy = false, statusMessage = "PDF statement saved.")
                            }
                        }.onFailure {
                            viewModel.reports.onReportsChanged {
                                it.copy(isBusy = false, errorMessage = "Could not save PDF.")
                            }
                        }
                }
            }
        }
    val csvLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            val csv = viewModel.reports.takePendingCsvForSave() ?: return@rememberLauncherForActivityResult
            if (uri != null) {
                viewModel.reports.onReportsChanged { it.copy(isBusy = true, errorMessage = null) }
                ioScope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val out =
                                    context.contentResolver.openOutputStream(uri)
                                        ?: error("Could not open selected location.")
                                out.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                            }
                        }
                    result
                        .onSuccess {
                            viewModel.reports.onReportsChanged {
                                it.copy(isBusy = false, statusMessage = "CSV file saved.")
                            }
                        }.onFailure {
                            viewModel.reports.onReportsChanged {
                                it.copy(isBusy = false, errorMessage = "Could not save CSV file.")
                            }
                        }
                }
            }
        }
    LaunchedEffect(state.eventDetail.event?.id) {
        val eid = state.eventDetail.event?.id ?: return@LaunchedEffect
        viewModel.reports.loadReceiptsForEvent(eid)
    }
    LaunchedEffect(state.reports.lastCsvOutput) {
        if (!state.reports.lastCsvOutput.isNullOrBlank()) {
            val filename = "subdebt-statement-${state.reports.dateFrom}.csv"
            if (viewModel.reports.consumeCsvForSave() != null) {
                csvLauncher.launch(filename)
            }
        }
    }

    MoreNavigationSheet(
        isOpen = state.showMoreSheet,
        onOpenAccounts = { viewModel.navigateTo(AppDestination.ACCOUNTS) },
        onOpenPlans = { viewModel.navigateTo(AppDestination.PLANS) },
        onOpenWallet = {
            viewModel.setMoreSheetOpen(false)
            viewModel.security?.setWalletSheetOpen(true)
        },
        onOpenTools = viewModel.reports::openToolsScreen,
        onOpenReports = { viewModel.reports.openReportsSheet(maskDefault = preferences.privacyMaskEnabled) },
        onOpenBackups = {
            viewModel.setMoreSheetOpen(false)
            viewModel.security?.setBackupSheetOpen(true)
        },
        onOpenSettings = {
            viewModel.setMoreSheetOpen(false)
            viewModel.setCustomizeSheetOpen(true)
        },
        onDismiss = { viewModel.setMoreSheetOpen(false) },
    )
    QuickAddChooserSheet(
        isOpen = state.showQuickAddChooser,
        contextDestination = state.activeDestination,
        onAddAccount = viewModel.accounts::openNewAccountSheet,
        onAddMoneyEntry = { viewModel.money.openMoneyEventSheet(it) },
        onAddPlanPreset = { viewModel.plans.openNewPlanSheet(it) },
        onAddPerson = viewModel.people::openNewPersonSheet,
        onQuickLedgerEntry = { dir ->
            viewModel.setQuickAddChooserOpen(false)
            val first = state.people.people.firstOrNull()
            if (first != null) {
                viewModel.people.openEntrySheet(first.person.id, first.person.displayName, dir)
            } else {
                viewModel.people.openNewPersonSheet()
            }
        },
        onDismiss = { viewModel.setQuickAddChooserOpen(false) },
    )
    AccountFormSheet(state.accountForm, {
        viewModel.accounts.onAccountFormChanged(name = it)
    }, {
        viewModel.accounts.onAccountFormChanged(type = it)
    }, {
        viewModel.accounts.onAccountFormChanged(maskedId = it)
    }, {
        viewModel.accounts.onAccountFormChanged(openingBalance = it)
    }, {
        viewModel.accounts.onAccountFormChanged(allowOverdraft = it)
    }, viewModel.accounts::chooseBrand, viewModel.accounts::submitAccountForm, viewModel.accounts::dismissAccountForm)
    if (!state.accountForm.isOpen) {
        MoneyEventSheet(
            state.moneyEventForm,
            state.accounts.accounts,
            state.people.people,
            viewModel.money::onMoneyEventFormChanged,
            viewModel.money::toggleSharedBillParticipant,
            viewModel.money::previewEvenSplit,
            viewModel.accounts::createForEntry,
            viewModel.money::submitMoneyEvent,
            viewModel.money::dismissMoneyEventSheet,
            state.accounts.importedCategories,
        )
    }
    EventDetailSheet(
        state.eventDetail,
        state.receipts.attachments.filter { it.eventId == state.eventDetail.event?.id },
        viewModel.reports::attachReceiptMetadata,
        { attachmentId, eventId ->
            viewModel.reports.removeReceipt(attachmentId, eventId) { relativePath ->
                ReceiptStorageHelper.deleteFile(context.applicationContext, relativePath)
            }
        },
        {
            state.eventDetail.event?.let(viewModel.money::openRefundSheet)
        },
        viewModel.money::onEventReverseReasonChanged,
        viewModel.money::requestConfirmEventReverse,
        viewModel.money::confirmReverseFinancialEvent,
        viewModel.money::dismissEventDetail,
        viewModel.money::editExpense,
    )
    RefundSheet(
        state.refundForm,
        state.accounts.accounts,
        viewModel.money::onRefundFormChanged,
        viewModel.money::submitRefund,
        viewModel.money::dismissRefundSheet,
    )
    BudgetSheet(state.budgetForm, {
        viewModel.money.onBudgetFormChanged(category = it, keepCategory = false)
    }, { viewModel.money.onBudgetFormChanged(capInput = it) }, viewModel.money::submitBudget, viewModel.money::clearBudget, {
        viewModel.money.dismissBudgetSheet()
        viewModel.money.drillDownBudgetCategory(it)
    }, viewModel.money::dismissBudgetSheet)
    PlanFormSheet(
        state.planForm,
        state.accounts.accounts,
        viewModel.plans::onPlanFormChanged,
        viewModel.plans::submitPlanForm,
        viewModel.plans::dismissPlanForm,
    )
    PlanDetailSheet(
        state.planDetail,
        state.accounts.accounts,
        viewModel.plans::onPlanDetailChanged,
        viewModel.plans::openEditPlanSheet,
        viewModel.plans::setPlanStatus,
        viewModel.plans::skipOccurrence,
        viewModel.plans::submitPlanPayment,
        viewModel.plans::linkExistingExpense,
        viewModel.plans::unlinkExpense,
        viewModel.plans::dismissPlanDetail,
    )
    NewPersonSheet(
        state.newPersonForm,
        { viewModel.people.onNewPersonChanged(name = it) },
        { viewModel.people.onNewPersonChanged(phone = it) },
        { viewModel.people.submitNewPerson(true) },
        viewModel.people::dismissNewPersonSheet,
        existingPeople = state.people.people,
    )
    val hasOpp =
        state.personDetail.detail?.openObligations?.any {
            !it.isVoided &&
                it.currency == state.entryForm.currency &&
                it.direction != state.entryForm.direction
        } ==
            true
    EntrySheet(state.entryForm, state.accounts.accounts, hasOpp, viewModel.people::onEntryDirectionChanged, { v ->
        viewModel.people
            .onEntryChanged({
                it.copy(amountInput = v)
            }, true)
    }, { a ->
        viewModel.people.onEntryChanged({
            it.copy(linkedAccountId = a)
        })
    }, { m ->
        viewModel.people.onEntryChanged({
            it.copy(settlementMode = m, targetObligationId = null)
        }, true)
    }, { d ->
        viewModel.people.onEntryChanged({
            it.copy(effectiveDate = d)
        })
    }, { d ->
        viewModel.people.onEntryChanged({
            it.copy(dueDate = d)
        })
    }, { n ->
        viewModel.people.onEntryChanged({
            it.copy(note = n)
        })
    }, { c -> viewModel.people.submitEntry(c) }, viewModel.people::dismissEntrySheet, onOpeningBalanceChange = { v ->
        viewModel.people.onEntryChanged({ it.copy(isOpeningBalance = v) })
    })
    EntryDetailSheet(state.correctionForm, { v ->
        viewModel.people.onCorrectionChanged {
            it.copy(newAmountInput = v)
        }
    }, { v ->
        viewModel.people.onCorrectionChanged {
            it.copy(newEffectiveDate = v)
        }
    }, { v ->
        viewModel.people.onCorrectionChanged {
            it.copy(newDueDate = v)
        }
    }, { v ->
        viewModel.people.onCorrectionChanged {
            it.copy(newNote = v)
        }
    }, { v ->
        viewModel.people.onCorrectionChanged {
            it.copy(reverseReason = v)
        }
    }, viewModel.people::submitObligationCorrection, { s ->
        viewModel.people.onCorrectionChanged {
            it.copy(showConfirmReverse = s)
        }
    }, viewModel.people::submitReversalOrVoid, viewModel.people::dismissEntryDetail)
    ToolsSheet(
        state.tools,
        viewModel.reports::onToolsChanged,
        viewModel.reports::calculateEmi,
        viewModel.reports::calculatePayoff,
        viewModel.reports::saveAndConvertFx,
        {
            viewModel.reports.closeToolsScreen()
            viewModel.reports.openReportsSheet(maskDefault = preferences.privacyMaskEnabled)
        },
        {
            viewModel.reports.closeToolsScreen()
            viewModel.reminders.openRemindersSheet()
        },
        viewModel.reports::closeToolsScreen,
    )
    ReportsExportSheet(
        state.reports,
        viewModel.reports::onReportsChanged,
        viewModel.reports::refreshReportPreview,
        viewModel.reports::generateCsvExport,
        {
            pdfLauncher.launch("subdebt-statement-${state.reports.dateFrom}.pdf")
        },
        viewModel.reports::dismissReportsSheet,
    )
    RemindersSettingsSheet(
        state.showRemindersSheet,
        state.reminders,
        viewModel.reminders::updatePreferences,
        {
            viewModel.reminders.triggerReconcile(true)
        },
        viewModel.reminders::sendTestReminder,
        viewModel.reminders::cancelTestReminder,
        viewModel.reminders::dismissRemindersSheet,
    )
    CustomizeSheet(
        state.showCustomizeSheet,
        preferences,
        viewModel::updateAppearance,
        viewModel::updateAccent,
        viewModel::updateDensity,
        viewModel::updateReducedEffects,
        viewModel::updateReduceMotion,
        viewModel::updateGlassRenderMode,
        viewModel::showIntroductionAgain,
        viewModel.reminders::openRemindersSheet,
        {
            viewModel.security?.setPrivacySheetOpen(true)
        },
        {
            viewModel.security?.setWalletSheetOpen(true)
        },
        {
            viewModel.security?.setBackupSheetOpen(true)
        },
        viewModel::restoreHomeSections,
        {
            viewModel.setTelegramHomeDismissed(false)
        },
        viewModel::markTelegramOpened,
        onOpenAboutUpdates,
    ) { viewModel.setCustomizeSheetOpen(false) }
    SecuritySheetsHost(viewModel, preferences)
}
