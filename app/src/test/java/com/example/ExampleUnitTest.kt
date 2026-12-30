package com.example

import com.example.actions.DeviceAction
import com.example.actions.VoiceActionExecutor
import com.example.data.CursorStyle
import com.example.data.EndpointValidator
import com.example.data.maskApiKey
import com.example.skills.SafeMathEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun safeMathEvaluator_handlesSpokenAndSymbolicExpressions() {
        assertEquals("(25/100)*480 = 120", SafeMathEvaluator.tryEvaluateSpokenMath("what is 25% of 480"))
        assertEquals("sqrt144 = 12", SafeMathEvaluator.tryEvaluateSpokenMath("square root of 144"))
        assertEquals("14*27 = 378", SafeMathEvaluator.tryEvaluateSpokenMath("calculate 14 times 27"))
        assertEquals("12*5 = 60", SafeMathEvaluator.tryEvaluateSpokenMath("12 x 5"))
        assertEquals("10+5*2 = 20", SafeMathEvaluator.tryEvaluateSpokenMath("10 + 5 * 2"))
        assertNull(SafeMathEvaluator.tryEvaluateSpokenMath("5 / 0"))
        assertNull(SafeMathEvaluator.tryEvaluateSpokenMath("sqrt(-4)"))
        assertNull(SafeMathEvaluator.tryEvaluateSpokenMath("tell me a joke about hexagon"))
        assertNull(SafeMathEvaluator.tryEvaluateSpokenMath("42"))
    }

    @Test
    fun voiceActionExecutor_parsesCommandsAccurately() {
        assertEquals(
            DeviceAction.OpenUrl("https://www.google.com", "Google"),
            VoiceActionExecutor.parseVoiceCommand("Hey GPT SKYDIVE, open Google.")
        )
        assertEquals(
            DeviceAction.OpenUrl("https://www.youtube.com", "YouTube"),
            VoiceActionExecutor.parseVoiceCommand("open YouTube")
        )
        assertEquals(DeviceAction.OpenGallery, VoiceActionExecutor.parseVoiceCommand("open my gallery"))
        assertEquals(DeviceAction.OpenSettings("wifi"), VoiceActionExecutor.parseVoiceCommand("turn on Wi-Fi"))
        assertEquals(DeviceAction.SetAlarm(7, 0, "GPT SKYDIVE Alarm"), VoiceActionExecutor.parseVoiceCommand("set an alarm for 7 am"))
        assertEquals(DeviceAction.SetTimer(300, "GPT SKYDIVE Timer"), VoiceActionExecutor.parseVoiceCommand("timer for 5 minutes"))
        assertEquals(DeviceAction.OpenSearchResult(0), VoiceActionExecutor.parseVoiceCommand("open the first result"))
        assertEquals(DeviceAction.OpenFilePicker, VoiceActionExecutor.parseVoiceCommand("find a file"))
        assertEquals(
            DeviceAction.ChangeCursorStyle(CursorStyle.ARROW),
            VoiceActionExecutor.parseVoiceCommand("change cursor to arrow")
        )

        val draw = VoiceActionExecutor.parseVoiceCommand("Draw a Rocket in my drawing app") as? DeviceAction.DrawOnCanvas
        assertEquals("a Rocket", draw?.prompt)
        assertEquals(false, draw?.append)

        val smsWithSaying = VoiceActionExecutor.parseVoiceCommand("text Mom saying I am home!") as? DeviceAction.DraftSms
        assertEquals("Mom", smsWithSaying?.recipient)
        assertEquals("I am home", smsWithSaying?.body)

        val smsSimple = VoiceActionExecutor.parseVoiceCommand("text Alex Hello there") as? DeviceAction.DraftSms
        assertEquals("Alex", smsSimple?.recipient)
        assertEquals("Hello there", smsSimple?.body)

        val mem = VoiceActionExecutor.parseVoiceCommand("Remember my name is Sarah") as? DeviceAction.RememberFact
        assertEquals("my name is Sarah", mem?.fact)

        val search = VoiceActionExecutor.parseVoiceCommand("Search for the history of ancient Egypt") as? DeviceAction.SearchWeb
        assertEquals("the history of ancient egypt", search?.query)

        assertNull(VoiceActionExecutor.parseVoiceCommand("Why is the sky blue?"))
    }

    @Test
    fun endpointValidator_enforcesHttpsAndBlocksPrivateHosts() {
        assertTrue(EndpointValidator.validateHttpsEndpoint("https://api.openai.com/v1").isSuccess)
        assertTrue(EndpointValidator.validateHttpsEndpoint("http://api.openai.com/v1").isFailure)
        assertTrue(EndpointValidator.validateHttpsEndpoint("https://localhost:8080/v1").isFailure)
        assertTrue(EndpointValidator.validateHttpsEndpoint("https://127.0.0.1/v1").isFailure)
        assertTrue(EndpointValidator.validateHttpsEndpoint("https://169.254.169.254/latest").isFailure)
        assertTrue(EndpointValidator.validateHttpsEndpoint("https://192.168.1.5/v1").isFailure)
    }

    @Test
    fun maskApiKey_hidesSecretsProperly() {
        assertEquals("Not set", maskApiKey(""))
        assertEquals("••••56", maskApiKey("123456"))
        assertEquals("sk-a••••wxyz", maskApiKey("sk-abcdefghwxyz"))
    }
}
