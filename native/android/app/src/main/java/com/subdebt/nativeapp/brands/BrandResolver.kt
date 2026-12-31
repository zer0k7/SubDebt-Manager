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
                resolveByServiceToken(norm, fallbackGenericId)?.let { return it }
            }
        }
        return BrandCatalog.byId[fallbackGenericId] ?: BrandCatalog.byId.getValue("generic_bank")
    }

    private fun resolveByServiceToken(
        norm: String,
        fallbackGenericId: String,
    ): BrandEntry? {
        val tokens = norm.split(' ')
        val isPlan = fallbackGenericId == "generic_plan"
        val candidates =
            BrandCatalog.entries
                .asSequence()
                .filter { it.role == BrandRole.SERVICE || it.role == BrandRole.PRODUCT }
                .flatMap { entry ->
                    entry.exactAliases.asSequence().mapNotNull { rawAlias ->
                        val normAlias = normalize(rawAlias)
                        val allowShort = isPlan && normAlias == "vi"
                        if (normAlias.length < 3 && !allowShort) return@mapNotNull null
                        val aliasTokens = normAlias.split(' ')
                        val matches = containsTokenSequence(tokens, aliasTokens)
                        if (matches) {
                            TokenMatch(entry, normAlias.length, norm.startsWith("$normAlias "))
                        } else {
                            null
                        }
                    }
                }.toList()
        if (candidates.isEmpty()) return null
        val maxLen = candidates.maxOf { it.aliasLength }
        val longest = candidates.filter { it.aliasLength == maxLen }
        val prefixOnly = longest.filter { it.isPrefix }
        val finalists = (if (prefixOnly.isNotEmpty()) prefixOnly else longest).map { it.entry }.distinctBy { it.id }
        return if (finalists.size == 1) finalists.single() else null
    }

    private fun containsTokenSequence(
        haystack: List<String>,
        needle: List<String>,
    ): Boolean {
        if (needle.isEmpty() || needle.size > haystack.size) return false
        val limit = haystack.size - needle.size
        for (start in 0..limit) {
            var matched = true
            for (offset in needle.indices) {
                if (haystack[start + offset] != needle[offset]) {
                    matched = false
                    break
                }
            }
            if (matched) return true
        }
        return false
    }

    private data class TokenMatch(
        val entry: BrandEntry,
        val aliasLength: Int,
        val isPrefix: Boolean,
    )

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
        val pool =
            if (roleFilter == null) {
                BrandCatalog.entries
            } else {
                BrandCatalog.entries.filter { it.role == roleFilter }
            }
        if (q.isEmpty()) return pool
        return pool.filter { entry ->
            normalize(entry.displayName).contains(q) ||
                entry.exactAliases.any { normalize(it).contains(q) } ||
                entry.id.contains(q)
        }
    }
}
