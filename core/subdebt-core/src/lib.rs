pub mod engine;
pub mod engine_timeline;
pub mod error;
mod ffi_functions;
mod ffi_money;
mod ffi_people;
mod ffi_plans;
mod ffi_reports;
mod ffi_security;
pub mod legacy_adapter;
mod legacy_adapter_events;
mod legacy_format;
mod legacy_records;
pub mod model;
pub mod money;
pub mod money_commands;
pub mod money_engine;
pub mod money_model;
pub mod plans_engine;
pub mod plans_model;
pub mod plans_payments_repo;
pub mod plans_queries;
pub mod plans_repo;
pub mod reminders_engine;
pub mod reminders_model;
pub mod reminders_queries;
pub mod reminders_repo;
pub mod reports_model;
pub mod schema;
pub mod security_model;
pub mod store;
pub mod tools_engine;

use std::path::Path;
use std::sync::{Arc, Mutex};

use error::LedgerError;
pub use ffi_functions::{
    calculate_emi, calculate_payoff, convert_manual_fx, format_money_minor, parse_money_to_minor,
    preview_even_split, preview_legacy_expo_backup,
};
use model::*;
use money_model::*;
use plans_model::*;
use reminders_model::*;
use reports_model::*;
use security_model::*;
use store::LedgerStore;

uniffi::setup_scaffolding!();

#[derive(uniffi::Object)]
pub struct LedgerEngine {
    store: Mutex<LedgerStore>,
}

#[uniffi::export]
impl LedgerEngine {
    #[uniffi::constructor]
    pub fn open_at_path(db_path: String) -> Result<Arc<Self>, LedgerError> {
        if db_path.trim().is_empty() {
            return Err(LedgerError::validation("db_path_required"));
        }
        Ok(Arc::new(Self {
            store: Mutex::new(LedgerStore::open_file(Path::new(&db_path))?),
        }))
    }

    #[uniffi::constructor]
    pub fn open_in_memory() -> Result<Arc<Self>, LedgerError> {
        Ok(Arc::new(Self {
            store: Mutex::new(LedgerStore::open_in_memory()?),
        }))
    }

    pub fn startup_info(&self) -> Result<StartupInfo, LedgerError> {
        ffi_money::startup_info(&self.store)
    }
    pub fn current_revision(&self) -> Result<u64, LedgerError> {
        ffi_people::current_revision(&self.store)
    }
    pub fn create_person(
        &self,
        command: CreatePersonCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_people::create_person(&self.store, command)
    }
    #[expect(
        clippy::too_many_arguments,
        reason = "Preserves existing UniFFI exported Kotlin binding signature"
    )]
    pub fn preview_entry(
        &self,
        person_id: String,
        direction: EntryDirection,
        currency: String,
        amount_input: String,
        settlement_mode: SettlementMode,
        target_obligation_id: Option<String>,
        today_date: String,
    ) -> Result<SettlementPreview, LedgerError> {
        ffi_people::preview_entry(
            &self.store,
            person_id,
            direction,
            currency,
            amount_input,
            settlement_mode,
            target_obligation_id,
            today_date,
        )
    }
    pub fn record_entry(&self, command: RecordEntryCommand) -> Result<CommandResult, LedgerError> {
        ffi_people::record_entry(&self.store, command)
    }
    pub fn record_linked_person_entry(
        &self,
        command: RecordLinkedPersonEntryCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::record_linked_person_entry(&self.store, command)
    }
    pub fn correct_obligation(
        &self,
        command: CorrectObligationCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_people::correct_obligation(&self.store, command)
    }
    pub fn reverse_payment(
        &self,
        command: ReversePaymentCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_people::reverse_payment(&self.store, command)
    }
    pub fn void_obligation(
        &self,
        command: VoidObligationCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_people::void_obligation(&self.store, command)
    }
    pub fn update_person(
        &self,
        command: UpdatePersonCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_people::update_person(&self.store, command)
    }
    pub fn set_person_archived(
        &self,
        command: SetPersonArchivedCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_people::set_person_archived(&self.store, command)
    }
    pub fn set_obligation_reminder(
        &self,
        command: SetObligationReminderCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_people::set_obligation_reminder(&self.store, command)
    }
    pub fn query_people(&self, query: PeopleQuery) -> Result<PeopleSnapshot, LedgerError> {
        ffi_people::query_people(&self.store, query)
    }
    pub fn query_person_detail(
        &self,
        query: PersonDetailQuery,
    ) -> Result<PersonDetailSnapshot, LedgerError> {
        ffi_people::query_person_detail(&self.store, query)
    }

    pub fn create_account(
        &self,
        command: CreateAccountCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::create_account(&self.store, command)
    }
    pub fn update_account(
        &self,
        command: UpdateAccountCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::update_account(&self.store, command)
    }
    pub fn set_account_archived(
        &self,
        command: SetAccountArchivedCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::set_account_archived(&self.store, command)
    }
    pub fn record_income(
        &self,
        command: RecordIncomeCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::record_income(&self.store, command)
    }
    pub fn save_expense(
        &self,
        command: RecordExpenseCommand,
        details: ExpenseDetails,
    ) -> Result<CommandResult, LedgerError> {
        self.store
            .lock()
            .map_err(|_| LedgerError::InternalError)?
            .save_expense(&command, &details)
    }
    pub fn record_expense(
        &self,
        command: RecordExpenseCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::record_expense(&self.store, command)
    }
    pub fn record_transfer(
        &self,
        command: RecordTransferCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::record_transfer(&self.store, command)
    }
    pub fn record_adjustment(
        &self,
        command: RecordAdjustmentCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::record_adjustment(&self.store, command)
    }
    pub fn record_shared_bill(
        &self,
        command: RecordSharedBillCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::record_shared_bill(&self.store, command)
    }
    pub fn record_refund(
        &self,
        command: RecordRefundCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::record_refund(&self.store, command)
    }
    pub fn reverse_financial_event(
        &self,
        command: ReverseFinancialEventCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_money::reverse_financial_event(&self.store, command)
    }
    pub fn set_budget(&self, command: SetBudgetCommand) -> Result<CommandResult, LedgerError> {
        ffi_money::set_budget(&self.store, command)
    }
    pub fn clear_budget(&self, command: ClearBudgetCommand) -> Result<CommandResult, LedgerError> {
        ffi_money::clear_budget(&self.store, command)
    }
    pub fn query_accounts(&self) -> Result<AccountsSnapshot, LedgerError> {
        ffi_money::query_accounts(&self.store)
    }
    pub fn query_account_passbook(
        &self,
        query: AccountPassbookQuery,
    ) -> Result<AccountPassbookSnapshot, LedgerError> {
        ffi_money::query_account_passbook(&self.store, query)
    }
    pub fn query_activity(&self, query: ActivityQuery) -> Result<ActivitySnapshot, LedgerError> {
        ffi_money::query_activity(&self.store, query)
    }
    pub fn query_overview(
        &self,
        currency: String,
        month_key: String,
        today_date: String,
    ) -> Result<OverviewSnapshot, LedgerError> {
        ffi_money::query_overview(&self.store, currency, month_key, today_date)
    }

    pub fn create_plan(&self, command: CreatePlanCommand) -> Result<CommandResult, LedgerError> {
        ffi_plans::create_plan(&self.store, command)
    }
    pub fn update_plan(&self, command: UpdatePlanCommand) -> Result<CommandResult, LedgerError> {
        ffi_plans::update_plan(&self.store, command)
    }
    pub fn update_plan_meta(
        &self,
        command: UpdatePlanMetaCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_plans::update_plan_meta(&self.store, command)
    }
    pub fn set_plan_status(
        &self,
        command: PlanLifecycleCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_plans::set_plan_status(&self.store, command)
    }
    pub fn skip_plan_occurrence(
        &self,
        command: SkipOccurrenceCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_plans::skip_plan_occurrence(&self.store, command)
    }
    pub fn record_plan_payment(
        &self,
        command: RecordPlanPaymentCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_plans::record_plan_payment(&self.store, command)
    }
    pub fn link_expense_to_occurrence(
        &self,
        command: LinkExpenseToOccurrenceCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_plans::link_expense_to_occurrence(&self.store, command)
    }
    pub fn unlink_plan_expense(
        &self,
        command: UnlinkPlanExpenseCommand,
    ) -> Result<CommandResult, LedgerError> {
        ffi_plans::unlink_plan_expense(&self.store, command)
    }
    pub fn query_plans(&self, today_date: String) -> Result<PlansSnapshot, LedgerError> {
        ffi_plans::query_plans(&self.store, today_date)
    }
    pub fn query_plan_detail(
        &self,
        plan_id: String,
        today_date: String,
    ) -> Result<PlanDetailSnapshot, LedgerError> {
        ffi_plans::query_plan_detail(&self.store, plan_id, today_date)
    }

    pub fn get_reminder_preferences(&self) -> Result<ReminderPreferences, LedgerError> {
        ffi_plans::get_reminder_preferences(&self.store)
    }
    pub fn update_reminder_preferences(
        &self,
        command: UpdateReminderPreferencesCommand,
    ) -> Result<ReminderPreferences, LedgerError> {
        ffi_plans::update_reminder_preferences(&self.store, command)
    }
    pub fn plan_reminders(
        &self,
        now_epoch_ms: i64,
        today_date: String,
        tz_override: Option<String>,
    ) -> Result<ReminderPlanSnapshot, LedgerError> {
        ffi_plans::plan_reminders(&self.store, now_epoch_ms, today_date, tz_override)
    }
    pub fn replace_reminder_registry(
        &self,
        entries: Vec<ReminderRegistryEntry>,
        updated_at_epoch_ms: i64,
    ) -> Result<(), LedgerError> {
        ffi_plans::replace_reminder_registry(&self.store, entries, updated_at_epoch_ms)
    }
    pub fn mark_reminder_delivered(
        &self,
        logical_key: String,
        delivered_at_epoch_ms: i64,
    ) -> Result<(), LedgerError> {
        ffi_plans::mark_reminder_delivered(&self.store, logical_key, delivered_at_epoch_ms)
    }
    pub fn check_delivery_eligibility(
        &self,
        logical_key: String,
        expected_generation: u64,
        now_epoch_ms: i64,
        today_date: String,
        tz_override: Option<String>,
    ) -> Result<DeliveryEligibility, LedgerError> {
        ffi_plans::check_delivery_eligibility(
            &self.store,
            logical_key,
            expected_generation,
            now_epoch_ms,
            today_date,
            tz_override,
        )
    }
    pub fn consume_budget_alert(
        &self,
        currency: String,
        month_key: String,
        category: String,
        stage: u32,
    ) -> Result<(), LedgerError> {
        ffi_plans::consume_budget_alert(&self.store, currency, month_key, category, stage)
    }

    pub fn query_report(&self, request: ReportRequest) -> Result<ReportSnapshot, LedgerError> {
        ffi_reports::query_report(&self.store, request)
    }
    pub fn query_daily_diary(
        &self,
        currency: String,
        date: String,
        tz_id: String,
    ) -> Result<DailyDiarySnapshot, LedgerError> {
        ffi_reports::query_daily_diary(&self.store, currency, date, tz_id)
    }
    pub fn query_person_statement(
        &self,
        person_id: String,
        currency: String,
        date_from: String,
        date_to: String,
    ) -> Result<PersonStatementSnapshot, LedgerError> {
        ffi_reports::query_person_statement(&self.store, person_id, currency, date_from, date_to)
    }
    pub fn query_account_statement(
        &self,
        account_id: String,
        date_from: String,
        date_to: String,
    ) -> Result<AccountStatementSnapshot, LedgerError> {
        ffi_reports::query_account_statement(&self.store, account_id, date_from, date_to)
    }
    pub fn add_receipt_attachment(
        &self,
        event_id: String,
        relative_path: String,
        mime_type: String,
        byte_size: u64,
        display_name: String,
        created_at_epoch_ms: i64,
    ) -> Result<ReceiptAttachmentRecord, LedgerError> {
        ffi_reports::add_receipt_attachment(
            &self.store,
            event_id,
            relative_path,
            mime_type,
            byte_size,
            display_name,
            created_at_epoch_ms,
        )
    }
    pub fn list_receipt_attachments(
        &self,
        event_id: String,
    ) -> Result<Vec<ReceiptAttachmentRecord>, LedgerError> {
        ffi_reports::list_receipt_attachments(&self.store, event_id)
    }
    pub fn delete_receipt_attachment(&self, attachment_id: String) -> Result<(), LedgerError> {
        ffi_reports::delete_receipt_attachment(&self.store, attachment_id)
    }
    pub fn upsert_manual_fx_rate(&self, rate: ManualFxRateRecord) -> Result<(), LedgerError> {
        ffi_reports::upsert_manual_fx_rate(&self.store, rate)
    }
    pub fn list_manual_fx_rates(&self) -> Result<Vec<ManualFxRateRecord>, LedgerError> {
        ffi_reports::list_manual_fx_rates(&self.store)
    }
    pub fn save_report_preset(
        &self,
        name: String,
        config_json: String,
        ts: i64,
    ) -> Result<ReportPresetRecord, LedgerError> {
        ffi_reports::save_report_preset(&self.store, name, config_json, ts)
    }
    pub fn list_report_presets(&self) -> Result<Vec<ReportPresetRecord>, LedgerError> {
        ffi_reports::list_report_presets(&self.store)
    }
    pub fn export_report_csv(
        &self,
        request: ReportRequest,
        mask_names: bool,
    ) -> Result<String, LedgerError> {
        ffi_reports::export_report_csv(&self.store, request, mask_names)
    }
    pub fn import_csv_batch(
        &self,
        request: CsvImportBatchRequest,
    ) -> Result<CsvImportBatchResult, LedgerError> {
        ffi_reports::import_csv_batch(&self.store, request)
    }

    pub fn upsert_wallet_item(
        &self,
        command: UpsertWalletItemCommand,
    ) -> Result<WalletItemRecord, LedgerError> {
        ffi_security::upsert_wallet_item(&self.store, command)
    }
    pub fn list_wallet_items(
        &self,
        search: Option<String>,
        category: Option<String>,
        include_archived: bool,
    ) -> Result<Vec<WalletItemRecord>, LedgerError> {
        ffi_security::list_wallet_items(&self.store, search, category, include_archived)
    }
    pub fn set_wallet_item_archived(
        &self,
        id: String,
        archived: bool,
        ts: i64,
    ) -> Result<(), LedgerError> {
        ffi_security::set_wallet_item_archived(&self.store, id, archived, ts)
    }
    pub fn delete_wallet_item(&self, id: String) -> Result<(), LedgerError> {
        ffi_security::delete_wallet_item(&self.store, id)
    }
    pub fn add_wallet_media(&self, record: WalletMediaRecord) -> Result<(), LedgerError> {
        ffi_security::add_wallet_media(&self.store, record)
    }
    pub fn list_wallet_media(
        &self,
        wallet_item_id: String,
    ) -> Result<Vec<WalletMediaRecord>, LedgerError> {
        ffi_security::list_wallet_media(&self.store, wallet_item_id)
    }
    pub fn build_backup_bundle(
        &self,
        includes_wallet: bool,
        today_date: String,
    ) -> Result<BackupBundlePayload, LedgerError> {
        ffi_security::build_backup_bundle(&self.store, includes_wallet, today_date)
    }
    pub fn record_backup_snapshot(&self, record: BackupSnapshotRecord) -> Result<(), LedgerError> {
        ffi_security::record_backup_snapshot(&self.store, record)
    }
    pub fn list_backup_snapshots(&self) -> Result<Vec<BackupSnapshotRecord>, LedgerError> {
        ffi_security::list_backup_snapshots(&self.store)
    }
    pub fn upsert_cloud_sync_state(&self, record: CloudSyncStateRecord) -> Result<(), LedgerError> {
        ffi_security::upsert_cloud_sync_state(&self.store, record)
    }
    pub fn list_cloud_sync_states(&self) -> Result<Vec<CloudSyncStateRecord>, LedgerError> {
        ffi_security::list_cloud_sync_states(&self.store)
    }
    pub fn import_legacy_expo_merge(
        &self,
        raw_json: String,
        ts: i64,
    ) -> Result<LegacyImportResult, LedgerError> {
        ffi_security::import_legacy_expo_merge(&self.store, raw_json, ts)
    }
    pub fn restore_expo(
        &self,
        raw_json: String,
        ts: i64,
        replace: bool,
        expected_revision: u64,
        protected_json: String,
    ) -> Result<LegacyImportResult, LedgerError> {
        let protected = serde_json::from_str(&protected_json)
            .map_err(|_| LedgerError::validation("invalid_media_manifest"))?;
        self.store
            .lock()
            .map_err(|_| LedgerError::InternalError)?
            .restore_expo(
                &raw_json,
                ts,
                replace,
                Some(expected_revision),
                Some(&protected),
            )
    }
    pub fn preview_native_backup_bundle(
        &self,
        raw_json: String,
    ) -> Result<NativeBackupPreview, LedgerError> {
        ffi_security::preview_native_backup(&self.store, raw_json)
    }
    pub fn restore_native_backup_bundle(
        &self,
        raw_json: String,
        mode: String,
        ts: i64,
    ) -> Result<NativeRestoreResult, LedgerError> {
        ffi_security::restore_native_backup(&self.store, raw_json, mode, ts)
    }
    pub fn record_auto_backup_run(&self, record: AutoBackupRunRecord) -> Result<(), LedgerError> {
        ffi_security::record_auto_backup_run(&self.store, record)
    }
    pub fn list_auto_backup_runs(
        &self,
        destination_kind: String,
    ) -> Result<Vec<AutoBackupRunRecord>, LedgerError> {
        ffi_security::list_auto_backup_runs(&self.store, destination_kind)
    }
    pub fn list_auto_backup_runs_for_destination(
        &self,
        destination_id: String,
    ) -> Result<Vec<AutoBackupRunRecord>, LedgerError> {
        ffi_security::list_auto_backup_runs_for_destination(&self.store, destination_id)
    }
    pub fn mark_interrupted_auto_backup_runs(
        &self,
        older_than_epoch_ms: i64,
    ) -> Result<u32, LedgerError> {
        ffi_security::mark_interrupted_auto_backup_runs(&self.store, older_than_epoch_ms)
    }
    pub fn mark_auto_backup_pruned(&self, id: String) -> Result<(), LedgerError> {
        ffi_security::mark_auto_backup_pruned(&self.store, id)
    }
}
