package com.subdebt.nativeapp.brands

import com.subdebt.nativeapp.data.DomainAccountType

internal object AccountIdentity {
    fun genericId(type: DomainAccountType): String =
        when (type) {
            DomainAccountType.CASH -> "generic_cash"
            DomainAccountType.WALLET -> "generic_wallet"
            else -> "generic_bank"
        }

    fun resolve(
        type: DomainAccountType,
        name: String,
        choice: String?,
    ): BrandEntry {
        val fallback = genericId(type)
        val manual = choice?.let { BrandCatalog.byId[it] }
        if (manual != null && (manual.isProvider || manual.role == BrandRole.GENERIC)) return manual
        val match = BrandResolver.resolve(displayName = name, fallbackGenericId = fallback)
        return if (type != DomainAccountType.CASH && match.isProvider) match else BrandCatalog.byId.getValue(fallback)
    }

    fun description(brand: BrandEntry): String {
        val issuer = brand.parentIssuerId?.let { BrandCatalog.byId[it] }
        return when {
            issuer == null -> brand.displayName
            brand.role == BrandRole.PRODUCT -> "${brand.displayName} · Issued by ${issuer.displayName}"
            else -> "${brand.displayName} · ${issuer.displayName}"
        }
    }

    fun mask(value: String?): String = value.orEmpty().filter(Char::isLetterOrDigit).takeLast(4)

    fun providers(query: String): List<BrandEntry> = BrandResolver.suggestCandidates(query).filter { it.isProvider }

    private val BrandEntry.isProvider: Boolean
        get() =
            role == BrandRole.ISSUER ||
                (role == BrandRole.PRODUCT && parentIssuerId?.let { BrandCatalog.byId[it]?.role } == BrandRole.ISSUER)
}
