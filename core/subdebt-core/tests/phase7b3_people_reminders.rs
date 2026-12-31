use subdebt_core::model::{
    BalanceStatus, CreatePersonCommand, EntryDirection, OverpaymentChoice, PeopleFilter,
    PeopleQuery, PersonDetailQuery, RecordEntryCommand, SetObligationReminderCommand,
    SetPersonArchivedCommand, SettlementMode, UpdatePersonCommand,
};
use subdebt_core::reminders_engine::local_datetime_to_epoch_ms;
use subdebt_core::reminders_model::UpdateReminderPreferencesCommand;
use subdebt_core::store::LedgerStore;

fn setup_store_with_person() -> (LedgerStore, String) {
    let mut store = LedgerStore::open_in_memory().expect("open");
    let person_id = store
        .create_person(&CreatePersonCommand {
            operation_id: "person-init".to_string(),
            display_name: "Asha".to_string(),
            phone: Some("9876543210".to_string()),
            created_at_epoch_ms: 1_100,
        })
        .expect("create person")
        .created_entity_id
        .expect("person id");
    (store, person_id)
}

fn entry_cmd(
    op_id: &str,
    person_id: &str,
    direction: EntryDirection,
    amount: &str,
    effective_date: &str,
    due_date: Option<&str>,
    ts: i64,
) -> RecordEntryCommand {
    RecordEntryCommand {
        operation_id: op_id.to_string(),
        person_id: person_id.to_string(),
        direction,
        currency: "INR".to_string(),
        amount_input: amount.to_string(),
        effective_date: effective_date.to_string(),
        due_date: due_date.map(str::to_string),
        note: None,
        is_opening_balance: false,
        settlement_mode: SettlementMode::NewObligation,
        target_obligation_id: None,
        overpayment_choice: OverpaymentChoice::Reject,
        created_at_epoch_ms: ts,
    }
}

fn enable_all_reminders(store: &mut LedgerStore) {
    store
        .update_reminder_preferences(&UpdateReminderPreferencesCommand {
            master_enabled: true,
            bills_recharges_enabled: true,
            subscriptions_trials_enabled: true,
            debts_i_owe_enabled: true,
            credits_owed_to_me_enabled: true,
            monthly_budget_enabled: true,
            category_budget_enabled: true,
            preferred_hour: 9,
            preferred_minute: 0,
            timezone_id: "UTC".to_string(),
            updated_at_epoch_ms: 2_000,
        })
        .expect("update prefs");
}

#[test]
fn balanced_with_open_entries_reminders_and_archived_person_suppression() {
    let (mut store, person_id) = setup_store_with_person();
    enable_all_reminders(&mut store);

    store
        .record_entry(&entry_cmd(
            "bal-gave",
            &person_id,
            EntryDirection::Gave,
            "1000",
            "2027-02-01",
            Some("2027-02-10"),
            1_200,
        ))
        .expect("gave");
    store
        .record_entry(&entry_cmd(
            "bal-got",
            &person_id,
            EntryDirection::Got,
            "1000",
            "2027-02-01",
            Some("2027-02-12"),
            1_300,
        ))
        .expect("got");

    let detail = store
        .query_person_detail(&PersonDetailQuery {
            person_id: person_id.clone(),
            today_date: "2027-02-01".to_string(),
            timeline_limit: 20,
            timeline_offset: 0,
        })
        .expect("detail");
    assert_eq!(
        detail.balances[0].status,
        BalanceStatus::BalancedWithOpenEntries
    );

    let now_ms = local_datetime_to_epoch_ms("2027-02-01", 8, 0, "UTC").expect("now");
    assert_eq!(
        store
            .plan_reminders(now_ms, "2027-02-01", Some("UTC"))
            .expect("plan")
            .items
            .len(),
        4
    );

    store
        .set_person_archived(&SetPersonArchivedCommand {
            operation_id: "arch-1".to_string(),
            person_id: person_id.clone(),
            is_archived: true,
            created_at_epoch_ms: 2_100,
        })
        .expect("archive");
    assert!(store
        .plan_reminders(now_ms, "2027-02-01", Some("UTC"))
        .expect("plan archived")
        .items
        .is_empty());

    store
        .set_person_archived(&SetPersonArchivedCommand {
            operation_id: "unarch-1".to_string(),
            person_id,
            is_archived: false,
            created_at_epoch_ms: 2_200,
        })
        .expect("unarchive");
    assert_eq!(
        store
            .plan_reminders(now_ms, "2027-02-01", Some("UTC"))
            .expect("plan restored")
            .items
            .len(),
        4
    );
}

#[test]
fn per_obligation_reminder_off_and_custom_lead_days() {
    let (mut store, person_id) = setup_store_with_person();
    enable_all_reminders(&mut store);

    let ob_id = store
        .record_entry(&entry_cmd(
            "rem-ob",
            &person_id,
            EntryDirection::Gave,
            "1000",
            "2027-02-01",
            Some("2027-02-15"),
            1_200,
        ))
        .expect("ob")
        .created_entity_id
        .expect("ob id");
    let now_ms = local_datetime_to_epoch_ms("2027-02-01", 8, 0, "UTC").expect("now");

    store
        .set_obligation_reminder(&SetObligationReminderCommand {
            operation_id: "rem-off".to_string(),
            obligation_id: ob_id.clone(),
            reminder_mode: "off".to_string(),
            reminder_lead_days_csv: String::new(),
            created_at_epoch_ms: 2_100,
        })
        .expect("set off");
    assert!(store
        .plan_reminders(now_ms, "2027-02-01", Some("UTC"))
        .expect("plan off")
        .items
        .is_empty());

    for (op, mode, csv) in [
        ("rem-bad-mode", "bogus", "1"),
        ("rem-empty-csv", "custom", ""),
        ("rem-out-of-range", "custom", "400"),
    ] {
        assert!(store
            .set_obligation_reminder(&SetObligationReminderCommand {
                operation_id: op.to_string(),
                obligation_id: ob_id.clone(),
                reminder_mode: mode.to_string(),
                reminder_lead_days_csv: csv.to_string(),
                created_at_epoch_ms: 2_200,
            })
            .is_err());
    }

    store
        .set_obligation_reminder(&SetObligationReminderCommand {
            operation_id: "rem-custom".to_string(),
            obligation_id: ob_id.clone(),
            reminder_mode: "custom".to_string(),
            reminder_lead_days_csv: "7, 2, 0".to_string(),
            created_at_epoch_ms: 2_300,
        })
        .expect("set custom");
    let stages: Vec<String> = store
        .plan_reminders(now_ms, "2027-02-01", Some("UTC"))
        .expect("plan custom")
        .items
        .into_iter()
        .map(|i| i.stage)
        .collect();
    assert_eq!(stages, vec!["lead_7", "lead_2", "same_day"]);

    let view = store
        .query_person_detail(&PersonDetailQuery {
            person_id,
            today_date: "2027-02-01".to_string(),
            timeline_limit: 10,
            timeline_offset: 0,
        })
        .expect("detail")
        .all_obligations
        .into_iter()
        .find(|o| o.id == ob_id)
        .expect("ob view");
    assert_eq!(view.reminder_mode, "custom");
    assert_eq!(view.reminder_lead_days_csv, "0,2,7");
}

#[test]
fn update_person_and_archive_are_idempotent() {
    let (mut store, person_id) = setup_store_with_person();
    let update_cmd = UpdatePersonCommand {
        operation_id: "upd-p1".to_string(),
        person_id: person_id.clone(),
        display_name: "Asha Rao".to_string(),
        phone: Some("9998887776".to_string()),
        created_at_epoch_ms: 2_000,
    };
    assert!(!store.update_person(&update_cmd).expect("update 1").replayed);
    assert!(store.update_person(&update_cmd).expect("update 2").replayed);

    let archive_cmd = SetPersonArchivedCommand {
        operation_id: "arch-p1".to_string(),
        person_id,
        is_archived: true,
        created_at_epoch_ms: 2_100,
    };
    assert!(
        !store
            .set_person_archived(&archive_cmd)
            .expect("arch 1")
            .replayed
    );
    assert!(
        store
            .set_person_archived(&archive_cmd)
            .expect("arch 2")
            .replayed
    );

    let snap = store
        .query_people(&PeopleQuery {
            search: None,
            filter: PeopleFilter::All,
            today_date: "2027-01-10".to_string(),
            limit: 20,
            offset: 0,
        })
        .expect("query people");
    assert_eq!(snap.people[0].person.display_name, "Asha Rao");
    assert_eq!(snap.people[0].person.phone.as_deref(), Some("9998887776"));
    assert!(snap.people[0].person.is_archived);
}

#[test]
fn v8_backup_bundle_restores_into_v9_with_defaults() {
    let v8_bundle = serde_json::json!({
        "format": "subdebt_native_backup_v2",
        "schema_version": 8,
        "db_revision": 2,
        "includes_portable_wallet": false,
        "raw_tables": {
            "people": [["p-v8", "Rohan", "9000011111", 1000, 1]],
            "obligations": [["o-v8", "p-v8", "gave", "INR", 25000, "2027-01-01", "2027-01-15", "Tea", 0, 0, 1100, 2]]
        }
    })
    .to_string();

    let mut store = LedgerStore::open_in_memory().expect("open");
    assert_eq!(
        store
            .preview_native_backup_bundle(&v8_bundle)
            .expect("preview v8")
            .people_count,
        1
    );
    assert_eq!(
        store
            .restore_native_backup_bundle(&v8_bundle, "merge", 2_000)
            .expect("restore v8")
            .inserted_rows,
        2
    );

    let detail = store
        .query_person_detail(&PersonDetailQuery {
            person_id: "p-v8".to_string(),
            today_date: "2027-01-10".to_string(),
            timeline_limit: 10,
            timeline_offset: 0,
        })
        .expect("detail");
    assert!(!detail.person.is_archived);
    assert_eq!(detail.all_obligations[0].reminder_mode, "default");
    assert_eq!(detail.all_obligations[0].reminder_lead_days_csv, "");
}
