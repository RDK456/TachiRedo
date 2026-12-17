package app.tachiredo.desktop

import java.io.File

/** Console programs started from a window app each open a visible console; under a headless conhost they open none. */
fun quiet(vararg command: String): List<String> {
    val conhost = File(System.getenv("WINDIR") ?: "C:\\Windows", "System32/conhost.exe")
    return if (conhost.exists()) listOf(conhost.path, "--headless") + command else command.toList()
}
