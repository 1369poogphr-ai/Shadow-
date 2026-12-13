package com.example.claudeterm

import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * ينفّذ أوامر shell ضمن صلاحيات هذا التطبيق فقط (sandbox الخاص بأندرويد).
 * لا يمنح وصولاً جذريًا (root)، ولا يتجاوز صلاحيات التطبيق، ولا يصل لأجهزة أخرى.
 * هذا هو نفس القيد الذي يخضع له أي تطبيق أندرويد عادي.
 */
object LocalShell {

    data class Result(val output: String, val exitCode: Int)

    fun run(command: String, workingDir: String? = null, timeoutSeconds: Long = 20): Result {
        return try {
            val pb = ProcessBuilder("/system/bin/sh", "-c", command)
            pb.redirectErrorStream(true)
            if (workingDir != null) {
                pb.directory(java.io.File(workingDir))
            }
            val process = pb.start()

            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return Result("⏱️ انتهت المهلة (timeout) بعد $timeoutSeconds ثانية.", -1)
            }

            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val output = reader.readText()
            Result(output.ifBlank { "(لا يوجد ناتج)" }, process.exitValue())
        } catch (e: Exception) {
            Result("❌ خطأ في التنفيذ: ${e.message}", -1)
        }
    }
}
