package com.alifinance.paymaster

import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.alifinance.paymaster.core.database.entity.AccountType
import com.alifinance.paymaster.core.ui.PmBackground
import com.alifinance.paymaster.core.ui.PmIconCatalog
import com.alifinance.paymaster.core.ui.defaultAccountIcon
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IconCatalogTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun everyKeyHasADrawableThatLoads() {
        assertEquals(205, PmIconCatalog.drawables.size)
        PmIconCatalog.drawables.forEach { (key, res) -> assertNotNull(key, ContextCompat.getDrawable(context, res)) }
    }

    @Test fun pickersOnlyOfferKnownKeys() {
        assertEquals(20, PmIconCatalog.accountKeys.size)
        assertEquals(9, PmIconCatalog.categoryPages.size)
        (PmIconCatalog.accountKeys + PmIconCatalog.categoryPages.flatten()).forEach { assertTrue(it, it in PmIconCatalog.drawables) }
        AccountType.entries.forEach { assertTrue(defaultAccountIcon(it) in PmIconCatalog.drawables) }
    }

    @Test fun seededCategoriesUseKnownIcons() {
        val src = File("src/main/java/com/alifinance/paymaster/data/AppInitializer.kt").readText()
        val keys = Regex("icon = \"(\\w+)\"").findAll(src).map { it.groupValues[1] }.toList()
        assertEquals(12, keys.size)
        keys.forEach { assertTrue(it, it in PmIconCatalog.drawables) }
    }

    @Test fun backgroundsLoadAndOldNamesStillResolve() {
        assertEquals(24, PmBackground.entries.size)
        PmBackground.entries.forEach {
            assertNotNull(it.name, ContextCompat.getDrawable(context, it.image))
            assertNotNull(it.name, ContextCompat.getDrawable(context, it.thumb))
        }
        assertEquals(PmBackground.VIOLET, PmBackground.of("AMETHYST"))
        assertEquals(PmBackground.DARK_2, PmBackground.of("CHARCOAL"))
        assertEquals(PmBackground.GREEN, PmBackground.of(null))
        assertEquals(PmBackground.RADIAL_INDIGO, PmBackground.of("RADIAL_INDIGO"))
    }
}
