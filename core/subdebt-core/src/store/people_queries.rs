use std::collections::HashMap;

use rusqlite::{params, Connection, OptionalExtension};

use crate::engine::{
    build_obligation_views, build_person_balances, build_settlement_preview, build_timeline,
    compute_currency_totals, StoredAllocation, StoredObligation, StoredPayment,
};
use crate::error::LedgerError;
use crate::model::{
    EntryDirection, PeopleFilter, PeopleQuery, PeopleSnapshot, PersonDetailQuery,
    PersonDetailSnapshot, PersonListItem, PersonRecord, SettlementMode, SettlementPreview,
};
use crate::money::{normalize_currency, parse_positive_minor, validate_iso_date};

use super::{read_revision, LedgerStore};

pub struct PreviewEntryRequest<'a> {
    pub person_id: &'a str,
    pub direction: EntryDirection,
    pub currency: &'a str,
    pub amount_input: &'a str,
    pub settlement_mode: SettlementMode,
    pub target_obligation_id: Option<&'a str>,
    pub today_date: &'a str,
}

impl LedgerStore {
    pub fn preview_entry(
        &self,
        req: &PreviewEntryRequest<'_>,
    ) -> Result<SettlementPreview, LedgerError> {
        let code = normalize_currency(req.currency)?;
        let amount_minor = parse_positive_minor(req.amount_input, &code)?;
        let today = validate_iso_date(req.today_date)?;
        ensure_person_exists(&self.conn, req.person_id)?;

        let obligations = load_obligations_for_person(&self.conn, req.person_id)?;
        let payments = load_payments_for_person(&self.conn, req.person_id)?;
        let allocations = load_allocations_for_person(&self.conn, req.person_id)?;
        let views = build_obligation_views(&obligations, &allocations, &payments, &today)?;
        let balances = build_person_balances(req.person_id, &views, &today)?;
        let current_net = balances
            .iter()
            .find(|b| b.currency == code)
            .map(|b| b.net_minor)
            .unwrap_or(0);

        if req.settlement_mode == SettlementMode::NewObligation {
            return build_settlement_preview(
                req.person_id,
                req.direction,
                &code,
                amount_minor,
                current_net,
                &[],
                None,
            );
        }
        let target = if req.settlement_mode == SettlementMode::TargetObligation {
            req.target_obligation_id
        } else {
            None
        };
        build_settlement_preview(
            req.person_id,
            req.direction,
            &code,
            amount_minor,
            current_net,
            &views,
            target,
        )
    }

    pub fn query_people(&self, query: &PeopleQuery) -> Result<PeopleSnapshot, LedgerError> {
        let today = validate_iso_date(&query.today_date)?;
        let tx = self
            .conn
            .unchecked_transaction()
            .map_err(|_| LedgerError::storage("read_tx_failed"))?;
        let revision = read_revision(&tx)?;
        let people = load_all_people(&tx)?;
        let obligations = load_all_obligations(&tx)?;
        let payments = load_all_payments(&tx)?;
        let allocations = load_all_allocations(&tx)?;
        tx.commit()
            .map_err(|_| LedgerError::storage("read_tx_commit_failed"))?;

        let views = build_obligation_views(&obligations, &allocations, &payments, &today)?;
        let person_ids: Vec<String> = people.iter().map(|p| p.id.clone()).collect();
        let totals = compute_currency_totals(&person_ids, &views, &today)?;
        let activity = compute_last_activity(&obligations, &payments);
        let search_norm = query
            .search
            .as_deref()
            .map(|s| s.trim().to_lowercase())
            .filter(|s| !s.is_empty());

        let mut items = Vec::with_capacity(people.len());
        for person in people {
            if let Some(ref needle) = search_norm {
                let hit = person.display_name.to_lowercase().contains(needle)
                    || person
                        .phone
                        .as_deref()
                        .map(|p| p.to_lowercase().contains(needle))
                        .unwrap_or(false);
                if !hit {
                    continue;
                }
            }
            let balances = build_person_balances(&person.id, &views, &today)?;
            let keep = match query.filter {
                PeopleFilter::All => true,
                PeopleFilter::ToCollect => balances.iter().any(|b| b.net_minor > 0),
                PeopleFilter::ToPay => balances.iter().any(|b| b.net_minor < 0),
                PeopleFilter::Settled => balances.iter().all(|b| b.net_minor == 0),
            };
            if !keep {
                continue;
            }
            let open_entries_count: u32 = balances
                .iter()
                .map(|b| b.open_receivable_count + b.open_payable_count)
                .sum();
            let has_overdue = balances.iter().any(|b| b.is_overdue);
            let primary_currency = balances
                .first()
                .map(|b| b.currency.clone())
                .unwrap_or_else(|| "INR".to_string());
            let (last_activity_date, last_activity_epoch_ms) = activity
                .get(&person.id)
                .cloned()
                .unwrap_or((None, person.created_at_epoch_ms));
            items.push(PersonListItem {
                person,
                balances,
                primary_currency,
                last_activity_date,
                last_activity_epoch_ms,
                open_entries_count,
                has_overdue,
            });
        }

        items.sort_by(|a, b| {
            b.last_activity_date
                .as_deref()
                .unwrap_or("")
                .cmp(a.last_activity_date.as_deref().unwrap_or(""))
                .then_with(|| b.last_activity_epoch_ms.cmp(&a.last_activity_epoch_ms))
                .then_with(|| b.person.sort_order.cmp(&a.person.sort_order))
                .then_with(|| a.person.id.cmp(&b.person.id))
        });

        let total = items.len() as u32;
        let offset = query.offset as usize;
        let limit = if query.limit == 0 {
            items.len()
        } else {
            query.limit as usize
        };
        let end = offset.saturating_add(limit).min(items.len());
        let page = if offset < items.len() {
            items[offset..end].to_vec()
        } else {
            Vec::new()
        };
        Ok(PeopleSnapshot {
            revision,
            totals,
            people: page,
            total_people_count: total,
            has_more: end < items.len(),
        })
    }

    pub fn query_person_detail(
        &self,
        query: &PersonDetailQuery,
    ) -> Result<PersonDetailSnapshot, LedgerError> {
        let today = validate_iso_date(&query.today_date)?;
        let tx = self
            .conn
            .unchecked_transaction()
            .map_err(|_| LedgerError::storage("read_tx_failed"))?;
        let revision = read_revision(&tx)?;
        let person = load_person_by_id(&tx, &query.person_id)?;
        let obligations = load_obligations_for_person(&tx, &query.person_id)?;
        let payments = load_payments_for_person(&tx, &query.person_id)?;
        let allocations = load_allocations_for_person(&tx, &query.person_id)?;
        tx.commit()
            .map_err(|_| LedgerError::storage("read_tx_commit_failed"))?;

        let all_obligations =
            build_obligation_views(&obligations, &allocations, &payments, &today)?;
        let balances = build_person_balances(&person.id, &all_obligations, &today)?;
        let open_obligations = all_obligations
            .iter()
            .filter(|o| !o.is_voided && o.remaining_minor > 0)
            .cloned()
            .collect();
        let mut timeline = build_timeline(
            &person.id,
            &all_obligations,
            &payments,
            &allocations,
            &today,
        )?;
        timeline.reverse();

        let total = timeline.len() as u32;
        let offset = query.timeline_offset as usize;
        let limit = if query.timeline_limit == 0 {
            timeline.len()
        } else {
            query.timeline_limit as usize
        };
        let end = offset.saturating_add(limit).min(timeline.len());
        let page = if offset < timeline.len() {
            timeline[offset..end].to_vec()
        } else {
            Vec::new()
        };
        Ok(PersonDetailSnapshot {
            revision,
            person,
            balances,
            open_obligations,
            all_obligations,
            timeline: page,
            total_timeline_count: total,
            has_more_timeline: end < timeline.len(),
        })
    }
}

fn compute_last_activity(
    obligations: &[StoredObligation],
    payments: &[StoredPayment],
) -> HashMap<String, (Option<String>, i64)> {
    let mut map: HashMap<String, (Option<String>, i64)> = HashMap::new();
    for ob in obligations.iter().filter(|o| !o.is_voided) {
        update_latest(
            &mut map,
            &ob.person_id,
            &ob.effective_date,
            ob.created_at_epoch_ms,
        );
    }
    for pay in payments.iter().filter(|p| !p.is_reversed) {
        update_latest(
            &mut map,
            &pay.person_id,
            &pay.effective_date,
            pay.created_at_epoch_ms,
        );
    }
    map
}

fn update_latest(
    map: &mut HashMap<String, (Option<String>, i64)>,
    person_id: &str,
    date: &str,
    ts: i64,
) {
    let entry = map.entry(person_id.to_string()).or_insert((None, ts));
    let replace = entry
        .0
        .as_deref()
        .map(|d| date > d || (date == d && ts > entry.1))
        .unwrap_or(true);
    if replace {
        *entry = (Some(date.to_string()), ts);
    }
}

pub(crate) fn ensure_person_exists(conn: &Connection, person_id: &str) -> Result<(), LedgerError> {
    let exists: Option<i64> = conn
        .query_row(
            "SELECT 1 FROM people WHERE id = ?1",
            params![person_id],
            |r| r.get(0),
        )
        .optional()
        .map_err(|_| LedgerError::storage("person_lookup_failed"))?;
    if exists.is_none() {
        return Err(LedgerError::not_found("person"));
    }
    Ok(())
}

pub(crate) fn load_person_by_id(conn: &Connection, id: &str) -> Result<PersonRecord, LedgerError> {
    conn.query_row(
        "SELECT id, display_name, phone, created_at_epoch_ms, sort_order, is_archived FROM people WHERE id = ?1",
        params![id],
        |r| {
            Ok(PersonRecord {
                id: r.get(0)?,
                display_name: r.get(1)?,
                phone: r.get(2)?,
                created_at_epoch_ms: r.get(3)?,
                sort_order: r.get(4)?,
                is_archived: r.get::<_, i64>(5)? != 0,
            })
        },
    )
    .optional()
    .map_err(|_| LedgerError::storage("load_person_failed"))?
    .ok_or_else(|| LedgerError::not_found("person"))
}

pub(crate) fn load_all_people(conn: &Connection) -> Result<Vec<PersonRecord>, LedgerError> {
    let mut stmt = conn
        .prepare("SELECT id, display_name, phone, created_at_epoch_ms, sort_order, is_archived FROM people")
        .map_err(|_| LedgerError::storage("prepare_people_failed"))?;
    let rows = stmt
        .query_map([], |r| {
            Ok(PersonRecord {
                id: r.get(0)?,
                display_name: r.get(1)?,
                phone: r.get(2)?,
                created_at_epoch_ms: r.get(3)?,
                sort_order: r.get(4)?,
                is_archived: r.get::<_, i64>(5)? != 0,
            })
        })
        .map_err(|_| LedgerError::storage("query_people_failed"))?;
    rows.collect::<Result<Vec<_>, _>>()
        .map_err(|_| LedgerError::storage("row_people_failed"))
}

fn map_ob(r: &rusqlite::Row<'_>) -> rusqlite::Result<StoredObligation> {
    let d: String = r.get(2)?;
    Ok(StoredObligation {
        id: r.get(0)?,
        person_id: r.get(1)?,
        direction: EntryDirection::from_db(&d).unwrap_or(EntryDirection::Gave),
        currency: r.get(3)?,
        amount_minor: r.get(4)?,
        effective_date: r.get(5)?,
        due_date: r.get(6)?,
        note: r.get(7)?,
        is_opening_balance: r.get::<_, i64>(8)? != 0,
        is_voided: r.get::<_, i64>(9)? != 0,
        reminder_mode: r.get(13)?,
        reminder_lead_days_csv: r.get(14)?,
        imported_closure_minor: r.get(12)?,
        created_at_epoch_ms: r.get(10)?,
        sort_order: r.get(11)?,
    })
}

fn map_pay(r: &rusqlite::Row<'_>) -> rusqlite::Result<StoredPayment> {
    let d: String = r.get(2)?;
    Ok(StoredPayment {
        id: r.get(0)?,
        person_id: r.get(1)?,
        direction: EntryDirection::from_db(&d).unwrap_or(EntryDirection::Gave),
        currency: r.get(3)?,
        amount_minor: r.get(4)?,
        effective_date: r.get(5)?,
        note: r.get(6)?,
        is_reversed: r.get::<_, i64>(7)? != 0,
        created_at_epoch_ms: r.get(8)?,
        sort_order: r.get(9)?,
    })
}

pub(crate) fn load_obligation_by_id(
    conn: &Connection,
    id: &str,
) -> Result<StoredObligation, LedgerError> {
    conn.query_row("SELECT id, person_id, direction, currency, amount_minor, effective_date, due_date, note, is_opening_balance, is_voided, created_at_epoch_ms, sort_order, COALESCE((SELECT json_extract(attributes_json,'$.closedMinor') FROM import_sources WHERE target_id=obligations.id AND (source_key LIKE 'debts:%' OR source_key LIKE 'credits:%') LIMIT 1),0), reminder_mode, reminder_lead_days_csv FROM obligations WHERE id = ?1", params![id], map_ob)
        .optional().map_err(|_| LedgerError::storage("load_obligation_failed"))?.ok_or_else(|| LedgerError::not_found("obligation"))
}

pub(crate) fn load_payment_by_id(
    conn: &Connection,
    id: &str,
) -> Result<StoredPayment, LedgerError> {
    conn.query_row("SELECT id, person_id, direction, currency, amount_minor, effective_date, note, is_reversed, created_at_epoch_ms, sort_order FROM payments WHERE id = ?1", params![id], map_pay)
        .optional().map_err(|_| LedgerError::storage("load_payment_failed"))?.ok_or_else(|| LedgerError::not_found("payment"))
}

pub(crate) fn load_all_obligations(
    conn: &Connection,
) -> Result<Vec<StoredObligation>, LedgerError> {
    let mut s = conn.prepare("SELECT id, person_id, direction, currency, amount_minor, effective_date, due_date, note, is_opening_balance, is_voided, created_at_epoch_ms, sort_order, COALESCE((SELECT json_extract(attributes_json,'$.closedMinor') FROM import_sources WHERE target_id=obligations.id AND (source_key LIKE 'debts:%' OR source_key LIKE 'credits:%') LIMIT 1),0), reminder_mode, reminder_lead_days_csv FROM obligations").map_err(|_| LedgerError::storage("prepare_obs_failed"))?;
    let r = s
        .query_map([], map_ob)
        .map_err(|_| LedgerError::storage("query_obs_failed"))?;
    r.collect::<Result<Vec<_>, _>>()
        .map_err(|_| LedgerError::storage("row_obs_failed"))
}

pub(crate) fn load_obligations_for_person(
    conn: &Connection,
    pid: &str,
) -> Result<Vec<StoredObligation>, LedgerError> {
    let mut s = conn.prepare("SELECT id, person_id, direction, currency, amount_minor, effective_date, due_date, note, is_opening_balance, is_voided, created_at_epoch_ms, sort_order, COALESCE((SELECT json_extract(attributes_json,'$.closedMinor') FROM import_sources WHERE target_id=obligations.id AND (source_key LIKE 'debts:%' OR source_key LIKE 'credits:%') LIMIT 1),0), reminder_mode, reminder_lead_days_csv FROM obligations WHERE person_id = ?1").map_err(|_| LedgerError::storage("prepare_obp_failed"))?;
    let r = s
        .query_map(params![pid], map_ob)
        .map_err(|_| LedgerError::storage("query_obp_failed"))?;
    r.collect::<Result<Vec<_>, _>>()
        .map_err(|_| LedgerError::storage("row_obp_failed"))
}

pub(crate) fn load_all_payments(conn: &Connection) -> Result<Vec<StoredPayment>, LedgerError> {
    let mut s = conn.prepare("SELECT id, person_id, direction, currency, amount_minor, effective_date, note, is_reversed, created_at_epoch_ms, sort_order FROM payments").map_err(|_| LedgerError::storage("prepare_pays_failed"))?;
    let r = s
        .query_map([], map_pay)
        .map_err(|_| LedgerError::storage("query_pays_failed"))?;
    r.collect::<Result<Vec<_>, _>>()
        .map_err(|_| LedgerError::storage("row_pays_failed"))
}

pub(crate) fn load_payments_for_person(
    conn: &Connection,
    pid: &str,
) -> Result<Vec<StoredPayment>, LedgerError> {
    let mut s = conn.prepare("SELECT id, person_id, direction, currency, amount_minor, effective_date, note, is_reversed, created_at_epoch_ms, sort_order FROM payments WHERE person_id = ?1").map_err(|_| LedgerError::storage("prepare_payp_failed"))?;
    let r = s
        .query_map(params![pid], map_pay)
        .map_err(|_| LedgerError::storage("query_payp_failed"))?;
    r.collect::<Result<Vec<_>, _>>()
        .map_err(|_| LedgerError::storage("row_payp_failed"))
}

pub(crate) fn load_all_allocations(
    conn: &Connection,
) -> Result<Vec<StoredAllocation>, LedgerError> {
    let mut s = conn
        .prepare("SELECT id, payment_id, obligation_id, amount_minor, is_active FROM allocations")
        .map_err(|_| LedgerError::storage("prepare_allocs_failed"))?;
    let r = s
        .query_map([], |row| {
            Ok(StoredAllocation {
                id: row.get(0)?,
                payment_id: row.get(1)?,
                obligation_id: row.get(2)?,
                amount_minor: row.get(3)?,
                is_active: row.get::<_, i64>(4)? != 0,
            })
        })
        .map_err(|_| LedgerError::storage("query_allocs_failed"))?;
    r.collect::<Result<Vec<_>, _>>()
        .map_err(|_| LedgerError::storage("row_allocs_failed"))
}

pub(crate) fn load_allocations_for_person(
    conn: &Connection,
    pid: &str,
) -> Result<Vec<StoredAllocation>, LedgerError> {
    let mut s = conn.prepare("SELECT a.id, a.payment_id, a.obligation_id, a.amount_minor, a.is_active FROM allocations a INNER JOIN payments p ON p.id = a.payment_id WHERE p.person_id = ?1").map_err(|_| LedgerError::storage("prepare_allocp_failed"))?;
    let r = s
        .query_map(params![pid], |row| {
            Ok(StoredAllocation {
                id: row.get(0)?,
                payment_id: row.get(1)?,
                obligation_id: row.get(2)?,
                amount_minor: row.get(3)?,
                is_active: row.get::<_, i64>(4)? != 0,
            })
        })
        .map_err(|_| LedgerError::storage("query_allocp_failed"))?;
    r.collect::<Result<Vec<_>, _>>()
        .map_err(|_| LedgerError::storage("row_allocp_failed"))
}
