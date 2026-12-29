use std::sync::Arc;
use std::thread;
use std::time::{SystemTime, UNIX_EPOCH};

use subdebt_core::engine::build_settlement_preview_message;
use subdebt_core::error::LedgerError;
use subdebt_core::model::{
    BalanceStatus, CorrectObligationCommand, CreatePersonCommand, EntryDirection,
    OverpaymentChoice, PeopleFilter, PeopleQuery, PersonDetailQuery, RecordEntryCommand,
    ReversePaymentCommand, SettlementMode, VoidObligationCommand,
};
use subdebt_core::money::{format_minor, group_indian, parse_positive_minor};
use subdebt_core::LedgerEngine;

const TODAY: &str = "2026-12-28";

fn person_cmd(op: &str, name: &str, ts: i64) -> CreatePersonCommand {
    CreatePersonCommand {
        operation_id: op.to_string(),
        display_name: name.to_string(),
        phone: None,
        created_at_epoch_ms: ts,
    }
}

#[allow(clippy::too_many_arguments)]
fn new_ob(
    op: &str,
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    amount: &str,
    date: &str,
    due: Option<&str>,
    note: Option<&str>,
    ts: i64,
) -> RecordEntryCommand {
    RecordEntryCommand {
        operation_id: op.to_string(),
        person_id: person_id.to_string(),
        direction,
        currency: currency.to_string(),
        amount_input: amount.to_string(),
        effective_date: date.to_string(),
        due_date: due.map(|s| s.to_string()),
        note: note.map(|s| s.to_string()),
        is_opening_balance: false,
        settlement_mode: SettlementMode::NewObligation,
        target_obligation_id: None,
        overpayment_choice: OverpaymentChoice::Reject,
        created_at_epoch_ms: ts,
    }
}

#[allow(clippy::too_many_arguments)]
fn target_pay(
    op: &str,
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    amount: &str,
    target_id: &str,
    date: &str,
    ts: i64,
) -> RecordEntryCommand {
    RecordEntryCommand {
        operation_id: op.to_string(),
        person_id: person_id.to_string(),
        direction,
        currency: currency.to_string(),
        amount_input: amount.to_string(),
        effective_date: date.to_string(),
        due_date: None,
        note: None,
        is_opening_balance: false,
        settlement_mode: SettlementMode::TargetObligation,
        target_obligation_id: Some(target_id.to_string()),
        overpayment_choice: OverpaymentChoice::Reject,
        created_at_epoch_ms: ts,
    }
}

#[allow(clippy::too_many_arguments)]
fn fifo_pay(
    op: &str,
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    amount: &str,
    date: &str,
    overpayment: OverpaymentChoice,
    ts: i64,
) -> RecordEntryCommand {
    RecordEntryCommand {
        operation_id: op.to_string(),
        person_id: person_id.to_string(),
        direction,
        currency: currency.to_string(),
        amount_input: amount.to_string(),
        effective_date: date.to_string(),
        due_date: None,
        note: None,
        is_opening_balance: false,
        settlement_mode: SettlementMode::FifoOldestFirst,
        target_obligation_id: None,
        overpayment_choice: overpayment,
        created_at_epoch_ms: ts,
    }
}

fn query_all_people(engine: &LedgerEngine) -> subdebt_core::model::PeopleSnapshot {
    engine
        .query_people(PeopleQuery {
            search: None,
            filter: PeopleFilter::All,
            today_date: TODAY.to_string(),
            limit: 100,
            offset: 0,
        })
        .expect("query_people should succeed")
}

fn detail(engine: &LedgerEngine, person_id: &str) -> subdebt_core::model::PersonDetailSnapshot {
    engine
        .query_person_detail(PersonDetailQuery {
            person_id: person_id.to_string(),
            today_date: TODAY.to_string(),
            timeline_limit: 200,
            timeline_offset: 0,
        })
        .expect("query_person_detail should succeed")
}

fn build_fixture_a_to_f(
    engine: &LedgerEngine,
) -> (String, String, String, String, String, String, String) {
    let a = engine
        .create_person(person_cmd("op-p-a", "Person A", 1))
        .unwrap()
        .created_entity_id
        .unwrap();
    let b = engine
        .create_person(person_cmd("op-p-b", "Person B", 2))
        .unwrap()
        .created_entity_id
        .unwrap();
    let c = engine
        .create_person(person_cmd("op-p-c", "Person C", 3))
        .unwrap()
        .created_entity_id
        .unwrap();
    let d = engine
        .create_person(person_cmd("op-p-d", "Person D", 4))
        .unwrap()
        .created_entity_id
        .unwrap();
    let e = engine
        .create_person(person_cmd("op-p-e", "Person E", 5))
        .unwrap()
        .created_entity_id
        .unwrap();
    let f = engine
        .create_person(person_cmd("op-p-f", "Person F", 6))
        .unwrap()
        .created_entity_id
        .unwrap();

    let a_ob = engine
        .record_entry(new_ob(
            "op-a-1",
            &a,
            EntryDirection::Got,
            "INR",
            "5000",
            "2026-11-01",
            Some("2026-12-01"),
            Some("Borrow A"),
            10,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-a-2",
            &a,
            EntryDirection::Gave,
            "INR",
            "1550",
            &a_ob,
            "2026-11-10",
            11,
        ))
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-a-3",
            &a,
            EntryDirection::Gave,
            "INR",
            "1000",
            &a_ob,
            "2026-11-20",
            12,
        ))
        .unwrap();

    let b_ob1 = engine
        .record_entry(new_ob(
            "op-b-1",
            &b,
            EntryDirection::Gave,
            "INR",
            "3500",
            "2026-10-01",
            None,
            Some("Loan B1"),
            20,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-b-2",
            &b,
            EntryDirection::Got,
            "INR",
            "1200",
            &b_ob1,
            "2026-10-10",
            21,
        ))
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-b-3",
            &b,
            EntryDirection::Got,
            "INR",
            "800",
            &b_ob1,
            "2026-10-20",
            22,
        ))
        .unwrap();
    let b_ob2 = engine
        .record_entry(new_ob(
            "op-b-4",
            &b,
            EntryDirection::Gave,
            "INR",
            "3800",
            "2026-11-05",
            None,
            Some("Loan B2"),
            23,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-b-5",
            &b,
            EntryDirection::Got,
            "INR",
            "697",
            &b_ob2,
            "2026-11-15",
            24,
        ))
        .unwrap();
    engine
        .record_entry(new_ob(
            "op-b-6",
            &b,
            EntryDirection::Got,
            "INR",
            "650",
            "2026-11-25",
            None,
            Some("Borrow B3"),
            25,
        ))
        .unwrap();

    let c_ob = engine
        .record_entry(new_ob(
            "op-c-1",
            &c,
            EntryDirection::Got,
            "INR",
            "3200",
            "2026-10-15",
            None,
            Some("Borrow C"),
            30,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-c-2",
            &c,
            EntryDirection::Gave,
            "INR",
            "1200",
            &c_ob,
            "2026-11-02",
            31,
        ))
        .unwrap();

    let d_ob1 = engine
        .record_entry(new_ob(
            "op-d-1",
            &d,
            EntryDirection::Gave,
            "INR",
            "4200",
            "2026-10-05",
            None,
            Some("Lend D1"),
            40,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-d-2",
            &d,
            EntryDirection::Got,
            "INR",
            "2200",
            &d_ob1,
            "2026-10-25",
            41,
        ))
        .unwrap();
    let d_ob2 = engine
        .record_entry(new_ob(
            "op-d-3",
            &d,
            EntryDirection::Got,
            "INR",
            "450",
            "2026-11-01",
            None,
            Some("Borrow D2"),
            42,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-d-4",
            &d,
            EntryDirection::Gave,
            "INR",
            "450",
            &d_ob2,
            "2026-11-03",
            43,
        ))
        .unwrap();

    engine
        .record_entry(new_ob(
            "op-e-1",
            &e,
            EntryDirection::Gave,
            "INR",
            "8500",
            "2026-11-12",
            None,
            Some("Lend E"),
            50,
        ))
        .unwrap();

    let f_ob = engine
        .record_entry(new_ob(
            "op-f-1",
            &f,
            EntryDirection::Gave,
            "INR",
            "2500",
            "2026-09-01",
            None,
            Some("Lend F"),
            60,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-f-2",
            &f,
            EntryDirection::Got,
            "INR",
            "2500",
            &f_ob,
            "2026-09-20",
            61,
        ))
        .unwrap();

    (a, b, c, d, e, f, d_ob1)
}

#[test]
fn acceptance_vectors_a_through_f_and_settlement_replay_reversal() {
    let engine = LedgerEngine::open_in_memory().unwrap();
    let (a, b, c, d, e, f, d_ob1) = build_fixture_a_to_f(&engine);

    let snap = query_all_people(&engine);
    assert_eq!(snap.totals.len(), 1);
    let inr = &snap.totals[0];
    assert_eq!(inr.currency, "INR");
    assert_eq!(inr.open_payable_count, 3);
    assert_eq!(inr.open_receivable_count, 4);
    assert_eq!(inr.gross_to_collect_minor, 1_510_300);
    assert_eq!(inr.gross_to_pay_minor, 510_000);
    assert_eq!(inr.person_net_to_collect_minor, 1_445_300);
    assert_eq!(inr.person_net_to_pay_minor, 445_000);
    assert_eq!(inr.net_minor, 1_000_300);

    let det_a = detail(&engine, &a);
    assert_eq!(det_a.balances[0].net_minor, -245_000);
    assert_eq!(det_a.open_obligations[0].remaining_minor, 245_000);
    assert!(det_a.open_obligations[0].is_overdue);

    let det_b = detail(&engine, &b);
    assert_eq!(det_b.balances[0].net_minor, 395_300);
    assert_eq!(det_b.balances[0].open_receivable_minor, 460_300);
    assert_eq!(det_b.balances[0].open_payable_minor, 65_000);
    assert_eq!(det_b.open_obligations.len(), 3);

    assert_eq!(detail(&engine, &c).balances[0].net_minor, -200_000);
    assert_eq!(detail(&engine, &d).balances[0].net_minor, 200_000);
    assert_eq!(detail(&engine, &e).balances[0].net_minor, 850_000);
    assert_eq!(detail(&engine, &f).balances[0].net_minor, 0);
    assert_eq!(
        detail(&engine, &f).balances[0].status,
        BalanceStatus::Settled
    );

    let pay_d_cmd = target_pay(
        "op-d-final",
        &d,
        EntryDirection::Got,
        "INR",
        "2000",
        &d_ob1,
        "2026-12-20",
        100,
    );
    let pay_res = engine.record_entry(pay_d_cmd.clone()).unwrap();
    let d_pay_id = pay_res.created_entity_id.clone().unwrap();
    assert!(!pay_res.replayed);

    let det_d_after = detail(&engine, &d);
    let settled_ob = det_d_after
        .all_obligations
        .iter()
        .find(|o| o.id == d_ob1)
        .unwrap();
    assert_eq!(settled_ob.allocated_minor, 420_000);
    assert_eq!(settled_ob.remaining_minor, 0);
    let pay_item = det_d_after
        .timeline
        .iter()
        .find(|t| t.entity_id == d_pay_id)
        .unwrap();
    assert_eq!(pay_item.amount_minor, 200_000);
    assert_eq!(pay_item.lifetime_repaid_minor, Some(420_000));

    let snap_after = query_all_people(&engine);
    let inr_after = &snap_after.totals[0];
    assert_eq!(inr_after.gross_to_collect_minor, 1_310_300);
    assert_eq!(inr_after.gross_to_pay_minor, 510_000);
    assert_eq!(inr_after.net_minor, 800_300);

    let replay = engine.record_entry(pay_d_cmd).unwrap();
    assert!(replay.replayed);
    assert_eq!(replay.revision, pay_res.revision);
    assert_eq!(
        query_all_people(&engine).totals[0].gross_to_collect_minor,
        1_310_300
    );

    let rev_cmd = ReversePaymentCommand {
        operation_id: "op-d-rev".to_string(),
        payment_id: d_pay_id,
        reason: Some("Wrong entry".to_string()),
        created_at_epoch_ms: 101,
    };
    engine.reverse_payment(rev_cmd).unwrap();
    let snap_restored = query_all_people(&engine);
    assert_eq!(snap_restored.totals[0].gross_to_collect_minor, 1_510_300);
    assert_eq!(snap_restored.totals[0].gross_to_pay_minor, 510_000);
    assert_eq!(snap_restored.totals[0].net_minor, 1_000_300);
}

#[test]
fn fifo_allocation_preview_and_overpayment_guard() {
    let engine = LedgerEngine::open_in_memory().unwrap();
    let p = engine
        .create_person(person_cmd("op-p", "Kiran", 1))
        .unwrap()
        .created_entity_id
        .unwrap();
    let ob1 = engine
        .record_entry(new_ob(
            "op-1",
            &p,
            EntryDirection::Gave,
            "INR",
            "400",
            "2026-10-01",
            None,
            Some("First"),
            10,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let ob2 = engine
        .record_entry(new_ob(
            "op-2",
            &p,
            EntryDirection::Gave,
            "INR",
            "600",
            "2026-10-05",
            None,
            Some("Second"),
            11,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();

    let preview_msg =
        build_settlement_preview_message("INR", EntryDirection::Got, 60_000, 0, 2, 40_000);
    assert_eq!(
        preview_msg,
        "₹600 goes toward two entries. You’ll still collect ₹400."
    );

    let preview = engine
        .preview_entry(
            p.clone(),
            EntryDirection::Got,
            "INR".to_string(),
            "700".to_string(),
            SettlementMode::FifoOldestFirst,
            None,
            TODAY.to_string(),
        )
        .unwrap();
    assert_eq!(preview.allocated_total_minor, 70_000);
    assert_eq!(preview.excess_minor, 0);
    assert_eq!(preview.lines.len(), 2);
    assert_eq!(preview.lines[0].obligation_id, ob1);
    assert_eq!(preview.lines[0].allocated_minor, 40_000);
    assert_eq!(preview.lines[1].obligation_id, ob2);
    assert_eq!(preview.lines[1].allocated_minor, 30_000);

    engine
        .record_entry(fifo_pay(
            "op-pay-700",
            &p,
            EntryDirection::Got,
            "INR",
            "700",
            "2026-10-10",
            OverpaymentChoice::Reject,
            12,
        ))
        .unwrap();
    let det1 = detail(&engine, &p);
    assert_eq!(det1.balances[0].net_minor, 30_000);
    let rev_before = det1.revision;

    let err = engine
        .record_entry(fifo_pay(
            "op-pay-500-reject",
            &p,
            EntryDirection::Got,
            "INR",
            "500",
            "2026-10-12",
            OverpaymentChoice::Reject,
            13,
        ))
        .unwrap_err();
    assert_eq!(
        err,
        LedgerError::OverpaymentRequiresChoice {
            excess_minor: 20_000
        }
    );
    assert_eq!(engine.current_revision().unwrap(), rev_before);

    let res = engine
        .record_entry(fifo_pay(
            "op-pay-500-confirm",
            &p,
            EntryDirection::Got,
            "INR",
            "500",
            "2026-10-12",
            OverpaymentChoice::CreateOppositeObligation,
            14,
        ))
        .unwrap();
    assert_eq!(res.allocated_total_minor, 30_000);
    assert_eq!(res.excess_minor, 20_000);
    assert!(res.created_opposite_obligation_id.is_some());

    let det2 = detail(&engine, &p);
    assert_eq!(det2.balances[0].net_minor, -20_000);
    assert_eq!(det2.open_obligations.len(), 1);
    assert_eq!(det2.open_obligations[0].direction, EntryDirection::Got);
    assert_eq!(det2.open_obligations[0].remaining_minor, 20_000);
}

#[test]
fn duplicates_same_day_tie_target_newer_zero_net_open_and_money_guards() {
    let engine = LedgerEngine::open_in_memory().unwrap();
    let p1 = engine
        .create_person(person_cmd("op-d1", "Rohan", 1))
        .unwrap()
        .created_entity_id
        .unwrap();
    let p2 = engine
        .create_person(person_cmd("op-d2", "Rohan", 2))
        .unwrap()
        .created_entity_id
        .unwrap();
    assert_ne!(p1, p2);
    assert_eq!(query_all_people(&engine).total_people_count, 2);

    let s1 = engine
        .record_entry(new_ob(
            "op-s1",
            &p1,
            EntryDirection::Gave,
            "INR",
            "100",
            "2026-12-01",
            None,
            Some("Earlier"),
            10,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let s2 = engine
        .record_entry(new_ob(
            "op-s2",
            &p1,
            EntryDirection::Gave,
            "INR",
            "200",
            "2026-12-01",
            None,
            Some("Newer"),
            10,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();

    engine
        .record_entry(target_pay(
            "op-t-newer",
            &p1,
            EntryDirection::Got,
            "INR",
            "50",
            &s2,
            "2026-12-02",
            11,
        ))
        .unwrap();
    let det = detail(&engine, &p1);
    assert_eq!(
        det.open_obligations
            .iter()
            .find(|o| o.id == s1)
            .unwrap()
            .remaining_minor,
        10_000
    );
    assert_eq!(
        det.open_obligations
            .iter()
            .find(|o| o.id == s2)
            .unwrap()
            .remaining_minor,
        15_000
    );

    let bal_p = engine
        .create_person(person_cmd("op-zero", "ZeroOpen", 20))
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_entry(new_ob(
            "op-z1",
            &bal_p,
            EntryDirection::Gave,
            "INR",
            "500",
            "2026-12-01",
            None,
            None,
            21,
        ))
        .unwrap();
    engine
        .record_entry(new_ob(
            "op-z2",
            &bal_p,
            EntryDirection::Got,
            "INR",
            "500",
            "2026-12-02",
            None,
            None,
            22,
        ))
        .unwrap();
    let det_z = detail(&engine, &bal_p);
    assert_eq!(
        det_z.balances[0].status,
        BalanceStatus::BalancedWithOpenEntries
    );
    assert_eq!(det_z.balances[0].status_label, "Balanced, 2 open entries");

    assert_eq!(parse_positive_minor("0.01", "INR").unwrap(), 1);
    assert_eq!(format_minor(1, "INR"), "₹0.01");
    assert_eq!(group_indian(264_262), "2,64,262");
    assert!(parse_positive_minor("0", "INR").is_err());
    assert!(parse_positive_minor("1.234", "INR").is_err());
    assert!(parse_positive_minor("99999999999999999", "INR").is_err());
    assert!(parse_positive_minor("12..3", "INR").is_err());

    engine
        .record_entry(new_ob(
            "op-usd",
            &p2,
            EntryDirection::Gave,
            "USD",
            "10.50",
            "2026-12-01",
            None,
            None,
            30,
        ))
        .unwrap();
    engine
        .record_entry(new_ob(
            "op-inr",
            &p2,
            EntryDirection::Gave,
            "INR",
            "500",
            "2026-12-01",
            None,
            None,
            31,
        ))
        .unwrap();
    let snap = query_all_people(&engine);
    assert_eq!(snap.totals.len(), 2);
    assert!(snap
        .totals
        .iter()
        .any(|t| t.currency == "INR" && t.gross_to_collect_minor == 125_000));
    assert!(snap
        .totals
        .iter()
        .any(|t| t.currency == "USD" && t.gross_to_collect_minor == 1_050));

    let err_conflict = engine
        .create_person(person_cmd("op-d1", "Different Name", 99))
        .unwrap_err();
    assert_eq!(err_conflict, LedgerError::OperationIdConflict);
}

#[test]
fn backdated_correction_reallocation_guard_void_and_reopen() {
    let unique = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap()
        .as_nanos();
    let db_path = std::env::temp_dir().join(format!("subdebt_phase1_test_{}.db", unique));
    let db_path_str = db_path.to_string_lossy().to_string();

    let person_id;
    let ob_id;
    {
        let engine = LedgerEngine::open_at_path(db_path_str.clone()).unwrap();
        person_id = engine
            .create_person(person_cmd("op-r-p", "Meera", 1))
            .unwrap()
            .created_entity_id
            .unwrap();
        ob_id = engine
            .record_entry(new_ob(
                "op-r-ob1",
                &person_id,
                EntryDirection::Gave,
                "INR",
                "1000",
                "2026-12-10",
                None,
                Some("Trip"),
                10,
            ))
            .unwrap()
            .created_entity_id
            .unwrap();
        engine
            .record_entry(target_pay(
                "op-r-pay1",
                &person_id,
                EntryDirection::Got,
                "INR",
                "600",
                &ob_id,
                "2026-12-12",
                11,
            ))
            .unwrap();

        let err_low = engine
            .correct_obligation(CorrectObligationCommand {
                operation_id: "op-r-corr-bad".to_string(),
                obligation_id: ob_id.clone(),
                new_amount_input: "500".to_string(),
                new_effective_date: "2026-12-05".to_string(),
                new_due_date: None,
                new_note: Some("Too low".to_string()),
                created_at_epoch_ms: 12,
            })
            .unwrap_err();
        assert_eq!(
            err_low,
            LedgerError::ReallocationRequired {
                allocated_minor: 60_000
            }
        );

        let err_void = engine
            .void_obligation(VoidObligationCommand {
                operation_id: "op-r-void-bad".to_string(),
                obligation_id: ob_id.clone(),
                reason: Some("Try void".to_string()),
                created_at_epoch_ms: 13,
            })
            .unwrap_err();
        assert_eq!(
            err_void,
            LedgerError::ReallocationRequired {
                allocated_minor: 60_000
            }
        );

        engine
            .correct_obligation(CorrectObligationCommand {
                operation_id: "op-r-corr-ok".to_string(),
                obligation_id: ob_id.clone(),
                new_amount_input: "1200".to_string(),
                new_effective_date: "2026-12-01".to_string(),
                new_due_date: Some("2026-12-30".to_string()),
                new_note: Some("Corrected".to_string()),
                created_at_epoch_ms: 14,
            })
            .unwrap();
    }

    let reopened = LedgerEngine::open_at_path(db_path_str.clone()).unwrap();
    let det = detail(&reopened, &person_id);
    assert_eq!(det.balances[0].net_minor, 60_000);
    let corrected = det.all_obligations.iter().find(|o| o.id == ob_id).unwrap();
    assert_eq!(corrected.principal_minor, 120_000);
    assert_eq!(corrected.effective_date, "2026-12-01");
    assert_eq!(corrected.remaining_minor, 60_000);

    let oldest = det.timeline.last().unwrap();
    assert_eq!(oldest.running_balance_after_minor, 120_000);
    let newest = det.timeline.first().unwrap();
    assert_eq!(newest.running_balance_after_minor, 60_000);

    let _ = std::fs::remove_file(&db_path);
    let _ = std::fs::remove_file(format!("{}-wal", db_path_str));
    let _ = std::fs::remove_file(format!("{}-shm", db_path_str));
}

#[test]
fn concurrent_retries_produce_single_payment() {
    let engine = Arc::new(LedgerEngine::open_in_memory().unwrap());
    let p = engine
        .create_person(person_cmd("op-cp", "Dev", 1))
        .unwrap()
        .created_entity_id
        .unwrap();
    let ob = engine
        .record_entry(new_ob(
            "op-cob",
            &p,
            EntryDirection::Gave,
            "INR",
            "1000",
            "2026-12-01",
            None,
            None,
            2,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();

    let mut handles = Vec::new();
    for _ in 0..8 {
        let eng = Arc::clone(&engine);
        let pid = p.clone();
        let oid = ob.clone();
        handles.push(thread::spawn(move || {
            eng.record_entry(target_pay(
                "op-same-tap",
                &pid,
                EntryDirection::Got,
                "INR",
                "400",
                &oid,
                "2026-12-02",
                3,
            ))
        }));
    }

    let mut non_replayed = 0u32;
    for h in handles {
        let res = h.join().unwrap().unwrap();
        if !res.replayed {
            non_replayed += 1;
        }
    }
    assert_eq!(non_replayed, 1);
    assert_eq!(detail(&engine, &p).balances[0].net_minor, 60_000);
}

#[test]
fn fifo_400_600_then_700_and_target_newer_loan_isolated() {
    let engine = LedgerEngine::open_in_memory().unwrap();
    let p1 = engine
        .create_person(person_cmd("op-f-p1", "Person One", 1))
        .unwrap()
        .created_entity_id
        .unwrap();
    let p2 = engine
        .create_person(person_cmd("op-f-p2", "Person Two", 2))
        .unwrap()
        .created_entity_id
        .unwrap();

    let p1_old = engine
        .record_entry(new_ob(
            "op-f-1",
            &p1,
            EntryDirection::Gave,
            "INR",
            "400",
            "2026-11-01",
            None,
            None,
            3,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let p1_new = engine
        .record_entry(new_ob(
            "op-f-2",
            &p1,
            EntryDirection::Gave,
            "INR",
            "600",
            "2026-11-05",
            None,
            None,
            4,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let pay_res = engine
        .record_entry(fifo_pay(
            "op-f-3",
            &p1,
            EntryDirection::Got,
            "INR",
            "700",
            "2026-11-10",
            OverpaymentChoice::Reject,
            5,
        ))
        .unwrap();
    assert_eq!(pay_res.allocated_total_minor, 70_000);
    assert_eq!(pay_res.excess_minor, 0);

    let d1 = detail(&engine, &p1);
    let d1_old = d1.open_obligations.iter().find(|o| o.id == p1_old);
    let d1_new = d1.open_obligations.iter().find(|o| o.id == p1_new).unwrap();
    assert!(d1_old.is_none());
    assert_eq!(d1_new.allocated_minor, 30_000);
    assert_eq!(d1_new.remaining_minor, 30_000);
    assert_eq!(d1.balances[0].net_minor, 30_000);

    let p2_old = engine
        .record_entry(new_ob(
            "op-t-1",
            &p2,
            EntryDirection::Gave,
            "INR",
            "400",
            "2026-11-01",
            None,
            None,
            6,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    let p2_new = engine
        .record_entry(new_ob(
            "op-t-2",
            &p2,
            EntryDirection::Gave,
            "INR",
            "600",
            "2026-11-05",
            None,
            None,
            7,
        ))
        .unwrap()
        .created_entity_id
        .unwrap();
    engine
        .record_entry(target_pay(
            "op-t-3",
            &p2,
            EntryDirection::Got,
            "INR",
            "250",
            &p2_new,
            "2026-11-10",
            8,
        ))
        .unwrap();

    let d2 = detail(&engine, &p2);
    let d2_old = d2.open_obligations.iter().find(|o| o.id == p2_old).unwrap();
    let d2_new = d2.open_obligations.iter().find(|o| o.id == p2_new).unwrap();
    assert_eq!(d2_old.remaining_minor, 40_000);
    assert_eq!(d2_old.allocated_minor, 0);
    assert_eq!(d2_new.remaining_minor, 35_000);
    assert_eq!(d2_new.allocated_minor, 25_000);
    assert!(d1.person.sort_order < d2.person.sort_order);
}
