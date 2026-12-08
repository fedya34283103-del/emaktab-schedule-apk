package com.example.emaktabschedule
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.zip.ZipInputStream

data class ScheduleEntry(
    val id: Long,
    val shift: Int, // 1 = 1-смена, 2 = 2-смена
    val day: String,
    val period: Int, // 1..7
    val className: String,
    val subject: String,
    val teacher: String,
    val room: String = ""
)

data class PeriodTime(
    val period: Int,
    val startTime: String,
    val endTime: String,
    val breakMinutes: Int = 10
)

private val BASE_DAYS = listOf("Dushanba", "Seshanba", "Chorshanba", "Payshanba", "Juma", "Shanba")
private val PERIODS = (1..7).toList()

private val DEFAULT_CLASSES = listOf(
    "1-A", "1-B", "2-A", "2-B",
    "3-A", "3-B", "4-A", "4-B",
    "5-A", "5-B", "6-A", "6-B",
    "7-A", "7-B", "8-A", "8-B",
    "9-A", "9-B", "10-A", "10-B",
    "11-A", "11-B"
)

private val DEFAULT_SHIFT_1_TIMES = listOf(
    PeriodTime(1, "08:00", "08:45", 10),
    PeriodTime(2, "08:55", "09:40", 10),
    PeriodTime(3, "09:50", "10:35", 10),
    PeriodTime(4, "10:45", "11:30", 10),
    PeriodTime(5, "11:40", "12:25", 10),
    PeriodTime(6, "12:35", "13:20", 10),
    PeriodTime(7, "13:30", "14:15", 0)
)

private val DEFAULT_SHIFT_2_TIMES = listOf(
    PeriodTime(1, "13:30", "14:15", 10),
    PeriodTime(2, "14:25", "15:10", 10),
    PeriodTime(3, "15:20", "16:05", 10),
    PeriodTime(4, "16:15", "17:00", 10),
    PeriodTime(5, "17:10", "17:55", 10),
    PeriodTime(6, "18:05", "18:50", 10),
    PeriodTime(7, "19:00", "19:45", 0)
)

private val PERIOD_COLORS = listOf(
    Color(0xFF15803D),
    Color(0xFF1D4ED8),
    Color(0xFF0F766E),
    Color(0xFF1E3A8A),
    Color(0xFF047857),
    Color(0xFF2563EB),
    Color(0xFF166534)
)

private fun toCyrillic(text: String): String {
    if (text.isEmpty()) return text
    var s = text
        .replace("O‘", "Ў").replace("o‘", "ў")
        .replace("O'", "Ў").replace("o'", "ў")
        .replace("O`", "Ў").replace("o`", "ў")
        .replace("G‘", "Ғ").replace("g‘", "ғ")
        .replace("G'", "Ғ").replace("g'", "ғ")
        .replace("G`", "Ғ").replace("g`", "ғ")
        .replace("Sh", "Ш").replace("SH", "Ш").replace("sh", "ш")
        .replace("Ch", "Ч").replace("CH", "Ч").replace("ch", "ч")
        .replace("Yo", "Ё").replace("YO", "Ё").replace("yo", "ё")
        .replace("Yu", "Ю").replace("YU", "Ю").replace("yu", "ю")
        .replace("Ya", "Я").replace("YA", "Я").replace("ya", "я")
        .replace("Ye", "Е").replace("YE", "Е").replace("ye", "е")

    val map = mapOf(
        'A' to 'А', 'a' to 'а',
        'B' to 'Б', 'b' to 'б',
        'D' to 'Д', 'd' to 'д',
        'E' to 'Э', 'e' to 'э',
        'F' to 'Ф', 'f' to 'ф',
        'G' to 'Г', 'g' to 'г',
        'H' to 'Ҳ', 'h' to 'ҳ',
        'I' to 'И', 'i' to 'и',
        'J' to 'Ж', 'j' to 'ж',
        'K' to 'К', 'k' to 'к',
        'L' to 'Л', 'l' to 'л',
        'M' to 'М', 'm' to 'м',
        'N' to 'Н', 'n' to 'н',
        'O' to 'О', 'o' to 'о',
        'P' to 'П', 'p' to 'п',
        'Q' to 'Қ', 'q' to 'қ',
        'R' to 'Р', 'r' to 'р',
        'S' to 'С', 's' to 'с',
        'T' to 'Т', 't' to 'т',
        'U' to 'У', 'u' to 'у',
        'V' to 'В', 'v' to 'в',
        'X' to 'Х', 'x' to 'х',
        'Y' to 'Й', 'y' to 'й',
        'Z' to 'З', 'z' to 'з',
        '\'' to 'ъ', '’' to 'ъ', '`' to 'ъ'
    )
    return buildString(s.length) {
        for (ch in s) append(map[ch] ?: ch)
    }
}

private fun toLatin(text: String): String {
    if (text.isEmpty()) return text
    val map = mapOf(
        "А" to "A", "а" to "a",
        "Б" to "B", "б" to "b",
        "В" to "V", "в" to "v",
        "Г" to "G", "г" to "g",
        "Д" to "D", "д" to "d",
        "Е" to "E", "е" to "e",
        "Ё" to "Yo", "ё" to "yo",
        "Ж" to "J", "ж" to "j",
        "З" to "Z", "з" to "z",
        "И" to "I", "и" to "i",
        "Й" to "Y", "й" to "y",
        "К" to "K", "к" to "k",
        "Л" to "L", "л" to "l",
        "М" to "M", "м" to "m",
        "Н" to "N", "н" to "n",
        "О" to "O", "о" to "o",
        "П" to "P", "п" to "p",
        "Р" to "R", "р" to "r",
        "С" to "S", "с" to "s",
        "Т" to "T", "т" to "t",
        "У" to "U", "у" to "u",
        "Ф" to "F", "ф" to "f",
        "Х" to "X", "х" to "x",
        "Ц" to "Ts", "ц" to "ts",
        "Ч" to "Ch", "ч" to "ch",
        "Ш" to "Sh", "ш" to "sh",
        "Щ" to "Shch", "щ" to "shch",
        "Ъ" to "’", "ъ" to "’",
        "Ы" to "I", "ы" to "i",
        "Ь" to "", "ь" to "",
        "Э" to "E", "э" to "e",
        "Ю" to "Yu", "ю" to "yu",
        "Я" to "Ya", "я" to "ya",
        "Ў" to "O‘", "ў" to "o‘",
        "Қ" to "Q", "қ" to "q",
        "Ғ" to "G‘", "ғ" to "g‘",
        "Ҳ" to "H", "ҳ" to "h"
    )
    var res = text
    for ((k, v) in map) res = res.replace(k, v)
    return res
}

private fun formatScript(text: String, isCyrillic: Boolean): String =
    if (isCyrillic) toCyrillic(text) else toLatin(text)

private fun detectDayOrNull(raw: String): String? {
    val low = raw.trim().lowercase()
    return when {
        low.contains("dush") || low.contains("душ") -> "Dushanba"
        low.contains("sesh") || low.contains("сеш") -> "Seshanba"
        low.contains("chor") || low.contains("чор") -> "Chorshanba"
        low.contains("pay") || low.contains("пай") -> "Payshanba"
        low.contains("jum") || low.contains("жум") -> "Juma"
        low.contains("shan") || low.contains("шан") -> "Shanba"
        else -> null
    }
}

private fun normalizeDayCanonical(raw: String): String = detectDayOrNull(raw) ?: "Dushanba"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF1D4ED8),
                    secondary = Color(0xFF15803D),
                    background = Color(0xFFF8FAFC),
                    surface = Color.White,
                    error = Color(0xFFDC2626)
                )
            ) {
                EMaktabScheduleApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EMaktabScheduleApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("emaktab_schedule_prefs", Context.MODE_PRIVATE) }

    var isCyrillic by remember { mutableStateOf(prefs.getBoolean("is_cyrillic", false)) }
    fun tr(s: String): String = formatScript(s, isCyrillic)

    var isLoggedIn by remember { mutableStateOf(prefs.getBoolean("is_logged_in", false)) }
    var currentUser by remember { mutableStateOf(prefs.getString("current_user", "Admin") ?: "Admin") }

    var entries by remember { mutableStateOf(loadEntries(prefs.getString("entries_json", null))) }
    var classesList by remember { mutableStateOf(loadClasses(prefs.getString("classes_json", null))) }
    var shift1Times by remember {
        mutableStateOf(loadPeriodTimes(prefs.getString("shift1_times_json", null), DEFAULT_SHIFT_1_TIMES))
    }
    var shift2Times by remember {
        mutableStateOf(loadPeriodTimes(prefs.getString("shift2_times_json", null), DEFAULT_SHIFT_2_TIMES))
    }
    var adminPin by remember { mutableStateOf(prefs.getString("admin_pin", "1234") ?: "1234") }
    var isAdminUnlocked by remember { mutableStateOf(false) }

    var selectedShift by remember { mutableIntStateOf(1) }
    var selectedClass by remember { mutableStateOf(if ("5-A" in classesList) "5-A" else (classesList.firstOrNull() ?: "1-A")) }
    var selectedDay by remember { mutableStateOf(BASE_DAYS.first()) }
    var selectedTab by remember { mutableIntStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }

    var showAddClassDialog by remember { mutableStateOf(false) }
    var showEntryDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ScheduleEntry?>(null) }
    var dialogDay by remember { mutableStateOf(BASE_DAYS.first()) }
    var dialogPeriod by remember { mutableIntStateOf(1) }

    var showBellDialog by remember { mutableStateOf(false) }
    var showAutoDialog by remember { mutableStateOf(false) }
    var showDocImportDialog by remember { mutableStateOf(false) }
    var showAdminDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var isReadingImage by remember { mutableStateOf(false) }

    fun saveEntries(updated: List<ScheduleEntry>) {
        entries = updated
        prefs.edit().putString("entries_json", encodeEntries(updated)).apply()
    }

    fun saveClasses(updated: List<String>) {
        classesList = updated
        prefs.edit().putString("classes_json", JSONArray(updated).toString()).apply()
        if (updated.isNotEmpty() && selectedClass !in updated) {
            selectedClass = updated.first()
        }
    }

    fun saveShift1Times(updated: List<PeriodTime>) {
        shift1Times = updated
        prefs.edit().putString("shift1_times_json", encodePeriodTimes(updated)).apply()
    }

    fun saveShift2Times(updated: List<PeriodTime>) {
        shift2Times = updated
        prefs.edit().putString("shift2_times_json", encodePeriodTimes(updated)).apply()
    }

    fun saveAdminPin(newPin: String) {
        adminPin = newPin
        prefs.edit().putString("admin_pin", newPin).apply()
    }

    fun getTimeForPeriod(shift: Int, period: Int): PeriodTime {
        val list = if (shift == 2) shift2Times else shift1Times
        val defaults = if (shift == 2) DEFAULT_SHIFT_2_TIMES else DEFAULT_SHIFT_1_TIMES
        return list.find { it.period == period } ?: defaults.first { it.period == period }
    }

    fun getConflictReasons(entry: ScheduleEntry): List<String> {
        val sameSlot = entries.filter {
            it.shift == entry.shift && it.day == entry.day && it.period == entry.period && it.id != entry.id
        }
        val reasons = mutableListOf<String>()
        if (sameSlot.any { it.className.equals(entry.className, ignoreCase = true) }) {
            reasons.add("${entry.className} (${entry.day}, ${entry.period}-soat)")
        }
        if (entry.teacher.isNotBlank() &&
            entry.teacher != "Ko'rsatilmagan" &&
            entry.teacher != "Кўрсатилмаган" &&
            sameSlot.any { it.teacher.equals(entry.teacher, ignoreCase = true) }
        ) {
            reasons.add("${entry.teacher} (${entry.day}, ${entry.period}-soat)")
        }
        return reasons
    }

    fun hasConflict(entry: ScheduleEntry): Boolean = getConflictReasons(entry).isNotEmpty()

    fun mergeImportedEntries(
        parsed: List<ScheduleEntry>,
        newTimes: List<PeriodTime>?,
        shift: Int
    ): Int {
        if (newTimes != null) {
            if (shift == 2) saveShift2Times(newTimes) else saveShift1Times(newTimes)
        }
        if (parsed.isEmpty()) return 0

        val extraClasses = parsed.map { it.className }.filter { cls ->
            classesList.none { it.equals(cls, ignoreCase = true) }
        }
        if (extraClasses.isNotEmpty()) {
            saveClasses(classesList + extraClasses)
        }

        // Бир хил кун+соат+синф+фан такрорланмаслиги учун текшириш
        val filteredNew = parsed.filterNot { candidate ->
            entries.any { existing ->
                existing.shift == candidate.shift &&
                    existing.day == candidate.day &&
                    existing.period == candidate.period &&
                    existing.className.equals(candidate.className, true) &&
                    existing.subject.equals(candidate.subject, true)
            }
        }
        val finalToAdd = if (filteredNew.isNotEmpty()) filteredNew else parsed
        saveEntries(entries + finalToAdd)
        selectedShift = shift
        selectedClass = finalToAdd.first().className
        return finalToAdd.size
    }

    fun applyImportedText(rawText: String, targetClass: String, shift: Int, fallbackDay: String): Int {
        val (parsed, newTimes) = parseScheduleLines(rawText, targetClass, shift, fallbackDay)
        return mergeImportedEntries(parsed, newTimes, shift)
    }

    // Ақлли расмдан импорт (координата ва блок/сатрлар бўйича таҳлил, тамом!)
    val smartImageImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            isReadingImage = true
            try {
                val image = InputImage.fromFilePath(context, uri)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        val (parsed, newTimes) = parseSmartVisionText(
                            visionText = visionText,
                            targetClass = selectedClass,
                            shift = selectedShift,
                            fallbackDay = selectedDay
                        )
                        val count = mergeImportedEntries(parsed, newTimes, selectedShift)
                        isReadingImage = false
                        if (count > 0) {
                            Toast.makeText(context, tr("Rasmdan $count ta dars aniqlandi. Tamom!"), Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(context, tr("Rasmdan dars matni topilmadi"), Toast.LENGTH_SHORT).show()
                        }
                    }
                    .addOnFailureListener { e ->
                        isReadingImage = false
                        Toast.makeText(context, tr("Rasmni o'qishda xato: ${e.message}"), Toast.LENGTH_LONG).show()
                    }
            } catch (e: Exception) {
                isReadingImage = false
                Toast.makeText(context, tr("Rasm ochilmadi: ${e.message}"), Toast.LENGTH_LONG).show()
            }
        }
    }

    if (!isLoggedIn) {
        LoginScreen(
            isCyrillic = isCyrillic,
            onToggleScript = {
                isCyrillic = !isCyrillic
                prefs.edit().putBoolean("is_cyrillic", isCyrillic).apply()
            },
            initialUser = currentUser,
            adminPin = adminPin,
            onLoginSuccess = { username ->
                currentUser = username.ifBlank { "Foydalanuvchi" }
                isLoggedIn = true
                prefs.edit()
                    .putBoolean("is_logged_in", true)
                    .putString("current_user", currentUser)
                    .apply()
            }
        )
        return
    }

    fun exportToExcelCsv() {
        if (entries.isEmpty()) {
            Toast.makeText(context, tr("Eksport qilish uchun jadval bo'sh"), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "eMaktab_Dars_Jadvali.csv")

            val sorted = entries.sortedWith(
                compareBy(
                    { it.shift },
                    { BASE_DAYS.indexOf(it.day).let { idx -> if (idx == -1) 99 else idx } },
                    { it.period },
                    { it.className }
                )
            )

            val sb = StringBuilder()
            sb.append("\uFEFF")
            sb.append(tr("Smena;Kun;Dars soati;Boshlanish;Tugash;Tanaffus(min);Sinf;Fan;O'qituvchi;Xona\n"))
            sorted.forEach { item ->
                val pTime = getTimeForPeriod(item.shift, item.period)
                sb.append(
                    "${item.shift}-${tr("smena")};${tr(item.day)};${item.period}-${tr("soat")};" +
                        "${pTime.startTime};${pTime.endTime};${pTime.breakMinutes};" +
                        "${tr(item.className.replace(";", ","))};${tr(item.subject.replace(";", ","))};" +
                        "${tr(item.teacher.replace(";", ","))};${tr(item.room.replace(";", ","))}\n"
                )
            }

            file.writeText(sb.toString(), Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, tr("eMaktab Dars Jadvali"))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, tr("Excel / Ulashish")))
        } catch (e: Exception) {
            Toast.makeText(context, tr("Eksport xatosi: ${e.message}"), Toast.LENGTH_LONG).show()
        }
    }

    val shiftEntries = entries.filter { it.shift == selectedShift }
    val dayShiftEntries = shiftEntries.filter { it.day == selectedDay }
    val classWeeklyEntries = shiftEntries.filter { it.className.equals(selectedClass, ignoreCase = true) }

    // 1. Паралел дарсларни аниқлаш
    val conflictingEntries = remember(entries) {
        entries.filter { hasConflict(it) }
    }

    val searchedEntries = dayShiftEntries.filter { item ->
        searchQuery.isBlank() ||
            item.className.contains(searchQuery.trim(), ignoreCase = true) ||
            item.teacher.contains(searchQuery.trim(), ignoreCase = true) ||
            item.subject.contains(searchQuery.trim(), ignoreCase = true) ||
            item.room.contains(searchQuery.trim(), ignoreCase = true) ||
            tr(item.className).contains(searchQuery.trim(), ignoreCase = true) ||
            tr(item.teacher).contains(searchQuery.trim(), ignoreCase = true) ||
            tr(item.subject).contains(searchQuery.trim(), ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1D4ED8),
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                title = {
                    Column {
                        Text(
                            text = tr("eMaktab Jadval"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1
                        )
                        Text(
                            text = tr("$currentUser • $selectedShift-smena • $selectedClass"),
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            isCyrillic = !isCyrillic
                            prefs.edit().putBoolean("is_cyrillic", isCyrillic).apply()
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp)
                    ) {
                        Icon(Icons.Default.Translate, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = if (isCyrillic) "LOT" else "КИР",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = { smartImageImportLauncher.launch("image/*") }) {
                        Icon(
                            Icons.Default.ImageSearch,
                            contentDescription = tr("Rasmdan import"),
                            tint = if (isReadingImage) Color(0xFF86EFAC) else Color.White
                        )
                    }
                    IconButton(onClick = { showDocImportDialog = true }) {
                        Icon(Icons.Default.Description, contentDescription = tr("Excel va Word import"))
                    }
                    IconButton(onClick = { showAutoDialog = true }) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = tr("Avtomatik jadval"))
                    }
                    IconButton(onClick = { showBellDialog = true }) {
                        Icon(Icons.Default.Schedule, contentDescription = tr("Dars vaqtlari"))
                    }
                    IconButton(onClick = { exportToExcelCsv() }) {
                        Icon(Icons.Default.TableView, contentDescription = tr("Excel eksport"))
                    }
                    IconButton(onClick = { showBackupDialog = true }) {
                        Icon(Icons.Default.Backup, contentDescription = tr("Zaxira"))
                    }
                    IconButton(onClick = { showAdminDialog = true }) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = tr("Admin"),
                            tint = if (isAdminUnlocked) Color(0xFF86EFAC) else Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            isLoggedIn = false
                            isAdminUnlocked = false
                            prefs.edit().putBoolean("is_logged_in", false).apply()
                        }
                    ) {
                        Icon(Icons.Default.ExitToApp, contentDescription = tr("Chiqish"))
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingEntry = null
                    dialogDay = selectedDay
                    dialogPeriod = 1
                    showEntryDialog = true
                },
                containerColor = Color(0xFF15803D),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = tr("Dars qo'shish"))
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF8FAFC))
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (isReadingImage) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
            }

            // Паралел дарс огоҳлантириш баннери
            if (conflictingEntries.isNotEmpty()) {
                val firstConflict = conflictingEntries.first()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clickable {
                            editingEntry = firstConflict
                            showEntryDialog = true
                        },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                    border = BorderStroke(1.5.dp, Color(0xFFDC2626))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("OGOHLANTIRISH: ${conflictingEntries.size} ta parallel dars aniqlandi!"),
                                color = Color(0xFF991B1B),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = tr(
                                    "${firstConflict.shift}-smena • ${firstConflict.day} • ${firstConflict.period}-soat • " +
                                        "${firstConflict.className} (${firstConflict.subject} — ${firstConflict.teacher})"
                                ),
                                color = Color(0xFFB91C1C),
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 1. Smena + Sinf
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1, 2).forEach { s ->
                    val active = selectedShift == s
                    FilterChip(
                        selected = active,
                        onClick = { selectedShift = s },
                        label = { Text(tr("$s-smena"), fontWeight = FontWeight.Bold, fontSize = 14.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF15803D),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White,
                            labelColor = Color(0xFF0F172A)
                        )
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Surface(color = Color(0xFFDBEAFE), shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = tr("Sinf: $selectedClass"),
                        color = Color(0xFF1E3A8A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 2. Sinf tanlash + Sinf qo'shish
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Sinf tanlash"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                        TextButton(
                            onClick = { showAddClassDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("Sinf qo'shish"), color = Color(0xFF15803D), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        classesList.forEach { cls ->
                            val isClsSelected = cls.equals(selectedClass, ignoreCase = true)
                            FilterChip(
                                selected = isClsSelected,
                                onClick = { selectedClass = cls },
                                label = {
                                    Text(
                                        text = tr(cls),
                                        fontWeight = if (isClsSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF15803D),
                                    selectedLabelColor = Color.White,
                                    containerColor = Color(0xFFF1F5F9),
                                    labelColor = Color(0xFF0F172A)
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3. Bo'limlar: Haftalik | Umumiy | O'qituvchi | Fan | Dars soati
            val tabTitles = listOf("Haftalik", "Umumiy", "O'qituvchi", "Fan", "Dars soati")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabTitles.forEachIndexed { index, title ->
                    val active = selectedTab == index
                    FilterChip(
                        selected = active,
                        onClick = { selectedTab = index },
                        label = {
                            Text(
                                text = tr(title),
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF1D4ED8),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White,
                            labelColor = Color(0xFF1E293B)
                        )
                    )
                }
            }

            if (selectedTab in listOf(2, 3, 4)) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BASE_DAYS.forEach { d ->
                        val active = d == selectedDay
                        FilterChip(
                            selected = active,
                            onClick = { selectedDay = d },
                            label = { Text(tr(d), fontSize = 13.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF15803D),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White,
                                labelColor = Color(0xFF1E293B)
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    label = { Text(tr("Sinf, fan, o'qituvchi yoki xonani topish")) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(BASE_DAYS) { day ->
                            val dayLessons = classWeeklyEntries.filter { it.day == day }.sortedBy { it.period }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tr("$selectedClass — $day ($selectedShift-smena)"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = Color(0xFF1E3A8A)
                                        )
                                        TextButton(
                                            onClick = {
                                                editingEntry = null
                                                dialogDay = day
                                                dialogPeriod = (dayLessons.maxOfOrNull { it.period } ?: 0) + 1
                                                showEntryDialog = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                        ) {
                                            Text(tr("+ Dars"), color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    if (dayLessons.isEmpty()) {
                                        Text(
                                            text = tr("Dars kiritilmagan. «+ Dars» bosib qo'shing."),
                                            color = Color(0xFF64748B),
                                            fontSize = 14.sp,
                                            modifier = Modifier.clickable {
                                                editingEntry = null
                                                dialogDay = day
                                                dialogPeriod = 1
                                                showEntryDialog = true
                                            }
                                        )
                                    } else {
                                        dayLessons.forEach { lesson ->
                                            val pTime = getTimeForPeriod(lesson.shift, lesson.period)
                                            val conflict = hasConflict(lesson)
                                            val badgeColor = PERIOD_COLORS[(lesson.period - 1) % PERIOD_COLORS.size]

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (conflict) Color(0xFFFEF2F2) else Color(0xFFF8FAFC))
                                                    .clickable {
                                                        editingEntry = lesson
                                                        showEntryDialog = true
                                                    }
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (conflict) Color(0xFFDC2626) else badgeColor)
                                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                                ) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Text(
                                                            text = tr("${lesson.period}-soat"),
                                                            color = Color.White,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp
                                                        )
                                                        Text(
                                                            text = "${pTime.startTime}-${pTime.endTime}",
                                                            color = Color.White.copy(alpha = 0.92f),
                                                            fontSize = 10.sp
                                                        )
                                                    }
                                                }

                                                Spacer(modifier = Modifier.width(10.dp))

                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = tr(lesson.subject),
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 15.sp,
                                                            color = Color(0xFF0F172A)
                                                        )
                                                        if (conflict) {
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Icon(
                                                                Icons.Default.Warning,
                                                                contentDescription = null,
                                                                tint = Color(0xFFDC2626),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = tr("O'qituvchi: ${lesson.teacher}") +
                                                            if (lesson.room.isNotBlank()) tr(" • ${lesson.room}") else "",
                                                        fontSize = 13.sp,
                                                        color = Color(0xFF475569)
                                                    )
                                                    if (conflict) {
                                                        Text(
                                                            text = tr("Parallel dars mavjud!"),
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFFDC2626)
                                                        )
                                                    }
                                                }

                                                IconButton(
                                                    onClick = { saveEntries(entries.filterNot { it.id == lesson.id }) }
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFF64748B))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    HorizontalScheduleMatrix(
                        selectedClass = tr(selectedClass),
                        selectedShift = selectedShift,
                        lessons = classWeeklyEntries,
                        isCyrillic = isCyrillic,
                        getPeriodTime = { p -> getTimeForPeriod(selectedShift, p) },
                        hasConflict = ::hasConflict,
                        onCellClick = { day, period, existing ->
                            editingEntry = existing
                            dialogDay = day
                            dialogPeriod = period
                            showEntryDialog = true
                        }
                    )
                }

                2 -> {
                    val grouped = searchedEntries.groupBy { it.teacher.ifBlank { "Ko'rsatilmagan" } }.toSortedMap()
                    if (grouped.isEmpty()) {
                        EmptyInfoCard(tr("Tanlangan kun va smenada o'qituvchi darslari topilmadi"))
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 80.dp)
                        ) {
                            items(grouped.entries.toList()) { (teacherName, list) ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(tr(teacherName), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                            Text(tr("${list.size} soat"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF15803D))
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        list.sortedBy { it.period }.forEach { item ->
                                            val t = getTimeForPeriod(item.shift, item.period)
                                            val itemConflict = hasConflict(item)
                                            Text(
                                                text = tr("• ${item.period}-soat (${t.startTime}–${t.endTime}): ${item.className} — ${item.subject}") +
                                                    if (item.room.isNotBlank()) tr(" [${item.room}]") else "" +
                                                    if (itemConflict) tr(" [PARALLEL!]") else "",
                                                fontSize = 13.sp,
                                                fontWeight = if (itemConflict) FontWeight.Bold else FontWeight.Normal,
                                                color = if (itemConflict) Color(0xFFDC2626) else Color(0xFF334155),
                                                modifier = Modifier
                                                    .padding(vertical = 2.dp)
                                                    .clickable {
                                                        editingEntry = item
                                                        showEntryDialog = true
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    val grouped = searchedEntries.groupBy { it.subject.ifBlank { "Fan ko'rsatilmagan" } }.toSortedMap()
                    if (grouped.isEmpty()) {
                        EmptyInfoCard(tr("Tanlangan kun va smenada fanlar topilmadi"))
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 80.dp)
                        ) {
                            items(grouped.entries.toList()) { (subjectName, list) ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(tr(subjectName), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1E3A8A))
                                            Text(tr("${list.size} ta dars"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1D4ED8))
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        list.sortedBy { it.period }.forEach { item ->
                                            val t = getTimeForPeriod(item.shift, item.period)
                                            Text(
                                                text = tr("• ${item.className} • ${item.period}-soat (${t.startTime}–${t.endTime}) • ${item.teacher}") +
                                                    if (item.room.isNotBlank()) tr(" • ${item.room}") else "",
                                                fontSize = 13.sp,
                                                color = Color(0xFF334155),
                                                modifier = Modifier
                                                    .padding(vertical = 2.dp)
                                                    .clickable {
                                                        editingEntry = item
                                                        showEntryDialog = true
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(PERIODS) { period ->
                            val t = getTimeForPeriod(selectedShift, period)
                            val list = searchedEntries.filter { it.period == period }.sortedBy { it.className }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = tr("$period-soat: ${t.startTime} – ${t.endTime}") +
                                            if (t.breakMinutes > 0) tr(" (Tanaffus: ${t.breakMinutes} daq)") else "",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color(0xFF15803D)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    if (list.isEmpty()) {
                                        Text(tr("Dars yo'q"), fontSize = 13.sp, color = Color(0xFF64748B))
                                    } else {
                                        list.forEach { item ->
                                            Text(
                                                text = tr("• ${item.className}: ${item.subject} (${item.teacher})") +
                                                    if (item.room.isNotBlank()) tr(" • ${item.room}") else "",
                                                fontSize = 13.sp,
                                                color = Color(0xFF0F172A),
                                                modifier = Modifier
                                                    .padding(vertical = 2.dp)
                                                    .clickable {
                                                        editingEntry = item
                                                        showEntryDialog = true
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDocImportDialog) {
        ExcelWordImportDialog(
            isCyrillic = isCyrillic,
            defaultShift = selectedShift,
            defaultClass = selectedClass,
            defaultDay = selectedDay,
            onDismiss = { showDocImportDialog = false },
            onImportText = { raw ->
                val count = applyImportedText(raw, selectedClass, selectedShift, selectedDay)
                showDocImportDialog = false
                Toast.makeText(context, tr("$count ta dars import qilindi"), Toast.LENGTH_LONG).show()
            }
        )
    }

    if (showAddClassDialog) {
        var newClassName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddClassDialog = false },
            title = { Text(tr("Yangi sinf qo'shish")) },
            text = {
                OutlinedTextField(
                    value = newClassName,
                    onValueChange = { newClassName = it },
                    label = { Text(tr("Sinf nomi (masalan: 7-V)")) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newClassName.trim()
                        if (trimmed.isNotEmpty()) {
                            if (classesList.none { it.equals(trimmed, ignoreCase = true) }) {
                                saveClasses(classesList + trimmed)
                            }
                            selectedClass = trimmed
                            showAddClassDialog = false
                        }
                    }
                ) { Text(tr("Qo'shish")) }
            },
            dismissButton = { TextButton(onClick = { showAddClassDialog = false }) { Text(tr("Bekor qilish")) } }
        )
    }

    if (showEntryDialog) {
        EntryEditorDialog(
            isCyrillic = isCyrillic,
            initial = editingEntry,
            defaultShift = selectedShift,
            defaultDay = dialogDay,
            defaultPeriod = dialogPeriod,
            defaultClass = selectedClass,
            classesList = classesList,
            shift1Times = shift1Times,
            shift2Times = shift2Times,
            onDismiss = {
                showEntryDialog = false
                editingEntry = null
            },
            onSave = { saved ->
                val warnings = getConflictReasons(saved)
                if (warnings.isNotEmpty()) {
                    Toast.makeText(
                        context,
                        tr("Diqqat! Parallel dars: ${warnings.joinToString(", ")}"),
                        Toast.LENGTH_LONG
                    ).show()
                }
                if (saved.className.isNotBlank() && classesList.none { it.equals(saved.className, true) }) {
                    saveClasses(classesList + saved.className)
                }
                val updated = if (editingEntry != null) {
                    entries.map { if (it.id == saved.id) saved else it }
                } else {
                    entries + saved
                }
                saveEntries(updated)
                selectedShift = saved.shift
                selectedClass = saved.className
                selectedDay = saved.day
                showEntryDialog = false
                editingEntry = null
            }
        )
    }

    if (showBellDialog) {
        BellAndBreakDialog(
            isCyrillic = isCyrillic,
            initialShift = selectedShift,
            shift1Times = shift1Times,
            shift2Times = shift2Times,
            onDismiss = { showBellDialog = false },
            onSave = { s1, s2 ->
                saveShift1Times(s1)
                saveShift2Times(s2)
                showBellDialog = false
                Toast.makeText(context, tr("Dars vaqtlari saqlandi"), Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAutoDialog) {
        AutoScheduleDialog(
            isCyrillic = isCyrillic,
            existingEntries = entries,
            defaultShift = selectedShift,
            defaultClass = selectedClass,
            onDismiss = { showAutoDialog = false },
            onGenerate = { generated, shiftNum, replaceShift ->
                val finalList = if (replaceShift) {
                    entries.filterNot { it.shift == shiftNum } + generated
                } else {
                    entries + generated
                }
                saveEntries(finalList)
                selectedShift = shiftNum
                showAutoDialog = false
                Toast.makeText(context, tr("$shiftNum-smena uchun ${generated.size} ta dars tuzildi"), Toast.LENGTH_LONG).show()
            }
        )
    }

    if (showBackupDialog) {
        BackupAndDbDialog(
            isCyrillic = isCyrillic,
            entriesJson = encodeEntries(entries),
            onDismiss = { showBackupDialog = false },
            onRestore = { restoredJson ->
                val restored = loadEntries(restoredJson)
                if (restored.isNotEmpty()) {
                    val restoredClasses = restored.map { it.className }.distinct()
                    saveClasses((classesList + restoredClasses).distinct())
                    saveEntries(restored)
                    Toast.makeText(context, tr("Zaxira tiklandi (${restored.size} ta dars)"), Toast.LENGTH_SHORT).show()
                }
                showBackupDialog = false
            }
        )
    }

    if (showAdminDialog) {
        AdminPinDialog(
            isCyrillic = isCyrillic,
            isUnlocked = isAdminUnlocked,
            currentPin = adminPin,
            onDismiss = { showAdminDialog = false },
            onUnlock = { enteredPin ->
                if (enteredPin == adminPin) {
                    isAdminUnlocked = true
                    showAdminDialog = false
                } else {
                    Toast.makeText(context, tr("PIN-kod noto'g'ri"), Toast.LENGTH_SHORT).show()
                }
            },
            onChangePin = { newPin ->
                if (newPin.length >= 4) {
                    saveAdminPin(newPin)
                    isAdminUnlocked = true
                    showAdminDialog = false
                }
            },
            onLock = {
                isAdminUnlocked = false
                showAdminDialog = false
            },
            onClearAll = {
                saveEntries(emptyList())
                showAdminDialog = false
            }
        )
    }
}

// Ақлли OCR таҳлилчи: блок ва сатр координаталарига қараб дунё/горизонтал/вертикал сатрларни ажратади
private fun parseSmartVisionText(
    visionText: Text,
    targetClass: String,
    shift: Int,
    fallbackDay: String
): Pair<List<ScheduleEntry>, List<PeriodTime>?> {
    val timeRegex = Regex("""(\d{1,2}:\d{2})\s*[-–]\s*(\d{1,2}:\d{2})""")
    val classRegex = Regex("""\b(1[01]|[1-9])\s*[-–]?\s*[A-Za-zА-Яа-яЎўҚқҒғҲҳ]\b""")
    val roomRegex = Regex("""(?i)\b(\d{1,3}\s*[-–]?\s*(xona|хона|kabinet|кабинет)|kabinet\s*yo['’`]?q|кабинет\s*йўқ)\b""")

    val baseTimes = (if (shift == 2) DEFAULT_SHIFT_2_TIMES else DEFAULT_SHIFT_1_TIMES).toMutableList()
    var timesChanged = false

    data class VisualLine(val text: String, val top: Int, val left: Int)

    val visualLines = mutableListOf<VisualLine>()
    for (block in visionText.textBlocks) {
        for (line in block.lines) {
            val cleaned = line.text.trim()
            if (cleaned.isNotEmpty()) {
                val box = line.boundingBox
                visualLines.add(VisualLine(cleaned, box?.top ?: 0, box?.left ?: 0))
            }
        }
    }

    if (visualLines.isEmpty()) {
        return parseScheduleLines(visionText.text, targetClass, shift, fallbackDay)
    }

    // Бир хил горизонтал қаторга тушган элементларни бирлаштириш (жадвал қаторлари учун)
    val sorted = visualLines.sortedWith(compareBy({ it.top }, { it.left }))
    val mergedRows = mutableListOf<List<VisualLine>>()
    for (item in sorted) {
        val lastRow = mergedRows.lastOrNull()
        val lastAvgTop = lastRow?.map { it.top }?.average() ?: -9999.0
        if (lastRow != null && kotlin.math.abs(item.top - lastAvgTop) <= 28) {
            mergedRows[mergedRows.lastIndex] = (lastRow + item).sortedBy { it.left }
        } else {
            mergedRows.add(listOf(item))
        }
    }

    val result = mutableListOf<ScheduleEntry>()
    val baseId = System.currentTimeMillis()
    var currentDay = fallbackDay
    var currentPeriod = 1
    var currentClass = targetClass

    mergedRows.forEachIndexed { rowIdx, rowItems ->
        val rowJoined = rowItems.joinToString(" ") { it.text }

        // Синф номи борми?
        classRegex.find(rowJoined)?.value?.let { foundCls ->
            currentClass = foundCls.replace(" ", "").uppercase()
        }

        // Ҳафта куни борми?
        val foundDay = rowItems.firstNotNullOfOrNull { detectDayOrNull(it.text) }
        if (foundDay != null && rowJoined.length < 36) {
            currentDay = foundDay
        }

        // Вақт оралиғи борми?
        val tm = timeRegex.find(rowJoined)
        if (tm != null) {
            val st = tm.groupValues[1]
            val en = tm.groupValues[2]
            val pMatch = rowItems.firstNotNullOfOrNull { v ->
                v.text.trim().toIntOrNull()?.takeIf { it in 1..7 }
            } ?: currentPeriod
            currentPeriod = pMatch
            val tObj = baseTimes.first { it.period == currentPeriod }
            baseTimes[currentPeriod - 1] = tObj.copy(startTime = st, endTime = en)
            timesChanged = true
        }

        // Агар фақат 1..7 сони бўлса — дарс соати
        val standalonePeriod = rowJoined.trim().toIntOrNull()
        if (standalonePeriod != null && standalonePeriod in 1..7 && tm == null) {
            currentPeriod = standalonePeriod
            return@forEachIndexed
        }

        // Хона / кабинетни ажратиш
        val roomMatch = roomRegex.find(rowJoined)?.value?.trim() ?: ""

        // Тозаланган матн (вақт, кун сарлавҳаси ва хонани олиб ташлаш)
        val withoutNoise = rowJoined
            .replace(timeRegex, "")
            .replace(roomRegex, "")
            .replace(Regex("""(?i)\b(dushanba|seshanba|chorshanba|payshanba|juma|shanba|душанба|сешанба|чоршанба|пайшанба|жума|шанба)\b"""), "")
            .trim()

        if (withoutNoise.isBlank() || withoutNoise.length < 2) return@forEachIndexed

        // Фан ва ўқитувчини ажратиш (агар "|" ёки "/" ёки "-" билан ёки алоҳида устунда бўлса)
        val parts = withoutNoise.split(Regex("""\s*\|\s*|\s*/\s*""")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size >= 2) {
            val subj = parts[0]
            val teach = parts[1]
            val rm = parts.getOrNull(2) ?: roomMatch
            result.add(
                ScheduleEntry(
                    id = baseId + rowIdx,
                    shift = shift,
                    day = currentDay,
                    period = currentPeriod,
                    className = currentClass,
                    subject = subj,
                    teacher = teach,
                    room = rm
                )
            )
            return@forEachIndexed
        }

        // Агар қатор фақат ўқитувчи Ф.И.Ш. (масалан: "AXMATOVA G.F." ёки "Karimova M.A.") бўлса, аввалги дарсга қўшиш
        val isTeacherOnly = withoutNoise.matches(Regex("""^[A-ZА-ЯЁЎҚҒҲa-zа-яёўқғҳ’'`.-]+\s+[A-ZА-ЯЁЎҚҒҲ]\.[A-ZА-ЯЁЎҚҒҲ]?\.?$"""))
        val prev = result.lastOrNull()
        if (isTeacherOnly && prev != null && prev.day == currentDay && prev.period == currentPeriod) {
            result[result.lastIndex] = prev.copy(
                teacher = if (prev.teacher == "Ko'rsatilmagan") withoutNoise else prev.teacher,
                room = if (prev.room.isBlank() && roomMatch.isNotBlank()) roomMatch else prev.room
            )
            return@forEachIndexed
        }

        // Агар фақат хона бўлса, аввалги дарс хонасига қўшиш
        if (withoutNoise.isEmpty() && roomMatch.isNotBlank() && prev != null) {
            result[result.lastIndex] = prev.copy(room = roomMatch)
            return@forEachIndexed
        }

        result.add(
            ScheduleEntry(
                id = baseId + rowIdx,
                shift = shift,
                day = currentDay,
                period = currentPeriod,
                className = currentClass,
                subject = withoutNoise,
                teacher = "Ko'rsatilmagan",
                room = roomMatch
            )
        )
    }

    return Pair(result, if (timesChanged) baseTimes else null)
}

@Composable
private fun LoginScreen(
    isCyrillic: Boolean,
    onToggleScript: () -> Unit,
    initialUser: String,
    adminPin: String,
    onLoginSuccess: (String) -> Unit
) {
    fun tr(s: String) = formatScript(s, isCyrillic)
    var username by remember { mutableStateOf(initialUser) }
    var pinCode by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEFF6FF))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFBFDBFE))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("eMaktab Jadval"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = Color(0xFF1D4ED8)
                    )
                    FilterChip(
                        selected = isCyrillic,
                        onClick = onToggleScript,
                        label = { Text(if (isCyrillic) "Кирилл" else "Lotin") }
                    )
                }

                Text(text = tr("Dasturga kirish"), fontSize = 14.sp, color = Color(0xFF475569))

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(tr("Foydalanuvchi nomi")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = pinCode,
                    onValueChange = { pinCode = it.filter { ch -> ch.isDigit() } },
                    label = { Text(tr("PIN-kod (ixtiyoriy, standart: $adminPin)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Text(text = tr(errorMsg!!), color = Color(0xFFDC2626), fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        if (pinCode.isNotEmpty() && pinCode != adminPin) {
                            errorMsg = "PIN-kod noto'g'ri"
                        } else {
                            errorMsg = null
                            onLoginSuccess(username.trim().ifEmpty { "Foydalanuvchi" })
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D))
                ) {
                    Text(tr("Kirish"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun ExcelWordImportDialog(
    isCyrillic: Boolean,
    defaultShift: Int,
    defaultClass: String,
    defaultDay: String,
    onDismiss: () -> Unit,
    onImportText: (String) -> Unit
) {
    fun tr(s: String) = formatScript(s, isCyrillic)
    val context = LocalContext.current
    var textInput by remember {
        mutableStateOf(
            "$defaultShift | $defaultDay | 1 | $defaultClass | Matematika | Karimova M.A. | 12-xona\n" +
                "$defaultShift | $defaultDay | 2 | $defaultClass | Ona tili | Rasulov J.T. | 14-xona"
        )
    }

    fun readFileContent(uri: Uri): String {
        val name = uri.lastPathSegment?.lowercase() ?: ""
        return if (name.endsWith(".docx")) {
            val sb = StringBuilder()
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (entry.name == "word/document.xml") {
                            val xml = zip.bufferedReader().readText()
                            val clean = xml
                                .replace(Regex("<w:p[^>]*>"), "\n")
                                .replace(Regex("<[^>]+>"), " ")
                                .replace(Regex("[ \\t]+"), " ")
                            sb.append(clean)
                            break
                        }
                        entry = zip.nextEntry
                    }
                }
            }
            sb.toString()
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            } ?: ""
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val content = readFileContent(uri)
                if (content.isNotBlank()) {
                    textInput = content
                    Toast.makeText(context, tr("Fayl o'qildi"), Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, tr("Faylni o'qishda xato: ${e.message}"), Toast.LENGTH_LONG).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Excel (.csv) va Word (.docx/.txt) import")) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { filePicker.launch("*/*") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                ) {
                    Text(tr("Excel (.csv) yoki Word (.docx/.txt) fayl tanlash"))
                }
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    modifier = Modifier.height(170.dp),
                    label = { Text(tr("Jadval matni (| yoki ; bilan)")) }
                )
            }
        },
        confirmButton = { TextButton(onClick = { onImportText(textInput) }) { Text(tr("Import qilish")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Bekor qilish")) } }
    )
}

private fun parseScheduleLines(
    rawText: String,
    defaultClass: String,
    defaultShift: Int,
    fallbackDay: String
): Pair<List<ScheduleEntry>, List<PeriodTime>?> {
    val timeRegex = Regex("""(\d{1,2}:\d{2})\s*[-–]\s*(\d{1,2}:\d{2})""")
    val baseTimes = (if (defaultShift == 2) DEFAULT_SHIFT_2_TIMES else DEFAULT_SHIFT_1_TIMES).toMutableList()
    var timesChanged = false

    val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val result = mutableListOf<ScheduleEntry>()
    val baseId = System.currentTimeMillis()
    var activeDay = fallbackDay
    var activePeriod = 1

    lines.forEachIndexed { idx, line ->
        val sep = if (line.contains("|")) "|" else if (line.contains(";")) ";" else null
        if (sep != null) {
            val parts = line.split(sep).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 3) {
                val firstDigitShift = parts[0].toIntOrNull()
                if (firstDigitShift == 1 || firstDigitShift == 2) {
                    val sh = firstDigitShift
                    val d = normalizeDayCanonical(parts.getOrElse(1) { fallbackDay })
                    val per = parts.getOrElse(2) { "1" }.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 7) ?: 1
                    val cls = parts.getOrElse(3) { defaultClass }
                    val sub = parts.getOrElse(4) { "" }
                    val tch = parts.getOrElse(5) { "Ko'rsatilmagan" }
                    val rm = parts.getOrElse(6) { "" }
                    if (sub.isNotBlank() && !sub.equals("Fan", true)) {
                        result.add(ScheduleEntry(baseId + idx, sh, d, per, cls, sub, tch, rm))
                        return@forEachIndexed
                    }
                } else {
                    val d = normalizeDayCanonical(parts[0])
                    val per = parts[1].filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 7) ?: activePeriod
                    val tm = timeRegex.find(line)
                    if (tm != null) {
                        val tObj = baseTimes.first { it.period == per }
                        baseTimes[per - 1] = tObj.copy(startTime = tm.groupValues[1], endTime = tm.groupValues[2])
                        timesChanged = true
                    }
                    val cleanParts = parts.drop(2).filter { !timeRegex.containsMatchIn(it) }
                    val sub = cleanParts.getOrNull(0) ?: ""
                    val tch = cleanParts.getOrNull(1) ?: "Ko'rsatilmagan"
                    val rm = cleanParts.getOrNull(2) ?: ""
                    if (sub.isNotBlank()) {
                        result.add(ScheduleEntry(baseId + idx, defaultShift, d, per, defaultClass, sub, tch, rm))
                        return@forEachIndexed
                    }
                }
            }
        }

        val foundDay = detectDayOrNull(line)
        if (foundDay != null && line.length < 30) {
            activeDay = foundDay
            return@forEachIndexed
        }

        line.toIntOrNull()?.let { n ->
            if (n in 1..7) {
                activePeriod = n
                return@forEachIndexed
            }
        }

        val tm = timeRegex.find(line)
        if (tm != null) {
            val tObj = baseTimes.first { it.period == activePeriod }
            baseTimes[activePeriod - 1] = tObj.copy(startTime = tm.groupValues[1], endTime = tm.groupValues[2])
            timesChanged = true
        }

        val cleaned = line.replace(timeRegex, "").trim()
        if (cleaned.isNotEmpty()) {
            val prev = result.lastOrNull()
            if (prev != null && prev.day == activeDay && prev.period == activePeriod &&
                (cleaned.contains("kabinet", true) || cleaned.contains("xona", true) || cleaned.contains("хона", true))
            ) {
                result[result.lastIndex] = prev.copy(room = cleaned)
            } else if (prev != null && prev.day == activeDay && prev.period == activePeriod &&
                prev.teacher == "Ko'rsatilmagan"
            ) {
                result[result.lastIndex] = prev.copy(teacher = cleaned)
            } else {
                result.add(
                    ScheduleEntry(
                        id = baseId + idx,
                        shift = defaultShift,
                        day = activeDay,
                        period = activePeriod,
                        className = defaultClass,
                        subject = cleaned,
                        teacher = "Ko'rsatilmagan",
                        room = ""
                    )
                )
            }
        }
    }

    return Pair(result, if (timesChanged) baseTimes else null)
}

@Composable
private fun HorizontalScheduleMatrix(
    selectedClass: String,
    selectedShift: Int,
    lessons: List<ScheduleEntry>,
    isCyrillic: Boolean,
    getPeriodTime: (Int) -> PeriodTime,
    hasConflict: (ScheduleEntry) -> Boolean,
    onCellClick: (day: String, period: Int, existing: ScheduleEntry?) -> Unit
) {
    fun tr(s: String) = formatScript(s, isCyrillic)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 80.dp)
    ) {
        Text(
            text = tr("$selectedClass ($selectedShift-smena) — Gorizontal jadval"),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color(0xFF1E3A8A),
            modifier = Modifier.padding(bottom = 6.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1D4ED8)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tr("Soat / Vaqt"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                PERIODS.forEach { period ->
                    val t = getPeriodTime(period)
                    val color = PERIOD_COLORS[(period - 1) % PERIOD_COLORS.size]
                    Column(
                        modifier = Modifier
                            .width(96.dp)
                            .height(104.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(color)
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(tr("$period-soat"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("${t.startTime}–${t.endTime}", color = Color.White.copy(alpha = 0.92f), fontSize = 11.sp)
                    }
                }
            }

            BASE_DAYS.forEach { day ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .width(156.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF15803D)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tr(day), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    PERIODS.forEach { period ->
                        val cellLessons = lessons.filter { it.day == day && it.period == period }
                        val firstLesson = cellLessons.firstOrNull()
                        val conflict = cellLessons.any { hasConflict(it) } || cellLessons.size > 1

                        Card(
                            modifier = Modifier
                                .width(156.dp)
                                .height(104.dp)
                                .clickable { onCellClick(day, period, firstLesson) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = when {
                                    conflict -> Color(0xFFFEF2F2)
                                    cellLessons.isNotEmpty() -> Color.White
                                    else -> Color(0xFFF1F5F9)
                                }
                            ),
                            border = BorderStroke(
                                width = if (conflict) 1.5.dp else 1.dp,
                                color = if (conflict) Color(0xFFDC2626) else Color(0xFFCBD5E1)
                            )
                        ) {
                            if (cellLessons.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                                    Text(tr("+ Dars qo'shish"), color = Color(0xFF64748B), fontSize = 12.sp)
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    cellLessons.forEach { l ->
                                        Text(tr(l.subject), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A), maxLines = 1)
                                        Text(tr(l.teacher), fontSize = 11.sp, color = Color(0xFF334155), maxLines = 1)
                                        Text(
                                            text = if (l.room.isNotBlank()) tr(l.room) else tr("Xona yo'q"),
                                            fontSize = 11.sp,
                                            color = if (conflict) Color(0xFFDC2626) else Color(0xFF1D4ED8),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyInfoCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
    ) {
        Text(text = text, color = Color(0xFF64748B), fontSize = 14.sp, modifier = Modifier.padding(16.dp))
    }
}

@Composable
fun EntryEditorDialog(
    isCyrillic: Boolean,
    initial: ScheduleEntry?,
    defaultShift: Int,
    defaultDay: String,
    defaultPeriod: Int,
    defaultClass: String,
    classesList: List<String>,
    shift1Times: List<PeriodTime>,
    shift2Times: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (ScheduleEntry) -> Unit
) {
    fun tr(s: String) = formatScript(s, isCyrillic)
    var shiftNum by remember(initial) { mutableIntStateOf(initial?.shift ?: defaultShift) }
    var day by remember(initial) { mutableStateOf(initial?.day ?: defaultDay) }
    var periodText by remember(initial) { mutableStateOf((initial?.period ?: defaultPeriod).toString()) }
    var className by remember(initial) { mutableStateOf(initial?.className ?: defaultClass) }
    var subject by remember(initial) { mutableStateOf(initial?.subject ?: "") }
    var teacher by remember(initial) {
        mutableStateOf(if (initial?.teacher == "Ko'rsatilmagan") "" else (initial?.teacher ?: ""))
    }
    var room by remember(initial) { mutableStateOf(initial?.room ?: "") }

    val pNum = periodText.toIntOrNull()?.coerceIn(1, 7) ?: 1
    val pTime = if (shiftNum == 2) {
        shift2Times.find { it.period == pNum } ?: DEFAULT_SHIFT_2_TIMES.first { it.period == pNum }
    } else {
        shift1Times.find { it.period == pNum } ?: DEFAULT_SHIFT_1_TIMES.first { it.period == pNum }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(if (initial != null) "Darsni tahrirlash" else "Yangi dars qo'shish")) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = shiftNum == 1, onClick = { shiftNum = 1 }, label = { Text(tr("1-smena")) })
                    FilterChip(selected = shiftNum == 2, onClick = { shiftNum = 2 }, label = { Text(tr("2-smena")) })
                }
                OutlinedTextField(
                    value = className,
                    onValueChange = { className = it },
                    label = { Text(tr("Sinf (masalan: 5-A)")) },
                    supportingText = { Text(tr("Mavjud: ${classesList.take(6).joinToString(", ")}")) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = day,
                    onValueChange = { day = it },
                    label = { Text(tr("Hafta kuni")) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = periodText,
                    onValueChange = { periodText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(tr("Dars soati (1–7)")) },
                    supportingText = { Text(tr("Vaqti: ${pTime.startTime}–${pTime.endTime} • Tanaffus: ${pTime.breakMinutes} daq")) },
                    singleLine = true
                )
                OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text(tr("Fan nomi")) }, singleLine = true)
                OutlinedTextField(value = teacher, onValueChange = { teacher = it }, label = { Text(tr("O'qituvchi F.I.Sh.")) }, singleLine = true)
                OutlinedTextField(value = room, onValueChange = { room = it }, label = { Text(tr("Sinf xonasi")) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val p = periodText.toIntOrNull()?.coerceIn(1, 7) ?: 1
                    if (className.isNotBlank() && subject.isNotBlank()) {
                        onSave(
                            ScheduleEntry(
                                id = initial?.id ?: System.currentTimeMillis(),
                                shift = shiftNum,
                                day = normalizeDayCanonical(day.ifBlank { "Dushanba" }),
                                period = p,
                                className = className.trim(),
                                subject = subject.trim(),
                                teacher = teacher.trim().ifEmpty { "Ko'rsatilmagan" },
                                room = room.trim()
                            )
                        )
                    }
                }
            ) { Text(tr("Saqlash")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Bekor qilish")) } }
    )
}

@Composable
fun BellAndBreakDialog(
    isCyrillic: Boolean,
    initialShift: Int,
    shift1Times: List<PeriodTime>,
    shift2Times: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (List<PeriodTime>, List<PeriodTime>) -> Unit
) {
    fun tr(s: String) = formatScript(s, isCyrillic)
    var editShift by remember { mutableIntStateOf(initialShift) }
    val s1 = remember {
        mutableStateListOf<PeriodTime>().apply {
            PERIODS.forEach { p -> add(shift1Times.find { it.period == p } ?: DEFAULT_SHIFT_1_TIMES.first { it.period == p }) }
        }
    }
    val s2 = remember {
        mutableStateListOf<PeriodTime>().apply {
            PERIODS.forEach { p -> add(shift2Times.find { it.period == p } ?: DEFAULT_SHIFT_2_TIMES.first { it.period == p }) }
        }
    }
    val list = if (editShift == 2) s2 else s1

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Dars vaqtlari va tanaffus")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = editShift == 1, onClick = { editShift = 1 }, label = { Text(tr("1-smena")) })
                    FilterChip(selected = editShift == 2, onClick = { editShift = 2 }, label = { Text(tr("2-smena")) })
                }
                Column(modifier = Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEachIndexed { idx, item ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(tr("${item.period}-s:"), fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                            OutlinedTextField(value = item.startTime, onValueChange = { list[idx] = item.copy(startTime = it) }, label = { Text(tr("Bosh")) }, singleLine = true, modifier = Modifier.weight(1.2f))
                            OutlinedTextField(value = item.endTime, onValueChange = { list[idx] = item.copy(endTime = it) }, label = { Text(tr("Tug")) }, singleLine = true, modifier = Modifier.weight(1.2f))
                            OutlinedTextField(
                                value = item.breakMinutes.toString(),
                                onValueChange = { txt -> list[idx] = item.copy(breakMinutes = txt.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                                label = { Text(tr("Tan")) },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(s1.toList(), s2.toList()) }) { Text(tr("Saqlash")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Bekor qilish")) } }
    )
}

@Composable
fun AutoScheduleDialog(
    isCyrillic: Boolean,
    existingEntries: List<ScheduleEntry>,
    defaultShift: Int,
    defaultClass: String,
    onDismiss: () -> Unit,
    onGenerate: (List<ScheduleEntry>, Int, Boolean) -> Unit
) {
    fun tr(s: String) = formatScript(s, isCyrillic)
    var shiftNum by remember { mutableIntStateOf(defaultShift) }
    var classesInput by remember { mutableStateOf(defaultClass) }
    var maxLessonsText by remember { mutableStateOf("6") }
    var replaceShift by remember { mutableStateOf(false) }
    var subjectsInput by remember {
        mutableStateOf(
            "Matematika | Karimova M.A. | 12-xona | 4\n" +
                "Ona tili | Rasulov J.T. | 14-xona | 3\n" +
                "Ingliz tili | Aliyeva N.S. | 18-xona | 3\n" +
                "Fizika | Hamidov T.D. | 21-xona | 2\n" +
                "Tarix | Qodirov S.B. | 10-xona | 2"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Avtomatik jadval tuzish")) },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = shiftNum == 1, onClick = { shiftNum = 1 }, label = { Text(tr("1-smena")) })
                    FilterChip(selected = shiftNum == 2, onClick = { shiftNum = 2 }, label = { Text(tr("2-smena")) })
                }
                OutlinedTextField(value = classesInput, onValueChange = { classesInput = it }, label = { Text(tr("Sinflar (5-A, 5-B)")) }, singleLine = true)
                OutlinedTextField(value = maxLessonsText, onValueChange = { maxLessonsText = it.filter { ch -> ch.isDigit() } }, label = { Text(tr("Kunlik maks. dars (1–7)")) }, singleLine = true)
                OutlinedTextField(value = subjectsInput, onValueChange = { subjectsInput = it }, modifier = Modifier.height(145.dp), label = { Text(tr("Fan | O'qituvchi | Xona | Haftalik soat")) })
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { replaceShift = !replaceShift }) {
                    Checkbox(checked = replaceShift, onCheckedChange = { replaceShift = it })
                    Text(tr("$shiftNum-smenadagi eski jadvalni almashtirish"), fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val classList = classesInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    data class LoadSpec(val subj: String, val teach: String, val room: String, val hrs: Int)

                    val loads = subjectsInput.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { line ->
                        val parts = line.split("|").map { it.trim() }
                        if (parts.size < 2) return@mapNotNull null
                        val subj = parts[0]
                        val teach = parts[1].ifEmpty { "Ko'rsatilmagan" }
                        val rm = parts.getOrNull(2)?.takeIf { !it.all { ch -> ch.isDigit() } } ?: ""
                        val hrsStr = if (parts.getOrNull(2)?.all { ch -> ch.isDigit() } == true) parts[2] else parts.getOrNull(3) ?: "2"
                        val hrs = hrsStr.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 14) ?: 2
                        if (subj.isBlank()) null else LoadSpec(subj, teach, rm, hrs)
                    }

                    val maxPerDay = maxLessonsText.toIntOrNull()?.coerceIn(1, 7) ?: 6
                    val occupied = if (replaceShift) existingEntries.filterNot { it.shift == shiftNum }.toMutableList() else existingEntries.toMutableList()
                    val generated = mutableListOf<ScheduleEntry>()
                    var idGen = System.currentTimeMillis()

                    for (cls in classList) {
                        for (load in loads) {
                            var placed = 0
                            var dayIdx = 0
                            var guard = 0
                            while (placed < load.hrs && guard < 220) {
                                guard++
                                val day = BASE_DAYS[dayIdx % BASE_DAYS.size]
                                dayIdx++
                                val sameDaySameSubj = occupied.any {
                                    it.shift == shiftNum && it.day == day && it.className.equals(cls, true) && it.subject.equals(load.subj, true)
                                }
                                if (sameDaySameSubj && guard < 60) continue

                                for (period in 1..maxPerDay) {
                                    val clsBusy = occupied.any { it.shift == shiftNum && it.day == day && it.period == period && it.className.equals(cls, true) }
                                    val teachBusy = load.teach != "Ko'rsatilmagan" && occupied.any { it.shift == shiftNum && it.day == day && it.period == period && it.teacher.equals(load.teach, true) }
                                    if (!clsBusy && !teachBusy) {
                                        val entry = ScheduleEntry(idGen++, shiftNum, day, period, cls, load.subj, load.teach, load.room)
                                        occupied.add(entry)
                                        generated.add(entry)
                                        placed++
                                        break
                                    }
                                }
                            }
                        }
                    }
                    onGenerate(generated, shiftNum, replaceShift)
                }
            ) { Text(tr("Tuzish")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Bekor qilish")) } }
    )
}

@Composable
fun BackupAndDbDialog(
    isCyrillic: Boolean,
    entriesJson: String,
    onDismiss: () -> Unit,
    onRestore: (String) -> Unit
) {
    fun tr(s: String) = formatScript(s, isCyrillic)
    var jsonText by remember(entriesJson) { mutableStateOf(entriesJson) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Zaxiralash va baza (JSON)")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Ma'lumotlar qurilmada saqlanadi. Nusxalang yoki tiklang:"), fontSize = 12.sp, color = Color(0xFF475569))
                OutlinedTextField(value = jsonText, onValueChange = { jsonText = it }, modifier = Modifier.height(170.dp), label = { Text("JSON") })
            }
        },
        confirmButton = { TextButton(onClick = { onRestore(jsonText) }) { Text(tr("Tiklash")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Yopish")) } }
    )
}

@Composable
fun AdminPinDialog(
    isCyrillic: Boolean,
    isUnlocked: Boolean,
    currentPin: String,
    onDismiss: () -> Unit,
    onUnlock: (String) -> Unit,
    onChangePin: (String) -> Unit,
    onLock: () -> Unit,
    onClearAll: () -> Unit
) {
    fun tr(s: String) = formatScript(s, isCyrillic)
    var pinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf(currentPin) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Administrator boshqaruvi")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isUnlocked) {
                    Text(tr("PIN-kod kiriting (standart: $currentPin)."), fontSize = 13.sp)
                    OutlinedTextField(value = pinInput, onValueChange = { pinInput = it.filter { ch -> ch.isDigit() } }, label = { Text(tr("PIN-kod")) }, singleLine = true)
                } else {
                    Text(tr("Admin rejimi ochiq."), fontWeight = FontWeight.SemiBold, color = Color(0xFF15803D))
                    OutlinedTextField(value = newPinInput, onValueChange = { newPinInput = it.filter { ch -> ch.isDigit() } }, label = { Text(tr("Yangi PIN-kod")) }, singleLine = true)
                    TextButton(onClick = { onChangePin(newPinInput) }) { Text(tr("PIN-kodni yangilash")) }
                    TextButton(onClick = onClearAll) { Text(tr("Barcha jadvallarni tozalash"), color = Color(0xFFDC2626)) }
                }
            }
        },
        confirmButton = {
            if (!isUnlocked) TextButton(onClick = { onUnlock(pinInput) }) { Text(tr("Kirish")) }
            else TextButton(onClick = onLock) { Text(tr("Qulflash")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Bekor qilish")) } }
    )
}

private fun loadClasses(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return DEFAULT_CLASSES
    return try {
        val arr = JSONArray(raw)
        val loaded = (0 until arr.length()).map { arr.getString(it).trim() }.filter { it.isNotEmpty() }
        if (loaded.isEmpty()) DEFAULT_CLASSES else loaded
    } catch (_: Exception) {
        DEFAULT_CLASSES
    }
}

private fun encodeEntries(list: List<ScheduleEntry>): String {
    val arr = JSONArray()
    list.forEach { item ->
        arr.put(
            JSONObject().apply {
                put("id", item.id)
                put("shift", item.shift)
                put("day", item.day)
                put("period", item.period)
                put("className", item.className)
                put("subject", item.subject)
                put("teacher", item.teacher)
                put("room", item.room)
            }
        )
    }
    return arr.toString()
}

private fun loadEntries(raw: String?): List<ScheduleEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            ScheduleEntry(
                id = obj.optLong("id", System.currentTimeMillis() + i),
                shift = obj.optInt("shift", 1).coerceIn(1, 2),
                day = normalizeDayCanonical(obj.optString("day", "Dushanba")),
                period = obj.optInt("period", 1).coerceIn(1, 7),
                className = obj.optString("className", ""),
                subject = obj.optString("subject", ""),
                teacher = obj.optString("teacher", ""),
                room = obj.optString("room", "")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun encodePeriodTimes(list: List<PeriodTime>): String {
    val arr = JSONArray()
    list.forEach { item ->
        arr.put(
            JSONObject().apply {
                put("period", item.period)
                put("startTime", item.startTime)
                put("endTime", item.endTime)
                put("breakMinutes", item.breakMinutes)
            }
        )
    }
    return arr.toString()
}

private fun loadPeriodTimes(raw: String?, defaults: List<PeriodTime>): List<PeriodTime> {
    if (raw.isNullOrBlank()) return defaults
    return try {
        val arr = JSONArray(raw)
        val loaded = (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            PeriodTime(
                period = obj.optInt("period", i + 1).coerceIn(1, 7),
                startTime = obj.optString("startTime", defaults[i % 7].startTime),
                endTime = obj.optString("endTime", defaults[i % 7].endTime),
                breakMinutes = obj.optInt("breakMinutes", defaults[i % 7].breakMinutes)
            )
        }
        if (loaded.size == 7) loaded else defaults
    } catch (_: Exception) {
        defaults
    }
}
