package com.subdebt.nativeapp.brands

import com.subdebt.nativeapp.R

enum class BrandRole(val label: String) {
    ISSUER("Issuer"),
    PRODUCT("Product"),
    NETWORK("Network"),
    SERVICE("Service"),
    GENERIC("Generic")
}

enum class BrandReviewStatus {
    VERIFIED_OFFICIAL,
    MAPPING_ONLY_FIX,
    UNRESOLVED_PENDING_PRESS_KIT,
    INTENTIONAL_GENERIC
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
    val sourceRef: String
)

object BrandCatalog {
    const val CATALOG_VERSION = "1.0.0"

    val entries: List<BrandEntry> = listOf(
        BrandEntry("bank_jk", BrandRole.ISSUER, "J&K Bank", "J&K", exactAliases = setOf("j&k bank", "jammu and kashmir bank", "jammu & kashmir bank", "j and k bank"), legacyKeys = setOf("jk_bank"), badgeBgHex = 0xFF007BC3, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_sbi", BrandRole.ISSUER, "State Bank of India", "SBI", exactAliases = setOf("sbi", "state bank of india"), legacyKeys = setOf("sbi"), badgeBgHex = 0xFF0C2340, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("issuer_sbi_card", BrandRole.ISSUER, "SBI Card", "SBIC", parentIssuerId = "bank_sbi", exactAliases = setOf("sbi card", "sbi cards", "sbi credit card"), badgeBgHex = 0xFF006CB7, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://www.sbicard.com/"),
        BrandEntry("bank_hdfc", BrandRole.ISSUER, "HDFC Bank", "HDFC", exactAliases = setOf("hdfc", "hdfc bank"), legacyKeys = setOf("hdfc"), badgeBgHex = 0xFF004C8F, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_icici", BrandRole.ISSUER, "ICICI Bank", "ICIC", exactAliases = setOf("icici", "icici bank"), legacyKeys = setOf("icici"), badgeBgHex = 0xFF8B1C24, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_kotak", BrandRole.ISSUER, "Kotak Mahindra Bank", "KOT", exactAliases = setOf("kotak", "kotak mahindra", "kotak mahindra bank"), legacyKeys = setOf("kotak"), badgeBgHex = 0xFF0C346B, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("prod_kotak_811", BrandRole.PRODUCT, "Kotak 811", "811", parentIssuerId = "bank_kotak", exactAliases = setOf("kotak 811", "kotak811"), badgeBgHex = 0xFFED1C24, reviewStatus = BrandReviewStatus.MAPPING_ONLY_FIX, sourceRef = "https://www.kotak.com/en/personal-banking/accounts/savings-account/811-zero-balance-digital-savings-account.html"),
        BrandEntry("bank_axis", BrandRole.ISSUER, "Axis Bank", "AXIS", exactAliases = setOf("axis", "axis bank"), legacyKeys = setOf("axis"), badgeBgHex = 0xFF861F41, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_pnb", BrandRole.ISSUER, "Punjab National Bank", "PNB", exactAliases = setOf("pnb", "punjab national bank"), legacyKeys = setOf("pnb"), badgeBgHex = 0xFF781123, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_bob", BrandRole.ISSUER, "Bank of Baroda", "BOB", exactAliases = setOf("bob", "bank of baroda"), legacyKeys = setOf("bob"), badgeBgHex = 0xFFF26522, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_canara", BrandRole.ISSUER, "Canara Bank", "CNRB", exactAliases = setOf("canara", "canara bank"), legacyKeys = setOf("canara"), badgeBgHex = 0xFF0072BB, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_union", BrandRole.ISSUER, "Union Bank of India", "UBOI", exactAliases = setOf("union bank", "union bank of india"), legacyKeys = setOf("union"), badgeBgHex = 0xFF0054A6, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_indusind", BrandRole.ISSUER, "IndusInd Bank", "IND", exactAliases = setOf("indusind", "indusind bank"), legacyKeys = setOf("indusind"), badgeBgHex = 0xFF841829, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_yes", BrandRole.ISSUER, "Yes Bank", "YES", exactAliases = setOf("yes bank"), legacyKeys = setOf("yes"), badgeBgHex = 0xFF0B4EA2, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_federal", BrandRole.ISSUER, "Federal Bank", "FED", exactAliases = setOf("federal bank"), legacyKeys = setOf("federal"), badgeBgHex = 0xFF003580, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_idfc", BrandRole.ISSUER, "IDFC FIRST Bank", "IDFC", exactAliases = setOf("idfc first", "idfc first bank", "idfc bank"), legacyKeys = setOf("idfc"), badgeBgHex = 0xFF9E1B32, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_ippb", BrandRole.ISSUER, "India Post Payments Bank", "IPPB", exactAliases = setOf("ippb", "india post payments bank"), legacyKeys = setOf("ippb"), badgeBgHex = 0xFFD92429, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_slice_sfb", BrandRole.ISSUER, "slice Small Finance Bank", "SLCE", exactAliases = setOf("slice small finance bank", "slice bank", "slice sfb"), legacyKeys = setOf("slice"), badgeBgHex = 0xFF8B19E6, reviewStatus = BrandReviewStatus.MAPPING_ONLY_FIX, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_airtel_pb", BrandRole.ISSUER, "Airtel Payments Bank", "APB", exactAliases = setOf("airtel payments bank"), legacyKeys = setOf("airtel"), badgeBgHex = 0xFFE40000, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("bank_paytm_pb", BrandRole.ISSUER, "Paytm Payments Bank", "PPBL", exactAliases = setOf("paytm payments bank"), legacyKeys = setOf("paytm"), badgeBgHex = 0xFF002970, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/praveenpuglia/indian-banks"),
        BrandEntry("net_visa", BrandRole.NETWORK, "Visa", "VISA", exactAliases = setOf("visa"), badgeBgHex = 0xFF1A1F71, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://corporate.visa.com/en/about-visa/brand.html"),
        BrandEntry("net_mastercard", BrandRole.NETWORK, "Mastercard", "MC", exactAliases = setOf("mastercard", "master card"), badgeBgHex = 0xFF111827, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://www.mastercard.com/brandcenter/us/en/download-artwork.html"),
        BrandEntry("net_rupay", BrandRole.NETWORK, "RuPay", "RuPy", exactAliases = setOf("rupay", "ru pay"), badgeBgHex = 0xFF097969, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://www.npci.org.in/what-we-do/rupay/product-overview"),
        BrandEntry("net_amex", BrandRole.NETWORK, "American Express", "AMEX", exactAliases = setOf("american express", "amex"), badgeBgHex = 0xFF006FCF, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://www.americanexpress.com/"),
        BrandEntry("svc_netflix", BrandRole.SERVICE, "Netflix", "N", exactAliases = setOf("netflix"), legacyKeys = setOf("netflix"), badgeBgHex = 0xFFE50914, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("svc_spotify", BrandRole.SERVICE, "Spotify", "SP", exactAliases = setOf("spotify", "spotify duo", "spotify family"), legacyKeys = setOf("spotify"), badgeBgHex = 0xFF1DB954, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("svc_youtube", BrandRole.SERVICE, "YouTube", "YT", exactAliases = setOf("youtube"), legacyKeys = setOf("youtube"), badgeBgHex = 0xFFFF0000, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("prod_youtube_premium", BrandRole.PRODUCT, "YouTube Premium", "YT+", parentIssuerId = "svc_youtube", exactAliases = setOf("youtube premium"), badgeBgHex = 0xFFCC0000, reviewStatus = BrandReviewStatus.MAPPING_ONLY_FIX, sourceRef = "https://www.youtube.com/premium"),
        BrandEntry("svc_chatgpt", BrandRole.SERVICE, "ChatGPT", "GPT", exactAliases = setOf("chatgpt"), legacyKeys = setOf("chatgpt"), badgeBgHex = 0xFF10A37F, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://openai.com/brand/"),
        BrandEntry("prod_chatgpt_plus", BrandRole.PRODUCT, "ChatGPT Plus", "GPT+", parentIssuerId = "svc_chatgpt", exactAliases = setOf("chatgpt plus"), badgeBgHex = 0xFF0E8E6E, reviewStatus = BrandReviewStatus.MAPPING_ONLY_FIX, sourceRef = "https://openai.com/brand/"),
        BrandEntry("svc_claude", BrandRole.SERVICE, "Claude", "CL", exactAliases = setOf("claude", "claude pro"), legacyKeys = setOf("claude"), badgeBgHex = 0xFFD97757, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("svc_figma", BrandRole.SERVICE, "Figma", "FG", exactAliases = setOf("figma"), legacyKeys = setOf("figma"), badgeBgHex = 0xFF1E1E1E, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("svc_adobe", BrandRole.SERVICE, "Adobe", "Ad", exactAliases = setOf("adobe", "adobe creative cloud"), legacyKeys = setOf("adobe"), badgeBgHex = 0xFFFA0F00, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("svc_apple_music", BrandRole.SERVICE, "Apple Music", "AM", exactAliases = setOf("apple music"), legacyKeys = setOf("applemusic"), badgeBgHex = 0xFFFA243C, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("svc_github", BrandRole.SERVICE, "GitHub", "GH", exactAliases = setOf("github", "github pro", "github copilot"), legacyKeys = setOf("github"), badgeBgHex = 0xFF24292F, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/logos"),
        BrandEntry("prod_google_one", BrandRole.PRODUCT, "Google One", "G1", exactAliases = setOf("google one"), legacyKeys = setOf("googleone"), badgeBgHex = 0xFF4285F4, reviewStatus = BrandReviewStatus.MAPPING_ONLY_FIX, sourceRef = "https://one.google.com/"),
        BrandEntry("svc_microsoft", BrandRole.SERVICE, "Microsoft", "MS", exactAliases = setOf("microsoft", "microsoft 365"), legacyKeys = setOf("microsoft"), badgeBgHex = 0xFF0078D4, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("svc_amazon", BrandRole.SERVICE, "Amazon", "az", exactAliases = setOf("amazon"), legacyKeys = setOf("amazon"), badgeBgHex = 0xFF232F3E, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("prod_amazon_prime", BrandRole.PRODUCT, "Amazon Prime", "PR", parentIssuerId = "svc_amazon", exactAliases = setOf("amazon prime", "prime video"), badgeBgHex = 0xFF00A8E1, reviewStatus = BrandReviewStatus.MAPPING_ONLY_FIX, sourceRef = "https://www.primevideo.com/"),
        BrandEntry("svc_disney", BrandRole.SERVICE, "Disney+", "D+", exactAliases = setOf("disney", "disney+", "jiohotstar"), legacyKeys = setOf("disney"), badgeBgHex = 0xFF113CCF, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("svc_notion", BrandRole.SERVICE, "Notion", "N", exactAliases = setOf("notion"), legacyKeys = setOf("notion"), badgeBgHex = 0xFF191919, reviewStatus = BrandReviewStatus.UNRESOLVED_PENDING_PRESS_KIT, sourceRef = "https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md"),
        BrandEntry("svc_telegram_official", BrandRole.SERVICE, "SubDebt Manager", "TG", exactAliases = setOf("telegram", "subdebt manager"), badgeBgHex = 0xFF229ED9, drawableRes = R.drawable.ic_brand_telegram, reviewStatus = BrandReviewStatus.VERIFIED_OFFICIAL, sourceRef = "https://core.telegram.org/api/links"),
        BrandEntry("generic_cash", BrandRole.GENERIC, "Cash", "₹", badgeBgHex = 0xFF334155, reviewStatus = BrandReviewStatus.INTENTIONAL_GENERIC, sourceRef = "subdebt_internal_generic"),
        BrandEntry("generic_bank", BrandRole.GENERIC, "Bank Account", "BK", badgeBgHex = 0xFF475569, reviewStatus = BrandReviewStatus.INTENTIONAL_GENERIC, sourceRef = "subdebt_internal_generic"),
        BrandEntry("generic_wallet", BrandRole.GENERIC, "Digital Wallet", "WL", badgeBgHex = 0xFF3B4252, reviewStatus = BrandReviewStatus.INTENTIONAL_GENERIC, sourceRef = "subdebt_internal_generic"),
        BrandEntry("generic_card", BrandRole.GENERIC, "Card", "CD", badgeBgHex = 0xFF374151, reviewStatus = BrandReviewStatus.INTENTIONAL_GENERIC, sourceRef = "subdebt_internal_generic"),
        BrandEntry("generic_plan", BrandRole.GENERIC, "Subscription / Bill", "PL", badgeBgHex = 0xFF3F3F46, reviewStatus = BrandReviewStatus.INTENTIONAL_GENERIC, sourceRef = "subdebt_internal_generic")
    )

    val byId: Map<String, BrandEntry> = entries.associateBy { it.id }
}
