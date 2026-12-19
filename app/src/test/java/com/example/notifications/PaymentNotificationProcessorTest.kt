package com.example.notifications

import com.example.domain.NotificationTextFields
import com.example.domain.PaymentNotificationParser
import com.example.domain.PaymentParseOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentNotificationProcessorTest {

    private val postTime = 1_766_012_345_000L

    @Test
    fun featureOffDoesNothingAndNeverReadsText() {
        var observed = false
        var textRead = false
        var parsedCalled = false

        val status = PaymentNotificationProcessor.process(
            meta = IncomingNotificationMeta(
                packageName = PaymentNotificationParser.PKG_GOOGLE_WALLET,
                selfPackageName = "com.aistudio.fintrack.vkmqrx",
                notificationKey = "0|wallet|1",
                postTimeMillis = postTime,
                isOngoing = false,
                isGroupSummary = false
            ),
            enabled = false,
            enabledPackages = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES,
            onObservePackage = { observed = true },
            textProvider = {
                textRead = true
                NotificationTextFields(title = "Tim Hortons", text = "$12.50")
            },
            onParsed = { _, _ -> parsedCalled = true }
        )

        assertEquals(NotificationProcessStatus.DISABLED, status)
        assertFalse(observed)
        assertFalse(textRead)
        assertFalse(parsedCalled)
    }

    @Test
    fun otherAppsTextIsNeverReadWhilePackageNameIsObserved() {
        val observedPackages = mutableListOf<String>()
        var textRead = false
        var parsedCalled = false

        val status = PaymentNotificationProcessor.process(
            meta = IncomingNotificationMeta(
                packageName = "com.whatsapp",
                selfPackageName = "com.aistudio.fintrack.vkmqrx",
                notificationKey = "0|whatsapp|99",
                postTimeMillis = postTime,
                isOngoing = false,
                isGroupSummary = false
            ),
            enabled = true,
            enabledPackages = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES,
            onObservePackage = { observedPackages.add(it) },
            textProvider = {
                textRead = true
                NotificationTextFields(title = "Friend", text = "Paid $25.00 at Metro")
            },
            onParsed = { _, _ -> parsedCalled = true }
        )

        assertEquals(NotificationProcessStatus.DROPPED_PACKAGE_NOT_ENABLED, status)
        assertEquals(listOf("com.whatsapp"), observedPackages)
        assertFalse("Must never read text from non-enabled app", textRead)
        assertFalse(parsedCalled)
    }

    @Test
    fun skipsOwnOngoingAndGroupSummaryNotificationsWithoutReadingText() {
        val cases = listOf(
            IncomingNotificationMeta("com.aistudio.fintrack.vkmqrx", "com.aistudio.fintrack.vkmqrx", "k1", postTime, false, false),
            IncomingNotificationMeta(PaymentNotificationParser.PKG_GOOGLE_WALLET, "com.aistudio.fintrack.vkmqrx", "k2", postTime, true, false),
            IncomingNotificationMeta(PaymentNotificationParser.PKG_GOOGLE_WALLET, "com.aistudio.fintrack.vkmqrx", "k3", postTime, false, true)
        )
        cases.forEach { meta ->
            var textRead = false
            val status = PaymentNotificationProcessor.process(
                meta = meta,
                enabled = true,
                enabledPackages = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES,
                onObservePackage = { error("Should not observe skipped notification") },
                textProvider = {
                    textRead = true
                    NotificationTextFields(title = "Tim Hortons", text = "$12.50")
                },
                onParsed = { _, _ -> error("Should not parse skipped notification") }
            )
            assertEquals(NotificationProcessStatus.SKIPPED_SELF_OR_SYSTEM_FLAG, status)
            assertFalse(textRead)
        }
    }

    @Test
    fun enabledWalletNotificationUsesPostTimeAsArrivalTime() {
        var capturedParsed: PaymentParseOutcome.Parsed? = null
        var capturedArrival: Long? = null

        val status = PaymentNotificationProcessor.process(
            meta = IncomingNotificationMeta(
                packageName = PaymentNotificationParser.PKG_GOOGLE_WALLET,
                selfPackageName = "com.aistudio.fintrack.vkmqrx",
                notificationKey = "0|wallet|7",
                postTimeMillis = postTime,
                isOngoing = false,
                isGroupSummary = false
            ),
            enabled = true,
            enabledPackages = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES,
            onObservePackage = {},
            textProvider = {
                NotificationTextFields(
                    title = "Deal Depot",
                    text = "$19.99 with Visa •••• 1234"
                )
            },
            onParsed = { parsed, arrivedAt ->
                capturedParsed = parsed
                capturedArrival = arrivedAt
            }
        )

        assertEquals(NotificationProcessStatus.PARSED_PAYMENT, status)
        assertNotNull(capturedParsed)
        assertEquals(19.99, capturedParsed!!.amount!!, 0.001)
        assertEquals("Deal Depot", capturedParsed!!.merchant)
        assertEquals(postTime, capturedArrival)
        assertTrue(capturedParsed!!.cardLast4 == "1234")
    }
}
