use subdebt_core::error::LedgerError;
use subdebt_core::model::{
    CorrectObligationCommand, CreatePersonCommand, EntryDirection, OverpaymentChoice,
    RecordEntryCommand, ReversePaymentCommand, SettlementMode, VoidObligationCommand,
};
use subdebt_core::money_model::{
    AccountType, ActivityQuery, CreateAccountCommand, FinancialEventKind,
    RecordLinkedPersonEntryCommand,
};
use subdebt_core::store::LedgerStore;

fn setup_store(opening: &str) -> (LedgerStore, String, String) {
    let mut store = LedgerStore::open_in_memory().expect("open");
    let account_id = store
        .create_account(&CreateAccountCommand {
            operation_id: "acct-init".to_string(),
            name: "Main Bank".to_string(),
            account_type: AccountType::Bank,
            currency: "INR".to_string(),
            masked_identifier: Some("1111".to_string()),
            opening_balance_input: opening.to_string(),
            effective_date: "2027-01-01".to_string(),
            allow_overdraft: false,
            created_at_epoch_ms: 1_000,
        })
        .expect("create account")
        .created_entity_id
        .expect("account id");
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
    (store, account_id, person_id)
}

#[allow(clippy::too_many_arguments)]
fn linked_cmd(
    op_id: &str,
    person_id: &str,
    account_id: &str,
    direction: EntryDirection,
    amount: &str,
    effective_date: &str,
    mode: SettlementMode,
    overpayment: OverpaymentChoice,
    ts: i64,
) -> RecordLinkedPersonEntryCommand {
    RecordLinkedPersonEntryCommand {
        operation_id: op_id.to_string(),
        person_id: person_id.to_string(),
        account_id: Some(account_id.to_string()),
        direction,
        currency: "INR".to_string(),
        amount_input: amount.to_string(),
        effective_date: effective_date.to_string(),
        due_date: None,
        note: Some("Linked".to_string()),
        is_opening_balance: false,
        settlement_mode: mode,
        target_obligation_id: None,
        overpayment_choice: overpayment,
        created_at_epoch_ms: ts,
    }
}

fn account_balance(store: &LedgerStore, account_id: &str) -> i64 {
    store
        .query_accounts()
        .expect("query accounts")
        .accounts
        .into_iter()
        .find(|a| a.id == account_id)
        .expect("account exists")
        .current_balance_minor
}

#[test]
fn void_linked_obligation_reverses_event_and_restores_account_balance() {
    let (mut store, account_id, person_id) = setup_store("10000");
    let ob_id = store
        .record_linked_person_entry(&linked_cmd(
            "link-gave-1",
            &person_id,
            &account_id,
            EntryDirection::Gave,
            "3000",
            "2027-01-05",
            SettlementMode::NewObligation,
            OverpaymentChoice::Reject,
            1_200,
        ))
        .expect("record linked")
        .created_entity_id
        .expect("ob id");
    assert_eq!(account_balance(&store, &account_id), 700_000);

    store
        .void_obligation(&VoidObligationCommand {
            operation_id: "void-1".to_string(),
            obligation_id: ob_id,
            reason: Some("Entered by mistake".to_string()),
            created_at_epoch_ms: 1_300,
        })
        .expect("void obligation");
    assert_eq!(account_balance(&store, &account_id), 1_000_000);

    let active = store
        .query_activity(&ActivityQuery {
            currency: "INR".to_string(),
            month_key: "2027-01".to_string(),
            search: None,
            account_id: Some(account_id),
            category: None,
            kind_filter: Some(FinancialEventKind::PersonLink),
            date_from: None,
            date_to: None,
            include_reversed: false,
            limit: 50,
            offset: 0,
        })
        .expect("query active");
    assert!(active.events.is_empty());
}

#[test]
fn correct_linked_obligation_updates_balance_and_checks_overdraft() {
    let (mut store, account_id, person_id) = setup_store("5000");
    let ob_id = store
        .record_linked_person_entry(&linked_cmd(
            "link-gave-2",
            &person_id,
            &account_id,
            EntryDirection::Gave,
            "3000",
            "2027-01-05",
            SettlementMode::NewObligation,
            OverpaymentChoice::Reject,
            1_200,
        ))
        .expect("record linked")
        .created_entity_id
        .expect("ob id");
    assert_eq!(account_balance(&store, &account_id), 200_000);

    store
        .correct_obligation(&CorrectObligationCommand {
            operation_id: "corr-inc".to_string(),
            obligation_id: ob_id.clone(),
            new_amount_input: "4000".to_string(),
            new_effective_date: "2027-01-06".to_string(),
            new_due_date: Some("2027-01-25".to_string()),
            new_note: Some("Increased loan".to_string()),
            created_at_epoch_ms: 1_300,
        })
        .expect("increase obligation");
    assert_eq!(account_balance(&store, &account_id), 100_000);

    let err = store
        .correct_obligation(&CorrectObligationCommand {
            operation_id: "corr-overdraft".to_string(),
            obligation_id: ob_id.clone(),
            new_amount_input: "6000".to_string(),
            new_effective_date: "2027-01-06".to_string(),
            new_due_date: Some("2027-01-25".to_string()),
            new_note: Some("Too much".to_string()),
            created_at_epoch_ms: 1_400,
        })
        .expect_err("overdraft rejected");
    assert_eq!(
        err,
        LedgerError::InsufficientFunds {
            available_minor: 100_000
        }
    );
    assert_eq!(account_balance(&store, &account_id), 100_000);

    store
        .correct_obligation(&CorrectObligationCommand {
            operation_id: "corr-dec".to_string(),
            obligation_id: ob_id,
            new_amount_input: "1500".to_string(),
            new_effective_date: "2027-01-06".to_string(),
            new_due_date: None,
            new_note: Some("Decreased loan".to_string()),
            created_at_epoch_ms: 1_500,
        })
        .expect("decrease obligation");
    assert_eq!(account_balance(&store, &account_id), 350_000);
}

#[test]
fn linked_overpayment_splits_events_and_reverse_payment_preserves_opposite_obligation() {
    let (mut store, account_id, person_id) = setup_store("10000");
    store
        .record_entry(&RecordEntryCommand {
            operation_id: "unlinked-gave".to_string(),
            person_id: person_id.clone(),
            direction: EntryDirection::Gave,
            currency: "INR".to_string(),
            amount_input: "1000".to_string(),
            effective_date: "2027-01-02".to_string(),
            due_date: None,
            note: Some("Initial loan".to_string()),
            is_opening_balance: false,
            settlement_mode: SettlementMode::NewObligation,
            target_obligation_id: None,
            overpayment_choice: OverpaymentChoice::Reject,
            created_at_epoch_ms: 1_200,
        })
        .expect("initial obligation");
    assert_eq!(account_balance(&store, &account_id), 1_000_000);

    let res = store
        .record_linked_person_entry(&linked_cmd(
            "overpay-got",
            &person_id,
            &account_id,
            EntryDirection::Got,
            "1500",
            "2027-01-05",
            SettlementMode::FifoOldestFirst,
            OverpaymentChoice::CreateOppositeObligation,
            1_300,
        ))
        .expect("overpayment");
    let pay_id = res.created_entity_id.expect("payment id");
    let opp_id = res.created_opposite_obligation_id.expect("opposite ob id");
    assert_eq!(res.allocated_total_minor, 100_000);
    assert_eq!(res.excess_minor, 50_000);
    assert_ne!(pay_id, opp_id);
    assert_eq!(account_balance(&store, &account_id), 1_150_000);

    store
        .reverse_payment(&ReversePaymentCommand {
            operation_id: "rev-pay".to_string(),
            payment_id: pay_id,
            reason: Some("Bounced transfer".to_string()),
            created_at_epoch_ms: 1_400,
        })
        .expect("reverse payment");
    assert_eq!(account_balance(&store, &account_id), 1_050_000);

    store
        .void_obligation(&VoidObligationCommand {
            operation_id: "void-opp".to_string(),
            obligation_id: opp_id,
            reason: Some("Cleanup".to_string()),
            created_at_epoch_ms: 1_500,
        })
        .expect("void opposite");
    assert_eq!(account_balance(&store, &account_id), 1_000_000);
}
