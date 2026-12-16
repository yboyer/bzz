package app.bzz

import org.junit.Assert.assertEquals
import org.junit.Test

class PulseDragTest {
    private val pulse = Pulse(ms = 200, gap = 90, level = 60)

    @Test
    fun horizontalDragKeepsDurationAxisEvenAfterTurningDown() {
        val drag = PulseDrag(pulse, true)
        drag.move(15f, 1f)
        assertEquals(pulse.copy(ms = 260), drag.move(0f, 80f))
        assertEquals(pulse.copy(ms = 180), drag.move(-20f, 0f))
    }

    @Test
    fun verticalDragKeepsIntensityAxisEvenAfterTurningRight() {
        val drag = PulseDrag(pulse, true)
        drag.move(0f, 0f)
        drag.move(2f, 10f)
        assertEquals(pulse.copy(level = 50), drag.move(60f, 0f))
        assertEquals(pulse.copy(level = 70), drag.move(0f, -20f))
    }

    @Test
    fun verticalDragWithoutAmplitudeControlLeavesDurationAlone() {
        val drag = PulseDrag(pulse, false)
        drag.move(1f, 10f)
        assertEquals(pulse, drag.move(75f, 0f))
    }

    @Test
    fun returningToStartRestoresSystemIntensity() {
        val drag = PulseDrag(Pulse(), true)
        drag.move(0f, 12f)
        assertEquals(Pulse(), drag.move(60f, -12f))
    }
}
