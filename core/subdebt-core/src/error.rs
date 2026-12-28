use thiserror::Error;

#[derive(Debug, Clone, PartialEq, Eq, Error, uniffi::Error)]
pub enum LedgerError {
    #[error("validation_failed:{code}")]
    ValidationFailed { code: String },
    #[error("invalid_amount:{code}")]
    InvalidAmount { code: String },
    #[error("amount_overflow")]
    AmountOverflow,
    #[error("currency_mismatch")]
    CurrencyMismatch,
    #[error("not_found:{entity}")]
    NotFound { entity: String },
    #[error("operation_id_conflict")]
    OperationIdConflict,
    #[error("reallocation_required:{allocated_minor}")]
    ReallocationRequired { allocated_minor: i64 },
    #[error("overpayment_requires_choice:{excess_minor}")]
    OverpaymentRequiresChoice { excess_minor: i64 },
    #[error("insufficient_funds:{available_minor}")]
    InsufficientFunds { available_minor: i64 },
    #[error("refund_limit_exceeded:{refundable_minor}")]
    RefundLimitExceeded { refundable_minor: i64 },
    #[error("split_sum_mismatch")]
    SplitSumMismatch,
    #[error("same_account_transfer")]
    SameAccountTransfer,
    #[error("account_archived")]
    AccountArchived,
    #[error("invalid_state:{code}")]
    InvalidState { code: String },
    #[error("migration_failed:{version}")]
    MigrationFailed { version: i64 },
    #[error("storage_error:{code}")]
    StorageError { code: String },
    #[error("internal_error")]
    InternalError,
}

impl LedgerError {
    pub fn validation(code: &str) -> Self {
        Self::ValidationFailed {
            code: code.to_string(),
        }
    }

    pub fn invalid_amount(code: &str) -> Self {
        Self::InvalidAmount {
            code: code.to_string(),
        }
    }

    pub fn not_found(entity: &str) -> Self {
        Self::NotFound {
            entity: entity.to_string(),
        }
    }

    pub fn invalid_state(code: &str) -> Self {
        Self::InvalidState {
            code: code.to_string(),
        }
    }

    pub fn storage(code: &str) -> Self {
        Self::StorageError {
            code: code.to_string(),
        }
    }
}
