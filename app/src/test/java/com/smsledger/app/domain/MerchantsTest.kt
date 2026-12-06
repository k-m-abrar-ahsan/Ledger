package com.smsledger.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantsTest {
    @Test fun `normaliser groups variants of the same shop`() {
        listOf("SAMPLE FOODS DHAKA ", "SAMPLE FOODS >DHAKA", "Sample Foods DHA", "SAMPLE FOODS LIMITED").forEach {
            assertEquals(it, "SAMPLE FOODS", MerchantNormalizer.normalize(it))
        }
    }

    @Test fun `normaliser drops store codes and truncation leftovers but keeps meaningful numbers`() {
        assertEquals("FRIED CHICKEN BRANCH", MerchantNormalizer.normalize("FRIED CHICKEN BRANCH 426 >"))
        assertEquals("CORNER RESORT", MerchantNormalizer.normalize("CORNER RESORT L"))
        assertEquals("4 SEASONS RESORT", MerchantNormalizer.normalize("4 SEASONS RESORT L"))
        assertEquals("EBL SAMPLE BR", MerchantNormalizer.normalize("EBL SAMPLE BR. ."))
        assertNull(MerchantNormalizer.normalize("  "))
        assertNull(MerchantNormalizer.normalize(null))
    }

    @Test fun `catalog maps common Bangladeshi merchants to categories`() {
        assertEquals(CategoryKeys.FOOD, MerchantCatalog.categoryFor("SAMPLE FOODS"))
        assertEquals(CategoryKeys.FOOD, MerchantCatalog.categoryFor("KFC BANANI"))
        assertEquals(CategoryKeys.HEALTH, MerchantCatalog.categoryFor("CITY PHARMACY"))
        assertEquals(CategoryKeys.GROCERIES, MerchantCatalog.categoryFor("UNIMART GULSHAN"))
        assertEquals(CategoryKeys.GROCERIES, MerchantCatalog.categoryFor("DAILY SHOPPING"))
        assertEquals(CategoryKeys.TRAVEL, MerchantCatalog.categoryFor("4 SEASONS RESORT"))
        assertEquals(CategoryKeys.SUBSCRIPTIONS, MerchantCatalog.categoryFor("NETFLIX COM"))
        assertEquals(CategoryKeys.BILLS, MerchantCatalog.categoryFor("DESCO PREPAID"))
    }

    @Test fun `savings and investment products go to savings`() {
        listOf("DPS INSTALLMENT", "FDR OPENING", "SANCHAYAPATRA PURCHASE", "SAMPLE MUTUAL FUND", "SAMPLE SECURITIES LTD").forEach {
            assertEquals(it, CategoryKeys.SAVINGS, MerchantCatalog.categoryFor(MerchantNormalizer.normalize(it)))
        }
    }

    @Test fun `catalog matches whole words only and skips gateways`() {
        assertNull(MerchantCatalog.categoryFor("SEAFOODIE"))
        assertNull(MerchantCatalog.categoryFor("BANGLA QR PAYMENT"))
        assertTrue(MerchantCatalog.isGateway("BANGLA QR PAYMENT"))
        assertNull(MerchantCatalog.categoryFor(null))
    }
}
