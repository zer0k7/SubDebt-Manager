use crate::legacy_adapter::Import;
use crate::legacy_format::*;
use crate::money::{checked_add, checked_sub, format_minor};
use crate::money_engine::PostingSpec;
use crate::money_model::FinancialEventKind as Kind;
use crate::store::journal_helpers::{insert_category_split, insert_event_with_postings};
use crate::store::{hash_payload, next_sort_order};
use rusqlite::params;
use serde_json::{json, Value};
use std::collections::{BTreeMap, HashMap};
use uuid::Uuid;

pub(crate) struct Account {
    id: String,
    currency: String,
    opening: Option<i64>,
    current: Option<i64>,
    delta: i64,
    movements: usize,
}
type Accounts = HashMap<String, Account>;

fn exported_balance(v: &Value, cur: &str, warnings: &mut Vec<String>) -> Result<i64> {
    let err = match minor(v, cur) {
        Ok(value) => return Ok(value),
        Err(err) => err,
    };
    let Some(number) = v.as_number() else {
        return Err(err);
    };
    let raw = number.to_string();
    let negative = raw.starts_with('-');
    let Some((whole, fraction)) = raw.trim_start_matches('-').split_once('.') else {
        return Err(err);
    };
    let scale = crate::money::currency_scale(cur)? as usize;
    if !fraction.bytes().all(|b| b.is_ascii_digit()) || fraction.len() < scale + 9 {
        return Err(err);
    }
    let (digits, residue) = fraction.split_at(scale);
    let round_up = residue.starts_with("99999999");
    if !round_up && !residue.starts_with("00000000") {
        return Err(err);
    }
    let cleaned = if scale == 0 {
        whole.to_owned()
    } else {
        format!("{whole}.{digits}")
    };
    let n = checked_add(minor(&Value::String(cleaned), cur)?, i64::from(round_up))?;
    warnings.push(format!(
        "Removed sub-minor-unit arithmetic residue from {cur} balance {raw}."
    ));
    Ok(if negative { -n } else { n })
}

pub(crate) fn reconcile(v: &Value, warnings: &mut Vec<String>) -> Result<Accounts> {
    let base = currency(&v["settings"], "INR")?;
    let mut accounts = Accounts::new();
    for a in rows(v, "accounts") {
        let cur = currency(a, &base)?;
        let opening = a
            .get("initialBalance")
            .map(|x| minor(x, &cur))
            .transpose()?;
        let current = a
            .get("currentBalance")
            .map(|x| exported_balance(x, &cur, warnings))
            .transpose()?;
        if current.is_none() && opening.is_none() {
            return Err(invalid("account_missing_balance"));
        }
        let id = required(a, "id")?;
        accounts.insert(
            id.to_string(),
            Account {
                id: String::new(),
                currency: cur,
                opening,
                current,
                delta: 0,
                movements: 0,
            },
        );
    }
    for t in rows(v, "accountTransactions") {
        let id = required(t, "accountId")?;
        let a = accounts
            .get_mut(id)
            .ok_or_else(|| invalid("passbook_missing_account_restore_full_backup"))?;
        let cur = a.currency.clone();
        if currency(t, &cur)? != cur {
            return Err(invalid("passbook_currency_mismatch"));
        }
        let amount = positive(t, &cur)?;
        date(required(t, "date")?)?;
        let kind = required(t, "type")?;
        a.delta = checked_add(
            a.delta,
            match kind {
                "deposit" => amount,
                "withdrawal" | "transfer" => -amount,
                _ => return Err(invalid("unknown_passbook_type")),
            },
        )?;
        a.movements += 1;
        if kind == "transfer" {
            let dest = required(t, "toAccountId")?;
            if dest == id {
                return Err(invalid("same_transfer_account"));
            }
            let b = accounts
                .get_mut(dest)
                .ok_or_else(|| invalid("missing_transfer_destination"))?;
            if b.currency != cur {
                return Err(invalid("cross_currency_transfer_requires_review"));
            }
            b.delta = checked_add(b.delta, amount)?;
            b.movements += 1;
        }
    }
    let mut totals = BTreeMap::new();
    for (id, a) in &mut accounts {
        let opening = match (a.opening, a.current) {
            (Some(start), Some(end)) if checked_add(start, a.delta)? != end => {
                if a.movements != 0 {
                    return Err(invalid(&format!("balance_mismatch_account_{id}")));
                }
                warnings.push(format!("Account {id}: missing passbook. Keeping the exported current balance as an undated carry-forward."));
                end
            }
            (Some(start), _) => start,
            (None, Some(end)) => {
                warnings.push(format!(
                    "Account {id}: opening derived from current balance less recorded movements."
                ));
                checked_sub(end, a.delta)?
            }
            _ => return Err(invalid("account_missing_balance")),
        };
        if a.opening != Some(opening) {
            a.opening = None;
        }
        let total = totals.entry(a.currency.clone()).or_insert(0);
        *total = checked_add(*total, checked_add(opening, a.delta)?)?;
    }
    for (cur, total) in totals {
        warnings.push(format!(
            "Reconciled balance including archives: {cur} {}.",
            format_minor(total, &cur)
        ));
    }
    for (key, when) in [
        ("dailySpending", "spentAt"),
        ("incomeEntries", "receivedAt"),
    ] {
        let mut sums = BTreeMap::new();
        for row in rows(v, key) {
            date(
                text(row, when)
                    .or_else(|| text(row, "date"))
                    .ok_or_else(|| invalid("missing_activity_date"))?,
            )?;
            let a = text(row, "paidFromAccountId")
                .or_else(|| text(row, "accountId"))
                .and_then(|id| accounts.get(id));
            let cur = currency(row, a.map(|a| a.currency.as_str()).unwrap_or(&base))?;
            let sum = sums.entry(cur.clone()).or_insert(0);
            *sum = checked_add(*sum, positive(row, &cur)?)?;
        }
        for (cur, sum) in sums {
            warnings.push(format!(
                "{key}: {cur} {}. No additional balance movement.",
                format_minor(sum, &cur)
            ));
        }
    }
    Ok(accounts)
}

struct Event<'a> {
    kind: Kind,
    cur: &'a str,
    amount: i64,
    day: &'a str,
    category: Option<&'a str>,
    note: Option<&'a str>,
    ts: i64,
}
impl Event<'_> {
    fn write(
        &self,
        m: &Import<'_, '_>,
        debit: Option<&str>,
        credit: Option<&str>,
    ) -> Result<String> {
        let post = |id: Option<&str>, bucket: &'static str, delta: i64| PostingSpec {
            account_id: id.map(str::to_owned),
            ledger_bucket: if id.is_some() { "asset" } else { bucket },
            currency: self.cur.to_string(),
            delta_minor: delta,
        };
        let (out, into) = match self.kind {
            Kind::Income => ("income", "adjustment"),
            Kind::Expense => ("adjustment", "expense"),
            Kind::OpeningBalance => ("opening_equity", "opening_equity"),
            _ => ("adjustment", "adjustment"),
        };
        let postings = [
            post(debit, out, -self.amount),
            post(credit, into, self.amount),
        ];
        let id = insert_event_with_postings(
            m.tx,
            self.kind,
            self.cur,
            self.amount,
            0,
            self.day,
            self.category,
            self.note,
            None,
            None,
            None,
            self.ts,
            &postings,
        )?;
        if self.kind == Kind::Expense {
            insert_category_split(
                m.tx,
                &id,
                self.category.unwrap_or("General"),
                self.amount,
                true,
            )?;
        }
        Ok(id)
    }
}

pub(crate) fn import_finances(
    m: &mut Import<'_, '_>,
    v: &Value,
    mut accounts: Accounts,
    protected: Option<&Value>,
) -> Result<()> {
    for row in rows(v, "accounts") {
        let source = required(row, "id")?;
        let a = accounts
            .get_mut(source)
            .ok_or_else(|| invalid("missing_account"))?;
        let key = format!("acc:{source}");
        let mut identity = row.clone();
        if a.opening.is_some() {
            identity
                .as_object_mut()
                .ok_or_else(|| invalid("invalid_account"))?
                .remove("currentBalance");
        }
        if let Some(id) = m.existing(&key, &identity)? {
            a.id = id;
            continue;
        }
        let start = match a.opening {
            Some(n) => n,
            None => checked_sub(
                a.current.ok_or_else(|| invalid("missing_balance"))?,
                a.delta,
            )?,
        };
        let kind = text(row, "accountType").unwrap_or("bank");
        let archived = row["isArchived"].as_bool().unwrap_or(false);
        let name = required(row, "name")?;
        let ts = timestamp(row, m.ts);
        let suffix = text(row, "accountNumberMasked").map(|s| {
            s.chars()
                .rev()
                .take(4)
                .collect::<Vec<_>>()
                .into_iter()
                .rev()
                .collect::<String>()
        });
        a.id = Uuid::new_v4().to_string();
        m.tx.execute("INSERT INTO accounts(id,name,account_type,currency,masked_identifier,opening_balance_minor,is_archived,allow_overdraft,created_at_epoch_ms,sort_order) VALUES(?1,?2,?3,?4,?5,?6,?7,?8,?9,?10)",params![a.id,name,kind,a.currency,suffix,start.max(0),archived,row["allowOverdraft"].as_bool().unwrap_or(false),ts,next_sort_order(m.tx)?]).map_err(db)?;
        if start != 0 {
            if let (Some(created), Some(_)) = (text(row, "createdAt"), a.opening) {
                let day = m.day(created)?;
                Event {
                    kind: Kind::OpeningBalance,
                    cur: &a.currency,
                    amount: start.abs(),
                    day: &day,
                    category: None,
                    note: None,
                    ts,
                }
                .write(
                    m,
                    (start < 0).then_some(a.id.as_str()),
                    (start > 0).then_some(a.id.as_str()),
                )?;
            } else {
                m.tx.execute(
                    "INSERT INTO undated_openings(account_id,amount_minor) VALUES(?1,?2)",
                    params![a.id, start],
                )
                .map_err(db)?;
                m.warn(format!(
                    "Account {source}: carried balance without a dated opening transaction."
                ));
            }
        }
        m.remember(&key,&identity,&a.id,&json!({"color":row["color"],"opening":row["initialBalance"],"createdAt":row["createdAt"]}))?;
    }
    for row in rows(v, "accountTransactions") {
        let key = format!("tx:{}", required(row, "id")?);
        if m.existing(&key, row)?.is_some() {
            continue;
        }
        let a = accounts
            .get(required(row, "accountId")?)
            .ok_or_else(|| invalid("passbook_missing_account"))?;
        let (kind, from, to) = match required(row, "type")? {
            "deposit" => (Kind::Adjustment, None, Some(a.id.as_str())),
            "withdrawal" => (Kind::Adjustment, Some(a.id.as_str()), None),
            "transfer" => {
                let b = accounts
                    .get(required(row, "toAccountId")?)
                    .ok_or_else(|| invalid("missing_transfer_destination"))?;
                (Kind::Transfer, Some(a.id.as_str()), Some(b.id.as_str()))
            }
            _ => return Err(invalid("invalid_movement")),
        };
        let id = Event {
            kind,
            cur: &a.currency,
            amount: positive(row, &a.currency)?,
            day: &m.day(required(row, "date")?)?,
            category: text(row, "category"),
            note: text(row, "reasonNotes"),
            ts: timestamp(row, m.ts),
        }
        .write(m, from, to)?;
        m.remember(&key, row, &id, row)?;
    }
    for (section, prefix, when) in [
        ("dailySpending", "exp", "spentAt"),
        ("incomeEntries", "inc", "receivedAt"),
    ] {
        for row in rows(v, section) {
            let source = required(row, "id")?;
            let key = format!("{prefix}:{source}");
            if m.existing(&key, row)?.is_some() {
                continue;
            }
            let account = text(row, "paidFromAccountId").or_else(|| text(row, "accountId"));
            let found = account.and_then(|id| accounts.get(id));
            let cur = currency(
                row,
                found
                    .map(|a| a.currency.as_str())
                    .unwrap_or(&m.default_currency),
            )?;
            let funding = found.filter(|a| a.currency == cur).map(|a| a.id.as_str());
            if account.is_some() && funding.is_none() {
                m.warn(format!(
                    "{key}: missing or different-currency source. Kept as unlinked history."
                ));
            }
            let expense = prefix == "exp";
            let raw_day = text(row, when)
                .or_else(|| text(row, "date"))
                .ok_or_else(|| invalid("missing_activity_date"))?;
            let (day, local_time) = m.calendar(raw_day)?;
            let category =
                text(row, "category").unwrap_or(if expense { "General" } else { "Income" });
            let title = text(row, if expense { "title" } else { "source" });
            let id = Event {
                kind: if expense { Kind::Expense } else { Kind::Income },
                cur: &cur,
                amount: positive(row, &cur)?,
                day: &day,
                category: Some(category),
                note: text(row, "notes"),
                ts: timestamp(row, m.ts),
            }
            .write(m, None, None)?;
            m.tx.execute("INSERT INTO spend_details(event_id,source_account_id,merchant,local_time,payment_method) VALUES(?1,?2,?3,?4,?5)",params![id,funding,title,local_time,text(row,"paymentMethod")]).map_err(db)?;
            if expense && text(row, "receiptImage").is_some() {
                if let Some(img) = protected.and_then(|p| p["receipts"].get(source)) {
                    let path = required(img, "file")?;
                    if !path
                        .bytes()
                        .all(|c| c.is_ascii_alphanumeric() || c == b'-' || c == b'.')
                        || path.contains("..")
                    {
                        return Err(invalid("invalid_receipt_file"));
                    }
                    m.result.installed_files.push(path.to_owned());
                    m.tx.execute(
                        "INSERT INTO receipt_attachments VALUES(?1,?2,?3,?4,?5,?6,?7)",
                        params![
                            hash_payload("receipt", &key),
                            id,
                            format!("receipts/{path}"),
                            required(img, "mime")?,
                            img["size"].as_i64(),
                            path,
                            m.ts
                        ],
                    )
                    .map_err(db)?;
                } else {
                    m.warn(format!("{key}: receipt bytes unavailable in this export."));
                }
            }
            m.remember(&key,row,&id,&json!({"sourceId":account,"sourceName":row["paidFromAccountName"],"date":raw_day,"recurrence":row["recurrence"],"isRecurring":row["isRecurring"]}))?;
        }
    }
    Ok(())
}
