package io.github.benedibiskit.imhelper

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime
import java.util.UUID

class ReminderTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun reminderOpensMedicineScreenAndSwitchIsOptIn() {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(MedicineReminders.OPEN_MEDICINES)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<MainActivity>(intent).use {
            onView(withId(R.id.btnAdd)).perform(click())
            // Bring the entire control into view, away from the lower dialog edge.
            onView(withId(R.id.btnSaveMedicine)).perform(scrollTo())
            onView(withId(R.id.dailyReminder)).check(matches(isCompletelyDisplayed()))
                .check(matches(isNotChecked())).perform(click()).check(matches(isChecked()))
        }
    }

    @Test fun notificationUsesGenericTextAndCanBeCancelled() {
        val manager = context.getSystemService(NotificationManager::class.java)!!
        if (Build.VERSION.SDK_INT >= 33 && !manager.areNotificationsEnabled()) {
            org.junit.Assume.assumeTrue("Use an emulator or enable notifications first",
                Build.HARDWARE in setOf("ranchu", "goldfish"))
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName, android.Manifest.permission.POST_NOTIFICATIONS
            )
        }
        val reminders = MedicineReminders(context)
        val now = ZonedDateTime.now().withSecond(0).withNano(0)
        val item = Medicine(UUID.randomUUID().toString(), "TestSensitiveName", "", 1, 1, "",
            "", "", "Ежедневно", now.toLocalTime().toString(), reminder = true)
        val due = now.toInstant().toEpochMilli()
        fun posted() = manager.activeNotifications.firstOrNull { it.tag == item.id }
        try {
            reminders.deliver(item.copy(takenToday = true), due)
            assertNull(posted())
            reminders.deliver(item, due)
            val notification = checkNotNull(waitForNotification { posted() }).notification
            assertEquals(context.getString(R.string.reminder_message),
                notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            assertEquals(Notification.VISIBILITY_SECRET, notification.visibility)
        } finally {
            reminders.cancel(item.id)
        }
        assertNotNull(waitForNotification { if (posted() == null) true else null })
    }

    private fun <T> waitForNotification(read: () -> T?): T? {
        repeat(40) {
            read()?.let { return it }
            Thread.sleep(50)
        }
        return null
    }
}
