package io.github.benedibiskit.imhelper

import org.junit.Assert.*
import org.junit.Test

class MedicineListTest {
    private val first = Medicine("a", "Тест", "", 2, 1, "", "", "", "", "12:30", true)
    private val second = first.copy(id = "b", name = "Пример", time = "08:00", takenToday = false)
    private val items = listOf(first, second)

    @Test fun searchIgnoresCaseAndSpaces() {
        assertEquals(listOf(second), items.matchingName(" РИМ "))
        assertTrue(items.matchingName("zzz").isEmpty())
    }

    @Test fun clearingSearchRestoresAllItems() {
        items.matchingName("Тест")
        assertEquals(listOf(first, second), items.matchingName(" "))
    }

    @Test fun orderPreservesTakenFlagsAndStorageOrder() {
        assertEquals(listOf(second, first), items.byIntakeTime())
        assertEquals(listOf(first, second), items)
    }

    @Test fun equalTimesAreStableAndUnknownTimesComeLast() {
        val same = second.copy(time = first.time)
        val unknown = first.copy(id = "c", time = "")
        assertEquals(listOf(first, same, unknown), listOf(unknown, first, same).byIntakeTime())
    }
}
