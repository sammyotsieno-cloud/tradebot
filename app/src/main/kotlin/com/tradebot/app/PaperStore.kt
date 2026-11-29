package com.tradebot.app

import com.tradebot.core.paper.PaperState
import com.tradebot.core.paper.PaperStateCodec
import java.io.File

/** Keeps the paper account in a file inside the app's private storage. */
class PaperStore(private val file: File, private val startEquity: () -> Double) {

    fun exists(): Boolean = file.exists()

    /** Loads the saved account, or creates a fresh one. Throws if the file is damaged. */
    fun load(): PaperState =
        if (file.exists()) PaperStateCodec.decode(file.readText()) else PaperState(startEquity())

    fun save(state: PaperState) {
        val tmp = File(file.path + ".tmp")
        val text = PaperStateCodec.encode(state)
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    fun delete() {
        if (file.exists()) file.delete()
    }
}
