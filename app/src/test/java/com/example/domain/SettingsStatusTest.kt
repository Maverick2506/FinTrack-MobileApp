package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStatusTest {

    @Test
    fun morningSummary_onAndOff() {
        val on = SettingsStatus.morningSummary(enabled = true)
        assertEquals("Around 8 am, with your week on Sundays", on.text)
        assertFalse(on.isWarning)

        val off = SettingsStatus.morningSummary(enabled = false)
        assertEquals("Off", off.text)
        assertFalse(off.isWarning)
    }

    @Test
    fun paymentPrompts_off_onWithApps_waiting_andProblems() {
        val off = SettingsStatus.paymentPrompts(
            enabled = false,
            notificationAccessEnabled = false,
            hasNotificationPermission = false,
            enabledAppCount = 3,
            pendingCount = 2
        )
        assertEquals("Off", off.text)
        assertFalse(off.isWarning)

        val oneApp = SettingsStatus.paymentPrompts(
            enabled = true,
            notificationAccessEnabled = true,
            hasNotificationPermission = true,
            enabledAppCount = 1,
            pendingCount = 0
        )
        assertEquals("On, 1 app", oneApp.text)
        assertFalse(oneApp.isWarning)

        val threeApps = SettingsStatus.paymentPrompts(
            enabled = true,
            notificationAccessEnabled = true,
            hasNotificationPermission = true,
            enabledAppCount = 3,
            pendingCount = 0
        )
        assertEquals("On, 3 apps", threeApps.text)
        assertFalse(threeApps.isWarning)

        val waiting = SettingsStatus.paymentPrompts(
            enabled = true,
            notificationAccessEnabled = true,
            hasNotificationPermission = true,
            enabledAppCount = 3,
            pendingCount = 2
        )
        assertEquals("On, 2 waiting", waiting.text)
        assertFalse(waiting.isWarning)

        val missingAccess = SettingsStatus.paymentPrompts(
            enabled = true,
            notificationAccessEnabled = false,
            hasNotificationPermission = true,
            enabledAppCount = 3,
            pendingCount = 0
        )
        assertEquals("Needs notification access", missingAccess.text)
        assertTrue(missingAccess.isWarning)

        val missingPermission = SettingsStatus.paymentPrompts(
            enabled = true,
            notificationAccessEnabled = true,
            hasNotificationPermission = false,
            enabledAppCount = 3,
            pendingCount = 0
        )
        assertEquals("Notifications are blocked", missingPermission.text)
        assertTrue(missingPermission.isWarning)
    }

    @Test
    fun forecastAndPay_automaticAndChosenPay() {
        val auto = SettingsStatus.forecastAndPay(
            forecastBuffer = 150.0,
            selectedPayLabel = null
        )
        assertEquals("Cushion $150.00, pay detected automatically", auto.text)
        assertFalse(auto.isWarning)

        val blankAuto = SettingsStatus.forecastAndPay(
            forecastBuffer = 150.0,
            selectedPayLabel = "   "
        )
        assertEquals("Cushion $150.00, pay detected automatically", blankAuto.text)

        val chosen = SettingsStatus.forecastAndPay(
            forecastBuffer = 150.0,
            selectedPayLabel = "Employer Payroll"
        )
        assertEquals("Cushion $150.00, pay: Employer Payroll", chosen.text)
        assertFalse(chosen.isWarning)
    }

    @Test
    fun widget_hiddenAndShown() {
        val hidden = SettingsStatus.widget(hideAmounts = true)
        assertEquals("Amounts hidden", hidden.text)
        assertFalse(hidden.isWarning)

        val shown = SettingsStatus.widget(hideAmounts = false)
        assertEquals("Amounts shown", shown.text)
        assertFalse(shown.isWarning)
    }

    @Test
    fun appLock_off_timeouts_andNoScreenLock() {
        val off = SettingsStatus.appLock(
            enabled = false,
            availability = AppLockAvailability.READY,
            relockTimeoutSeconds = 30
        )
        assertEquals("Off", off.text)
        assertFalse(off.isWarning)

        val immediately = SettingsStatus.appLock(
            enabled = true,
            availability = AppLockAvailability.READY,
            relockTimeoutSeconds = 0
        )
        assertEquals("On, locks immediately", immediately.text)
        assertFalse(immediately.isWarning)

        val thirtySeconds = SettingsStatus.appLock(
            enabled = true,
            availability = AppLockAvailability.READY,
            relockTimeoutSeconds = 30
        )
        assertEquals("On, locks after 30 seconds", thirtySeconds.text)
        assertFalse(thirtySeconds.isWarning)

        val twoMinutes = SettingsStatus.appLock(
            enabled = true,
            availability = AppLockAvailability.READY,
            relockTimeoutSeconds = 120
        )
        assertEquals("On, locks after 2 minutes", twoMinutes.text)
        assertFalse(twoMinutes.isWarning)

        val noneEnrolled = SettingsStatus.appLock(
            enabled = true,
            availability = AppLockAvailability.NONE_ENROLLED,
            relockTimeoutSeconds = 30
        )
        assertEquals("No screen lock set up", noneEnrolled.text)
        assertTrue(noneEnrolled.isWarning)

        val noHardware = SettingsStatus.appLock(
            enabled = false,
            availability = AppLockAvailability.NO_HARDWARE,
            relockTimeoutSeconds = 30
        )
        assertEquals("Unavailable on this device", noHardware.text)
        assertFalse(noHardware.isWarning)
    }

    @Test
    fun theme_returnsDisplayName() {
        val status = SettingsStatus.theme("Wealthsimple Noir")
        assertEquals("Wealthsimple Noir", status.text)
        assertFalse(status.isWarning)
    }

    @Test
    fun aiUsage_notLoaded_andLoadedCounts() {
        val notLoaded = SettingsStatus.aiUsage(used = null, limit = null)
        assertEquals("Not loaded yet", notLoaded.text)
        assertFalse(notLoaded.isWarning)

        val zeroOfHundred = SettingsStatus.aiUsage(used = 0, limit = 100)
        assertEquals("0 of 100 calls today", zeroOfHundred.text)
        assertFalse(zeroOfHundred.isWarning)

        val usedOfCap = SettingsStatus.aiUsage(used = 12, limit = 50)
        assertEquals("12 of 50 calls today", usedOfCap.text)
        assertFalse(usedOfCap.isWarning)
    }

    @Test
    fun accountAndSync_connected_syncing_offline_andErrors() {
        val connected = SettingsStatus.accountAndSync(
            isConnected = true,
            isOfflineMode = false,
            isSyncing = false,
            syncError = null,
            authError = null
        )
        assertEquals("Connected", connected.text)
        assertFalse(connected.isWarning)

        val syncing = SettingsStatus.accountAndSync(
            isConnected = true,
            isOfflineMode = false,
            isSyncing = true,
            syncError = null,
            authError = null
        )
        assertEquals("Syncing...", syncing.text)
        assertFalse(syncing.isWarning)

        val syncFailed = SettingsStatus.accountAndSync(
            isConnected = true,
            isOfflineMode = false,
            isSyncing = false,
            syncError = "Server unreachable",
            authError = null
        )
        assertEquals("Sync failed: Server unreachable", syncFailed.text)
        assertTrue(syncFailed.isWarning)

        val offline = SettingsStatus.accountAndSync(
            isConnected = false,
            isOfflineMode = true,
            isSyncing = false,
            syncError = null,
            authError = null
        )
        assertEquals("Offline (local only)", offline.text)
        assertTrue(offline.isWarning)

        val signedOut = SettingsStatus.accountAndSync(
            isConnected = false,
            isOfflineMode = false,
            isSyncing = false,
            syncError = null,
            authError = null
        )
        assertEquals("Not signed in", signedOut.text)
        assertTrue(signedOut.isWarning)

        val authErr = SettingsStatus.accountAndSync(
            isConnected = false,
            isOfflineMode = false,
            isSyncing = false,
            syncError = null,
            authError = "Session expired"
        )
        assertEquals("Session expired", authErr.text)
        assertTrue(authErr.isWarning)
    }

    @Test
    fun defaultExpandedSections_allClosedWhenHealthy_opensProblemsByDefault() {
        val healthyPrompts = SettingsStatus.paymentPrompts(
            enabled = true,
            notificationAccessEnabled = true,
            hasNotificationPermission = true,
            enabledAppCount = 2,
            pendingCount = 0
        )
        val healthyLock = SettingsStatus.appLock(
            enabled = true,
            availability = AppLockAvailability.READY,
            relockTimeoutSeconds = 30
        )
        val healthySync = SettingsStatus.accountAndSync(
            isConnected = true,
            isOfflineMode = false,
            isSyncing = false,
            syncError = null,
            authError = null
        )

        assertEquals(
            emptySet<SettingsSectionId>(),
            SettingsStatus.defaultExpandedSections(healthyPrompts, healthyLock, healthySync)
        )

        val brokenPrompts = SettingsStatus.paymentPrompts(
            enabled = true,
            notificationAccessEnabled = false,
            hasNotificationPermission = true,
            enabledAppCount = 2,
            pendingCount = 0
        )
        val brokenLock = SettingsStatus.appLock(
            enabled = true,
            availability = AppLockAvailability.NONE_ENROLLED,
            relockTimeoutSeconds = 30
        )
        val brokenSync = SettingsStatus.accountAndSync(
            isConnected = true,
            isOfflineMode = false,
            isSyncing = false,
            syncError = "Timed out",
            authError = null
        )

        assertEquals(
            setOf(SettingsSectionId.PAYMENT_PROMPTS),
            SettingsStatus.defaultExpandedSections(brokenPrompts, healthyLock, healthySync)
        )
        assertEquals(
            setOf(SettingsSectionId.APP_LOCK),
            SettingsStatus.defaultExpandedSections(healthyPrompts, brokenLock, healthySync)
        )
        assertEquals(
            setOf(SettingsSectionId.ACCOUNT_AND_SYNC),
            SettingsStatus.defaultExpandedSections(healthyPrompts, healthyLock, brokenSync)
        )
        assertEquals(
            setOf(
                SettingsSectionId.PAYMENT_PROMPTS,
                SettingsSectionId.APP_LOCK,
                SettingsSectionId.ACCOUNT_AND_SYNC
            ),
            SettingsStatus.defaultExpandedSections(brokenPrompts, brokenLock, brokenSync)
        )
    }
}
