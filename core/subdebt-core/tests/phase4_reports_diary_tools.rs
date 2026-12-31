use subdebt_core::model::CreatePersonCommand;
use subdebt_core::money_model::{
    AccountType, CategorySplitInput, CreateAccountCommand, RecordExpenseCommand,
    RecordIncomeCommand, RecordRefundCommand, RecordSharedBillCommand, RecordTransferCommand,
    SharedParticipantInput,
};
use subdebt_core::plans_model::{CreatePlanCommand, ItemReminderMode, PlanKind, PlanScheduleKind};
use subdebt_core::reminders_engine::local_datetime_to_epoch_ms;
use subdebt_core::reports_model::{CsvImportBatchRequest, CsvImportRowInput, ReportRequest};
use subdebt_core::schema::CURRENT_SCHEMA_VERSION;
use subdebt_core::store::LedgerStore;
use subdebt_core::tools_engine::{
    compute_emi, compute_payoff, convert_with_manual_fx, escape_csv_text,
};

fn acc(op: &str, name: &str, kind: AccountType, opening: &str) -> CreateAccountCommand {
    CreateAccountCommand {
        operation_id: op.to_string(),
        name: name.to_string(),
        account_type: kind,
        currency: "INR".to_string(),
        masked_identifier: None,
        opening_balance_input: opening.to_string(),
        effective_date: "2026-12-01".to_string(),
        allow_overdraft: false,
        created_at_epoch_ms: 1,
    }
}

#[test]
fn daily_diary_regression_dec28_and_dec29_refund() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let cash = store
        .create_account(&acc("op-c", "Cash", AccountType::Cash, "2000"))
        .unwrap()
        .created_entity_id
        .unwrap();
    let bank = store
        .create_account(&acc("op-b", "Bank", AccountType::Bank, "10000"))
        .unwrap()
        .created_entity_id
        .unwrap();

    store
        .record_expense(&RecordExpenseCommand {
            operation_id: "d1".into(),
            account_id: cash.clone(),
            currency: "INR".into(),
            amount_input: "40".into(),
            effective_date: "2026-12-28".into(),
            category: "Food".into(),
            note: Some("Tea".into()),
            splits: vec![],
            created_at_epoch_ms: 10,
        })
        .unwrap();
    store
        .record_expense(&RecordExpenseCommand {
            operation_id: "d2".into(),
            account_id: cash.clone(),
            currency: "INR".into(),
            amount_input: "60".into(),
            effective_date: "2026-12-28".into(),
            category: "Transport".into(),
            note: Some("Bus".into()),
            splits: vec![],
            created_at_epoch_ms: 11,
        })
        .unwrap();
    let lunch = store
        .record_expense(&RecordExpenseCommand {
            operation_id: "d3".into(),
            account_id: cash.clone(),
            currency: "INR".into(),
            amount_input: "150".into(),
            effective_date: "2026-12-28".into(),
            category: "Food".into(),
            note: Some("Lunch".into()),
            splits: vec![],
            created_at_epoch_ms: 12,
        })
        .unwrap()
        .created_entity_id
        .unwrap();
    store
        .record_transfer(&RecordTransferCommand {
            operation_id: "d4".into(),
            from_account_id: bank.clone(),
            to_account_id: cash.clone(),
            currency: "INR".into(),
            amount_input: "1000".into(),
            fee_input: None,
            effective_date: "2026-12-28".into(),
            note: None,
            created_at_epoch_ms: 13,
        })
        .unwrap();
    store
        .record_income(&RecordIncomeCommand {
            operation_id: "d5".into(),
            account_id: bank,
            currency: "INR".into(),
            amount_input: "5000".into(),
            effective_date: "2026-12-28".into(),
            category: "Salary".into(),
            note: None,
            created_at_epoch_ms: 14,
        })
        .unwrap();

    let day28 = store
        .query_daily_diary("INR", "2026-12-28", "Asia/Kolkata")
        .unwrap();
    assert_eq!(day28.expense_count, 3);
    assert_eq!(day28.net_spent_minor, 25_000);
    assert_eq!(
        day28
            .categories
            .iter()
            .find(|c| c.category == "Food")
            .unwrap()
            .net_spent_minor,
        19_000
    );
    assert_eq!(
        day28
            .categories
            .iter()
            .find(|c| c.category == "Transport")
            .unwrap()
            .net_spent_minor,
        6_000
    );

    store
        .record_refund(&RecordRefundCommand {
            operation_id: "d6".into(),
            original_event_id: lunch,
            target_account_id: cash,
            amount_input: "50".into(),
            effective_date: "2026-12-29".into(),
            note: Some("Lunch refund".into()),
            category_allocations: vec![],
            created_at_epoch_ms: 20,
        })
        .unwrap();
    assert_eq!(
        store
            .query_daily_diary("INR", "2026-12-28", "Asia/Kolkata")
            .unwrap()
            .net_spent_minor,
        25_000
    );
    let day29 = store
        .query_daily_diary("INR", "2026-12-29", "Asia/Kolkata")
        .unwrap();
    assert_eq!(day29.refunds_minor, 5_000);
    assert_eq!(day29.net_spent_minor, -5_000);

    let two_day = store
        .query_report(&ReportRequest {
            kind_filter: None,
            currency: "INR".into(),
            date_from: "2026-12-28".into(),
            date_to: "2026-12-29".into(),
            account_id: None,
            category: None,
            person_id: None,
            search: None,
            timezone_id: "Asia/Kolkata".into(),
            include_reversed: false,
        })
        .unwrap();
    assert_eq!(two_day.net_spent_minor, 20_000);
}

#[test]
fn auto_multi_category_partial_refund_respects_caps() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let acc_id = store
        .create_account(&acc("a1", "Bank", AccountType::Bank, "5000"))
        .unwrap()
        .created_entity_id
        .unwrap();
    let ev = store
        .record_expense(&RecordExpenseCommand {
            operation_id: "sp1".into(),
            account_id: acc_id.clone(),
            currency: "INR".into(),
            amount_input: "500".into(),
            effective_date: "2026-12-10".into(),
            category: "A".into(),
            note: None,
            splits: vec![
                CategorySplitInput {
                    category: "A".into(),
                    amount_input: "200".into(),
                },
                CategorySplitInput {
                    category: "B".into(),
                    amount_input: "300".into(),
                },
            ],
            created_at_epoch_ms: 1,
        })
        .unwrap()
        .created_entity_id
        .unwrap();
    store
        .record_refund(&RecordRefundCommand {
            operation_id: "rf1".into(),
            original_event_id: ev,
            target_account_id: acc_id,
            amount_input: "250".into(),
            effective_date: "2026-12-11".into(),
            note: None,
            category_allocations: vec![],
            created_at_epoch_ms: 2,
        })
        .unwrap();
    let rep = store
        .query_report(&ReportRequest {
            kind_filter: None,
            currency: "INR".into(),
            date_from: "2026-12-01".into(),
            date_to: "2026-12-31".into(),
            account_id: None,
            category: None,
            person_id: None,
            search: None,
            timezone_id: "Asia/Kolkata".into(),
            include_reversed: false,
        })
        .unwrap();
    assert_eq!(rep.net_spent_minor, 25_000);
    assert_eq!(
        rep.categories
            .iter()
            .find(|c| c.category == "A")
            .unwrap()
            .net_spent_minor,
        0
    );
    assert_eq!(
        rep.categories
            .iter()
            .find(|c| c.category == "B")
            .unwrap()
            .net_spent_minor,
        25_000
    );
}

#[test]
fn iana_dst_gap_overlap_and_arbitrary_zone() {
    let gap = local_datetime_to_epoch_ms("2027-03-14", 2, 30, "America/New_York");
    assert!(gap.is_ok());
    let overlap = local_datetime_to_epoch_ms("2027-11-07", 1, 30, "America/New_York");
    assert!(overlap.is_ok());
    let tokyo = local_datetime_to_epoch_ms("2027-01-10", 9, 0, "Asia/Tokyo").unwrap();
    let utc = local_datetime_to_epoch_ms("2027-01-10", 0, 0, "UTC").unwrap();
    assert_eq!(tokyo, utc);
}

#[test]
fn emi_payoff_fx_csv_formula_and_idempotent_import() {
    let emi_zero = compute_emi(1_200_000, 0, 12).unwrap();
    assert_eq!(emi_zero.monthly_emi_minor, 100_000);
    assert_eq!(emi_zero.total_interest_minor, 0);
    let payoff = compute_payoff(1_000_000, 1200, 200_000).unwrap();
    assert!(payoff.months_to_payoff > 0);
    assert_eq!(convert_with_manual_fx(10_000, 83_500_000).unwrap(), 835_000);
    assert_eq!(escape_csv_text("=SUM(A1:A2)"), "'=SUM(A1:A2)");

    let mut store = LedgerStore::open_in_memory().unwrap();
    assert_eq!(
        store.startup_info().unwrap().schema_version,
        CURRENT_SCHEMA_VERSION
    );
    let bank = store
        .create_account(&acc("b1", "Bank", AccountType::Bank, "10000"))
        .unwrap()
        .created_entity_id
        .unwrap();
    let batch = CsvImportBatchRequest {
        batch_id: "batch-1".into(),
        source_name: "demo.csv".into(),
        account_id: bank.clone(),
        currency: "INR".into(),
        rows: vec![
            CsvImportRowInput {
                row_key: "r1".into(),
                effective_date: "2026-12-05".into(),
                kind: "expense".into(),
                currency: "INR".into(),
                amount_input: "100".into(),
                category: "Coffee".into(),
                note: Some("=bad".into()),
            },
            CsvImportRowInput {
                row_key: "r2".into(),
                effective_date: "2026-12-05".into(),
                kind: "expense".into(),
                currency: "INR".into(),
                amount_input: "100".into(),
                category: "Coffee".into(),
                note: Some("Same day".into()),
            },
        ],
        created_at_epoch_ms: 5,
    };
    let r1 = store.import_csv_batch(&batch).unwrap();
    assert_eq!(r1.imported_count, 2);
    let r2 = store.import_csv_batch(&batch).unwrap();
    assert_eq!(r2.imported_count, 0);
    assert_eq!(r2.skipped_count, 2);

    let csv_out = store
        .export_report_csv(
            &ReportRequest {
                kind_filter: None,
                currency: "INR".into(),
                date_from: "2026-12-01".into(),
                date_to: "2026-12-31".into(),
                account_id: Some(bank),
                category: None,
                person_id: None,
                search: None,
                timezone_id: "Asia/Kolkata".into(),
                include_reversed: false,
            },
            false,
        )
        .unwrap();
    assert!(csv_out.contains("'=bad"));
}

#[test]
fn report_12m_forecast_uses_real_anchored_occurrences() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    store
        .create_plan(&CreatePlanCommand {
            operation_id: "pl1".into(),
            name: "Annual".into(),
            kind: PlanKind::Subscription,
            schedule_kind: PlanScheduleKind::Yearly,
            custom_interval_days: None,
            currency: "INR".into(),
            amount_input: "2400".into(),
            my_share_input: None,
            is_shared: false,
            payer_mode: "self".into(),
            auto_renew_expected: true,
            is_trial: false,
            trial_end_date: None,
            cutoff_local_time: None,
            first_due_date: "2027-03-15".into(),
            account_id: None,
            category: "Subs".into(),
            note: None,
            reminder_mode: ItemReminderMode::Default,
            reminder_lead_days: vec![],
            created_at_epoch_ms: 1,
        })
        .unwrap();
    let rep = store
        .query_report(&ReportRequest {
            kind_filter: None,
            currency: "INR".into(),
            date_from: "2027-01-01".into(),
            date_to: "2027-01-31".into(),
            account_id: None,
            category: None,
            person_id: None,
            search: None,
            timezone_id: "Asia/Kolkata".into(),
            include_reversed: false,
        })
        .unwrap();
    assert_eq!(rep.forecast_12m.len(), 12);
    assert_eq!(rep.forecast_12m[2].month_key, "2027-03");
    assert_eq!(rep.forecast_12m[2].known_charges_minor, 240_000);
    assert_eq!(rep.forecast_12m[0].known_charges_minor, 0);

    let p1 = store
        .create_person(&CreatePersonCommand {
            operation_id: "ps1".into(),
            display_name: "Alice".into(),
            phone: None,
            created_at_epoch_ms: 2,
        })
        .unwrap()
        .created_entity_id
        .unwrap();
    let acc_id = store
        .create_account(&acc("ac1", "Bank", AccountType::Bank, "1000"))
        .unwrap()
        .created_entity_id
        .unwrap();
    store
        .record_shared_bill(&RecordSharedBillCommand {
            operation_id: "sb1".into(),
            payer_account_id: acc_id.clone(),
            currency: "INR".into(),
            total_amount_input: "600".into(),
            user_share_input: "300".into(),
            effective_date: "2027-01-10".into(),
            category: "Dining".into(),
            note: None,
            participants: vec![SharedParticipantInput {
                person_id: p1.clone(),
                amount_input: "300".into(),
            }],
            created_at_epoch_ms: 3,
        })
        .unwrap();
    assert_eq!(
        store
            .query_person_statement(&p1, "INR", "2027-01-01", "2027-01-31")
            .unwrap()
            .closing_net_minor,
        30_000
    );
    assert_eq!(
        store
            .query_account_statement(&acc_id, "2027-01-01", "2027-01-31")
            .unwrap()
            .closing_balance_minor,
        40_000
    );
}
