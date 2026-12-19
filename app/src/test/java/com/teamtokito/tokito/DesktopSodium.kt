package com.teamtokito.tokito

import com.goterl.lazysodium.LazySodiumJava
import com.goterl.lazysodium.SodiumJava
import java.io.File

/** The desktop libsodium that ships inside lazysodium-java, extracted and loaded by path (its own loader skips it on some setups). */
object DesktopSodium {
    val instance: LazySodiumJava by lazy {
        val os = System.getProperty("os.name").lowercase(); val arch = System.getProperty("os.arch").lowercase()
        val res = when {
            "win" in os -> "/windows64/libsodium.dll"
            "mac" in os -> if ("aarch64" in arch || "arm64" in arch) "/mac/aarch64/libsodium.dylib" else "/mac/intel/libsodium.dylib"
            else -> "/linux64/libsodium.so"
        }
        val out = File.createTempFile("sodium-test", res.substringAfterLast('.').let { ".$it" }).apply { deleteOnExit() }
        SodiumJava::class.java.getResourceAsStream(res)!!.use { i -> out.outputStream().use { i.copyTo(it) } }
        LazySodiumJava(SodiumJava(out.absolutePath))
    }
}
