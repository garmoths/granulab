package com.example.granularreport.midi

import android.content.Context
import android.media.midi.MidiDeviceInfo.PortInfo
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class MidiControllerTest {
    private val events = mutableListOf<String>()
    private val controller = MidiController(mockk<Context>(relaxed = true)).apply {
        onNoteOn = { note, velocity -> events += "on $note $velocity" }
        onNoteOff = { note -> events += "off $note" }
        onCcReceived = { cc, value -> events += "cc $cc $value" }
    }

    private fun receive(vararg bytes: Int) {
        val data = ByteArray(bytes.size) { bytes[it].toByte() }
        controller.handleMessages(data, 0, data.size)
    }

    @Test
    fun `every message in one buffer is read`() {
        receive(0x90, 60, 100, 0xF8, 0xB0, 1, 64, 0xC0, 5, 0x80, 60, 0)
        assertEquals(listOf("on 60 100", "cc 1 64", "off 60"), events)
    }

    @Test
    fun `running status and SysEx are handled`() {
        receive(0xF0, 1, 2, 3, 0xF7, 0x91, 60, 100, 60, 0)
        assertEquals(listOf("on 60 100", "off 60"), events)
    }

    @Test
    fun `output ports are opened by their own number`() {
        fun port(kind: Int, number: Int) = mockk<PortInfo> {
            every { type } returns kind
            every { portNumber } returns number
        }
        val ports = arrayOf(port(PortInfo.TYPE_INPUT, 0), port(PortInfo.TYPE_OUTPUT, 0))
        assertEquals(listOf(0), outputPortNumbers(ports))
    }
}
