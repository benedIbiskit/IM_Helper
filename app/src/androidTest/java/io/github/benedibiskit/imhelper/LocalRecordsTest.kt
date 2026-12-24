package io.github.benedibiskit.imhelper

import android.app.Application
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

class LocalRecordsTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val files = listOf(
        REGISTRATION_PREFERENCES, APPOINTMENTS_PREFERENCES, "health_metric_history",
        "local_medicines", "water_intake", "step_counter_history"
    )
    private var ownsData = false
    private val email = "test@example.invalid"
    private val password = "fixture-only"
    private val medicine = Medicine("demo", "Тест", "", 4, 3, "", "", "1", "daily", "08:00")

    @Before fun requireEmptyEmulator() {
        assumeTrue("Use a disposable emulator", Build.HARDWARE in setOf("ranchu", "goldfish"))
        assumeTrue("Existing records must stay intact", files.all { app.securePreferences(it).all.isEmpty() })
        ownsData = true
    }

    @After fun removeFixtures() {
        if (ownsData) files.forEach { assertTrue(app.securePreferences(it).edit().clear().commit()) }
    }

    private fun register(): LocalAuthStore = LocalAuthStore(app).apply {
        assertEquals(LocalAuthStore.RegistrationResult.STARTED,
            beginRegistration(" Demo ", email, "000", password))
        completeRegistration(1990, "test", "test")
    }

    @Test fun pendingRegistrationDoesNotGrantAccessOrDeleteGuestRecords() {
        val auth = LocalAuthStore(app)
        WaterIntakeStore(app).addGlass()
        auth.beginRegistration("Demo", email, "000", password)
        assertFalse(auth.isRegistered())
        assertFalse(auth.isAuthenticated())
        assertEquals(LocalAuthStore.LoginResult.ACCOUNT_NOT_FOUND, auth.authenticate(email, password))
        assertEquals(1, WaterIntakeStore(app).today())
    }

    @Test fun completingRegistrationRemovesGuestData() {
        MedicineStore(app).saveAll(listOf(medicine))
        MetricHistoryStore(app).save(HealthMetric.PULSE, "72", "08:00")
        WaterIntakeStore(app).addGlass()
        StepCounterHistory(app).recordSensorTotal(50)
        app.securePreferences(APPOINTMENTS_PREFERENCES).edit().putString(APPOINTMENTS_KEY, "[]").apply()
        assertTrue(register().isAuthenticated())
        assertTrue(MedicineStore(app).getAll().isEmpty())
        assertFalse(MetricHistoryStore(app).snapshot(HealthMetric.PULSE).hasMeasurements)
        assertEquals(0, WaterIntakeStore(app).today())
        assertTrue(StepCounterHistory(app).history().isEmpty())
        assertFalse(app.securePreferences(APPOINTMENTS_PREFERENCES).contains(APPOINTMENTS_KEY))
    }

    @Test fun logoutSurvivesReopeningAndRequiresValidCredentials() {
        register().logout()
        val auth = LocalAuthStore(app)
        assertFalse(auth.isAuthenticated())
        assertEquals(LocalAuthStore.LoginResult.INVALID_CREDENTIALS, auth.authenticate(email, "wrong"))
        assertFalse(auth.isAuthenticated())
        assertEquals(LocalAuthStore.LoginResult.SUCCESS, auth.authenticate(" TEST@example.invalid ", password))
        assertTrue(LocalAuthStore(app).isAuthenticated())
    }

    @Test fun duplicateRegistrationCannotReplaceProfile() {
        val auth = register()
        assertEquals(LocalAuthStore.RegistrationResult.ACCOUNT_ALREADY_EXISTS,
            auth.beginRegistration("Other", "other@example.invalid", "111", "other"))
        assertEquals("Demo", auth.fullName())
        assertEquals(email, auth.email())
    }

    @Test fun sameDayInputReplacesOnlyTheSelectedMetric() {
        val home = HomeViewModel(app)
        home.recordMeasurement(HealthMetric.PULSE, "72")
        home.recordMeasurement(HealthMetric.GLUCOSE, "5,2")
        home.recordMeasurement(HealthMetric.PULSE, "75")
        val reopened = HomeViewModel(app)
        assertEquals(listOf("75"), reopened.snapshot(HealthMetric.PULSE).series)
        assertEquals("5.2", reopened.snapshot(HealthMetric.GLUCOSE).current)
    }

    @Test fun invalidInputLeavesLastReadingIntact() {
        val home = HomeViewModel(app)
        home.recordMeasurement(HealthMetric.PRESSURE, "120/80")
        assertNull(home.recordMeasurement(HealthMetric.PRESSURE, "120/"))
        assertEquals("120/80", home.snapshot(HealthMetric.PRESSURE).current)
    }

    @Test fun historyKeepsSevenCalendarDaysInOrder() {
        val store = MetricHistoryStore(app)
        val today = LocalDate.now()
        for (age in 0L..7L) {
            val instant = today.minusDays(age).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
            store.save(HealthMetric.PULSE, (70 + age).toString(), "12:00", Date.from(instant))
        }
        val state = store.snapshot(HealthMetric.PULSE)
        assertEquals((6L downTo 0L).map { today.minusDays(it).toString() }, state.dates)
        assertEquals("71", state.previous)
        assertEquals("70", state.current)
    }

    @Test fun undatedMedicineLosesOnlyUnverifiableMark() {
        val legacy = """[{"id":"demo","name":"Тест","courseDays":4,"remainingDays":3,
            "dosage":"1","frequency":"daily","time":"08:00","takenToday":true}]"""
        val prefs = app.securePreferences("local_medicines")
        prefs.edit().putString("medicines", legacy).apply()
        assertEquals(medicine, MedicineStore(app).getAll().single())
        assertTrue(prefs.getString("medicines", null)!!.contains("recordedOn"))
    }

    @Test fun editingThenRemovingOneMedicinePreservesTheOther() {
        val store = MedicineStore(app)
        val second = medicine.copy(id = "other", takenToday = true)
        store.saveAll(listOf(medicine, second))
        val edited = medicine.copy(time = "12:30")
        store.saveAll(store.getAll().map { if (it.id == edited.id) edited else it })
        assertEquals(listOf(edited, second), store.getAll())
        store.saveAll(store.getAll().filterNot { it.id == edited.id })
        assertEquals(listOf(second), MedicineStore(app).getAll())
    }

    @Test fun waterCountPersistsAndNeverBecomesNegative() {
        assertEquals(1, WaterIntakeStore(app).addGlass())
        val reopened = WaterIntakeStore(app)
        assertEquals(1, reopened.today())
        assertEquals(0, reopened.removeGlass())
        assertEquals(0, reopened.removeGlass())
    }

    @Test fun stepBaselineSurvivesReopening() {
        val steps = StepCounterHistory(app)
        assertEquals(0, steps.recordSensorTotal(1000))
        assertEquals(12, steps.recordSensorTotal(1012))
        steps.persistCurrent()
        val reopened = StepCounterHistory(app)
        assertEquals(12, reopened.today())
        assertEquals(15, reopened.recordSensorTotal(1015))
    }
}
