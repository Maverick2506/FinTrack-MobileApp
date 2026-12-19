package com.example.data

import com.example.domain.PaymentNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObservedAppsEngineTest {

    private val baseTime = 1_766_100_000_000L
    private val oneHourMs = ObservedAppsEngine.MIN_UPDATE_INTERVAL_MS

    @Test
    fun loadsVersion21JsonKeepingEnabledAppsPromptsCardChoicesSettingAndLegacyObservedApps() {
        val v21Json = """
            {
              "enabled": true,
              "enabledPackages": [
                "com.google.android.apps.walletnfcrel",
                "com.samsung.android.spay",
                "com.td.banking"
              ],
              "observedPackages": [
                "com.whatsapp",
                "com.td.banking",
                "com.rbc.mobile"
              ],
              "items": [
                {
                  "id": "prompt-v21-1",
                  "sourcePackage": "com.google.android.apps.walletnfcrel",
                  "notificationKey": "0|wallet|1",
                  "arrivedAtMillis": $baseTime,
                  "amount": 12.34,
                  "merchant": "COFFEE SHOP INC",
                  "cardHint": "American Express Cobalt •••• 1234",
                  "cardLast4": "1234",
                  "rawText": "COFFEE SHOP INC\n$12.34 with American Express Cobalt® Card ••1234",
                  "isIncomplete": false,
                  "status": "PENDING"
                }
              ],
              "cardMappings": {
                "last4:1234": "card-amex-cobalt",
                "name:amex cobalt": "card-amex-cobalt"
              }
            }
        """.trimIndent()

        val loaded = PaymentPromptStore.decodePersistedState(v21Json, nowMillis = baseTime + 1_000L)

        assertTrue(loaded.enabled)
        assertEquals(
            setOf(
                PaymentNotificationParser.PKG_GOOGLE_WALLET,
                PaymentNotificationParser.PKG_SAMSUNG_PAY,
                "com.td.banking"
            ),
            loaded.enabledPackages
        )
        assertEquals(1, loaded.pendingItems.size)
        assertEquals("prompt-v21-1", loaded.pendingItems.single().id)
        assertEquals("COFFEE SHOP INC", loaded.pendingItems.single().merchant)
        assertEquals("card-amex-cobalt", loaded.cardMappings["last4:1234"])
        assertEquals("card-amex-cobalt", loaded.cardMappings["name:amex cobalt"])
        assertEquals(
            setOf("com.whatsapp", "com.td.banking", "com.rbc.mobile"),
            loaded.observedPackages
        )
        assertTrue(loaded.observedApps.all { it.lastSeenMillis == 0L })

        // Verify v22 round-trip preserves timestamps as well
        val withTimestamps = loaded.copy(
            observedApps = listOf(
                ObservedAppRecord("com.rbc.mobile", baseTime + 5_000L),
                ObservedAppRecord("com.whatsapp", baseTime + 1_000L)
            )
        )
        val encoded = PaymentPromptStore.encodePersistedState(withTimestamps)
        assertNotNull(encoded)
        val reloaded = PaymentPromptStore.decodePersistedState(encoded, nowMillis = baseTime + 10_000L)
        assertEquals(listOf("com.rbc.mobile", "com.whatsapp"), reloaded.observedApps.map { it.packageName })
        assertEquals(baseTime + 5_000L, reloaded.observedApps.first().lastSeenMillis)
    }

    @Test
    fun mainSectionShowsOnlyWalletsAndTurnedOnAppsAndPickerSortsMostRecentlySeenFirst() {
        val enabled = setOf(
            PaymentNotificationParser.PKG_GOOGLE_WALLET,
            PaymentNotificationParser.PKG_SAMSUNG_PAY,
            "com.td.banking"
        )
        val labels = mapOf(
            "com.td.banking" to "TD Canada",
            "com.rbc.mobile" to "RBC Mobile",
            "com.bmo.mobile" to "BMO Mobile",
            "com.scotiabank.mobile" to "Scotiabank"
        )

        val mainList = ObservedAppsEngine.buildMainSectionPackages(
            enabledPackages = enabled,
            labelResolver = { labels[it] ?: ObservedAppsEngine.defaultDisplayName(it) }
        )
        assertEquals(
            listOf(
                PaymentNotificationParser.PKG_GOOGLE_WALLET,
                PaymentNotificationParser.PKG_SAMSUNG_PAY,
                "com.td.banking"
            ),
            mainList
        )

        val observed = listOf(
            ObservedAppRecord("com.bmo.mobile", baseTime + 1_000L),
            ObservedAppRecord("com.td.banking", baseTime + 9_000L), // already enabled -> excluded from picker
            ObservedAppRecord("com.scotiabank.mobile", baseTime + 5_000L),
            ObservedAppRecord("com.rbc.mobile", baseTime + 3_000L),
            ObservedAppRecord(PaymentNotificationParser.PKG_GOOGLE_WALLET, baseTime + 8_000L) // built-in -> excluded
        )

        val candidates = ObservedAppsEngine.buildAddAppCandidates(
            observedApps = observed,
            enabledPackages = enabled,
            labelResolver = { labels[it] ?: ObservedAppsEngine.defaultDisplayName(it) }
        )

        assertEquals(
            listOf(
                "com.scotiabank.mobile",
                "com.rbc.mobile",
                "com.bmo.mobile",
                PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES
            ),
            candidates.map { it.packageName }
        )
        val gmsCandidate = candidates.last()
        assertTrue(gmsCandidate.isGooglePlayServices)
        assertEquals("Google Play services", gmsCandidate.displayName)
        assertEquals(ObservedAppsEngine.GOOGLE_PLAY_SERVICES_EXPLANATION, gmsCandidate.explanation)

        // When Google Play services IS turned on, it moves to main section and is omitted from picker
        val enabledWithGms = enabled + PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES
        val candidatesWhenGmsOn = ObservedAppsEngine.buildAddAppCandidates(
            observedApps = observed,
            enabledPackages = enabledWithGms,
            labelResolver = { labels[it] ?: ObservedAppsEngine.defaultDisplayName(it) }
        )
        assertFalse(candidatesWhenGmsOn.any { it.packageName == PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES })
        assertTrue(
            ObservedAppsEngine.buildMainSectionPackages(enabledWithGms)
                .contains(PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES)
        )
    }

    @Test
    fun searchMatchesAppNameOrPackageNameAndReturnsEmptyWhenNothingMatches() {
        val candidates = listOf(
            PaymentPromptAppCandidate("com.scotiabank.mobile", "Scotiabank", baseTime + 5_000L),
            PaymentPromptAppCandidate("com.rbc.mobile", "Royal Bank", baseTime + 3_000L),
            PaymentPromptAppCandidate(
                PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES,
                "Google Play services",
                -1L,
                isGooglePlayServices = true,
                explanation = ObservedAppsEngine.GOOGLE_PLAY_SERVICES_EXPLANATION
            )
        )

        // Match by app display name (case-insensitive)
        val byName = ObservedAppsEngine.filterCandidates(candidates, "royal")
        assertEquals(listOf("com.rbc.mobile"), byName.map { it.packageName })

        // Match by package name (case-insensitive)
        val byPkg = ObservedAppsEngine.filterCandidates(candidates, "GMS")
        assertEquals(listOf(PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES), byPkg.map { it.packageName })

        // Match multiple preserves recent-first order
        val multi = ObservedAppsEngine.filterCandidates(candidates, "mobile")
        assertEquals(listOf("com.scotiabank.mobile", "com.rbc.mobile"), multi.map { it.packageName })

        // No match
        val none = ObservedAppsEngine.filterCandidates(candidates, "nonexistentbank")
        assertTrue(none.isEmpty())
    }

    @Test
    fun hundredAppLimitDropsOldestDisabledAppAndNeverDropsEnabledApps() {
        val enabledPackages = setOf(
            "com.bank.enabled.oldest1",
            "com.bank.enabled.oldest2"
        )
        val initial = buildList {
            // Make the enabled apps the two OLDEST entries
            add(ObservedAppRecord("com.bank.enabled.oldest1", baseTime + 1L))
            add(ObservedAppRecord("com.bank.enabled.oldest2", baseTime + 2L))
            // Add 98 disabled apps (total 100)
            for (i in 1..98) {
                add(ObservedAppRecord("com.disabled.app$i", baseTime + 100L + i))
            }
        }
        assertEquals(100, initial.size)

        // Add a 101st app (brand new, disabled)
        val result = ObservedAppsEngine.recordObserved(
            existingApps = initial,
            enabledPackages = enabledPackages,
            packageName = "com.disabled.newest",
            nowMillis = baseTime + 10_000L
        )

        assertTrue(result.shouldPersist)
        assertEquals(100, result.updatedApps.size)

        val keptPackages = result.updatedApps.map { it.packageName }.toSet()
        // Both enabled apps MUST still be kept despite being the oldest!
        assertTrue("com.bank.enabled.oldest1" in keptPackages)
        assertTrue("com.bank.enabled.oldest2" in keptPackages)
        // Newest disabled app MUST be kept
        assertTrue("com.disabled.newest" in keptPackages)
        // Oldest disabled app (app1) MUST be dropped
        assertFalse("com.disabled.app1" in keptPackages)
        assertTrue("com.disabled.app2" in keptPackages)
    }

    @Test
    fun hourlyThrottleAvoidsWritingOnRepeatNotificationsWithinOneHour() {
        val first = ObservedAppsEngine.recordObserved(
            existingApps = emptyList(),
            enabledPackages = emptySet(),
            packageName = "com.whatsapp",
            nowMillis = baseTime
        )
        assertTrue(first.shouldPersist)
        assertEquals(baseTime, first.updatedApps.single().lastSeenMillis)

        // Repeat notification 10 minutes later -> must NOT persist
        val tenMinLater = ObservedAppsEngine.recordObserved(
            existingApps = first.updatedApps,
            enabledPackages = emptySet(),
            packageName = "com.whatsapp",
            nowMillis = baseTime + 10L * 60L * 1000L
        )
        assertFalse(tenMinLater.shouldPersist)
        assertEquals(baseTime, tenMinLater.updatedApps.single().lastSeenMillis)

        // Repeat notification 59m 59s later -> still must NOT persist
        val almostOneHour = ObservedAppsEngine.recordObserved(
            existingApps = first.updatedApps,
            enabledPackages = emptySet(),
            packageName = "com.whatsapp",
            nowMillis = baseTime + oneHourMs - 1_000L
        )
        assertFalse(almostOneHour.shouldPersist)

        // Notification at exactly 1 hour -> persists and updates timestamp
        val atOneHour = ObservedAppsEngine.recordObserved(
            existingApps = first.updatedApps,
            enabledPackages = emptySet(),
            packageName = "com.whatsapp",
            nowMillis = baseTime + oneHourMs
        )
        assertTrue(atOneHour.shouldPersist)
        assertEquals(baseTime + oneHourMs, atOneHour.updatedApps.single().lastSeenMillis)

        // Migrated v21 entry (lastSeenMillis = 0L) updates immediately on first notification
        val migrated = listOf(ObservedAppRecord("com.legacy.app", 0L))
        val firstRealSeen = ObservedAppsEngine.recordObserved(
            existingApps = migrated,
            enabledPackages = emptySet(),
            packageName = "com.legacy.app",
            nowMillis = baseTime
        )
        assertTrue(firstRealSeen.shouldPersist)
        assertEquals(baseTime, firstRealSeen.updatedApps.single().lastSeenMillis)
    }

    @Test
    fun clearListRemovesTurnedOffSeenAppsWithoutChangingEnabledAppsPromptsOrCardChoices() {
        val enabledPackages = setOf(
            PaymentNotificationParser.PKG_GOOGLE_WALLET,
            PaymentNotificationParser.PKG_SAMSUNG_PAY,
            "com.td.banking"
        )
        val prompt = PendingPaymentPrompt(
            id = "pending-keep-1",
            sourcePackage = PaymentNotificationParser.PKG_GOOGLE_WALLET,
            arrivedAtMillis = baseTime,
            amount = 18.50,
            merchant = "Tim Hortons",
            cardHint = "American Express Cobalt •••• 1234",
            cardLast4 = "1234",
            rawText = "Tim Hortons\n$18.50"
        )
        val cardMappings = mapOf(
            "last4:1234" to "card-amex",
            "name:amex cobalt" to "card-amex"
        )
        val before = PaymentPromptStoreSnapshot(
            enabled = true,
            enabledPackages = enabledPackages,
            observedApps = listOf(
                ObservedAppRecord("com.whatsapp", baseTime + 5_000L),
                ObservedAppRecord("com.td.banking", baseTime + 4_000L),
                ObservedAppRecord("com.rbc.mobile", baseTime + 3_000L),
                ObservedAppRecord(PaymentNotificationParser.PKG_GOOGLE_WALLET, baseTime + 2_000L)
            ),
            allItems = listOf(prompt),
            cardMappings = cardMappings
        )

        val after = before.copy(
            observedApps = ObservedAppsEngine.clearDisabled(before.observedApps, before.enabledPackages)
        )

        // Only turned-off seen apps (whatsapp, rbc) were removed
        assertEquals(
            setOf("com.td.banking", PaymentNotificationParser.PKG_GOOGLE_WALLET),
            after.observedPackages
        )
        // Enabled apps, prompts, card choices, and on/off toggle are completely unchanged
        assertEquals(before.enabled, after.enabled)
        assertEquals(before.enabledPackages, after.enabledPackages)
        assertEquals(before.allItems, after.allItems)
        assertEquals(before.pendingItems, after.pendingItems)
        assertEquals(before.cardMappings, after.cardMappings)
    }
}
