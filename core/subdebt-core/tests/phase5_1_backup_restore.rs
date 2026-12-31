use subdebt_core::model::CreatePersonCommand;
use subdebt_core::money_model::{AccountType, CreateAccountCommand, RecordExpenseCommand};
use subdebt_core::schema::CURRENT_SCHEMA_VERSION;
use subdebt_core::security_model::AutoBackupRunRecord;
use subdebt_core::store::LedgerStore;

fn make_run(id: &str, day: &str, status: &str, ts: i64) -> AutoBackupRunRecord {
    AutoBackupRunRecord {
        id: id.to_string(),
        destination_kind: "folder".to_string(),
        destination_id: "folder:primary".to_string(),
        schedule_day: day.to_string(),
        schedule_generation: 1,
        is_manual: false,
        file_name: format!("SubDebt-{day}-2200-{id}.sdbk"),
        doc_uri_hash: "h".to_string(),
        remote_or_doc_ref: if status == "failed" {
            None
        } else {
            Some(format!("content://doc/{id}"))
        },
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
fn schema_v6_exports_and_restores_merge_and_replace_atomically() {
    assert_eq!(CURRENT_SCHEMA_VERSION, 10);
    let mut source = LedgerStore::open_in_memory().expect("open source");
    let person = source
        .create_person(&CreatePersonCommand {
            operation_id: "p1-op".to_string(),
            display_name: "Asha".to_string(),
            phone: None,
            created_at_epoch_ms: 1_700_000_000_000,
        })
        .expect("create person")
        .created_entity_id
        .expect("person id");
    let acct = source
        .create_account(&CreateAccountCommand {
            operation_id: "a1-op".to_string(),
            name: "Main Bank".to_string(),
            account_type: AccountType::Bank,
            currency: "INR".to_string(),
            masked_identifier: Some("1234".to_string()),
            opening_balance_input: "10000".to_string(),
            effective_date: "2027-01-01".to_string(),
            allow_overdraft: false,
            created_at_epoch_ms: 1_700_000_000_100,
        })
        .expect("create account")
        .created_entity_id
        .expect("account id");
    source
        .record_expense(&RecordExpenseCommand {
            operation_id: "e1-op".to_string(),
            account_id: acct.clone(),
            currency: "INR".to_string(),
            amount_input: "450".to_string(),
            effective_date: "2027-01-02".to_string(),
            category: "Food".to_string(),
            note: Some("Lunch".to_string()),
            splits: vec![],
            created_at_epoch_ms: 1_700_000_000_200,
        })
        .expect("expense");

    let bundle = source
        .build_backup_bundle(false, "2027-01-02")
        .expect("bundle");
    assert_eq!(bundle.schema_version, 10);

    let mut target = LedgerStore::open_in_memory().expect("open target");
    let preview = target
        .preview_native_backup_bundle(&bundle.json_payload)
        .expect("preview");
    assert!(preview.has_full_tables);
    assert_eq!(preview.people_count, 1);
    assert_eq!(preview.accounts_count, 1);

    let merge1 = target
        .restore_native_backup_bundle(&bundle.json_payload, "merge", 1_700_000_001_000)
        .expect("merge 1");
    assert!(merge1.inserted_rows > 0);
    let merge2 = target
        .restore_native_backup_bundle(&bundle.json_payload, "merge", 1_700_000_002_000)
        .expect("merge 2 idempotent");
    assert_eq!(merge2.inserted_rows, 0);
    assert!(merge2.skipped_rows >= merge1.inserted_rows);

    let replaced = target
        .restore_native_backup_bundle(&bundle.json_payload, "replace", 1_700_000_003_000)
        .expect("replace");
    assert!(replaced.replaced_tables > 0);
    assert_eq!(target.startup_info().expect("info").people_count, 1);
    assert!(!person.is_empty());
}

#[test]
fn invalid_backup_bundle_never_modifies_live_db() {
    let mut store = LedgerStore::open_in_memory().expect("open");
    store
        .create_person(&CreatePersonCommand {
            operation_id: "keep-op".to_string(),
            display_name: "Keep Me".to_string(),
            phone: None,
            created_at_epoch_ms: 1_700_000_000_000,
        })
        .expect("seed");
    assert!(store
        .restore_native_backup_bundle("{\"format\":\"wrong\"}", "replace", 10)
        .is_err());
    assert!(store
        .restore_native_backup_bundle(
            "{\"format\":\"subdebt_native_backup_v2\",\"schema_version\":999}",
            "replace",
            10
        )
        .is_err());
    assert_eq!(store.startup_info().expect("info").people_count, 1);
}

#[test]
fn auto_backup_runs_enforce_daily_idempotency_and_prune_tracking() {
    let mut store = LedgerStore::open_in_memory().expect("open");
    store
        .record_auto_backup_run(&make_run("run-failed", "2027-01-10", "failed", 100))
        .expect("failed run");
    store
        .record_auto_backup_run(&make_run("run-ok", "2027-01-10", "succeeded", 200))
        .expect("succeeded catch-up");
    store
        .record_auto_backup_run(&make_run("run-dup", "2027-01-10", "succeeded", 300))
        .expect("dup attempt ignored");

    let runs = store.list_auto_backup_runs("folder").expect("list");
    assert_eq!(runs.len(), 1);
    assert_eq!(runs[0].id, "run-ok");
    assert_eq!(runs[0].status, "succeeded");

    store.mark_auto_backup_pruned("run-ok").expect("prune");
    let after = store.list_auto_backup_runs("folder").expect("list after");
    assert_eq!(after[0].status, "pruned");
    assert!(after[0].remote_or_doc_ref.is_none());
}
