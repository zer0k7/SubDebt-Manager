use subdebt_core::money_commands::{
    CreateAccountCommand, RecordExpenseCommand, RecordRefundCommand, ReverseFinancialEventCommand,
    SetBudgetCommand,
};
use subdebt_core::money_model::{AccountType, ExpenseDetails};
use subdebt_core::store::LedgerStore;

fn account(store: &mut LedgerStore, name: &str) -> String {
    store
        .create_account(&CreateAccountCommand {
            operation_id: name.into(),
            name: name.into(),
            currency: "INR".into(),
            account_type: AccountType::Bank,
            opening_balance_input: "10000".into(),
            effective_date: "2025-01-01".into(),
            allow_overdraft: false,
            created_at_epoch_ms: 1,
            masked_identifier: None,
        })
        .unwrap()
        .created_entity_id
        .unwrap()
}
fn expense(op: &str, account: &str, amount: &str) -> RecordExpenseCommand {
    RecordExpenseCommand {
        operation_id: op.into(),
        account_id: account.into(),
        currency: "INR".into(),
        amount_input: amount.into(),
        effective_date: "2025-01-31".into(),
        category: "Food".into(),
        note: None,
        splits: vec![],
        created_at_epoch_ms: 2,
    }
}
fn reverse(store: &mut LedgerStore, event_id: String, op: &str) {
    store
        .reverse_financial_event(&ReverseFinancialEventCommand {
            operation_id: op.into(),
            event_id,
            reason: None,
            created_at_epoch_ms: 5,
        })
        .unwrap();
}
fn daily(store: &LedgerStore) -> i64 {
    store
        .query_daily_diary("INR", "2025-01-31", "UTC")
        .unwrap()
        .net_spent_minor
}
#[test]
fn bank_correction_source_change_and_reversal_are_atomic() {
    let mut s = LedgerStore::open_in_memory().unwrap();
    let a = account(&mut s, "First");
    let b = account(&mut s, "Second");
    s.set_budget(&SetBudgetCommand {
        operation_id: "cap".into(),
        month_key: "2025-01".into(),
        currency: "INR".into(),
        category: None,
        cap_input: "500".into(),
        created_at_epoch_ms: 1,
    })
    .unwrap();
    let balances = |s: &LedgerStore| {
        s.query_accounts()
            .unwrap()
            .accounts
            .iter()
            .map(|a| a.current_balance_minor)
            .collect::<Vec<_>>()
    };
    let mut details = ExpenseDetails {
        merchant: Some("Kitchen".into()),
        payment_method: Some("UPI".into()),
        local_time: Some("09:30".into()),
        ..Default::default()
    };
    let cmd = expense("new", &a, "200");
    let id = s
        .save_expense(&cmd, &details)
        .unwrap()
        .created_entity_id
        .unwrap();
    assert!(s.save_expense(&cmd, &details).unwrap().replayed);
    assert_eq!(balances(&s), [980000, 1000000]);
    details.editing_id = Some(id);
    assert!(s
        .save_expense(&expense("bad", &b, "10001"), &details)
        .is_err());
    assert_eq!(balances(&s), [980000, 1000000]);
    assert_eq!(daily(&s), 20000);
    let correction = expense("fix", &a, "300");
    let edited = s.save_expense(&correction, &details).unwrap();
    assert!(s.save_expense(&correction, &details).unwrap().replayed);
    assert_eq!(balances(&s), [970000, 1000000]);
    details.editing_id = edited.created_entity_id;
    details.editing_id = s
        .save_expense(&expense("move", &b, "300"), &details)
        .unwrap()
        .created_entity_id;
    assert_eq!(balances(&s), [1000000, 970000]);
    details.unlinked = true;
    details.payment_method = Some("Cash".into());
    let detached = s
        .save_expense(&expense("detach", "", "300"), &details)
        .unwrap()
        .created_entity_id
        .unwrap();
    assert_eq!(balances(&s), [1000000, 1000000]);
    assert_eq!(daily(&s), 30000);
    assert_eq!(
        s.query_overview("INR", "2025-01", "2025-01-31")
            .unwrap()
            .monthly_budget
            .remaining_minor,
        20000
    );
    reverse(&mut s, detached, "undo");
    assert_eq!(daily(&s), 0);
    assert_eq!(
        s.query_overview("INR", "2025-01", "2025-01-31")
            .unwrap()
            .monthly_budget
            .remaining_minor,
        50000
    );
}

#[test]
fn cash_without_accounts_refunds_and_month_boundaries() {
    let mut s = LedgerStore::open_in_memory().unwrap();
    let cmd = expense("cash", "", "31.19");
    assert!(s.record_expense(&cmd).is_err());
    let details = ExpenseDetails {
        unlinked: true,
        ..Default::default()
    };
    let original = s
        .save_expense(&cmd, &details)
        .unwrap()
        .created_entity_id
        .unwrap();
    let refund = RecordRefundCommand {
        operation_id: "return".into(),
        original_event_id: original.clone(),
        target_account_id: String::new(),
        amount_input: "9.11".into(),
        effective_date: "2025-02-01".into(),
        note: None,
        category_allocations: vec![],
        created_at_epoch_ms: 3,
    };
    let r = s.record_refund(&refund).unwrap();
    assert!(s.record_refund(&refund).unwrap().replayed);
    assert_eq!(daily(&s), 3119);
    assert_eq!(
        s.query_daily_diary("INR", "2025-02-01", "UTC")
            .unwrap()
            .net_spent_minor,
        -911
    );
    assert!(s.query_accounts().unwrap().accounts.is_empty());
    assert!(s
        .save_expense(
            &expense("cannot-edit", "", "1"),
            &ExpenseDetails {
                editing_id: Some(original.clone()),
                ..details
            }
        )
        .is_err());
    reverse(&mut s, r.created_entity_id.unwrap(), "undo-refund");
    reverse(&mut s, original, "undo-cash");
    assert_eq!(daily(&s), 0);
    assert_eq!(
        s.query_daily_diary("INR", "2025-02-01", "UTC")
            .unwrap()
            .net_spent_minor,
        0
    );
}
