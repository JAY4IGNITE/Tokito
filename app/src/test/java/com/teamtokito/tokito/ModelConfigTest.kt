package com.teamtokito.tokito

import org.junit.Assert.assertNotNull
import org.junit.Test

class ModelConfigTest {
    @Test
    fun testHfTokenBuildConfigFieldExists() {
        // BuildConfig.HF_TOKEN must be defined and non-null (may be empty string in default dev environments)
        val token: String = BuildConfig.HF_TOKEN
        assertNotNull("HF_TOKEN should be present in BuildConfig", token)
    }
}
