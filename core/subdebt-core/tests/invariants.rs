use subdebt_core::model::{
    CreatePersonCommand, EntryDirection, OverpaymentChoice, PeopleFilter, PeopleQuery,
    PersonDetailQuery, RecordEntryCommand, ReversePaymentCommand, SettlementMode,
};
use subdebt_core::LedgerEngine;

struct Lcg(u64);

impl Lcg {
    fn next_u64(&mut self) -> u64 {
        self.0 = self
            .0
            .wrapping_mul(6364136223846793005)
            .wrapping_add(1442695040888963407);
        self.0
    }

    fn range(&mut self, max: u64) -> u64 {
        self.next_u64() % max
    }
}

#[test]
fn deterministic_sequence_preserves_balance_and_allocation_invariants() {
    let engine = LedgerEngine::open_in_memory().unwrap();
    let mut rng = Lcg(0x5B_DE_B7_00_20_26);
    let mut people = Vec::new();
    let mut payment_ids = Vec::new();

    for i in 0..5 {
        let id = engine
            .create_person(CreatePersonCommand {
                operation_id: format!("inv-p-{}", i),
                display_name: format!("Synth {}", i),
                phone: None,
                created_at_epoch_ms: i as i64,
            })
            .unwrap()
            .created_entity_id
            .unwrap();
        people.push(id);
    }

    for step in 0..160u64 {
        let p_idx = rng.range(people.len() as u64) as usize;
        let person_id = people[p_idx].clone();
        let direction = if rng.range(2) == 0 {
            EntryDirection::Gave
        } else {
            EntryDirection::Got
        };
        let paise = (rng.range(50_000) + 1) as i64;
        let amount_str = format!("{}.{:02}", paise / 100, paise % 100);
        let day = (rng.range(28) + 1) as u32;
        let date = format!("2026-12-{:02}", day);
        let action = rng.range(10);

        if action < 4 {
            let _ = engine.record_entry(RecordEntryCommand {
                operation_id: format!("inv-ob-{}", step),
                person_id,
                direction,
                currency: "INR".to_string(),
                amount_input: amount_str,
                effective_date: date,
                due_date: None,
                note: None,
                is_opening_balance: false,
                settlement_mode: SettlementMode::NewObligation,
                target_obligation_id: None,
                overpayment_choice: OverpaymentChoice::Reject,
                created_at_epoch_ms: 100 + step as i64,
            });
        } else if action < 8 {
            if let Ok(res) = engine.record_entry(RecordEntryCommand {
                operation_id: format!("inv-pay-{}", step),
                person_id,
                direction,
                currency: "INR".to_string(),
                amount_input: amount_str,
                effective_date: date,
                due_date: None,
                note: None,
                is_opening_balance: false,
                settlement_mode: SettlementMode::FifoOldestFirst,
                target_obligation_id: None,
                overpayment_choice: OverpaymentChoice::CreateOppositeObligation,
                created_at_epoch_ms: 100 + step as i64,
            }) {
                if res.allocated_total_minor > 0 {
                    if let Some(pid) = res.created_entity_id {
                        payment_ids.push(pid);
                    }
                }
            }
        } else if !payment_ids.is_empty() {
            let idx = rng.range(payment_ids.len() as u64) as usize;
            let pid = payment_ids.swap_remove(idx);
            let _ = engine.reverse_payment(ReversePaymentCommand {
                operation_id: format!("inv-rev-{}", step),
                payment_id: pid,
                reason: Some("Invariant reversal".to_string()),
                created_at_epoch_ms: 100 + step as i64,
            });
        }

        let snap = engine
            .query_people(PeopleQuery {
                search: None,
                filter: PeopleFilter::All,
                today_date: "2026-12-28".to_string(),
                limit: 100,
                offset: 0,
            })
            .unwrap();

        if let Some(inr) = snap.totals.iter().find(|t| t.currency == "INR") {
            let gross_net = inr.gross_to_collect_minor - inr.gross_to_pay_minor;
            let person_net = inr.person_net_to_collect_minor - inr.person_net_to_pay_minor;
            assert_eq!(gross_net, person_net);
            assert_eq!(inr.net_minor, gross_net);
        }

        for p_item in &snap.people {
            let det = engine
                .query_person_detail(PersonDetailQuery {
                    person_id: p_item.person.id.clone(),
                    today_date: "2026-12-28".to_string(),
                    timeline_limit: 500,
                    timeline_offset: 0,
                })
                .unwrap();
            for ob in &det.all_obligations {
                assert!(ob.remaining_minor >= 0);
                assert!(ob.allocated_minor >= 0);
                assert_eq!(ob.principal_minor, ob.allocated_minor + ob.remaining_minor);
            }
            if let (Some(bal), Some(newest)) = (det.balances.first(), det.timeline.first()) {
                assert_eq!(newest.running_balance_after_minor, bal.net_minor);
            }
        }
    }
}
