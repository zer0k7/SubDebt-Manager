# SubDebt Native Architecture & Source-Size Rules

These rules govern all first-party Rust (`core/subdebt-core/src/`) and Kotlin (`native/android/app/src/main/java/com/subdebt/nativeapp/`) code from Phase 3 onward.

## Maintainability Targets
| Scope | Guideline |
| :--- | :--- |
| Production file | Aim for 100–300 readable lines. Review above 350. Split above 500 unless individually justified. |
| Hard ceiling | Zero hand-written production Rust or Kotlin files at 1,000+ physical lines. |
| Function / Composable | Prefer 15–40 lines. Review above 60. Split above 100 logical lines. |
| Tests & generated code | Generated UniFFI bindings, build outputs, and vendor dirs are excluded. Tests are tracked separately by behavior. |

## Enforcement
- Local & CI non-compiling guard: `python scripts/check_source_sizes.py` (self-test via `--self-test`).
- Formatting & lint in CI: `cargo fmt --all -- --check`, `cargo clippy -- -D warnings`, and pinned `ktlint 1.5.0`.

## Ownership Map After Phase 3A Refactor
| Former File (Pre-Refactor Lines) | New Modular Owners |
| :--- | :--- |
| `core/subdebt-core/src/money_store.rs` (2,329) | `store/{accounts_repo, journal_repo, splits_refunds_repo, budgets_repo, money_queries}.rs` |
| `core/subdebt-core/src/store.rs` (1,316) | `store/{mod, people_repo, people_queries}.rs` |
| `core/subdebt-core/src/schema.rs` | `schema/{mod, v1, v2, v3}.rs` |
| `core/subdebt-core/src/engine.rs` (631) | `engine.rs` (331) + `engine_timeline.rs` |
| `core/subdebt-core/src/lib.rs` (282) | `lib.rs` (thin UniFFI entry) + `ffi_money.rs` + `ffi_plans.rs` |
| `native/android/.../data/LedgerEnginePort.kt` (1,109) | `data/{LedgerErrorMapper, PeopleModels, PlansModels, ReminderModels, EnginePorts, UniFfiPeopleAdapter, UniFfiMoneyAdapter, UniFfiPlansAdapter, UniFfiLedgerPort}.kt` |
| `native/android/.../state/LedgerViewModel.kt` (1,252) | `state/{AppShellViewModel, AccountsController, MoneyController, PeopleController, PlansController, RemindersController, PlansAndRemindersUiState, StateHelpers}.kt` |
| `native/android/.../ui/screens/MoneyEventSheets.kt` (585) | `ui/screens/{QuickAddChooserSheet, AccountFormSheet, MoneyEventSheet, EventDetailSheet, RefundSheet, BudgetSheet}.kt` |
| `native/android/.../ui/screens/AccountsScreen.kt` (454) | `ui/screens/{AccountsScreen, AccountPassbookPane, FinancialEventRow}.kt` |

## Current Exceptions & Review Triggers
- None over 500 lines.
- Review watch (>350): `reminders_repo.rs` (396 lines), `store/people_repo.rs` (377 lines). Split if either grows past 450 lines in Phase 4–5.
