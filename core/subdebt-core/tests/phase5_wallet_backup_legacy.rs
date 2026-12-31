use serde_json::json;
use subdebt_core::legacy_adapter::inspect_legacy_expo_json;
use subdebt_core::schema::CURRENT_SCHEMA_VERSION;
use subdebt_core::security_model::{BackupSnapshotRecord, UpsertWalletItemCommand};
use subdebt_core::store::LedgerStore;

#[test]
fn schema_v5_wallet_ciphertext_and_backup_exclusions() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    assert_eq!(
        store.startup_info().unwrap().schema_version,
        CURRENT_SCHEMA_VERSION
    );

    let w = store
        .upsert_wallet_item(&UpsertWalletItemCommand {
            id: Some("w-test-1".into()),
            category: "card".into(),
            nickname: "Synthetic Test Card".into(),
            issuer: Some("Demo Bank".into()),
            masked_last4: Some("0000".into()),
            ciphertext_b64: "AAAA".into(),
            iv_b64: "BBBB".into(),
            key_alias: "subdebt_wallet_v1".into(),
            aad_version: 1,
            needs_legacy_review: false,
            timestamp_epoch_ms: 100,
        })
        .unwrap();
    assert_eq!(w.nickname, "Synthetic Test Card");
    assert!(store
        .list_wallet_items(Some("AAAA"), None, false)
        .unwrap()
        .is_empty());
    assert_eq!(
        store
            .list_wallet_items(Some("Synthetic"), None, false)
            .unwrap()
            .len(),
        1
    );

    let bundle_no_wallet = store.build_backup_bundle(false, "2026-12-28").unwrap();
    assert!(!bundle_no_wallet.json_payload.contains("ciphertext_b64"));
    let bundle_with_wallet = store.build_backup_bundle(true, "2026-12-28").unwrap();
    assert!(!bundle_with_wallet.json_payload.contains("ciphertext_b64"));
    assert!(bundle_with_wallet
        .json_payload
        .contains("device_bound_wallet_ciphertext"));
    assert!(bundle_with_wallet.json_payload.contains("app_pin"));
    assert_eq!(bundle_with_wallet.manifest_sha256.len(), 64);

    store
        .record_backup_snapshot(&BackupSnapshotRecord {
            id: "snap-1".into(),
            target_kind: "device".into(),
            destination_label: "Local".into(),
            is_portable: false,
            includes_wallet: false,
            manifest_sha256: bundle_no_wallet.manifest_sha256,
            schema_version: CURRENT_SCHEMA_VERSION,
            db_revision: bundle_no_wallet.db_revision,
            status: "verified".into(),
            error_message: None,
            created_at_epoch_ms: 200,
        })
        .unwrap();
    assert_eq!(store.list_backup_snapshots().unwrap().len(), 1);
}

#[test]
fn synthetic_legacy_expo_schema7_preview_merge_and_idempotency() {
    let accounts: Vec<_> = (0..5).map(|i| json!({ "id": format!("a{i}"), "name": format!("Acc {i}"), "accountType": "bank", "initialBalance": 1000.0 })).collect();
    let subs: Vec<_> = (0..6).map(|i| json!({ "id": format!("s{i}"), "name": format!("Sub {i}"), "amount": 199.0, "billingCycle": "monthly", "isTrial": i == 5, "nextRenewalDate": "2027-02-01" })).collect();
    let debts: Vec<_> = (0..4).map(|i| json!({ "id": format!("d{i}"), "personName": format!("DebtP {i}"), "amount": 1000.0, "takenDate": "2026-11-01", "isPaid": i == 0, "payments": if i == 0 { vec![json!({ "amount": 400.0, "date": "2026-11-10" })] } else { vec![] } })).collect();
    let credits: Vec<_> = (0..5).map(|i| json!({ "id": format!("c{i}"), "personName": format!("CredP {i}"), "amount": 1200.0, "lentDate": "2026-11-01", "isReturned": false, "payments": if i < 2 { vec![json!({ "amount": 200.0, "date": "2026-11-12" })] } else { vec![] } })).collect();
    let exps: Vec<_> = (0..34).map(|i| json!({ "id": format!("e{i}"), "title": format!("Spend {i}"), "amount": 100.0, "category": "Food", "spentAt": "2026-12-05", "paidFromAccountId": "a0" })).collect();
    let incs: Vec<_> = (0..5).map(|i| json!({ "id": format!("i{i}"), "source": "Salary", "amount": 5000.0, "date": "2026-12-01" })).collect();
    let txns: Vec<_> = (0..22).map(|i| json!({ "id": format!("t{i}"), "accountId": "a0", "amount": 100.0, "type": "withdrawal", "date": "2026-12-05" })).collect();
    let wallets = vec![
        json!({ "id": "w0", "cardNumber": "enc_v2:aa:bb:cc" }),
        json!({ "id": "w1", "cardNumber": "enc_v1:xx:yy" }),
        json!({ "id": "w2", "cardNumber": "0000-0000-0000-0000" }),
        json!({ "id": "w3", "cardNumber": "" }),
    ];
    let payload = json!({
        "version": "2.24.0",
        "schemaVersion": 7,
        "accounts": accounts,
        "subscriptions": subs,
        "debts": debts,
        "credits": credits,
        "dailySpending": exps,
        "incomeEntries": incs,
        "accountTransactions": txns,
        "walletItems": wallets,
        "customCategories": ["Cat1", "Cat2"],
        "settings": { "securityPinCode": "9999" }
    });
    let raw = serde_json::to_string(&payload).unwrap();

    let preview = inspect_legacy_expo_json(&raw).unwrap();
    assert_eq!(preview.source_schema_version, 7);
    assert_eq!(preview.subscriptions_count, 6);
    assert_eq!(preview.debts_count, 4);
    assert_eq!(preview.credits_count, 5);
    assert_eq!(preview.expenses_count, 34);
    assert_eq!(preview.incomes_count, 5);
    assert_eq!(preview.accounts_count, 5);
    assert_eq!(preview.passbook_count, 22);
    assert_eq!(preview.wallet_items_count, 4);
    assert_eq!(preview.custom_categories_count, 2);
    assert!(preview.has_plaintext_wallet);

    let mut store = LedgerStore::open_in_memory().unwrap();
    let r1 = store.import_legacy_expo_merge(&raw, 1000).unwrap();
    assert_eq!(r1.unreadable_wallet_count, 2);
    assert!(r1.flagged_for_review_count >= 1);
    assert!(r1.imported_count > 0);

    let bundle_1 = store.build_backup_bundle(false, "2026-12-28").unwrap();
    let rep_1 = store
        .query_report(&subdebt_core::reports_model::ReportRequest {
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
    assert_eq!(rep_1.gross_expense_minor, 340_000);
    assert_eq!(rep_1.income_minor, 2_500_000);

    let r2 = store.import_legacy_expo_merge(&raw, 2000).unwrap();
    assert_eq!(r2.imported_count, 0);
    assert!(r2.skipped_count > 0);

    let bundle_2 = store.build_backup_bundle(false, "2026-12-28").unwrap();
    let rep_2 = store
        .query_report(&subdebt_core::reports_model::ReportRequest {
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
    assert_eq!(rep_1.gross_expense_minor, rep_2.gross_expense_minor);
    assert_eq!(rep_1.income_minor, rep_2.income_minor);
    assert_eq!(bundle_1.record_count, bundle_2.record_count);
    let parsed_b: serde_json::Value = serde_json::from_str(&bundle_2.json_payload).unwrap();
    assert_eq!(parsed_b["accounts"].as_array().unwrap().len(), 5);
    let mut orders: Vec<i64> = parsed_b["people"]
        .as_array()
        .unwrap()
        .iter()
        .map(|person| person["sort_order"].as_i64().unwrap())
        .collect();
    let count_people = orders.len();
    orders.sort_unstable();
    orders.dedup();
    assert_eq!(orders.len(), count_people);
    assert!(orders.windows(2).all(|w| w[0] < w[1]));
}
