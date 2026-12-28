package com.subdebt.nativeapp.brands

data class CardBrandResolution(
    val issuer: BrandEntry,
    val network: BrandEntry?,
)

object BrandResolver {
    fun normalize(raw: String): String =
        raw
            .lowercase()
            .replace("+", "+ ")
            .replace(Regex("""[^a-z0-9&+]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun resolve(
        overrideBrandId: String? = null,
        canonicalId: String? = null,
        legacyKey: String? = null,
        displayName: String? = null,
        fallbackGenericId: String = "generic_bank",
    ): BrandEntry {
        overrideBrandId?.let { BrandCatalog.byId[it] }?.let { return it }
        canonicalId?.let { BrandCatalog.byId[it] }?.let { return it }
        if (!legacyKey.isNullOrBlank()) {
            val lk = legacyKey.trim().lowercase()
            BrandCatalog.entries.firstOrNull { lk in it.legacyKeys }?.let { return it }
        }
        if (!displayName.isNullOrBlank()) {
            val norm = normalize(displayName)
            if (norm.isNotEmpty()) {
                val exactHits =
                    BrandCatalog.entries.filter { entry ->
                        entry.exactAliases.any { normalize(it) == norm }
                    }
                if (exactHits.size == 1) return exactHits.single()
            }
        }
        return BrandCatalog.byId[fallbackGenericId] ?: BrandCatalog.byId.getValue("generic_bank")
    }

    fun resolveCard(
        issuerOverrideId: String? = null,
        issuerName: String? = null,
        networkName: String? = null,
    ): CardBrandResolution {
        val issuer =
            resolve(
                overrideBrandId = issuerOverrideId,
                displayName = issuerName,
                fallbackGenericId = "generic_card",
            )
        val network =
            if (!networkName.isNullOrBlank()) {
                val norm = normalize(networkName)
                BrandCatalog.entries.firstOrNull { entry ->
                    entry.role == BrandRole.NETWORK && entry.exactAliases.any { normalize(it) == norm }
                }
            } else {
                null
            }
        return CardBrandResolution(issuer = issuer, network = network)
    }

    fun suggestCandidates(
        query: String,
        roleFilter: BrandRole? = null,
    ): List<BrandEntry> {
        val q = normalize(query)
        val pool = if (roleFilter == null) BrandCatalog.entries else BrandCatalog.entries.filter { it.role == roleFilter }
        if (q.isEmpty()) return pool
        return pool.filter { entry ->
            normalize(entry.displayName).contains(q) ||
                entry.exactAliases.any { normalize(it).contains(q) } ||
                entry.id.contains(q)
        }
    }
}
