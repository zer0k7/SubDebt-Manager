use std::sync::Mutex;

use crate::error::LedgerError;
use crate::model::{
    CommandResult, CorrectObligationCommand, CreatePersonCommand, EntryDirection, PeopleQuery,
    PeopleSnapshot, PersonDetailQuery, PersonDetailSnapshot, RecordEntryCommand,
    ReversePaymentCommand, SetObligationReminderCommand, SetPersonArchivedCommand, SettlementMode,
    SettlementPreview, UpdatePersonCommand, VoidObligationCommand,
};
use crate::store::LedgerStore;

fn lock_mut<'a>(
    store: &'a Mutex<LedgerStore>,
) -> Result<std::sync::MutexGuard<'a, LedgerStore>, LedgerError> {
    store.lock().map_err(|_| LedgerError::InternalError)
}

pub(crate) fn current_revision(store: &Mutex<LedgerStore>) -> Result<u64, LedgerError> {
    lock_mut(store)?.current_revision()
}

pub(crate) fn create_person(
    store: &Mutex<LedgerStore>,
    command: CreatePersonCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.create_person(&command)
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn preview_entry(
    store: &Mutex<LedgerStore>,
    person_id: String,
    direction: EntryDirection,
    currency: String,
    amount_input: String,
    settlement_mode: SettlementMode,
    target_obligation_id: Option<String>,
    today_date: String,
) -> Result<SettlementPreview, LedgerError> {
    lock_mut(store)?.preview_entry(&crate::store::people_queries::PreviewEntryRequest {
        person_id: &person_id,
        direction,
        currency: &currency,
        amount_input: &amount_input,
        settlement_mode,
        target_obligation_id: target_obligation_id.as_deref(),
        today_date: &today_date,
    })
}

pub(crate) fn record_entry(
    store: &Mutex<LedgerStore>,
    command: RecordEntryCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.record_entry(&command)
}

pub(crate) fn correct_obligation(
    store: &Mutex<LedgerStore>,
    command: CorrectObligationCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.correct_obligation(&command)
}

pub(crate) fn reverse_payment(
    store: &Mutex<LedgerStore>,
    command: ReversePaymentCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.reverse_payment(&command)
}

pub(crate) fn void_obligation(
    store: &Mutex<LedgerStore>,
    command: VoidObligationCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.void_obligation(&command)
}

pub(crate) fn update_person(
    store: &Mutex<LedgerStore>,
    command: UpdatePersonCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.update_person(&command)
}

pub(crate) fn set_person_archived(
    store: &Mutex<LedgerStore>,
    command: SetPersonArchivedCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.set_person_archived(&command)
}

pub(crate) fn set_obligation_reminder(
    store: &Mutex<LedgerStore>,
    command: SetObligationReminderCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.set_obligation_reminder(&command)
}

pub(crate) fn query_people(
    store: &Mutex<LedgerStore>,
    query: PeopleQuery,
) -> Result<PeopleSnapshot, LedgerError> {
    lock_mut(store)?.query_people(&query)
}

pub(crate) fn query_person_detail(
    store: &Mutex<LedgerStore>,
    query: PersonDetailQuery,
) -> Result<PersonDetailSnapshot, LedgerError> {
    lock_mut(store)?.query_person_detail(&query)
}
