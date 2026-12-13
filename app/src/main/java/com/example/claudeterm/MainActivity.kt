package com.example.claudeterm

import android.app.AlertDialog
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.EditText
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import com.example.claudeterm.databinding.ActivityMainBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val uiScope = CoroutineScope(Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        appendOutput(getString(R.string.welcome_message))

        binding.btnRunLocal.setOnClickListener { runLocalCommand() }
        binding.btnAskClaude.setOnClickListener { askClaudeAgent() }
        binding.btnClear.setOnClickListener { binding.outputText.text = "" }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_settings) {
            showApiKeyDialog()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun showApiKeyDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_api_key, null)
        val input = view.findViewById<EditText>(R.id.apiKeyInput)
        input.setText(SecurePrefs.getApiKey(this) ?: "")

        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_api_key_title)
            .setView(view)
            .setPositiveButton(R.string.save) { _, _ ->
                SecurePrefs.saveApiKey(this, input.text.toString().trim())
                appendOutput("🔑 تم حفظ مفتاح API بأمان على جهازك.\n")
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun runLocalCommand() {
        val command = binding.commandInput.text.toString().trim()
        if (command.isEmpty()) return
        appendOutput("$ $command\n")
        binding.commandInput.setText("")

        uiScope.launch {
            val result = withContext(Dispatchers.IO) { LocalShell.run(command) }
            appendOutput("${result.output}\n")
        }
    }

    private fun askClaudeAgent() {
        val task = binding.commandInput.text.toString().trim()
        if (task.isEmpty()) return
        binding.commandInput.setText("")

        val apiKey = SecurePrefs.getApiKey(this)
        if (apiKey.isNullOrBlank()) {
            appendOutput("⚠️ لم يتم إدخال مفتاح API بعد. افتح الإعدادات (⋮) وأضف مفتاحك.\n")
            return
        }

        val engine = AgentEngine(
            apiKey = apiKey,
            onStep = { text -> runOnUiThread { appendOutput(text) } },
            confirmDangerous = { command -> isCommandSafe(command) }
        )

        uiScope.launch {
            withContext(Dispatchers.IO) {
                engine.startTask(task)
            }
        }
    }

    /**
     * فحص أولي بسيط لمنع الأوامر الواضحة الخطورة قبل تنفيذها.
     * هذا إجراء احترازي إضافي، وليس بديلاً عن قيود صندوق حماية أندرويد نفسه.
     */
    private fun isCommandSafe(command: String): Boolean {
        val dangerousPatterns = listOf("rm -rf /", "mkfs", ":(){:|:&};:", "dd if=")
        for (pattern in dangerousPatterns) {
            if (command.contains(pattern)) {
                appendOutput("🚫 تم رفض الأمر تلقائيًا لاحتوائه على نمط خطير: $pattern\n")
                return false
            }
        }
        return true
    }

    private fun appendOutput(text: String) {
        binding.outputText.append(text)
        binding.outputScroll.post {
            binding.outputScroll.fullScroll(ScrollView.FOCUS_DOWN)
        }
    }
}
