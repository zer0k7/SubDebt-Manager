use std::time::Instant;

use subdebt_core::model::{
    CreatePersonCommand, EntryDirection, OverpaymentChoice, PeopleFilter, PeopleQuery,
    PersonDetailQuery, RecordEntryCommand, SettlementMode,
};
use subdebt_core::LedgerEngine;

#[test]
#[ignore = "synthetic benchmark fixture executed manually or in perf CI job"]
fn large_history_pagination_fixture() {
    let engine = LedgerEngine::open_in_memory().unwrap();
    let person_id = engine
        .create_person(CreatePersonCommand {
            operation_id: "perf-p-1".to_string(),
            display_name: "Large History Contact".to_string(),
            phone: None,
            created_at_epoch_ms: 1,
        })
        .unwrap()
        .created_entity_id
        .unwrap();

    for i in 0..1000u64 {
        let day = (i % 28) + 1;
        let month = ((i / 28) % 12) + 1;
        let year = 2024 + (i / 336);
        let dir = if i % 2 == 0 {
            EntryDirection::Gave
        } else {
            EntryDirection::Got
        };
        engine
            .record_entry(RecordEntryCommand {
                operation_id: format!("perf-ob-{}", i),
                person_id: person_id.clone(),
                direction: dir,
                currency: "INR".to_string(),
                amount_input: format!("{}", 100 + (i % 500)),
                effective_date: format!("{:04}-{:02}-{:02}", year, month, day),
                due_date: None,
                note: Some(format!("Entry {}", i)),
                is_opening_balance: false,
                settlement_mode: SettlementMode::NewObligation,
                target_obligation_id: None,
                overpayment_choice: OverpaymentChoice::Reject,
                created_at_epoch_ms: 100 + i as i64,
            })
            .unwrap();
    }

    let t0 = Instant::now();
    let page = engine
        .query_person_detail(PersonDetailQuery {
            person_id,
            today_date: "2026-12-28".to_string(),
            timeline_limit: 50,
            timeline_offset: 0,
        })
        .unwrap();
    let detail_ms = t0.elapsed().as_millis();

    let t1 = Instant::now();
    let people = engine
        .query_people(PeopleQuery {
            search: None,
            filter: PeopleFilter::All,
            today_date: "2026-12-28".to_string(),
            limit: 50,
            offset: 0,
        })
        .unwrap();
    let people_ms = t1.elapsed().as_millis();

    assert_eq!(page.total_timeline_count, 1000);
    assert_eq!(page.timeline.len(), 50);
    assert!(page.has_more_timeline);
    assert_eq!(people.total_people_count, 1);
    println!(
        "large_history detail_ms={} people_ms={}",
        detail_ms, people_ms
    );
}
