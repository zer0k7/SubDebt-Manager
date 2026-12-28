package com.subdebt.nativeapp.data

import com.subdebt.core.LedgerEngine
import com.subdebt.core.formatMoneyMinor
import com.subdebt.core.parseMoneyToMinor

class UniFfiLedgerPort private constructor(
    private val engine: LedgerEngine,
) : LedgerEnginePort,
    PeopleEnginePort by UniFfiPeopleAdapter(engine),
    MoneyEnginePort by UniFfiMoneyAdapter(engine),
    PlansEnginePort by UniFfiPlansAdapter(engine),
    RemindersEnginePort by UniFfiPlansAdapter(engine),
    ReportsEnginePort by UniFfiReportsAdapter(engine),
    SecurityEnginePort by UniFfiSecurityAdapter(engine) {
    override fun startupInfo(): DomainStartupInfo =
        runCoreSafe {
            engine.startupInfo().let { info ->
                DomainStartupInfo(
                    schemaVersion = info.schemaVersion,
                    revision = info.revision.toLong(),
                    hasExistingData = info.hasExistingData,
                    peopleCount = info.peopleCount.toInt(),
                    accountsCount = info.accountsCount.toInt(),
                    eventsCount = info.eventsCount.toInt(),
                )
            }
        }

    override fun currentRevision(): Long =
        runCoreSafe {
            engine.currentRevision().toLong()
        }

    override fun formatMinor(
        amountMinor: Long,
        currency: String,
    ): String =
        try {
            formatMoneyMinor(amountMinor, currency)
        } catch (_: Throwable) {
            "$currency $amountMinor"
        }

    override fun parsePositiveMinor(
        amountInput: String,
        currency: String,
    ): Long =
        runCoreSafe {
            parseMoneyToMinor(amountInput, currency)
        }

    companion object {
        fun openAtPath(dbPath: String): UniFfiLedgerPort =
            runCoreSafe {
                UniFfiLedgerPort(LedgerEngine.openAtPath(dbPath))
            }

        fun openInMemory(): UniFfiLedgerPort =
            runCoreSafe {
                UniFfiLedgerPort(LedgerEngine.openInMemory())
            }
    }
}
