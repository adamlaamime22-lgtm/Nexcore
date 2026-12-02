package com.example.shizuku

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

class ShizukuShellService : IShizukuShellService.Stub {

    @Suppress("unused")
    private var context: Context? = null

    constructor(context: Context?) {
        this.context = context
    }

    constructor() {
        this.context = null
    }

    override fun execCommand(command: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    output.append(line).append('\n')
                }
            }
            process.waitFor(8, TimeUnit.SECONDS)
            output.toString().trim()
        } catch (e: Exception) {
            Log.e(TAG, "ShizukuShellService exec failed: $command", e)
            "ERROR: ${e.message}"
        }
    }

    override fun execCommandExitCode(command: String): Int {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            process.inputStream.bufferedReader().readText()
            if (process.waitFor(8, TimeUnit.SECONDS)) process.exitValue() else -1
        } catch (e: Exception) {
            Log.e(TAG, "ShizukuShellService exitCode failed: $command", e)
            -1
        }
    }

    override fun destroy() {
        exitProcess(0)
    }

    companion object {
        private const val TAG = "ShizukuShellService"
    }
}
