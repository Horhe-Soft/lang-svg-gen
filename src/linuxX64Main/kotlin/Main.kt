@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

import kotlinx.cinterop.*
import platform.posix.*

private val RUNTIME_DIR = getenv("XDG_RUNTIME_DIR")?.toKString() ?: "/tmp"
private val SVG_FILE = "/tmp/generated_lang.svg"

private const val COL_TRACK = "rgb(255, 255, 255)"
private const val COL_TEXT  = "#e0f2e9" // Текст

// Цвета для градиента
private const val COL_PINE_LIGHT = "rgb(67, 91, 65)"
private const val COL_PINE_DARK  = "#131913"

data class LayoutState(
    val code: String,        // "EN", "RU"
    val fullName: String,    // Полное название
    val topColor: String,    // Цвет верхней части
    val bottomColor: String  // Цвет нижней части
)

// Определение раскладки из Hyprland
fun getCurrentLayout(): LayoutState {
    val pipe = popen("hyprctl devices -j", "r") ?: return defaultLayout()
    val sb = StringBuilder()
    val buffer = ByteArray(2048)

    try {
        buffer.usePinned { pinned ->
            while (fgets(pinned.addressOf(0), buffer.size, pipe) != null) {
                sb.append(pinned.addressOf(0).toKString())
            }
        }
    } finally {
        pclose(pipe)
    }

    val json = sb.toString()
    val mainIdx = json.indexOf("\"main\": true")
    val searchArea = if (mainIdx != -1) json.substring(maxOf(0, mainIdx - 300), minOf(json.length, mainIdx + 300)) else json

    val keymapLine = searchArea.lineSequence().firstOrNull { it.contains("\"active_keymap\":") } ?: ""
    val keymap = keymapLine.substringAfter(": \"").substringBefore("\"").lowercase()

    return when {
        keymap.contains("rus") -> LayoutState(
            code = "Я",
            fullName = "Русский",
            topColor = COL_PINE_DARK,    // Сверху темный
            bottomColor = COL_PINE_LIGHT // Снизу светлый
        )
        else -> LayoutState(
            code = "Z",
            fullName = "English (US)",
            topColor = COL_PINE_LIGHT,   // Сверху светлый
            bottomColor = COL_PINE_DARK  // Снизу темный
        )
    }
}

private fun defaultLayout() = LayoutState("EN", "English", COL_PINE_LIGHT, COL_PINE_DARK)

fun generateSvg(state: LayoutState, size: Int = 32, stroke: Double = 3.5): String {
    val cx = size / 2.0
    val cy = size / 2.0
    val r = (size - stroke) / 2.0 - 0.5

    println("Success")

    return """ы
<svg xmlns="http://www.w3.org/2000/svg" width="$size" height="$size" viewBox="0 0 $size $size">
  <defs>
    <linearGradient id="pineGrad" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="${state.topColor}" />
      <stop offset="1" stop-color="${state.bottomColor}" />
    </linearGradient>
  </defs>

  <circle cx="$cx" cy="$cy" r="$r" fill="none" stroke="url(#pineGrad)" stroke-width="$stroke" />

  <text x="$cx" y="${cy + 6.4}"
        text-anchor="middle"
        fill="$COL_TEXT"
        font-family="Google Sans"
        font-weight="bold"
        font-size="18">${state.code}
  </text>
</svg>
    """.trimIndent()
}

fun writeAtomic(path: String, content: String) {
    val tmpPath = "$path.tmp"
    val file = fopen(tmpPath, "w") ?: return
    try {
        fputs(content, file)
    } finally {
        fclose(file)
    }
    rename(tmpPath, path)
}

fun listenHyprlandEvents() {
    val sig = getenv("HYPRLAND_INSTANCE_SIGNATURE")?.toKString()
    if (sig.isNullOrEmpty()) {
        fprintf(stderr, "HYPRLAND_INSTANCE_SIGNATURE is not set\n")
        exit(1)
    }

    val socketPath = "$RUNTIME_DIR/hypr/$sig/.socket2.sock"
    val fd = socket(AF_UNIX, SOCK_STREAM, 0)
    if (fd < 0) {
        perror("socket")
        exit(1)
    }

    memScoped {
        val addrBuf = allocArray<ByteVar>(110)
        memset(addrBuf, 0, 110.convert())
        addrBuf.reinterpret<ShortVar>()[0] = AF_UNIX.convert()
        strncpy(addrBuf + 2, socketPath, 107.convert())

        if (connect(fd, addrBuf.reinterpret(), 110.convert()) < 0) {
            perror("connect to Hyprland socket2")
            close(fd)
            exit(1)
        }
    }

    val stream = fdopen(fd, "r")
    if (stream == null) {
        perror("fdopen")
        close(fd)
        exit(1)
        return
    }

    val buffer = ByteArray(1024)
    try {
        buffer.usePinned { pinned ->
            while (fgets(pinned.addressOf(0), buffer.size, stream) != null) {
                val event = pinned.addressOf(0).toKString()
                if (event.startsWith("activelayout>>")) {
                    val layout = getCurrentLayout()
                    writeAtomic(SVG_FILE, generateSvg(layout))
                }
            }
        }
    } finally {
        fclose(stream)
    }
}

fun main() {
    // Генерируем сразу при запуске демона
    val initialLayout = getCurrentLayout()
    writeAtomic(SVG_FILE, generateSvg(initialLayout))

    listenHyprlandEvents()

    exit(1)
}
