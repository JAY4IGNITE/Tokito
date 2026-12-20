package com.teamtokito.tokito

import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.services.ExtractionEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExtractionEngineDynamicTest {

    @Test
    fun testCatalogHasBundledModelAndOptionalPlus() {
        val llms = ModelCatalog.models.filter { ModelCatalog.isLlmModel(it) }
        assertEquals(listOf(ModelCatalog.ID_QWEN, ModelCatalog.ID_GEMMA), llms.map { it.id })
        assertNotNull(ModelCatalog.getModelById(ModelCatalog.ID_RULE_BASED))
    }

    @Test
    fun testNullModelPathFallsBackToRuleBased() {
        val context = fakeContext()
        val engine = ExtractionEngine(context, modelPath = null)
        assertFalse(engine.isLlmLoaded())
        assertEquals("Rule-based Regex", engine.lastInferenceMode)
    }

    @Test
    fun testSwitchModelToNullSwitchesToRuleBased() = runBlocking {
        val context = fakeContext()
        val engine = ExtractionEngine(context, modelPath = null)
        val switched = engine.switchModel(null, "Rule-based Regex")
        assertTrue(switched)
        assertFalse(engine.isLlmLoaded())
        assertEquals("Rule-based Regex", engine.lastInferenceMode)
    }

    private fun fakeContext(): android.content.Context {
        return object : android.content.ContextWrapper(null) {
            override fun getFilesDir(): File = File(System.getProperty("java.io.tmpdir"))
            override fun getNoBackupFilesDir(): File = File(System.getProperty("java.io.tmpdir"))
            override fun getCacheDir(): File = File(System.getProperty("java.io.tmpdir"))
            override fun getSharedPreferences(name: String?, mode: Int): android.content.SharedPreferences {
                return FakeSharedPreferences()
            }
        }
    }

    private class FakeSharedPreferences : android.content.SharedPreferences {
        private val map = mutableMapOf<String, Any?>()
        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): android.content.SharedPreferences.Editor = Editor(map)
        override fun registerOnSharedPreferenceChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}

        private class Editor(private val map: MutableMap<String, Any?>) : android.content.SharedPreferences.Editor {
            override fun putString(key: String?, value: String?): android.content.SharedPreferences.Editor { map[key ?: ""] = value; return this }
            override fun putStringSet(key: String?, values: MutableSet<String>?): android.content.SharedPreferences.Editor = this
            override fun putInt(key: String?, value: Int): android.content.SharedPreferences.Editor { map[key ?: ""] = value; return this }
            override fun putLong(key: String?, value: Long): android.content.SharedPreferences.Editor { map[key ?: ""] = value; return this }
            override fun putFloat(key: String?, value: Float): android.content.SharedPreferences.Editor { map[key ?: ""] = value; return this }
            override fun putBoolean(key: String?, value: Boolean): android.content.SharedPreferences.Editor { map[key ?: ""] = value; return this }
            override fun remove(key: String?): android.content.SharedPreferences.Editor { map.remove(key); return this }
            override fun clear(): android.content.SharedPreferences.Editor { map.clear(); return this }
            override fun commit(): Boolean = true
            override fun apply() {}
        }
    }
}
