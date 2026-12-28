package com.subdebt.nativeapp.brands

enum class BrandRole(
    val label: String,
) {
    ISSUER("Issuer"),
    PRODUCT("Product"),
    NETWORK("Network"),
    SERVICE("Service"),
    GENERIC("Generic"),
}

enum class BrandReviewStatus {
    VERIFIED_OFFICIAL,
    MAPPING_ONLY_FIX,
    UNRESOLVED_PENDING_PRESS_KIT,
    INTENTIONAL_GENERIC,
}

data class BrandEntry(
    val id: String,
    val role: BrandRole,
    val displayName: String,
    val monogram: String,
    val parentIssuerId: String? = null,
    val exactAliases: Set<String> = emptySet(),
    val legacyKeys: Set<String> = emptySet(),
    val badgeBgHex: Long,
    val badgeFgHex: Long = 0xFFFFFFFFL,
    val drawableRes: Int? = null,
    val reviewStatus: BrandReviewStatus,
    val sourceRef: String,
)

object BrandCatalog {
    const val CATALOG_VERSION = "1.0.0"

    val entries: List<BrandEntry> =
        bankAndNetworkBrandEntries + serviceAndGenericBrandEntries

    val byId: Map<String, BrandEntry> = entries.associateBy { it.id }
}
