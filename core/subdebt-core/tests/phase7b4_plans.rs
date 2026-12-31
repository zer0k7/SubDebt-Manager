use rusqlite::Connection;
use subdebt_core::money_model::{AccountType, CreateAccountCommand};
use subdebt_core::plans_engine::next_due_date;
use subdebt_core::plans_model::{
    CreatePlanCommand, ItemReminderMode, OccurrenceStatus, PlanKind, PlanLifecycleCommand,
    PlanScheduleKind, PlanStatus, RecordPlanPaymentCommand, SkipOccurrenceCommand,
    UpdatePlanCommand, UpdatePlanMetaCommand,
};
use subdebt_core::schema::{configure_connection, run_migrations, CURRENT_SCHEMA_VERSION};
use subdebt_core::store::LedgerStore;
use subdebt_core::tools_engine::build_12_month_forecast;

fn make_plan_cmd(
    op: &str,
    name: &str,
    kind: PlanKind,
    sched: PlanScheduleKind,
    currency: &str,
    amt: &str,
    due: &str,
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
        currency: currency.to_string(),
        amount_input: amt.to_string(),
        my_share_input: None,
        is_shared: false,
        payer_mode: "self".to_string(),
        auto_renew_expected: true,
        is_trial: false,
        trial_end_date: None,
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

fn make_upd_cmd(
    op: &str,
    plan_id: &str,
    name: &str,
    amt: &str,
    share: Option<&str>,
    due: &str,
    ts: i64,
) -> UpdatePlanCommand {
    UpdatePlanCommand {
        operation_id: op.to_string(),
        plan_id: plan_id.to_string(),
        name: name.to_string(),
        amount_input: amt.to_string(),
        my_share_input: share.map(|s| s.to_string()),
        next_due_date: due.to_string(),
        cutoff_local_time: None,
        account_id: None,
        category: "Subscriptions".to_string(),
        note: None,
        reminder_mode: ItemReminderMode::Default,
        reminder_lead_days: vec![],
        created_at_epoch_ms: ts,
    }
}

fn make_pay_cmd(
    op: &str,
    occ_id: &str,
    acc_id: &str,
    amt: &str,
    date: &str,
    note: Option<&str>,
    ts: i64,
) -> RecordPlanPaymentCommand {
    RecordPlanPaymentCommand {
        operation_id: op.to_string(),
        occurrence_id: occ_id.to_string(),
        account_id: acc_id.to_string(),
        amount_input: amt.to_string(),
        effective_date: date.to_string(),
        note: note.map(|s| s.to_string()),
        created_at_epoch_ms: ts,
    }
}

#[test]
fn month_end_leap_year_and_28_day_recharge_recurrence() {
    let m1 = next_due_date("2027-01-31", PlanScheduleKind::Monthly, Some(31), None).unwrap();
    let m2 = next_due_date("2027-02-28", PlanScheduleKind::Monthly, Some(31), None).unwrap();
    let y1 = next_due_date("2024-02-29", PlanScheduleKind::Yearly, Some(29), None).unwrap();
    let y2 = next_due_date("2027-02-28", PlanScheduleKind::Yearly, Some(29), None).unwrap();
    let r1 = next_due_date("2027-01-01", PlanScheduleKind::CustomDays, None, Some(28)).unwrap();
    let r2 = next_due_date("2027-01-29", PlanScheduleKind::CustomDays, None, Some(28)).unwrap();
    assert_eq!(m1.as_deref(), Some("2027-02-28"));
    assert_eq!(m2.as_deref(), Some("2027-03-31"));
    assert_eq!(y1.as_deref(), Some("2025-02-28"));
    assert_eq!(y2.as_deref(), Some("2028-02-29"));
    assert_eq!(r1.as_deref(), Some("2027-01-29"));
    assert_eq!(r2.as_deref(), Some("2027-02-26"));
}

#[test]
fn skipped_trial_retains_trial_flags_and_paid_trial_clears_them() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let mut cmd = make_plan_cmd(
        "op-tr1",
        "Cloud Trial",
        PlanKind::Trial,
        PlanScheduleKind::Monthly,
        "INR",
        "599",
        "2027-02-01",
    );
    cmd.is_trial = true;
    cmd.trial_end_date = Some("2027-02-01".to_string());
    let plan_id = store.create_plan(&cmd).unwrap().created_entity_id.unwrap();

    let d1 = store.query_plan_detail(&plan_id, "2027-01-25").unwrap();
    assert!(d1.plan.is_trial);
    assert_eq!(d1.plan.trial_end_date.as_deref(), Some("2027-02-01"));
    let occ1 = d1.plan.active_occurrence_id.clone().unwrap();

    store
        .skip_plan_occurrence(&SkipOccurrenceCommand {
            operation_id: "op-tr-skip".to_string(),
            occurrence_id: occ1,
            created_at_epoch_ms: 1_700_000_001_000,
        })
        .unwrap();

    let d2 = store.query_plan_detail(&plan_id, "2027-02-10").unwrap();
    assert!(d2.plan.is_trial);
    assert_eq!(d2.plan.trial_end_date.as_deref(), Some("2027-02-01"));
    assert_eq!(d2.plan.next_due_date, "2027-03-01");
    let occ2 = d2
        .occurrences
        .iter()
        .find(|o| o.due_date == "2027-03-01")
        .unwrap();
    assert!(occ2.is_trial_event);

    store
        .record_plan_payment(&make_pay_cmd(
            "op-tr-pay",
            &occ2.id,
            "",
            "599",
            "2027-03-01",
            Some("Converted via cash"),
            1_700_000_002_000,
        ))
        .unwrap();

    let d3 = store.query_plan_detail(&plan_id, "2027-03-02").unwrap();
    assert!(!d3.plan.is_trial);
    assert_eq!(d3.plan.trial_end_date, None);
    let occ3 = d3
        .occurrences
        .iter()
        .find(|o| o.due_date == "2027-04-01")
        .unwrap();
    assert!(!occ3.is_trial_event);
}

#[test]
fn update_plan_updates_only_earliest_open_occurrence_anchor_and_shared_other_payer() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let mut cmd = make_plan_cmd(
        "op-upd1",
        "Family Plan",
        PlanKind::Subscription,
        PlanScheduleKind::Monthly,
        "INR",
        "1000",
        "2027-01-31",
    );
    cmd.is_shared = true;
    cmd.payer_mode = "other".to_string();
    cmd.my_share_input = Some("250".to_string());
    let plan_id = store.create_plan(&cmd).unwrap().created_entity_id.unwrap();

    let detail0 = store.query_plan_detail(&plan_id, "2027-01-20").unwrap();
    assert_eq!(detail0.plan.anchor_day, Some(31));
    assert_eq!(detail0.occurrences[0].expected_amount_minor, 25_000);

    let inject_second = serde_json::json!({
        "format": "subdebt_native_backup_v2",
        "schema_version": CURRENT_SCHEMA_VERSION,
        "db_revision": 2,
        "raw_tables": {
            "plan_occurrences": [[
                "occ-early", plan_id, "2027-01-10", null, null,
                25000, 0, "open", 0, 1700000000100i64
            ]]
        }
    })
    .to_string();
    store
        .restore_native_backup_bundle(&inject_second, "merge", 1_700_000_000_200)
        .unwrap();
    let mismatched = store.query_plan_detail(&plan_id, "2027-01-15").unwrap();
    assert_eq!(mismatched.plan.next_due_date, "2027-01-31");
    assert!(mismatched.plan.is_overdue);

    store
        .update_plan(&make_upd_cmd(
            "op-upd-name",
            &plan_id,
            "Family Plan Plus",
            "1200",
            Some("300"),
            "2027-01-31",
            1_700_000_001_000,
        ))
        .unwrap();
    let d1 = store.query_plan_detail(&plan_id, "2027-01-20").unwrap();
    assert_eq!(d1.plan.anchor_day, Some(31));
    let early = d1.occurrences.iter().find(|o| o.id == "occ-early").unwrap();
    let later = d1
        .occurrences
        .iter()
        .find(|o| o.due_date == "2027-01-31" && o.id != "occ-early")
        .unwrap();
    assert_eq!(early.expected_amount_minor, 30_000);
    assert_eq!(later.expected_amount_minor, 25_000);

    store
        .update_plan(&make_upd_cmd(
            "op-upd-date",
            &plan_id,
            "Family Plan Plus",
            "1200",
            Some("300"),
            "2027-01-15",
            1_700_000_002_000,
        ))
        .unwrap();
    let d2 = store.query_plan_detail(&plan_id, "2027-01-20").unwrap();
    assert_eq!(d2.plan.anchor_day, Some(15));
    assert!(d2.plan.is_overdue);
    assert!(d2.occurrences.iter().any(|o| o.due_date == "2027-01-15"));
    assert!(d2.occurrences.iter().any(|o| o.due_date == "2027-01-31"));
}

#[test]
fn forecast_isolates_currency_skips_inactive_and_advances_overdue_weekly() {
    let mut s = LedgerStore::open_in_memory().unwrap();
    let (m, w, p, b) = (
        PlanScheduleKind::Monthly,
        PlanScheduleKind::Weekly,
        PlanKind::Subscription,
        PlanKind::Bill,
    );
    let paused = s
        .create_plan(&make_plan_cmd(
            "f1",
            "Paused",
            p,
            m,
            "INR",
            "1000",
            "2027-01-10",
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    s.set_plan_status(&PlanLifecycleCommand {
        operation_id: "f1p".to_string(),
        plan_id: paused,
        new_status: PlanStatus::Paused,
        detail: None,
        created_at_epoch_ms: 1_700_000_000_100,
    })
    .unwrap();
    s.create_plan(&make_plan_cmd("f2", "USD", p, m, "USD", "20", "2027-01-05"))
        .unwrap();
    s.create_plan(&make_plan_cmd(
        "f3",
        "OldW",
        b,
        w,
        "INR",
        "100",
        "2025-01-01",
    ))
    .unwrap();
    s.create_plan(&make_plan_cmd(
        "f4",
        "OldM",
        p,
        m,
        "INR",
        "500",
        "2025-01-31",
    ))
    .unwrap();

    let snap = s.query_plans("2027-01-01").unwrap();
    let mut all = snap.overdue;
    all.extend(snap.due_today);
    all.extend(snap.upcoming);
    all.extend(snap.inactive);

    let inr = build_12_month_forecast(&all, "2027-01", "INR").unwrap();
    assert_eq!(inr.len(), 12);
    assert_eq!(
        (
            inr[0].month_key.as_str(),
            inr[0].known_charges_minor,
            inr[0].item_count
        ),
        ("2027-01", 90_000, 5)
    );
    assert_eq!(
        (inr[1].month_key.as_str(), inr[1].known_charges_minor),
        ("2027-02", 90_000)
    );
    let usd = build_12_month_forecast(&all, "2027-01", "USD").unwrap();
    assert_eq!((usd[0].known_charges_minor, usd[0].item_count), (2_000, 1));
}

#[test]
fn cash_plan_payment_updates_occurrence_and_lifecycle_without_financial_event() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let plan_id = store
        .create_plan(&make_plan_cmd(
            "op-cash-p1",
            "Broadband",
            PlanKind::Bill,
            PlanScheduleKind::Monthly,
            "INR",
            "800",
            "2027-02-05",
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let acc_id = store
        .create_account(&CreateAccountCommand {
            operation_id: "op-cash-acc".to_string(),
            name: "Main Bank".to_string(),
            account_type: AccountType::Bank,
            currency: "INR".to_string(),
            masked_identifier: None,
            opening_balance_input: "5000".to_string(),
            effective_date: "2027-01-01".to_string(),
            allow_overdraft: false,
            created_at_epoch_ms: 1_700_000_000_000,
        })
        .unwrap()
        .created_entity_id
        .unwrap();
    let occ_id = store
        .query_plan_detail(&plan_id, "2027-02-01")
        .unwrap()
        .plan
        .active_occurrence_id
        .unwrap();

    assert!(store
        .record_plan_payment(&make_pay_cmd(
            "op-cash-over",
            &occ_id,
            "",
            "900",
            "2027-02-05",
            None,
            1_700_000_001_000,
        ))
        .is_err());
    store
        .record_plan_payment(&make_pay_cmd(
            "op-cash-part",
            &occ_id,
            "",
            "300",
            "2027-02-04",
            Some("Cash advance"),
            1_700_000_002_000,
        ))
        .unwrap();
    let mid = store.query_plan_detail(&plan_id, "2027-02-04").unwrap();
    let mid_occ = mid.occurrences.iter().find(|o| o.id == occ_id).unwrap();
    assert_eq!(mid_occ.paid_minor, 30_000);
    assert_eq!(mid_occ.status, OccurrenceStatus::Partial);

    store
        .record_plan_payment(&make_pay_cmd(
            "op-cash-rest",
            &occ_id,
            "",
            "500",
            "2027-02-05",
            None,
            1_700_000_003_000,
        ))
        .unwrap();
    let after = store.query_plan_detail(&plan_id, "2027-02-06").unwrap();
    let paid_occ = after.occurrences.iter().find(|o| o.id == occ_id).unwrap();
    assert_eq!(paid_occ.paid_minor, 80_000);
    assert_eq!(paid_occ.status, OccurrenceStatus::Paid);
    assert!(paid_occ.linked_event_ids.is_empty());
    assert_eq!(after.plan.next_due_date, "2027-03-05");
    assert!(after
        .lifecycle_actions
        .iter()
        .any(|a| a.starts_with("cash_payment")));
    assert_eq!(
        store.query_accounts().unwrap().accounts[0].current_balance_minor,
        500_000
    );

    let next_occ_id = after.plan.active_occurrence_id.unwrap();
    store
        .record_plan_payment(&make_pay_cmd(
            "op-linked-full",
            &next_occ_id,
            &acc_id,
            "800",
            "2027-03-05",
            None,
            1_700_000_004_000,
        ))
        .unwrap();
    assert_eq!(
        store.query_accounts().unwrap().accounts[0].current_balance_minor,
        420_000
    );
}

#[test]
fn update_plan_meta_and_schema_v10_backup_compat() {
    assert_eq!(CURRENT_SCHEMA_VERSION, 10);
    let mut store = LedgerStore::open_in_memory().unwrap();
    let plan_id = store
        .create_plan(&make_plan_cmd(
            "op-meta-p1",
            "StreamFlix",
            PlanKind::Subscription,
            PlanScheduleKind::Monthly,
            "INR",
            "649",
            "2027-02-15",
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let meta_cmd = UpdatePlanMetaCommand {
        operation_id: "op-meta-u1".to_string(),
        plan_id: plan_id.clone(),
        brand_id: Some("netflix".to_string()),
        payment_method: Some("UPI AutoPay".to_string()),
        cancel_url: Some("https://example.com/cancel".to_string()),
        auto_record: true,
        created_at_epoch_ms: 1_700_000_001_000,
    };
    let r1 = store.update_plan_meta(&meta_cmd).unwrap();
    let r2 = store.update_plan_meta(&meta_cmd).unwrap();
    assert_eq!(r1.revision, r2.revision);
    assert!(store
        .update_plan_meta(&UpdatePlanMetaCommand {
            operation_id: "op-meta-miss".to_string(),
            plan_id: "missing-plan".to_string(),
            ..meta_cmd.clone()
        })
        .is_err());

    let detail = store.query_plan_detail(&plan_id, "2027-02-01").unwrap();
    assert_eq!(detail.plan.brand_id.as_deref(), Some("netflix"));
    assert_eq!(detail.plan.payment_method.as_deref(), Some("UPI AutoPay"));
    assert_eq!(
        detail.plan.cancel_url.as_deref(),
        Some("https://example.com/cancel")
    );
    assert!(detail.plan.auto_record);

    let legacy_v9_bundle = serde_json::json!({
        "format": "subdebt_native_backup_v2",
        "schema_version": 9,
        "db_revision": 5,
        "raw_tables": {
            "plans": [[
                "legacy-p1", "Old Sub", "subscription", "monthly", null, 10, "INR",
                19900, 19900, 0, "self", 1, 0, null, null, "2027-02-10", null,
                "Subs", null, "active", "default", "1", 1000, 1
            ]]
        }
    })
    .to_string();
    let mut restored = LedgerStore::open_in_memory().unwrap();
    restored
        .restore_native_backup_bundle(&legacy_v9_bundle, "merge", 2000)
        .unwrap();
    let loaded = restored
        .query_plan_detail("legacy-p1", "2027-02-01")
        .unwrap();
    assert_eq!(loaded.plan.brand_id, None);
    assert_eq!(loaded.plan.payment_method, None);
    assert_eq!(loaded.plan.cancel_url, None);
    assert!(!loaded.plan.auto_record);

    let mut conn = Connection::open_in_memory().unwrap();
    configure_connection(&conn).unwrap();
    run_migrations(&mut conn).unwrap();
    let v: i64 = conn
        .query_row("SELECT MAX(version) FROM schema_migrations", [], |r| {
            r.get(0)
        })
        .unwrap();
    assert_eq!(v, 10);
}
