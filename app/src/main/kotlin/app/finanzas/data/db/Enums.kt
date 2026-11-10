package app.finanzas.data.db

/** Independent state axes from docs/02. Stored by name (Room enum support). */
enum class AccountType { SAVINGS, CHECKING, CREDIT_CARD, CASH, WALLET, OTHER }

enum class TrustState { ENROLLED_SOURCE, UNKNOWN_SOURCE, USER_CONFIRMED }

enum class ParseState { NOT_RUN, SUCCESS, NOT_TRANSACTION, FAILURE, UNSAFE_TO_STORE, REDACTED }

enum class LedgerStatus { PENDING, CONFIRMED, IGNORED, DELETED }

enum class TransferState { NONE, PROPOSED, CONFIRMED, REJECTED }

enum class TimeBasis { BANK_TEXT, SOURCE_FALLBACK, MANUAL }

enum class Origin { MANUAL, CAPTURED, IMPORTED }

enum class CategoryKind { EXPENSE, INCOME, ANY }

/** Why an item is in Pendientes (docs/12 F06). */
enum class PendingReason {
    UNKNOWN_SOURCE,
    PARSE_FAILURE,
    UNRESOLVED_ACCOUNT,
    POSSIBLE_DUPLICATE,
    NEEDS_CLASSIFICATION,
    REDACTED,
    METADATA_ONLY,
    IMPORTED_REVIEW,
    INCOME_REVIEW,

    /** Known income notice without an amount (international transfer); the owner fills it in. */
    INCOME_AMOUNT_MISSING
}

enum class DecisionTarget { RAW_MESSAGE, TRANSACTION }

enum class DecisionChoice { CONFIRM, IGNORE, DELETE, EDIT }

enum class EvidenceRole { PRIMARY, SUPPORTING }
