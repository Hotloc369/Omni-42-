package com.example

import com.example.data.model.ActionStatus
import com.example.data.model.ActionType
import com.example.data.model.AiConfig
import com.example.data.model.AiProvider
import com.example.data.model.DeviceAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ExampleRobolectricTest {

    @Test
    fun `test ai config defaults`() {
        val config = AiConfig()
        assertEquals(AiProvider.OPEN_AI, config.provider)
        assertEquals("gpt-6.2-sol", config.model)
    }

    @Test
    fun `test device action creation`() {
        val action = DeviceAction(
            type = ActionType.FLASHLIGHT,
            title = "Фонарик",
            statusText = "Включён",
            status = ActionStatus.SUCCESS,
            iconKey = "flashlight"
        )
        assertEquals(ActionType.FLASHLIGHT, action.type)
        assertEquals("Включён", action.statusText)
        assertEquals(ActionStatus.SUCCESS, action.status)
    }
}
