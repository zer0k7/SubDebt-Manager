package com.subdebt.nativeapp

import com.subdebt.nativeapp.brands.AccountIdentity
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountPresentationTest {
    @Test
    fun providerSearchSeparatesBankProductsFromSubscriptionsAndNetworks() {
        assertTrue(AccountIdentity.providers("YouTube Premium").isEmpty())
        assertTrue(AccountIdentity.providers("Visa").isEmpty())
        val product = AccountIdentity.providers("Kotak 811").single { it.id == "prod_kotak_811" }
        assertEquals("Kotak 811 · Issued by Kotak Mahindra Bank", AccountIdentity.description(product))
        assertEquals("generic_bank", AccountIdentity.resolve(DomainAccountType.BANK, "YouTube Premium", null).id)
    }

    @Test
    fun manualChoiceSurvivesAnAccountRenameAndOnlyTheSuffixIsShown() {
        val type = DomainAccountType.SAVINGS
        assertEquals("bank_sbi", AccountIdentity.resolve(type, "HDFC Bank", "bank_sbi").id)
        assertEquals("generic_bank", AccountIdentity.resolve(type, "SBI", "generic_bank").id)
        assertEquals("generic_wallet", AccountIdentity.resolve(DomainAccountType.WALLET, "Unknown provider", null).id)
        assertEquals("4920", AccountIdentity.mask("0123-4567-4920"))
    }

    @Test
    fun negativeBalancesKeepEveryMinorUnitAtTheSignedLimit() {
        assertEquals("-₹92,23,37,20,36,85,47,758.08", DisplayFormatters.formatMinorDisplay(Long.MIN_VALUE, "INR"))
        assertEquals("-¥9,223,372,036,854,775,808", DisplayFormatters.formatMinorDisplay(Long.MIN_VALUE, "JPY"))
        assertEquals("-₹0.01", DisplayFormatters.formatMinorDisplay(-1L, "INR"))
        assertEquals("₹9,750", DisplayFormatters.formatMinorDisplay(975_000L, "INR"))
    }
}
