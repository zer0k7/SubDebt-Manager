use subdebt_core::model::CreatePersonCommand;
use subdebt_core::money_model::{AccountType, CreateAccountCommand, RecordExpenseCommand};
use subdebt_core::schema::CURRENT_SCHEMA_VERSION;
use subdebt_core::security_model::AutoBackupRunRecord;
use subdebt_core::store::LedgerStore;

fn run_rec(
    id: &str,
    kind: &str,
    dest: &str,
    day: &str,
    manual: bool,
    status: &str,
    ts: i64,
) -> AutoBackupRunRecord {
    AutoBackupRunRecord {
        id: id.to_string(),
        destination_kind: kind.to_string(),
        destination_id: dest.to_string(),
        schedule_day: day.to_string(),
        schedule_generation: 1,
        is_manual: manual,
        file_name: format!("SubDebt-{day}-2200-{id}.sdbk"),
        doc_uri_hash: "h".to_string(),
        remote_or_doc_ref: Some(format!("ref://{id}")),
        manifest_sha256: "m".to_string(),
        archive_format: "SDAR_V2".to_string(),
        protection_version: 2,
        includes_wallet: false,
        wallet_bundle_rev: 0,
        receipt_rev: 0,
        db_revision: 1,
        byte_size: 512,
        status: status.to_string(),
        created_at_epoch_ms: ts,
        updated_at_epoch_ms: ts,
    }
}

#[test]
fn schema_v7_isolates_destinations_and_preserves_manual_vs_auto_slots() {
    assert_eq!(CURRENT_SCHEMA_VERSION, 10);
    let mut store = LedgerStore::open_in_memory().expect("open");

    store
        .record_auto_backup_run(&run_rec(
            "fa-man",
            "folder",
            "folder:aaa",
            "2027-01-10",
            true,
            "succeeded",
            100,
        ))
        .expect("manual");
    store
        .record_auto_backup_run(&run_rec(
            "fa-int",
            "folder",
            "folder:aaa",
            "2027-01-10",
            false,
            "writing",
            150,
        ))
        .expect("interrupted claim");
    let marked = store.mark_interrupted_auto_backup_runs(200).expect("mark");
    assert_eq!(marked, 1);

    store
        .record_auto_backup_run(&run_rec(
            "fa-ok",
            "folder",
            "folder:aaa",
            "2027-01-10",
            false,
            "succeeded",
            250,
        ))
        .expect("retry succeeded");
    store
        .record_auto_backup_run(&run_rec(
            "fb-ok",
            "folder",
            "folder:bbb",
            "2027-01-10",
            false,
            "succeeded",
            300,
        ))
        .expect("folder B same day");
    store
        .record_auto_backup_run(&run_rec(
            "dx-ok",
            "google_drive",
            "drive:xxx",
            "2027-01-10",
            false,
            "succeeded",
            310,
        ))
        .expect("drive X same day");
    store
        .record_auto_backup_run(&run_rec(
            "dy-ok",
            "google_drive",
            "drive:yyy",
            "2027-01-10",
            false,
            "succeeded",
            320,
        ))
        .expect("drive Y same day");

    let fa = store
        .list_auto_backup_runs_for_destination("folder:aaa")
        .expect("fa");
    assert_eq!(fa.len(), 2);
    assert!(fa.iter().any(|r| r.is_manual && r.id == "fa-man"));
    assert!(fa
        .iter()
        .any(|r| !r.is_manual && r.id == "fa-ok" && r.status == "succeeded"));

    assert_eq!(
        store
            .list_auto_backup_runs_for_destination("folder:bbb")
            .expect("fb")
            .len(),
        1
    );
    assert_eq!(
        store
            .list_auto_backup_runs_for_destination("drive:xxx")
            .expect("dx")
            .len(),
        1
    );
    assert_eq!(
        store
            .list_auto_backup_runs_for_destination("drive:yyy")
            .expect("dy")
            .len(),
        1
    );
}

#[test]
fn allowlisted_bundle_excludes_device_tables_and_preserves_operations_for_dedup() {
    let mut source = LedgerStore::open_in_memory().expect("src");
    source
        .create_person(&CreatePersonCommand {
            operation_id: "op-person-1".to_string(),
            display_name: "Kiran".to_string(),
            phone: None,
            created_at_epoch_ms: 1000,
        })
        .expect("person");
    let acct = source
        .create_account(&CreateAccountCommand {
            operation_id: "op-acct-1".to_string(),
            name: "HDFC".to_string(),
            account_type: AccountType::Bank,
            currency: "INR".to_string(),
            masked_identifier: Some("4321".to_string()),
            opening_balance_input: "264262".to_string(),
            effective_date: "2027-01-01".to_string(),
            allow_overdraft: false,
            created_at_epoch_ms: 1100,
        })
        .expect("acct")
        .created_entity_id
        .expect("id");
    source
        .record_expense(&RecordExpenseCommand {
            operation_id: "op-exp-1".to_string(),
            account_id: acct,
            currency: "INR".to_string(),
            amount_input: "50305".to_string(),
            effective_date: "2027-01-02".to_string(),
            category: "Living".to_string(),
            note: Some("Legacy baseline".to_string()),
            splits: vec![],
            created_at_epoch_ms: 1200,
        })
        .expect("exp");
    source
        .record_auto_backup_run(&run_rec(
            "dev-only",
            "folder",
            "folder:aaa",
            "2027-01-02",
            false,
            "succeeded",
            1300,
        ))
        .expect("run");

    let bundle = source
        .build_backup_bundle(true, "2027-01-02")
        .expect("bundle");
    assert!(bundle.json_payload.contains("subdebt_native_backup_v2"));
    assert!(bundle.json_payload.contains("\"operations\""));
    assert!(!bundle.json_payload.contains("\"auto_backup_runs\":[["));
    assert!(!bundle.json_payload.contains("\"wallet_items\":[["));

    let mut clean_phone_b = LedgerStore::open_in_memory().expect("dst");
    clean_phone_b
        .update_reminder_preferences(
            &subdebt_core::reminders_model::UpdateReminderPreferencesCommand {
                master_enabled: false,
                bills_recharges_enabled: true,
                subscriptions_trials_enabled: true,
                debts_i_owe_enabled: true,
                credits_owed_to_me_enabled: true,
                monthly_budget_enabled: true,
                category_budget_enabled: true,
                preferred_hour: 9,
                preferred_minute: 0,
                timezone_id: "Asia/Kolkata".to_string(),
                updated_at_epoch_ms: 500,
            },
        )
        .expect("disable master");

    let preview = clean_phone_b
        .preview_native_backup_bundle(&bundle.json_payload)
        .expect("preview");
    assert!(preview.operations_count >= 3);

    let first = clean_phone_b
        .restore_native_backup_bundle(&bundle.json_payload, "replace", 2000)
        .expect("restore");
    assert!(first.inserted_rows >= 3);
    assert!(
        !clean_phone_b
            .get_reminder_preferences()
            .expect("prefs")
            .master_enabled
    );
    assert_eq!(
        clean_phone_b.query_accounts().expect("accts").accounts[0].current_balance_minor,
        (264262 - 50305) * 100
    );

    let dup = clean_phone_b
        .restore_native_backup_bundle(&bundle.json_payload, "merge", 3000)
        .expect("merge dup");
    assert_eq!(dup.inserted_rows, 0);
}
