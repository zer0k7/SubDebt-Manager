use rusqlite::Connection;
use subdebt_core::model::{
    CreatePersonCommand, EntryDirection, OverpaymentChoice, RecordEntryCommand, SettlementMode,
};
use subdebt_core::money_model::{
    AccountType, ActivityQuery, CategorySplitInput, CreateAccountCommand, RecordExpenseCommand,
    RecordRefundCommand, SetBudgetCommand,
};
use subdebt_core::plans_engine::{exclusive_end_date, inclusive_last_valid_day, next_due_date};
use subdebt_core::plans_model::{
    CreatePlanCommand, ItemReminderMode, LinkExpenseToOccurrenceCommand, PlanKind,
    PlanLifecycleCommand, PlanScheduleKind, PlanStatus, RecordPlanPaymentCommand,
    UnlinkPlanExpenseCommand, UpdatePlanCommand,
};
use subdebt_core::reminders_engine::{evaluate_budget_threshold, local_datetime_to_epoch_ms};
use subdebt_core::reminders_model::UpdateReminderPreferencesCommand;
use subdebt_core::schema::{configure_connection, run_migrations, CURRENT_SCHEMA_VERSION};
use subdebt_core::store::LedgerStore;

fn make_plan_cmd(
    op: &str,
    name: &str,
    kind: PlanKind,
    sched: PlanScheduleKind,
    amt: &str,
    due: &str,
    is_trial: bool,
) -> CreatePlanCommand {
    CreatePlanCommand {
        operation_id: op.to_string(),
        name: name.to_string(),
        kind,
        schedule_kind: sched,
        custom_interval_days: if sched == PlanScheduleKind::CustomDays {
            Some(28)
        } else {
            None
        },
        currency: "INR".to_string(),
        amount_input: amt.to_string(),
        my_share_input: None,
        is_shared: false,
        payer_mode: "self".to_string(),
        auto_renew_expected: true,
        is_trial,
        trial_end_date: if is_trial {
            Some(due.to_string())
        } else {
            None
        },
        cutoff_local_time: None,
        first_due_date: due.to_string(),
        account_id: None,
        category: "Subscriptions".to_string(),
        note: None,
        reminder_mode: ItemReminderMode::Default,
        reminder_lead_days: vec![],
        created_at_epoch_ms: 1_700_000_000_000,
    }
}

fn make_account(op: &str, name: &str, kind: AccountType, opening: &str) -> CreateAccountCommand {
    CreateAccountCommand {
        operation_id: op.to_string(),
        name: name.to_string(),
        account_type: kind,
        currency: "INR".to_string(),
        masked_identifier: None,
        opening_balance_input: opening.to_string(),
        effective_date: "2027-01-01".to_string(),
        allow_overdraft: false,
        created_at_epoch_ms: 1,
    }
}

#[test]
fn subscription_normalized_equivalent_and_pause() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let p1 = store
        .create_plan(&make_plan_cmd(
            "op-s1",
            "Plan A",
            PlanKind::Subscription,
            PlanScheduleKind::Monthly,
            "499",
            "2027-02-01",
            false,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    store
        .create_plan(&make_plan_cmd(
            "op-s2",
            "Plan B",
            PlanKind::Subscription,
            PlanScheduleKind::Monthly,
            "149",
            "2027-02-05",
            false,
        ))
        .unwrap();
    store
        .create_plan(&make_plan_cmd(
            "op-s3",
            "Plan C",
            PlanKind::Subscription,
            PlanScheduleKind::Monthly,
            "799",
            "2027-02-10",
            false,
        ))
        .unwrap();
    store
        .create_plan(&make_plan_cmd(
            "op-s4",
            "Annual D",
            PlanKind::Subscription,
            PlanScheduleKind::Yearly,
            "2100",
            "2027-06-01",
            false,
        ))
        .unwrap();
    store
        .create_plan(&make_plan_cmd(
            "op-s5",
            "Trial E",
            PlanKind::Trial,
            PlanScheduleKind::Yearly,
            "1999",
            "2027-01-25",
            true,
        ))
        .unwrap();

    let snap = store.query_plans("2027-01-10").unwrap();
    let m = &snap.metrics[0];
    assert_eq!(m.paid_monthly_equivalent_minor, 162_200);
    assert_eq!(m.conditional_trial_total_minor, 199_900);

    store
        .set_plan_status(&PlanLifecycleCommand {
            operation_id: "op-pause".to_string(),
            plan_id: p1,
            new_status: PlanStatus::Paused,
            detail: None,
            created_at_epoch_ms: 1_700_000_001_000,
        })
        .unwrap();
    let after = store.query_plans("2027-01-10").unwrap();
    assert_eq!(after.metrics[0].paid_monthly_equivalent_minor, 112_300);
    assert_eq!(after.metrics[0].conditional_trial_total_minor, 199_900);
}

#[test]
fn kolkata_recharge_reminder_reschedule_and_off() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let mut cmd = make_plan_cmd(
        "op-rc",
        "Mobile 28d",
        PlanKind::Recharge,
        PlanScheduleKind::CustomDays,
        "299",
        "2027-01-12",
        false,
    );
    cmd.reminder_mode = ItemReminderMode::Both;
    let plan_id = store.create_plan(&cmd).unwrap().created_entity_id.unwrap();

    let now_ms = local_datetime_to_epoch_ms("2027-01-10", 8, 0, "Asia/Kolkata").unwrap();
    let r1 = store
        .plan_reminders(now_ms, "2027-01-10", Some("Asia/Kolkata"))
        .unwrap();
    let dates1: Vec<&str> = r1.items.iter().map(|i| i.fire_date.as_str()).collect();
    assert_eq!(dates1, vec!["2027-01-11", "2027-01-12"]);
    assert_eq!(
        r1.items[0].fire_at_epoch_ms,
        local_datetime_to_epoch_ms("2027-01-11", 9, 0, "Asia/Kolkata").unwrap()
    );
    assert_eq!(
        r1.items[1].fire_at_epoch_ms,
        local_datetime_to_epoch_ms("2027-01-12", 9, 0, "Asia/Kolkata").unwrap()
    );

    store
        .update_plan(&UpdatePlanCommand {
            operation_id: "op-rc-move".to_string(),
            plan_id: plan_id.clone(),
            name: "Mobile 28d".to_string(),
            amount_input: "299".to_string(),
            my_share_input: None,
            next_due_date: "2027-01-20".to_string(),
            cutoff_local_time: None,
            account_id: None,
            category: "Recharge".to_string(),
            note: None,
            reminder_mode: ItemReminderMode::Both,
            reminder_lead_days: vec![],
            created_at_epoch_ms: now_ms + 1_000,
        })
        .unwrap();
    let r2 = store
        .plan_reminders(now_ms, "2027-01-10", Some("Asia/Kolkata"))
        .unwrap();
    let dates2: Vec<&str> = r2.items.iter().map(|i| i.fire_date.as_str()).collect();
    assert_eq!(dates2, vec!["2027-01-19", "2027-01-20"]);

    store
        .update_plan(&UpdatePlanCommand {
            operation_id: "op-rc-off".to_string(),
            plan_id,
            name: "Mobile 28d".to_string(),
            amount_input: "299".to_string(),
            my_share_input: None,
            next_due_date: "2027-01-20".to_string(),
            cutoff_local_time: None,
            account_id: None,
            category: "Recharge".to_string(),
            note: None,
            reminder_mode: ItemReminderMode::Off,
            reminder_lead_days: vec![],
            created_at_epoch_ms: now_ms + 2_000,
        })
        .unwrap();
    let r3 = store
        .plan_reminders(now_ms, "2027-01-10", Some("Asia/Kolkata"))
        .unwrap();
    assert!(r3.items.is_empty());
}

#[test]
fn month_end_anchor_leap_year_28_day_and_dst() {
    assert_eq!(
        next_due_date("2027-01-31", PlanScheduleKind::Monthly, Some(31), None)
            .unwrap()
            .as_deref(),
        Some("2027-02-28")
    );
    assert_eq!(
        next_due_date("2027-02-28", PlanScheduleKind::Monthly, Some(31), None)
            .unwrap()
            .as_deref(),
        Some("2027-03-31")
    );
    assert_eq!(
        next_due_date("2028-01-31", PlanScheduleKind::Monthly, Some(31), None)
            .unwrap()
            .as_deref(),
        Some("2028-02-29")
    );
    assert_eq!(exclusive_end_date("2027-01-10", 28).unwrap(), "2027-02-07");
    assert_eq!(
        inclusive_last_valid_day("2027-01-10", 28).unwrap(),
        "2027-02-06"
    );

    let before_dst = local_datetime_to_epoch_ms("2027-03-13", 9, 0, "America/New_York").unwrap();
    let after_dst = local_datetime_to_epoch_ms("2027-03-15", 9, 0, "America/New_York").unwrap();
    assert_eq!((after_dst - before_dst) / 3_600_000, 47);
}

#[test]
fn partial_bill_payment_replay_and_reopen() {
    let dir = std::env::temp_dir().join(format!("subdebt_p3_{}", uuid::Uuid::new_v4()));
    let db_path = dir.join("subdebt_ledger_v1.db");
    let mut store = LedgerStore::open_file(&db_path).unwrap();
    let acc_id = store
        .create_account(&make_account("op-acc", "Bank", AccountType::Bank, "5000"))
        .unwrap()
        .created_entity_id
        .unwrap();
    let plan_id = store
        .create_plan(&make_plan_cmd(
            "op-bill",
            "Electricity",
            PlanKind::Bill,
            PlanScheduleKind::OneOff,
            "1200",
            "2027-01-20",
            false,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let occ_id = store
        .query_plan_detail(&plan_id, "2027-01-10")
        .unwrap()
        .plan
        .active_occurrence_id
        .unwrap();

    let pay1 = RecordPlanPaymentCommand {
        operation_id: "op-p1".to_string(),
        occurrence_id: occ_id.clone(),
        account_id: acc_id.clone(),
        amount_input: "500".to_string(),
        effective_date: "2027-01-12".to_string(),
        note: None,
        created_at_epoch_ms: 2,
    };
    let pay2 = RecordPlanPaymentCommand {
        operation_id: "op-p2".to_string(),
        occurrence_id: occ_id,
        account_id: acc_id.clone(),
        amount_input: "700".to_string(),
        effective_date: "2027-01-15".to_string(),
        note: None,
        created_at_epoch_ms: 3,
    };
    store.record_plan_payment(&pay1).unwrap();
    assert_eq!(
        store
            .query_plan_detail(&plan_id, "2027-01-12")
            .unwrap()
            .plan
            .remaining_due_minor,
        70_000
    );
    store.record_plan_payment(&pay2).unwrap();
    assert_eq!(
        store
            .query_plan_detail(&plan_id, "2027-01-15")
            .unwrap()
            .plan
            .remaining_due_minor,
        0
    );

    assert!(store.record_plan_payment(&pay1).unwrap().replayed);
    assert!(store.record_plan_payment(&pay2).unwrap().replayed);
    drop(store);

    let reopened = LedgerStore::open_file(&db_path).unwrap();
    let bank = reopened
        .query_accounts()
        .unwrap()
        .accounts
        .into_iter()
        .find(|a| a.id == acc_id)
        .unwrap();
    assert_eq!(bank.current_balance_minor, 380_000);
    let act = reopened
        .query_activity(&ActivityQuery {
            currency: "INR".to_string(),
            month_key: "2027-01".to_string(),
            search: None,
            account_id: None,
            category: None,
            kind_filter: None,
            date_from: None,
            date_to: None,
            include_reversed: false,
            limit: 20,
            offset: 0,
        })
        .unwrap();
    assert_eq!(act.net_spent_minor, 120_000);
    let _ = std::fs::remove_dir_all(&dir);
}

#[test]
fn link_unlink_existing_expense_no_double_debit() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let acc_id = store
        .create_account(&make_account("op-a", "Cash", AccountType::Cash, "2000"))
        .unwrap()
        .created_entity_id
        .unwrap();
    let ev_id = store
        .record_expense(&RecordExpenseCommand {
            operation_id: "op-e".to_string(),
            account_id: acc_id,
            currency: "INR".to_string(),
            amount_input: "600".to_string(),
            effective_date: "2027-01-10".to_string(),
            category: "Internet".to_string(),
            note: None,
            splits: vec![],
            created_at_epoch_ms: 2,
        })
        .unwrap()
        .created_entity_id
        .unwrap();
    let p1 = store
        .create_plan(&make_plan_cmd(
            "op-p1",
            "Fiber",
            PlanKind::Bill,
            PlanScheduleKind::OneOff,
            "600",
            "2027-01-12",
            false,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let p2 = store
        .create_plan(&make_plan_cmd(
            "op-p2",
            "Other",
            PlanKind::Bill,
            PlanScheduleKind::OneOff,
            "600",
            "2027-01-12",
            false,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let occ1 = store
        .query_plan_detail(&p1, "2027-01-10")
        .unwrap()
        .plan
        .active_occurrence_id
        .unwrap();
    let occ2 = store
        .query_plan_detail(&p2, "2027-01-10")
        .unwrap()
        .plan
        .active_occurrence_id
        .unwrap();

    store
        .link_expense_to_occurrence(&LinkExpenseToOccurrenceCommand {
            operation_id: "op-lnk".to_string(),
            occurrence_id: occ1.clone(),
            event_id: ev_id.clone(),
            amount_input: "600".to_string(),
            created_at_epoch_ms: 3,
        })
        .unwrap();
    assert!(store
        .link_expense_to_occurrence(&LinkExpenseToOccurrenceCommand {
            operation_id: "op-lnk2".to_string(),
            occurrence_id: occ2,
            event_id: ev_id.clone(),
            amount_input: "600".to_string(),
            created_at_epoch_ms: 4
        })
        .is_err());
    assert_eq!(
        store.query_accounts().unwrap().accounts[0].current_balance_minor,
        140_000
    );

    store
        .unlink_plan_expense(&UnlinkPlanExpenseCommand {
            operation_id: "op-unlnk".to_string(),
            occurrence_id: occ1,
            event_id: ev_id,
            created_at_epoch_ms: 5,
        })
        .unwrap();
    assert_eq!(
        store.query_accounts().unwrap().accounts[0].current_balance_minor,
        140_000
    );
    assert_eq!(
        store
            .query_plan_detail(&p1, "2027-01-10")
            .unwrap()
            .plan
            .remaining_due_minor,
        60_000
    );
}

#[test]
fn debt_remaining_consistent_across_ledger_and_reminder() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let pid = store
        .create_person(&CreatePersonCommand {
            operation_id: "op-per".to_string(),
            display_name: "Person A".to_string(),
            phone: None,
            created_at_epoch_ms: 1,
        })
        .unwrap()
        .created_entity_id
        .unwrap();
    store
        .record_entry(&RecordEntryCommand {
            operation_id: "op-d1".to_string(),
            person_id: pid.clone(),
            direction: EntryDirection::Got,
            currency: "INR".to_string(),
            amount_input: "5000".to_string(),
            effective_date: "2027-01-01".to_string(),
            due_date: Some("2027-01-20".to_string()),
            note: None,
            is_opening_balance: false,
            settlement_mode: SettlementMode::NewObligation,
            target_obligation_id: None,
            overpayment_choice: OverpaymentChoice::Reject,
            created_at_epoch_ms: 2,
        })
        .unwrap();
    store
        .record_entry(&RecordEntryCommand {
            operation_id: "op-r1".to_string(),
            person_id: pid.clone(),
            direction: EntryDirection::Gave,
            currency: "INR".to_string(),
            amount_input: "1550".to_string(),
            effective_date: "2027-01-05".to_string(),
            due_date: None,
            note: None,
            is_opening_balance: false,
            settlement_mode: SettlementMode::FifoOldestFirst,
            target_obligation_id: None,
            overpayment_choice: OverpaymentChoice::Reject,
            created_at_epoch_ms: 3,
        })
        .unwrap();
    store
        .record_entry(&RecordEntryCommand {
            operation_id: "op-r2".to_string(),
            person_id: pid.clone(),
            direction: EntryDirection::Gave,
            currency: "INR".to_string(),
            amount_input: "1000".to_string(),
            effective_date: "2027-01-08".to_string(),
            due_date: None,
            note: None,
            is_opening_balance: false,
            settlement_mode: SettlementMode::FifoOldestFirst,
            target_obligation_id: None,
            overpayment_choice: OverpaymentChoice::Reject,
            created_at_epoch_ms: 4,
        })
        .unwrap();

    let preview = store
        .preview_entry(&subdebt_core::store::people_queries::PreviewEntryRequest {
            person_id: &pid,
            direction: EntryDirection::Gave,
            currency: "INR",
            amount_input: "2450",
            settlement_mode: SettlementMode::FifoOldestFirst,
            target_obligation_id: None,
            today_date: "2027-01-10",
        })
        .unwrap();
    assert_eq!(preview.projected_net_minor, 0);
    let now_ms = local_datetime_to_epoch_ms("2027-01-10", 8, 0, "Asia/Kolkata").unwrap();
    let rem = store
        .plan_reminders(now_ms, "2027-01-10", Some("Asia/Kolkata"))
        .unwrap();
    assert!(!rem.items.is_empty());
    assert!(rem.items.iter().all(|i| i.amount_minor == 245_000));
}

#[test]
fn ten_bills_same_time_one_settles_gives_nine_in_single_group() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let acc_id = store
        .create_account(&make_account("op-acc", "Bank", AccountType::Bank, "50000"))
        .unwrap()
        .created_entity_id
        .unwrap();
    let mut first_occ = String::new();
    for i in 0..10 {
        let mut cmd = make_plan_cmd(
            &format!("op-b{}", i),
            &format!("Bill {}", i),
            PlanKind::Bill,
            PlanScheduleKind::OneOff,
            "100",
            "2027-01-20",
            false,
        );
        cmd.reminder_mode = ItemReminderMode::SameDay;
        let pid = store.create_plan(&cmd).unwrap().created_entity_id.unwrap();
        if i == 0 {
            first_occ = store
                .query_plan_detail(&pid, "2027-01-10")
                .unwrap()
                .plan
                .active_occurrence_id
                .unwrap();
        }
    }
    store
        .record_plan_payment(&RecordPlanPaymentCommand {
            operation_id: "op-pay0".to_string(),
            occurrence_id: first_occ,
            account_id: acc_id,
            amount_input: "100".to_string(),
            effective_date: "2027-01-10".to_string(),
            note: None,
            created_at_epoch_ms: 10,
        })
        .unwrap();
    let now_ms = local_datetime_to_epoch_ms("2027-01-10", 8, 0, "Asia/Kolkata").unwrap();
    let rem = store
        .plan_reminders(now_ms, "2027-01-10", Some("Asia/Kolkata"))
        .unwrap();
    assert_eq!(rem.grouped_slots.len(), 1);
    assert_eq!(rem.grouped_slots[0].item_count, 9);
}

#[test]
fn budget_threshold_jump_refund_and_multi_category_refund_cap() {
    assert_eq!(
        evaluate_budget_threshold(0, 500, false, false),
        (None, false, false)
    );
    assert_eq!(
        evaluate_budget_threshold(1000, 750, false, false),
        (None, false, false)
    );
    assert_eq!(
        evaluate_budget_threshold(1000, 1050, false, false),
        (Some(100), true, true)
    );
    assert_eq!(
        evaluate_budget_threshold(1000, 1050, true, true),
        (None, true, true)
    );

    let mut store = LedgerStore::open_in_memory().unwrap();
    let acc_id = store
        .create_account(&make_account("op-a", "Bank", AccountType::Bank, "5000"))
        .unwrap()
        .created_entity_id
        .unwrap();
    store
        .set_budget(&SetBudgetCommand {
            operation_id: "op-b".to_string(),
            currency: "INR".to_string(),
            month_key: "2027-01".to_string(),
            category: None,
            cap_input: "1000".to_string(),
            created_at_epoch_ms: 2,
        })
        .unwrap();
    let ev_id = store
        .record_expense(&RecordExpenseCommand {
            operation_id: "op-e".to_string(),
            account_id: acc_id.clone(),
            currency: "INR".to_string(),
            amount_input: "1050".to_string(),
            effective_date: "2027-01-10".to_string(),
            category: "Groceries".to_string(),
            note: None,
            splits: vec![
                CategorySplitInput {
                    category: "Groceries".to_string(),
                    amount_input: "700".to_string(),
                },
                CategorySplitInput {
                    category: "Home".to_string(),
                    amount_input: "350".to_string(),
                },
            ],
            created_at_epoch_ms: 3,
        })
        .unwrap()
        .created_entity_id
        .unwrap();
    let now_ms = local_datetime_to_epoch_ms("2027-01-10", 8, 0, "Asia/Kolkata").unwrap();
    let p = store
        .plan_reminders(now_ms, "2027-01-10", Some("Asia/Kolkata"))
        .unwrap();
    assert_eq!(p.pending_budget_alerts.len(), 1);
    assert_eq!(p.pending_budget_alerts[0].stage, 100);
    store
        .consume_budget_alert("INR", "2027-01", "__MONTHLY__", 100)
        .unwrap();

    assert!(store
        .record_refund(&RecordRefundCommand {
            operation_id: "op-ref-over".to_string(),
            original_event_id: ev_id.clone(),
            target_account_id: acc_id.clone(),
            amount_input: "400".to_string(),
            effective_date: "2027-01-11".to_string(),
            note: None,
            category_allocations: vec![CategorySplitInput {
                category: "Home".to_string(),
                amount_input: "400".to_string()
            }],
            created_at_epoch_ms: 4,
        })
        .is_err());

    store
        .record_refund(&RecordRefundCommand {
            operation_id: "op-ref-ok".to_string(),
            original_event_id: ev_id,
            target_account_id: acc_id,
            amount_input: "250".to_string(),
            effective_date: "2027-01-11".to_string(),
            note: None,
            category_allocations: vec![
                CategorySplitInput {
                    category: "Groceries".to_string(),
                    amount_input: "150".to_string(),
                },
                CategorySplitInput {
                    category: "Home".to_string(),
                    amount_input: "100".to_string(),
                },
            ],
            created_at_epoch_ms: 5,
        })
        .unwrap();
    assert!(store
        .plan_reminders(now_ms, "2027-01-11", Some("Asia/Kolkata"))
        .unwrap()
        .pending_budget_alerts
        .is_empty());
}

#[test]
fn master_off_invalidates_generation_and_schema_v3_future_rejected() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let prefs = store.get_reminder_preferences().unwrap();
    let updated = store
        .update_reminder_preferences(&UpdateReminderPreferencesCommand {
            master_enabled: false,
            bills_recharges_enabled: prefs.bills_recharges_enabled,
            subscriptions_trials_enabled: prefs.subscriptions_trials_enabled,
            debts_i_owe_enabled: prefs.debts_i_owe_enabled,
            credits_owed_to_me_enabled: prefs.credits_owed_to_me_enabled,
            monthly_budget_enabled: prefs.monthly_budget_enabled,
            category_budget_enabled: prefs.category_budget_enabled,
            preferred_hour: 9,
            preferred_minute: 0,
            timezone_id: "Asia/Kolkata".to_string(),
            updated_at_epoch_ms: 10,
        })
        .unwrap();
    assert!(updated.generation > prefs.generation);
    assert!(!updated.master_enabled);
    let elig = store
        .check_delivery_eligibility("any", prefs.generation, 10, "2027-01-10", None)
        .unwrap();
    assert!(!elig.allowed);

    let mut conn = Connection::open_in_memory().unwrap();
    configure_connection(&conn).unwrap();
    run_migrations(&mut conn).unwrap();
    let v: i64 = conn
        .query_row("SELECT MAX(version) FROM schema_migrations", [], |r| {
            r.get(0)
        })
        .unwrap();
    assert_eq!(v, CURRENT_SCHEMA_VERSION);
    conn.execute(
        "INSERT INTO schema_migrations (version, applied_at_epoch_ms) VALUES (99, 0)",
        [],
    )
    .unwrap();
    assert!(run_migrations(&mut conn).is_err());
}
