package com.example.claudeterm

import org.json.JSONObject

/**
 * يحاكي حلقة عمل Claude Code: المستخدم يصف المهمة، النموذج يقترح أمرًا واحدًا
 * بصيغة JSON، التطبيق ينفّذه محليًا (ضمن صندوق حمايته فقط)، ثم يُعيد الناتج
 * إلى النموذج ليقرر الخطوة التالية — حتى يُعلن الانتهاء أو يصل لحد الخطوات.
 *
 * هذا سلوك "وكيل" (agentic loop) حقيقي، لكنه يبقى محصورًا داخل صلاحيات
 * هذا التطبيق على هذا الجهاز فقط.
 */
class AgentEngine(
    private val apiKey: String,
    private val onStep: (String) -> Unit,       // لعرض كل خطوة في واجهة المستخدم
    private val confirmDangerous: (String) -> Boolean // تأكيد قبل أي أمر قد يكون حساسًا (حذف، إلخ)
) {
    private val client = ClaudeClient(apiKey)

    private val systemPrompt = """
        أنت مساعد برمجي يعمل داخل تطبيق أندرويد يُدعى ClaudeTerm.
        تستطيع اقتراح أمر shell واحد في كل مرة لتنفيذه ضمن صندوق حماية هذا التطبيق فقط
        (لا صلاحيات جذر (root)، لا وصول لملفات تطبيقات أخرى، لا شبكة خارجية غير معلنة).

        رُد دائمًا بصيغة JSON فقط، بدون أي نص خارج الـJSON، بأحد الشكلين التاليين:

        لتنفيذ أمر:
        {"action": "run_shell", "command": "الأمر هنا", "reason": "شرح قصير لماذا"}

        لإنهاء المهمة وتقديم الجواب النهائي:
        {"action": "final", "message": "الرسالة النهائية للمستخدم"}

        لا تقترح أبدًا أوامر خطيرة أو مدمرة (مثل rm -rf على مسارات خارج مجلد التطبيق)،
        ولا تحاول الوصول إلى صلاحيات جذر أو التحايل على قيود النظام.
        اكتفِ بالعمل ضمن ما هو متاح فعليًا لتطبيق أندرويد عادي.
    """.trimIndent()

    private val history = mutableListOf<Pair<String, String>>()
    private var steps = 0
    private val maxSteps = 8

    fun startTask(userTask: String) {
        history.clear()
        steps = 0
        history.add("user" to userTask)
        onStep("🧑 أنت: $userTask\n")
        runLoop()
    }

    private fun runLoop() {
        if (steps >= maxSteps) {
            onStep("⚠️ تم الوصول للحد الأقصى من الخطوات ($maxSteps) لتفادي حلقة لا نهائية.\n")
            return
        }
        steps++

        val reply: String
        try {
            reply = client.sendMessage(systemPrompt, history)
        } catch (e: Exception) {
            onStep("❌ خطأ في الاتصال بـ Claude: ${e.message}\n")
            return
        }

        history.add("assistant" to reply)

        val parsed = try {
            JSONObject(reply)
        } catch (e: Exception) {
            // إذا لم يرد بصيغة JSON صحيحة، نعرضه كرسالة نهائية كما هي
            onStep("🤖 Claude: $reply\n")
            return
        }

        when (parsed.optString("action")) {
            "run_shell" -> {
                val command = parsed.optString("command")
                val reason = parsed.optString("reason")
                onStep("🤖 Claude يقترح تنفيذ:\n   $ $command\n   (السبب: $reason)\n")

                if (!confirmDangerous(command)) {
                    onStep("🚫 تم إلغاء الأمر من قبل المستخدم.\n")
                    history.add("user" to """{"cancelled_by_user": true}""")
                    runLoop()
                    return
                }

                val result = LocalShell.run(command)
                onStep("📤 الناتج (exit=${result.exitCode}):\n${result.output}\n")

                val feedback = JSONObject().apply {
                    put("exit_code", result.exitCode)
                    put("output", result.output.take(4000)) // تفادي إرسال ناتج ضخم جدًا
                }
                history.add("user" to feedback.toString())
                runLoop()
            }

            "final" -> {
                val message = parsed.optString("message")
                onStep("✅ Claude: $message\n")
            }

            else -> {
                onStep("🤖 Claude (رد غير متوقع): $reply\n")
            }
        }
    }
}
