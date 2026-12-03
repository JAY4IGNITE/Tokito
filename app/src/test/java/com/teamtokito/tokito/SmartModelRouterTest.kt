package com.teamtokito.tokito

import com.teamtokito.tokito.models.ModelUseCase
import com.teamtokito.tokito.models.SmartModelRouter
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartModelRouterTest {

    @Test
    fun testClassifyDeviceActions() {
        assertEquals(ModelUseCase.DEVICE_ACTION, SmartModelRouter.classifyUseCase("turn on flashlight"))
        assertEquals(ModelUseCase.DEVICE_ACTION, SmartModelRouter.classifyUseCase("open whatsapp"))
        assertEquals(ModelUseCase.DEVICE_ACTION, SmartModelRouter.classifyUseCase("remind me to call mom in 30 minutes"))
        assertEquals(ModelUseCase.DEVICE_ACTION, SmartModelRouter.classifyUseCase("scroll down"))
        assertEquals(ModelUseCase.DEVICE_ACTION, SmartModelRouter.classifyUseCase("what time is it?"))
        assertEquals(ModelUseCase.DEVICE_ACTION, SmartModelRouter.classifyUseCase("tell me a joke"))
    }

    @Test
    fun testClassifyVisionDocuments() {
        assertEquals(ModelUseCase.VISION_OCR, SmartModelRouter.classifyUseCase("scan this aadhaar card"))
        assertEquals(ModelUseCase.VISION_OCR, SmartModelRouter.classifyUseCase("verify this fake legal notice"))
        assertEquals(ModelUseCase.VISION_OCR, SmartModelRouter.classifyUseCase("read text on screen with ocr"))
        assertEquals(ModelUseCase.VISION_OCR, SmartModelRouter.classifyUseCase("inspect this photo"))
        assertEquals(ModelUseCase.VISION_OCR, SmartModelRouter.classifyUseCase("document scanner"))
    }

    @Test
    fun testClassifyCodeAndEngineering() {
        assertEquals(ModelUseCase.CODE_MATH, SmartModelRouter.classifyUseCase("write a python script to parse json"))
        assertEquals(ModelUseCase.CODE_MATH, SmartModelRouter.classifyUseCase("solve this derivative equation"))
        assertEquals(ModelUseCase.CODE_MATH, SmartModelRouter.classifyUseCase("debug this kotlin compile error"))
    }

    @Test
    fun testClassifyGeneralReasoning() {
        assertEquals(ModelUseCase.REASONING_KNOWLEDGE, SmartModelRouter.classifyUseCase("what are some fun weekend activities?"))
        assertEquals(ModelUseCase.REASONING_KNOWLEDGE, SmartModelRouter.classifyUseCase("explain quantum physics"))
        assertEquals(ModelUseCase.REASONING_KNOWLEDGE, SmartModelRouter.classifyUseCase("summarize my day"))
    }
}
