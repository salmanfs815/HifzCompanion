package com.hifzcompanion.recite

import android.content.Context
import com.google.android.play.core.splitcompat.SplitCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/**
 * The engine that listens. It is in the :reciteengine module, which is on the phone only once
 * reciting is turned on, so the app knows it by this interface.
 */
interface ReciteEngine {
    /**
     * Downloads the files the engine needs beside its code, checks them and makes sure the engine
     * starts with them. Does no more than that check if they are all here already. [onProgress]
     * gets the bytes here so far, of [ReciteFiles.BYTES].
     */
    suspend fun download(onProgress: (bytes: Long) -> Unit)
}

/** Gives the engine once its module is on the phone. */
fun interface EngineProvider {
    fun engine(): ReciteEngine
}

class InstalledEngine @Inject constructor(@ApplicationContext private val context: Context) : EngineProvider {
    override fun engine(): ReciteEngine {
        // Android itself sees a new module only after the app restarts. This makes it usable now.
        SplitCompat.install(context)
        return Class.forName(ENGINE, true, context.classLoader).getDeclaredConstructor(Context::class.java).newInstance(context) as ReciteEngine
    }

    private companion object {
        /** Kept by name in the app's keepRules/rules.keep. */
        const val ENGINE = "ca.salmanfs.hifzcompanion.reciteengine.TilawaEngine"
    }
}

/** The files the engine downloads beside its code: the models that listen, and the Qur'an text they compare with. */
object ReciteFiles {
    /** All of them together, for Tilawa 3.1.0. */
    const val BYTES = 41_697_136L

    /** Where Tilawa's kit keeps them. Android never backs this folder up. */
    fun folder(context: Context) = File(context.noBackupFilesDir, "tilawa")

    fun finishedBytes(context: Context): Long =
        folder(context).walk().filter { it.isFile && it.extension != "part" }.sumOf { it.length() }
}
