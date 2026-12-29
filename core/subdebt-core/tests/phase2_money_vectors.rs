use std::time::{SystemTime, UNIX_EPOCH};

use rusqlite::Connection;
use subdebt_core::error::LedgerError;
use subdebt_core::model::{
    CreatePersonCommand, EntryDirection, OverpaymentChoice, PeopleFilter, PeopleQuery,
    PersonDetailQuery, SettlementMode,
};
use subdebt_core::money_model::{
    AccountPassbookQuery, AccountType, ActivityQuery, CategorySplitInput, CreateAccountCommand,
    RecordExpenseCommand, RecordIncomeCommand, RecordLinkedPersonEntryCommand, RecordRefundCommand,
    RecordSharedBillCommand, RecordTransferCommand, ReverseFinancialEventCommand,
    SetAccountArchivedCommand, SetBudgetCommand, SharedParticipantInput,
};
use subdebt_core::schema::CURRENT_SCHEMA_VERSION;
use subdebt_core::{preview_even_split, LedgerEngine};

const MONTH: &str = "2026-12";
const TODAY: &str = "2026-12-28";

fn temp_db_path(tag: &str) -> String {
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap()
        .as_nanos();
    std::env::temp_dir()
        .join(format!("subdebt_p2_{}_{}.db", tag, nanos))
        .to_string_lossy()
        .to_string()
}

fn cleanup(path: &str) {
    let _ = std::fs::remove_file(path);
    let _ = std::fs::remove_file(format!("{}-wal", path));
    let _ = std::fs::remove_file(format!("{}-shm", path));
}

#[test]
fn end_to_end_financial_vector_replay_reopen_and_reversal() {
    let db = temp_db_path("e2e");
    let bank_id: String;
    let cash_id: String;
    let p1_id: String;
    let p2_id: String;
    let last_collect_event_id: String;

    {
        let engine = LedgerEngine::open_at_path(db.clone()).unwrap();

        let bank_cmd = CreateAccountCommand {
            operation_id: "e2e-bank".to_string(),
            name: "Main Bank".to_string(),
            account_type: AccountType::Bank,
            currency: "INR".to_string(),
            masked_identifier: Some("•••• 1234".to_string()),
            opening_balance_input: "10000".to_string(),
            effective_date: "2026-12-01".to_string(),
            allow_overdraft: false,
            created_at_epoch_ms: 1,
        };
        let cash_cmd = CreateAccountCommand {
            operation_id: "e2e-cash".to_string(),
            name: "Cash".to_string(),
            account_type: AccountType::Cash,
            currency: "INR".to_string(),
            masked_identifier: None,
            opening_balance_input: "1000".to_string(),
            effective_date: "2026-12-01".to_string(),
            allow_overdraft: false,
            created_at_epoch_ms: 2,
        };
        let cap_cmd = SetBudgetCommand {
            operation_id: "e2e-cap".to_string(),
            currency: "INR".to_string(),
            month_key: MONTH.to_string(),
            category: None,
            cap_input: "2000".to_string(),
            created_at_epoch_ms: 3,
        };

        bank_id = engine
            .create_account(bank_cmd.clone())
            .unwrap()
            .created_entity_id
            .unwrap();
        cash_id = engine
            .create_account(cash_cmd.clone())
            .unwrap()
            .created_entity_id
            .unwrap();
        engine.set_budget(cap_cmd.clone()).unwrap();

        let sal_cmd = RecordIncomeCommand {
            operation_id: "e2e-sal".to_string(),
            account_id: bank_id.clone(),
            currency: "INR".to_string(),
            amount_input: "5000".to_string(),
            effective_date: "2026-12-02".to_string(),
            category: "Salary".to_string(),
            note: Some("December salary".to_string()),
            created_at_epoch_ms: 4,
        };
        engine.record_income(sal_cmd.clone()).unwrap();

        let xfer_cmd = RecordTransferCommand {
            operation_id: "e2e-xfer".to_string(),
            from_account_id: bank_id.clone(),
            to_account_id: cash_id.clone(),
            currency: "INR".to_string(),
            amount_input: "2000".to_string(),
            fee_input: None,
            effective_date: "2026-12-03".to_string(),
            note: Some("ATM withdrawal".to_string()),
            created_at_epoch_ms: 5,
        };
        engine.record_transfer(xfer_cmd.clone()).unwrap();

        let groc_cmd = RecordExpenseCommand {
            operation_id: "e2e-groc".to_string(),
            account_id: cash_id.clone(),
            currency: "INR".to_string(),
            amount_input: "800".to_string(),
            effective_date: "2026-12-04".to_string(),
            category: "Groceries".to_string(),
            note: Some("Market".to_string()),
            splits: vec![],
            created_at_epoch_ms: 6,
        };
        let groc_event_id = engine
            .record_expense(groc_cmd.clone())
            .unwrap()
            .created_entity_id
            .unwrap();

        let ref_cmd = RecordRefundCommand {
            operation_id: "e2e-ref".to_string(),
            original_event_id: groc_event_id.clone(),
            target_account_id: cash_id.clone(),
            amount_input: "200".to_string(),
            effective_date: "2026-12-05".to_string(),
            note: Some("Returned item".to_string()),
            category_allocations: vec![],
            created_at_epoch_ms: 7,
        };
        engine.record_refund(ref_cmd.clone()).unwrap();

        p1_id = engine
            .create_person(CreatePersonCommand {
                operation_id: "e2e-p1".to_string(),
                display_name: "Person One".to_string(),
                phone: None,
                created_at_epoch_ms: 8,
            })
            .unwrap()
            .created_entity_id
            .unwrap();
        p2_id = engine
            .create_person(CreatePersonCommand {
                operation_id: "e2e-p2".to_string(),
                display_name: "Person Two".to_string(),
                phone: None,
                created_at_epoch_ms: 9,
            })
            .unwrap()
            .created_entity_id
            .unwrap();

        let bill_cmd = RecordSharedBillCommand {
            operation_id: "e2e-bill".to_string(),
            payer_account_id: bank_id.clone(),
            currency: "INR".to_string(),
            total_amount_input: "900".to_string(),
            user_share_input: "300".to_string(),
            effective_date: "2026-12-06".to_string(),
            category: "Dining".to_string(),
            note: Some("Dinner split".to_string()),
            participants: vec![
                SharedParticipantInput {
                    person_id: p1_id.clone(),
                    amount_input: "300".to_string(),
                },
                SharedParticipantInput {
                    person_id: p2_id.clone(),
                    amount_input: "300".to_string(),
                },
            ],
            created_at_epoch_ms: 10,
        };
        engine.record_shared_bill(bill_cmd.clone()).unwrap();

        let collect_cmd = RecordLinkedPersonEntryCommand {
            operation_id: "e2e-collect".to_string(),
            person_id: p1_id.clone(),
            account_id: Some(bank_id.clone()),
            direction: EntryDirection::Got,
            currency: "INR".to_string(),
            amount_input: "125".to_string(),
            effective_date: "2026-12-07".to_string(),
            due_date: None,
            note: Some("Partial repayment".to_string()),
            is_opening_balance: false,
            settlement_mode: SettlementMode::FifoOldestFirst,
            target_obligation_id: None,
            overpayment_choice: OverpaymentChoice::Reject,
            created_at_epoch_ms: 11,
        };
        engine
            .record_linked_person_entry(collect_cmd.clone())
            .unwrap();

        assert!(engine.create_account(bank_cmd).unwrap().replayed);
        assert!(engine.create_account(cash_cmd).unwrap().replayed);
        assert!(engine.set_budget(cap_cmd).unwrap().replayed);
        assert!(engine.record_income(sal_cmd).unwrap().replayed);
        assert!(engine.record_transfer(xfer_cmd).unwrap().replayed);
        assert!(engine.record_expense(groc_cmd).unwrap().replayed);
        assert!(engine.record_refund(ref_cmd).unwrap().replayed);
        assert!(engine.record_shared_bill(bill_cmd).unwrap().replayed);
        assert!(
            engine
                .record_linked_person_entry(collect_cmd)
                .unwrap()
                .replayed
        );

        let bank_pb = engine
            .query_account_passbook(AccountPassbookQuery {
                account_id: bank_id.clone(),
                search: None,
                limit: 50,
                offset: 0,
            })
            .unwrap();
        last_collect_event_id = bank_pb.events.first().unwrap().id.clone();
    }

    let reopened = LedgerEngine::open_at_path(db.clone()).unwrap();
    let overview = reopened
        .query_overview("INR".to_string(), MONTH.to_string(), TODAY.to_string())
        .unwrap();
    let accounts = reopened.query_accounts().unwrap();
    let bank = accounts.accounts.iter().find(|a| a.id == bank_id).unwrap();
    let cash = accounts.accounts.iter().find(|a| a.id == cash_id).unwrap();

    assert_eq!(bank.current_balance_minor, 1_222_500);
    assert_eq!(cash.current_balance_minor, 240_000);
    assert_eq!(overview.total_funds_minor, 1_462_500);
    assert_eq!(overview.month_net_spent_minor, 90_000);
    assert_eq!(overview.month_income_minor, 500_000);
    assert_eq!(overview.monthly_budget.percent_used, 45);
    assert_eq!(overview.monthly_budget.remaining_minor, 110_000);

    let people = reopened
        .query_people(PeopleQuery {
            search: None,
            filter: PeopleFilter::All,
            today_date: TODAY.to_string(),
            limit: 50,
            offset: 0,
        })
        .unwrap();
    assert_eq!(people.totals[0].gross_to_collect_minor, 47_500);
    let d1 = reopened
        .query_person_detail(PersonDetailQuery {
            person_id: p1_id.clone(),
            today_date: TODAY.to_string(),
            timeline_limit: 50,
            timeline_offset: 0,
        })
        .unwrap();
    let d2 = reopened
        .query_person_detail(PersonDetailQuery {
            person_id: p2_id.clone(),
            today_date: TODAY.to_string(),
            timeline_limit: 50,
            timeline_offset: 0,
        })
        .unwrap();
    assert_eq!(d1.balances[0].net_minor, 17_500);
    assert_eq!(d2.balances[0].net_minor, 30_000);

    reopened
        .reverse_financial_event(ReverseFinancialEventCommand {
            operation_id: "e2e-rev-last".to_string(),
            event_id: last_collect_event_id,
            reason: Some("Reversed test".to_string()),
            created_at_epoch_ms: 20,
        })
        .unwrap();

    let after_rev_accounts = reopened.query_accounts().unwrap();
    assert_eq!(
        after_rev_accounts
            .accounts
            .iter()
            .find(|a| a.id == bank_id)
            .unwrap()
            .current_balance_minor,
        1_210_000
    );
    assert_eq!(
        reopened
            .query_overview("INR".to_string(), MONTH.to_string(), TODAY.to_string())
            .unwrap()
            .ledger_totals[0]
            .gross_to_collect_minor,
        60_000
    );
    let pb_after = reopened
        .query_account_passbook(AccountPassbookQuery {
            account_id: bank_id,
            search: None,
            limit: 50,
            offset: 0,
        })
        .unwrap();
    assert_eq!(
        pb_after.events[1].running_balance_after_minor,
        Some(1_210_000)
    );

    cleanup(&db);
}

#[test]
fn v1_to_v2_migration_preserves_existing_data_and_rejects_future_schema() {
    let db = temp_db_path("mig");
    {
        let conn = Connection::open(&db).unwrap();
        conn.execute_batch(
            "CREATE TABLE schema_migrations (version INTEGER PRIMARY KEY, applied_at_epoch_ms INTEGER NOT NULL);
             INSERT INTO schema_migrations (version, applied_at_epoch_ms) VALUES (1, 100);
             CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
             INSERT INTO meta (key, value) VALUES ('db_revision', '3');
             INSERT INTO meta (key, value) VALUES ('next_sort_order', '10');
             CREATE TABLE people (id TEXT PRIMARY KEY, display_name TEXT NOT NULL, phone TEXT, created_at_epoch_ms INTEGER NOT NULL, sort_order INTEGER NOT NULL);
             INSERT INTO people VALUES ('p-legacy', 'Legacy User', NULL, 100, 1);
             CREATE TABLE obligations (id TEXT PRIMARY KEY, person_id TEXT NOT NULL, direction TEXT NOT NULL, currency TEXT NOT NULL, amount_minor INTEGER NOT NULL, effective_date TEXT NOT NULL, due_date TEXT, note TEXT, is_opening_balance INTEGER NOT NULL, is_voided INTEGER NOT NULL, created_at_epoch_ms INTEGER NOT NULL, sort_order INTEGER NOT NULL);
             INSERT INTO obligations VALUES ('ob-legacy', 'p-legacy', 'gave', 'INR', 250000, '2026-10-01', NULL, 'Old loan', 0, 0, 101, 2);
             CREATE TABLE payments (id TEXT PRIMARY KEY, person_id TEXT NOT NULL, direction TEXT NOT NULL, currency TEXT NOT NULL, amount_minor INTEGER NOT NULL, effective_date TEXT NOT NULL, note TEXT, is_reversed INTEGER NOT NULL, reversed_by_operation_id TEXT, created_at_epoch_ms INTEGER NOT NULL, sort_order INTEGER NOT NULL);
             INSERT INTO payments VALUES ('pay-legacy', 'p-legacy', 'got', 'INR', 50000, '2026-10-05', 'Part', 0, NULL, 102, 3);
             CREATE TABLE allocations (id TEXT PRIMARY KEY, payment_id TEXT NOT NULL, obligation_id TEXT NOT NULL, amount_minor INTEGER NOT NULL, is_active INTEGER NOT NULL);
             INSERT INTO allocations VALUES ('al-legacy', 'pay-legacy', 'ob-legacy', 50000, 1);
             CREATE TABLE revisions (id INTEGER PRIMARY KEY AUTOINCREMENT, operation_id TEXT NOT NULL, entity_type TEXT NOT NULL, entity_id TEXT NOT NULL, action TEXT NOT NULL, previous_json TEXT, new_json TEXT, created_at_epoch_ms INTEGER NOT NULL);
             CREATE TABLE operations (operation_id TEXT PRIMARY KEY, command_kind TEXT NOT NULL, payload_hash TEXT NOT NULL, result_json TEXT NOT NULL, revision INTEGER NOT NULL, created_at_epoch_ms INTEGER NOT NULL);",
        )
        .unwrap();
    }

    let engine = LedgerEngine::open_at_path(db.clone()).unwrap();
    let info = engine.startup_info().unwrap();
    assert_eq!(info.schema_version, CURRENT_SCHEMA_VERSION);
    assert!(info.has_existing_data);
    assert_eq!(info.people_count, 1);
    assert_eq!(info.accounts_count, 0);
    let det = engine
        .query_person_detail(PersonDetailQuery {
            person_id: "p-legacy".to_string(),
            today_date: TODAY.to_string(),
            timeline_limit: 50,
            timeline_offset: 0,
        })
        .unwrap();
    assert_eq!(det.balances[0].net_minor, 200_000);

    let future_db = temp_db_path("future");
    {
        let conn = Connection::open(&future_db).unwrap();
        conn.execute_batch(
            "CREATE TABLE schema_migrations (version INTEGER PRIMARY KEY, applied_at_epoch_ms INTEGER NOT NULL);
             INSERT INTO schema_migrations VALUES (99, 1);",
        )
        .unwrap();
    }
    let err = LedgerEngine::open_at_path(future_db.clone()).err().unwrap();
    assert_eq!(err, LedgerError::MigrationFailed { version: 99 });

    cleanup(&db);
    cleanup(&future_db);
}

#[test]
fn guards_uneven_split_over_refund_linked_reversal_archive_and_rollover() {
    let engine = LedgerEngine::open_in_memory().unwrap();

    let even = preview_even_split("100".to_string(), "INR".to_string(), 3).unwrap();
    assert_eq!(even.shares_minor, vec![3334, 3333, 3333]);
    assert!(even.has_remainder);

    let a1 = engine
        .create_account(CreateAccountCommand {
            operation_id: "g-a1".to_string(),
            name: "Bank A".to_string(),
            account_type: AccountType::Bank,
            currency: "INR".to_string(),
            masked_identifier: None,
            opening_balance_input: "500".to_string(),
            effective_date: "2026-11-01".to_string(),
            allow_overdraft: false,
            created_at_epoch_ms: 1,
        })
        .unwrap()
        .created_entity_id
        .unwrap();

    let same_err = engine
        .record_transfer(RecordTransferCommand {
            operation_id: "g-same".to_string(),
            from_account_id: a1.clone(),
            to_account_id: a1.clone(),
            currency: "INR".to_string(),
            amount_input: "10".to_string(),
            fee_input: None,
            effective_date: "2026-11-02".to_string(),
            note: None,
            created_at_epoch_ms: 2,
        })
        .unwrap_err();
    assert_eq!(same_err, LedgerError::SameAccountTransfer);

    let split_exp = engine
        .record_expense(RecordExpenseCommand {
            operation_id: "g-exp".to_string(),
            account_id: a1.clone(),
            currency: "INR".to_string(),
            amount_input: "100.01".to_string(),
            effective_date: "2026-11-10".to_string(),
            category: "Food".to_string(),
            note: Some("Split check".to_string()),
            splits: vec![
                CategorySplitInput {
                    category: "Food".to_string(),
                    amount_input: "60".to_string(),
                },
                CategorySplitInput {
                    category: "Household".to_string(),
                    amount_input: "40.01".to_string(),
                },
            ],
            created_at_epoch_ms: 3,
        })
        .unwrap()
        .created_entity_id
        .unwrap();

    let over_ref = engine
        .record_refund(RecordRefundCommand {
            operation_id: "g-oref".to_string(),
            original_event_id: split_exp.clone(),
            target_account_id: a1.clone(),
            amount_input: "70".to_string(),
            effective_date: "2026-12-01".to_string(),
            note: None,
            category_allocations: vec![CategorySplitInput {
                category: "Food".to_string(),
                amount_input: "70".to_string(),
            }],
            created_at_epoch_ms: 4,
        })
        .unwrap_err();
    assert_eq!(
        over_ref,
        LedgerError::RefundLimitExceeded {
            refundable_minor: 6000
        }
    );

    let nov_act = engine
        .query_activity(ActivityQuery {
            currency: "INR".to_string(),
            month_key: "2026-11".to_string(),
            search: None,
            account_id: None,
            category: None,
            kind_filter: None,
            date_from: None,
            date_to: None,
            include_reversed: false,
            limit: 50,
            offset: 0,
        })
        .unwrap();
    assert_eq!(nov_act.net_spent_minor, 10_001);
    assert!(!nov_act.monthly_budget.is_configured);

    let p = engine
        .create_person(CreatePersonCommand {
            operation_id: "g-p".to_string(),
            display_name: "Dup".to_string(),
            phone: None,
            created_at_epoch_ms: 5,
        })
        .unwrap()
        .created_entity_id
        .unwrap();
    let bill_id = engine
        .record_shared_bill(RecordSharedBillCommand {
            operation_id: "g-bill".to_string(),
            payer_account_id: a1.clone(),
            currency: "INR".to_string(),
            total_amount_input: "100".to_string(),
            user_share_input: "50".to_string(),
            effective_date: "2026-12-02".to_string(),
            category: "Snacks".to_string(),
            note: None,
            participants: vec![SharedParticipantInput {
                person_id: p.clone(),
                amount_input: "50".to_string(),
            }],
            created_at_epoch_ms: 6,
        })
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_linked_person_entry(RecordLinkedPersonEntryCommand {
            operation_id: "g-repay".to_string(),
            person_id: p,
            account_id: Some(a1.clone()),
            direction: EntryDirection::Got,
            currency: "INR".to_string(),
            amount_input: "10".to_string(),
            effective_date: "2026-12-03".to_string(),
            due_date: None,
            note: None,
            is_opening_balance: false,
            settlement_mode: SettlementMode::FifoOldestFirst,
            target_obligation_id: None,
            overpayment_choice: OverpaymentChoice::Reject,
            created_at_epoch_ms: 7,
        })
        .unwrap();
    let rev_bill_err = engine
        .reverse_financial_event(ReverseFinancialEventCommand {
            operation_id: "g-rev-bill".to_string(),
            event_id: bill_id,
            reason: None,
            created_at_epoch_ms: 8,
        })
        .unwrap_err();
    assert_eq!(
        rev_bill_err,
        LedgerError::ReallocationRequired {
            allocated_minor: 1000
        }
    );

    engine
        .set_account_archived(SetAccountArchivedCommand {
            operation_id: "g-arch".to_string(),
            account_id: a1.clone(),
            is_archived: true,
            created_at_epoch_ms: 9,
        })
        .unwrap();
    let arch_err = engine
        .record_income(RecordIncomeCommand {
            operation_id: "g-arch-inc".to_string(),
            account_id: a1.clone(),
            currency: "INR".to_string(),
            amount_input: "1".to_string(),
            effective_date: "2026-12-04".to_string(),
            category: "Other".to_string(),
            note: None,
            created_at_epoch_ms: 10,
        })
        .unwrap_err();
    assert_eq!(arch_err, LedgerError::AccountArchived);

    engine
        .set_account_archived(SetAccountArchivedCommand {
            operation_id: "g-reopen".to_string(),
            account_id: a1.clone(),
            is_archived: false,
            created_at_epoch_ms: 11,
        })
        .unwrap();
    let one_paise = engine
        .record_income(RecordIncomeCommand {
            operation_id: "g-paise".to_string(),
            account_id: a1,
            currency: "INR".to_string(),
            amount_input: "0.01".to_string(),
            effective_date: "2026-12-05".to_string(),
            category: "Rounding".to_string(),
            note: None,
            created_at_epoch_ms: 12,
        })
        .unwrap();
    assert!(one_paise.created_entity_id.is_some());
}
