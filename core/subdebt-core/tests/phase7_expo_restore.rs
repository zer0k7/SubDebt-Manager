use serde_json::{json, Value};
use subdebt_core::{
    legacy_adapter::inspect_legacy_expo_json,
    model::{PeopleFilter, PeopleQuery, PersonDetailQuery},
    store::LedgerStore,
};

fn historical() -> Value {
    json!({
        "version":"2.24.0","schemaVersion":7,"exportedAt":"2024-02-29T22:01:00Z",
        "accounts":[
            {"id":"checking","name":"Current","accountType":"bank","currency":"INR","initialBalance":200,"currentBalance":224.55,"createdAt":"2024-01-01T10:00:00Z"},
            {"id":"reserve","name":"Reserve","accountType":"wallet","currency":"INR","initialBalance":10,"currentBalance":30,"isArchived":true}
        ],
        "accountTransactions":[
            {"id":"in","accountId":"checking","type":"deposit","amount":50,"date":"2024-02-01"},
            {"id":"out","accountId":"checking","type":"withdrawal","amount":5.45,"date":"2024-02-29"},
            {"id":"move","accountId":"checking","toAccountId":"reserve","type":"transfer","amount":20,"date":"2024-02-28"}
        ],
        "incomeEntries":[{"id":"pay","amount":50,"source":"Contract","receivedAt":"2024-02-01","createdAt":"2024-03-01T00:00:00Z"}],
        "dailySpending":[
            {"id":"a","paidFromAccountId":"checking","title":"Market","category":"Food","amount":5.45,"spentAt":"2024-02-29T16:12:00Z"},
            {"id":"b","paidFromAccountId":"reserve","title":"Train","category":"Travel","amount":5.45,"spentAt":"2024-02-29"},
            {"id":"c","paidFromAccountId":"gone","title":"Tea","category":"Food","amount":1,"spentAt":"2024-03-01"}
        ],
        "monthlyBudget":{"amount":100,"categoryLimits":{"Food":10}},
        "customCategories":[{"name":"Travel","icon":"bus","color":"blue"}],
        "settings":{"currency":"INR","dailyRemindersEnabled":false,"dailyReminderTime":"07:15"},
        "debts":[{"id":"loan","amount":50,"takenDate":"2024-01-05","personName":"Test A","payments":[{"id":"part","paidDate":"2024-02-02","amount":5}]}],
        "credits":[{"id":"advance","amount":30,"lentDate":"2024-02-12","personName":"Test B","isReturned":true,"returnedDate":"2024-02-29","payments":[{"id":"ret","returnedDate":"2024-02-20","amount":8}]}],
        "subscriptions":[{"id":"mobile","kind":"recharge","billingCycle":"custom","customCycleDays":28,"name":"Phone","amount":42,"expiryDate":"2024-03-15","reminderDaysBefore":[1,3]}]
    })
}

#[test]
fn reconciles_without_inventing_links_or_reposting_history() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let raw = historical().to_string();
    let result = store.import_legacy_expo_merge(&raw, 100).unwrap();
    assert!(result.warnings.iter().any(|s| s.contains("unlinked")));
    let snapshot = store.query_accounts().unwrap();
    assert_eq!(snapshot.imported_categories, vec!["Travel"]);
    let accounts = &snapshot.accounts;
    assert_eq!(accounts[0].current_balance_minor, 22455);
    assert!(accounts[1].is_archived);
    assert_eq!(accounts[1].current_balance_minor, 3000);
    let feb = store
        .query_overview("INR", "2024-02", "2024-02-29")
        .unwrap();
    assert_eq!(
        (feb.month_income_minor, feb.month_net_spent_minor),
        (5000, 1090)
    );
    assert_eq!(feb.monthly_budget.remaining_minor, 8910);
    let day = store
        .query_daily_diary("INR", "2024-02-29", "Asia/Kolkata")
        .unwrap();
    assert_eq!(day.expense_count, 2);
    for (name, account) in [("Market", &accounts[0]), ("Train", &accounts[1])] {
        let e = day
            .entries
            .iter()
            .find(|e| e.merchant.as_deref() == Some(name))
            .unwrap();
        assert_eq!(e.primary_account_id.as_ref(), Some(&account.id));
        assert!(e.account_delta_minor.is_none());
    }
    let march = store
        .query_daily_diary("INR", "2024-03-01", "Asia/Kolkata")
        .unwrap();
    assert_eq!(march.net_spent_minor, 100);
    assert!(march.entries[0].primary_account_id.is_none());
    let bundle = store.build_backup_bundle(false, "2024-03-01").unwrap();
    let exported: Value = serde_json::from_str(&bundle.json_payload).unwrap();
    let tables = &exported["raw_tables"];
    assert_eq!(tables["financial_events"].as_array().unwrap().len(), 8);
    assert_eq!(tables["payments"].as_array().unwrap().len(), 2);
    assert_eq!(tables["allocations"].as_array().unwrap().len(), 2);
    assert_eq!(tables["plans"].as_array().unwrap().len(), 1);
    assert_eq!(
        store
            .import_legacy_expo_merge(&raw, 200)
            .unwrap()
            .imported_count,
        0
    );
    assert_eq!(store.query_accounts().unwrap(), snapshot);
}

#[test]
fn legacy_export_generations_and_partial_imports() {
    for (schema, version) in [
        (1, "1.0"),
        (2, "2.8.0"),
        (4, "2.16.0"),
        (5, "2.20.0"),
        (6, "2.21.0"),
        (7, "2.25.0"),
    ] {
        let mut v = json!({"version":version,"subscriptions":[],"debts":[],"credits":[],"dailySpending":[{"id":"day","title":"Lunch","currency":"INR","category":"Food","amount":12.34,"spentAt":"2023-12-31"}]});
        if schema > 1 {
            v["schemaVersion"] = json!(schema);
            v["customCategories"] = json!([]);
        }
        if schema >= 4 {
            v["accounts"] = json!([]);
            v["accountTransactions"] = json!([]);
        }
        if schema >= 5 {
            v["receiptImages"] = json!({});
        }
        if schema == 7 {
            v["walletItems"] = json!([]);
            v["mediaManifest"] = json!({});
        }
        let raw = v.to_string();
        assert_eq!(
            inspect_legacy_expo_json(&raw)
                .unwrap()
                .source_schema_version,
            schema
        );
        let mut store = LedgerStore::open_in_memory().unwrap();
        store.import_legacy_expo_merge(&raw, 500).unwrap();
        assert_eq!(
            store
                .query_daily_diary("INR", "2023-12-31", "UTC")
                .unwrap()
                .net_spent_minor,
            1234
        );
        assert!(store.query_accounts().unwrap().accounts.is_empty());
    }
}

#[test]
fn invalid_or_changed_rows_and_stale_snapshots_cannot_damage_the_ledger() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let raw = historical().to_string();
    store.import_legacy_expo_merge(&raw, 10).unwrap();
    let before = store.build_backup_bundle(false, "2024-03-01").unwrap();
    let mut changed = historical();
    changed["dailySpending"][0]["amount"] = json!(20);
    assert!(store
        .import_legacy_expo_merge(&changed.to_string(), 11)
        .is_err());
    assert!(store
        .restore_expo(&raw, 11, true, Some(before.db_revision + 1), None)
        .is_err());
    let mut broken = historical();
    broken["credits"][0]["payments"][0]["amount"] = json!(500);
    assert!(store
        .restore_expo(
            &broken.to_string(),
            12,
            true,
            Some(before.db_revision),
            None
        )
        .is_err());
    assert_eq!(
        store
            .build_backup_bundle(false, "2024-03-01")
            .unwrap()
            .json_payload,
        before.json_payload
    );
    for input in [
        "{",
        "[]",
        r#"{"schemaVersion":3,"debts":[]}"#,
        r#"{"schemaVersion":7,"dailySpending":[{"id":"x","amount":"2..0"}]}"#,
    ] {
        assert!(inspect_legacy_expo_json(input).is_err());
    }
    broken = historical();
    broken["accounts"][0]["currentBalance"] = json!(1);
    assert!(inspect_legacy_expo_json(&broken.to_string()).is_err());
    store
        .restore_expo(
            &changed.to_string(),
            13,
            true,
            Some(before.db_revision),
            None,
        )
        .unwrap();
    assert_eq!(
        store
            .query_daily_diary("INR", "2024-02-29", "UTC")
            .unwrap()
            .net_spent_minor,
        2545
    );
}

#[test]
fn large_batch_replays_once_and_preserves_minor_units() {
    let items: Vec<_> = (0..2000)
        .map(|i| json!({"id":i.to_string(),"amount":0.01,"spentAt":"2022-03-01"}))
        .collect();
    let raw = json!({"version":"2.22.0","schemaVersion":7,"dailySpending":items}).to_string();
    let mut store = LedgerStore::open_in_memory().unwrap();
    assert_eq!(
        store
            .import_legacy_expo_merge(&raw, 1)
            .unwrap()
            .imported_count,
        2000
    );
    assert_eq!(
        store
            .import_legacy_expo_merge(&raw, 2)
            .unwrap()
            .skipped_count,
        2000
    );
    assert_eq!(
        store
            .query_daily_diary("INR", "2022-03-01", "UTC")
            .unwrap()
            .net_spent_minor,
        2000
    );
}

#[test]
fn expo_time_and_decimal_residue_survive_native_round_trip() {
    let mut db = LedgerStore::open_in_memory().unwrap();
    let raw = r#"{"schemaVersion":7,"accounts":[{"id":"bank","name":"Bank","initialBalance":0.1,"currentBalance":0.30000000000000004}],"accountTransactions":[{"id":"d","date":"2024-12-31","type":"deposit","amount":0.2,"accountId":"bank"}],"dailySpending":[{"id":"late","amount":0.2,"spentAt":"2024-12-31T22:00:00.000Z","paidFromAccountId":"bank","receiptImage":"file:///old/photo.jpg"}]}"#;
    let staged = json!({"timezone":"Asia/Kolkata","receipts":{"late":{"file":"photo.jpg","mime":"image/jpeg","size":20}}});
    let saved = db.restore_expo(raw, 1, false, None, Some(&staged)).unwrap();
    assert_eq!(saved.installed_files, ["photo.jpg"]);
    let bundle = db.build_backup_bundle(false, "2025-01-01").unwrap();
    let mut next = LedgerStore::open_in_memory().unwrap();
    next.restore_native_backup_bundle(&bundle.json_payload, "replace", 2)
        .unwrap();
    assert_eq!(
        next.import_legacy_expo_merge(raw, 3)
            .unwrap()
            .imported_count,
        0
    );
    assert_eq!(
        next.query_accounts().unwrap().accounts[0].current_balance_minor,
        30
    );
    let day = next
        .query_daily_diary("INR", "2025-01-01", "Asia/Kolkata")
        .unwrap();
    assert_eq!(day.entries[0].local_time.as_deref(), Some("03:30"));
    assert_eq!(day.net_spent_minor, 20);
}

#[test]
fn settled_without_itemized_payments_preserves_closure_without_fabricating_payments() {
    let mut store = LedgerStore::open_in_memory().unwrap();
    let mut payload = historical();
    payload["debts"].as_array_mut().unwrap().push(json!({
        "id": "closed-empty",
        "amount": 45.5,
        "takenDate": "2024-02-10",
        "personName": "Test C",
        "isPaid": true,
        "paidDate": "2024-02-15",
        "payments": []
    }));
    let raw = payload.to_string();
    let result = store.import_legacy_expo_merge(&raw, 300).unwrap();
    let warned = |id: &str| {
        result
            .warnings
            .iter()
            .any(|w| w.contains(id) && w.contains("without an itemized payment"))
    };
    assert!(warned("credits:advance"));
    assert!(warned("debts:closed-empty"));

    let people = store
        .query_people(&PeopleQuery {
            search: None,
            filter: PeopleFilter::All,
            today_date: "2024-03-01".to_string(),
            limit: 0,
            offset: 0,
        })
        .unwrap();

    let test_b = people
        .people
        .iter()
        .find(|p| p.person.display_name == "Test B")
        .unwrap();
    let detail_b = store
        .query_person_detail(&PersonDetailQuery {
            person_id: test_b.person.id.clone(),
            today_date: "2024-03-01".to_string(),
            timeline_limit: 0,
            timeline_offset: 0,
        })
        .unwrap();
    assert!(detail_b.open_obligations.is_empty());
    assert_eq!(detail_b.all_obligations.len(), 1);
    assert_eq!(detail_b.all_obligations[0].allocated_minor, 800);
    assert_eq!(detail_b.all_obligations[0].remaining_minor, 0);
    assert!(detail_b.all_obligations[0].is_settled);

    let test_c = people
        .people
        .iter()
        .find(|p| p.person.display_name == "Test C")
        .unwrap();
    let detail_c = store
        .query_person_detail(&PersonDetailQuery {
            person_id: test_c.person.id.clone(),
            today_date: "2024-03-01".to_string(),
            timeline_limit: 0,
            timeline_offset: 0,
        })
        .unwrap();
    assert!(detail_c.open_obligations.is_empty());
    assert_eq!(detail_c.all_obligations.len(), 1);
    assert_eq!(detail_c.all_obligations[0].allocated_minor, 0);
    assert_eq!(detail_c.all_obligations[0].remaining_minor, 0);
    assert!(detail_c.all_obligations[0].is_settled);

    let bundle = store.build_backup_bundle(false, "2024-03-01").unwrap();
    let exported: Value = serde_json::from_str(&bundle.json_payload).unwrap();
    let tables = &exported["raw_tables"];
    assert_eq!(tables["payments"].as_array().unwrap().len(), 2);
    assert_eq!(tables["allocations"].as_array().unwrap().len(), 2);
}
