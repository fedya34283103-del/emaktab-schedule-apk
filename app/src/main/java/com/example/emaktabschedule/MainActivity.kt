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
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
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
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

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

private val DAYS = listOf("Душанба", "Сешанба", "Чоршанба", "Пайшанба", "Жума", "Шанба")
private val PERIODS = (1..7).toList()

private val DEFAULT_CLASSES = listOf(
    "1-А", "1-Б", "2-А", "2-Б",
    "3-А", "3-Б", "4-А", "4-Б",
    "5-А", "5-Б", "6-А", "6-Б",
    "7-А", "7-Б", "8-А", "8-Б",
    "9-А", "9-Б", "10-А", "10-Б",
    "11-А", "11-Б"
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
    var selectedClass by remember { mutableStateOf(if ("5-А" in classesList) "5-А" else (classesList.firstOrNull() ?: "1-А")) }
    var selectedDay by remember { mutableStateOf(DAYS.first()) }
    var selectedTab by remember { mutableIntStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }

    var showAddClassDialog by remember { mutableStateOf(false) }
    var showEntryDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ScheduleEntry?>(null) }
    var dialogDay by remember { mutableStateOf(DAYS.first()) }
    var dialogPeriod by remember { mutableIntStateOf(1) }

    var showBellDialog by remember { mutableStateOf(false) }
    var showAutoDialog by remember { mutableStateOf(false) }
    var showImageImportDialog by remember { mutableStateOf(false) }
    var showAdminDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }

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

    fun hasConflict(entry: ScheduleEntry): Boolean {
        val sameSlot = entries.filter {
            it.shift == entry.shift && it.day == entry.day && it.period == entry.period && it.id != entry.id
        }
        val teacherConflict = entry.teacher.isNotBlank() &&
            entry.teacher != "Кўрсатилмаган" &&
            sameSlot.any { it.teacher.equals(entry.teacher, ignoreCase = true) }
        val classConflict = sameSlot.any { it.className.equals(entry.className, ignoreCase = true) }
        return teacherConflict || classConflict
    }

    fun exportToExcelCsv() {
        if (entries.isEmpty()) {
            Toast.makeText(context, "Экспорт қилиш учун жадвал бўш", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "Е_Мактаб_Дарс_Жадвали.csv")

            val sorted = entries.sortedWith(
                compareBy(
                    { it.shift },
                    { DAYS.indexOf(it.day).let { idx -> if (idx == -1) 99 else idx } },
                    { it.period },
                    { it.className }
                )
            )

            val sb = StringBuilder()
            sb.append("\uFEFF")
            sb.append("Смена;Кун;Дарс соати;Бошланиш;Тугаш;Танаффус(мин);Синф;Фан;Ўқитувчи;Хона\n")
            sorted.forEach { item ->
                val pTime = getTimeForPeriod(item.shift, item.period)
                sb.append(
                    "${item.shift}-смена;${item.day};${item.period}-дарс;${pTime.startTime};${pTime.endTime};" +
                        "${pTime.breakMinutes};${item.className.replace(";", ",")};" +
                        "${item.subject.replace(";", ",")};${item.teacher.replace(";", ",")};" +
                        "${item.room.replace(";", ",")}\n"
                )
            }

            file.writeText(sb.toString(), Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Е-МАКТАБ Дарс жадвали")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Excel / Чоп этиш учун улашиш"))
        } catch (e: Exception) {
            Toast.makeText(context, "Экспорт хатоси: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    val shiftEntries = entries.filter { it.shift == selectedShift }
    val dayShiftEntries = shiftEntries.filter { it.day == selectedDay }
    val classWeeklyEntries = shiftEntries.filter { it.className.equals(selectedClass, ignoreCase = true) }

    val searchedEntries = dayShiftEntries.filter { item ->
        searchQuery.isBlank() ||
            item.className.contains(searchQuery.trim(), ignoreCase = true) ||
            item.teacher.contains(searchQuery.trim(), ignoreCase = true) ||
            item.subject.contains(searchQuery.trim(), ignoreCase = true) ||
            item.room.contains(searchQuery.trim(), ignoreCase = true)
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
                            text = "Е-МАКТАБ Дарс жадвали",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1
                        )
                        Text(
                            text = "Смена: $selectedShift • Синф: $selectedClass • Офлайн база",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showAutoDialog = true }) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = "Автоматик жадвал")
                    }
                    IconButton(onClick = { showBellDialog = true }) {
                        Icon(Icons.Default.Schedule, contentDescription = "Дарс вақти ва танаффус")
                    }
                    IconButton(onClick = { showImageImportDialog = true }) {
                        Icon(Icons.Default.ImageSearch, contentDescription = "Расмдан импорт")
                    }
                    IconButton(onClick = { exportToExcelCsv() }) {
                        Icon(Icons.Default.TableView, contentDescription = "Excel / Чоп этиш")
                    }
                    IconButton(onClick = { showBackupDialog = true }) {
                        Icon(Icons.Default.Backup, contentDescription = "Захиралаш ва база")
                    }
                    IconButton(onClick = { showAdminDialog = true }) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "Администратор",
                            tint = if (isAdminUnlocked) Color(0xFF86EFAC) else Color.White
                        )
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
                Icon(Icons.Default.Add, contentDescription = "Дарс қўшиш")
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
                        label = {
                            Text(
                                text = "$s-смена",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF15803D),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White,
                            labelColor = Color(0xFF0F172A)
                        )
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Surface(
                    color = Color(0xFFDBEAFE),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "Синф: $selectedClass",
                        color = Color(0xFF1E3A8A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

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
                            text = "Синф танлаш",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                        TextButton(
                            onClick = { showAddClassDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                tint = Color(0xFF15803D),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Синф қўшиш",
                                color = Color(0xFF15803D),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        classesList.forEach { cls ->
                            val isClsSelected = cls.equals(selectedClass, ignoreCase = true)
                            FilterChip(
                                selected = isClsSelected,
                                onClick = { selectedClass = cls },
                                label = {
                                    Text(
                                        text = cls,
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

            val tabTitles = listOf("Ҳафталик", "Умумий", "Ўқитувчи", "Фан", "Дарс соати")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabTitles.forEachIndexed { index, title ->
                    val active = selectedTab == index
                    FilterChip(
                        selected = active,
                        onClick = { selectedTab = index },
                        label = {
                            Text(
                                text = title,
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DAYS.forEach { d ->
                        val active = d == selectedDay
                        FilterChip(
                            selected = active,
                            onClick = { selectedDay = d },
                            label = { Text(d, fontSize = 13.sp) },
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
                    label = { Text("Синф, фан, ўқитувчи ёки хонани топиш") },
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
                        items(DAYS) { day ->
                            val dayLessons = classWeeklyEntries
                                .filter { it.day == day }
                                .sortedBy { it.period }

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
                                            text = "$selectedClass — $day ($selectedShift-смена)",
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
                                            Text("+ Дарс", color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    if (dayLessons.isEmpty()) {
                                        Text(
                                            text = "Дарс киритилмаган. «+ Дарс» босиб қўшинг.",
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
                                                    .background(
                                                        if (conflict) Color(0xFFFEF2F2) else Color(0xFFF8FAFC)
                                                    )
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
                                                            text = "${lesson.period}-дарс",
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
                                                            text = lesson.subject,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 15.sp,
                                                            color = Color(0xFF0F172A)
                                                        )
                                                        if (conflict) {
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Icon(
                                                                Icons.Default.Warning,
                                                                contentDescription = "Конфликт",
                                                                tint = Color(0xFFDC2626),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = "Ўқитувчи: ${lesson.teacher}" +
                                                            if (lesson.room.isNotBlank()) " • ${lesson.room}" else "",
                                                        fontSize = 13.sp,
                                                        color = Color(0xFF475569)
                                                    )
                                                }

                                                IconButton(
                                                    onClick = {
                                                        saveEntries(entries.filterNot { it.id == lesson.id })
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Ўчириш",
                                                        tint = Color(0xFF64748B)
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

                1 -> {
                    HorizontalScheduleMatrix(
                        selectedClass = selectedClass,
                        selectedShift = selectedShift,
                        lessons = classWeeklyEntries,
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
                    val grouped = searchedEntries.groupBy { it.teacher.ifBlank { "Кўрсатилмаган" } }.toSortedMap()
                    if (grouped.isEmpty()) {
                        EmptyInfoCard("Танланган кун ва сменада ўқитувчи дарслари топилмади")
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
                                            Text(
                                                text = teacherName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = Color(0xFF0F172A)
                                            )
                                            Text(
                                                text = "${list.size} соат",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = Color(0xFF15803D)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        list.sortedBy { it.period }.forEach { item ->
                                            val t = getTimeForPeriod(item.shift, item.period)
                                            Text(
                                                text = "• ${item.period}-дарс (${t.startTime}–${t.endTime}): ${item.className} — ${item.subject}" +
                                                    if (item.room.isNotBlank()) " [${item.room}]" else "",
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

                3 -> {
                    val grouped = searchedEntries.groupBy { it.subject.ifBlank { "Фан кўрсатилмаган" } }.toSortedMap()
                    if (grouped.isEmpty()) {
                        EmptyInfoCard("Танланган кун ва сменада фанлар топилмади")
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
                                            Text(
                                                text = subjectName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = Color(0xFF1E3A8A)
                                            )
                                            Text(
                                                text = "${list.size} та дарс",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = Color(0xFF1D4ED8)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        list.sortedBy { it.period }.forEach { item ->
                                            val t = getTimeForPeriod(item.shift, item.period)
                                            Text(
                                                text = "• ${item.className} • ${item.period}-дарс (${t.startTime}–${t.endTime}) • ${item.teacher}" +
                                                    if (item.room.isNotBlank()) " • ${item.room}" else "",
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
                                        text = "$period-дарс: ${t.startTime} – ${t.endTime}" +
                                            if (t.breakMinutes > 0) " (Танаффус: ${t.breakMinutes} дақ)" else "",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color(0xFF15803D)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    if (list.isEmpty()) {
                                        Text(
                                            text = "Дарс йўқ",
                                            fontSize = 13.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    } else {
                                        list.forEach { item ->
                                            Text(
                                                text = "• ${item.className}: ${item.subject} (${item.teacher})" +
                                                    if (item.room.isNotBlank()) " • ${item.room}" else "",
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

    if (showAddClassDialog) {
        var newClassName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddClassDialog = false },
            title = { Text("Янги синф қўшиш") },
            text = {
                OutlinedTextField(
                    value = newClassName,
                    onValueChange = { newClassName = it },
                    label = { Text("Синф номи (масалан: 5-В ёки 7-А)") },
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
                            Toast.makeText(context, "$trimmed синф танланди", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Қўшиш")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddClassDialog = false }) {
                    Text("Бекор қилиш")
                }
            }
        )
    }

    if (showEntryDialog) {
        EntryEditorDialog(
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
            initialShift = selectedShift,
            shift1Times = shift1Times,
            shift2Times = shift2Times,
            onDismiss = { showBellDialog = false },
            onSave = { s1, s2 ->
                saveShift1Times(s1)
                saveShift2Times(s2)
                showBellDialog = false
                Toast.makeText(context, "Дарс ва танаффус вақтлари сақланди", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAutoDialog) {
        AutoScheduleDialog(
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
                Toast.makeText(
                    context,
                    "$shiftNum-смена учун ${generated.size} та дарс тузилди",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    if (showImageImportDialog) {
        ImageScheduleImportDialog(
            defaultShift = selectedShift,
            defaultClass = selectedClass,
            defaultDay = selectedDay,
            onDismiss = { showImageImportDialog = false },
            onImport = { parsedList, updatedTimes ->
                if (updatedTimes != null) {
                    if (selectedShift == 2) saveShift2Times(updatedTimes) else saveShift1Times(updatedTimes)
                }
                if (parsedList.isNotEmpty()) {
                    val newClasses = parsedList.map { it.className }.filter { cls ->
                        classesList.none { it.equals(cls, true) }
                    }
                    if (newClasses.isNotEmpty()) {
                        saveClasses(classesList + newClasses)
                    }
                    saveEntries(entries + parsedList)
                    selectedShift = parsedList.first().shift
                    selectedClass = parsedList.first().className
                    Toast.makeText(
                        context,
                        "Расмдан ${parsedList.size} та дарс импорт қилинди",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(context, "Расмдан дарс маълумоти ажратилмади", Toast.LENGTH_SHORT).show()
                }
                showImageImportDialog = false
            }
        )
    }

    if (showBackupDialog) {
        BackupAndDbDialog(
            entriesJson = encodeEntries(entries),
            onDismiss = { showBackupDialog = false },
            onRestore = { restoredJson ->
                val restored = loadEntries(restoredJson)
                if (restored.isNotEmpty()) {
                    val restoredClasses = restored.map { it.className }.distinct()
                    saveClasses((classesList + restoredClasses).distinct())
                    saveEntries(restored)
                    Toast.makeText(context, "Захира тикланди (${restored.size} та дарс)", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Нотўғри ёки бўш JSON маълумот", Toast.LENGTH_SHORT).show()
                }
                showBackupDialog = false
            }
        )
    }

    if (showAdminDialog) {
        AdminPinDialog(
            isUnlocked = isAdminUnlocked,
            currentPin = adminPin,
            onDismiss = { showAdminDialog = false },
            onUnlock = { enteredPin ->
                if (enteredPin == adminPin) {
                    isAdminUnlocked = true
                    showAdminDialog = false
                    Toast.makeText(context, "Админ режими очилди", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "PIN-код нотўғри", Toast.LENGTH_SHORT).show()
                }
            },
            onChangePin = { newPin ->
                if (newPin.length >= 4) {
                    saveAdminPin(newPin)
                    isAdminUnlocked = true
                    showAdminDialog = false
                    Toast.makeText(context, "Янги админ PIN-код сақланди", Toast.LENGTH_SHORT).show()
                }
            },
            onLock = {
                isAdminUnlocked = false
                showAdminDialog = false
            },
            onClearAll = {
                saveEntries(emptyList())
                showAdminDialog = false
                Toast.makeText(context, "Барча жадваллар тозаланди", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun HorizontalScheduleMatrix(
    selectedClass: String,
    selectedShift: Int,
    lessons: List<ScheduleEntry>,
    getPeriodTime: (Int) -> PeriodTime,
    hasConflict: (ScheduleEntry) -> Boolean,
    onCellClick: (day: String, period: Int, existing: ScheduleEntry?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 80.dp)
    ) {
        Text(
            text = "$selectedClass ($selectedShift-смена) — Горизонтал жадвал",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color(0xFF1E3A8A),
            modifier = Modifier.padding(bottom = 6.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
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
                    Text(
                        text = "Дарс / Вақт",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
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
                        Text(
                            text = "$period-дарс",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${t.startTime}–${t.endTime}",
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            DAYS.forEach { day ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .width(156.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF15803D)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    PERIODS.forEach { period ->
                        val cellLessons = lessons.filter { it.day == day && it.period == period }
                        val firstLesson = cellLessons.firstOrNull()
                        val conflict = cellLessons.any { hasConflict(it) }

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
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "+ Дарс қўшиш",
                                        color = Color(0xFF64748B),
                                        fontSize = 12.sp
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    cellLessons.forEach { l ->
                                        Text(
                                            text = l.subject,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color(0xFF0F172A),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = l.teacher,
                                            fontSize = 11.sp,
                                            color = Color(0xFF334155),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = if (l.room.isNotBlank()) l.room else "Кабинет йўқ",
                                            fontSize = 11.sp,
                                            color = Color(0xFF1D4ED8),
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
fun ImageScheduleImportDialog(
    defaultShift: Int,
    defaultClass: String,
    defaultDay: String,
    onDismiss: () -> Unit,
    onImport: (List<ScheduleEntry>, List<PeriodTime>?) -> Unit
) {
    val context = LocalContext.current
    var classNameInput by remember { mutableStateOf(defaultClass) }
    var shiftNum by remember { mutableIntStateOf(defaultShift) }
    var isRecognizing by remember { mutableStateOf(false) }
    var extractedText by remember { mutableStateOf("") }

    fun parseExtractedOcrText(raw: String, targetClass: String, shift: Int): Pair<List<ScheduleEntry>, List<PeriodTime>?> {
        val timeRegex = Regex("""(\d{1,2}:\d{2})\s*[-–]\s*(\d{1,2}:\d{2})""")
        val baseTimes = (if (shift == 2) DEFAULT_SHIFT_2_TIMES else DEFAULT_SHIFT_1_TIMES).toMutableList()
        var timesChanged = false

        fun detectDay(s: String): String? {
            val low = s.lowercase()
            return when {
                low.contains("dush") || low.contains("душ") -> "Душанба"
                low.contains("sesh") || low.contains("сеш") -> "Сешанба"
                low.contains("chor") || low.contains("чор") -> "Чоршанба"
                low.contains("pay") || low.contains("пай") -> "Пайшанба"
                low.contains("jum") || low.contains("жум") -> "Жума"
                low.contains("shan") || low.contains("шан") -> "Шанба"
                else -> null
            }
        }

        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var currentDay = defaultDay
        var currentPeriod = 1
        val result = mutableListOf<ScheduleEntry>()
        val baseId = System.currentTimeMillis()

        // Кетма-кет ёки | билан ажратилган сатрларни таҳлил қилиш
        lines.forEachIndexed { idx, line ->
            val foundDay = detectDay(line)
            if (foundDay != null && line.length < 28) {
                currentDay = foundDay
                return@forEachIndexed
            }

            val standalonePeriod = line.trim().toIntOrNull()
            if (standalonePeriod != null && standalonePeriod in 1..7) {
                currentPeriod = standalonePeriod
                return@forEachIndexed
            }

            val timeMatch = timeRegex.find(line)
            var st = ""
            var en = ""
            if (timeMatch != null) {
                st = timeMatch.groupValues[1]
                en = timeMatch.groupValues[2]
                val tObj = baseTimes.first { it.period == currentPeriod }
                baseTimes[currentPeriod - 1] = tObj.copy(startTime = st, endTime = en)
                timesChanged = true
            }

            val cleanedLine = line
                .replace(timeRegex, "")
                .replace(Regex("""(?i)kabinet\s*yo['’`]?q|кабинет\s*йўқ"""), "Кабинет йўқ")
                .trim()

            if (cleanedLine.isNotBlank() && !cleanedLine.equals("Кабинет йўқ", true)) {
                val pipeParts = cleanedLine.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                if (pipeParts.size >= 2) {
                    val d = detectDay(pipeParts[0]) ?: currentDay
                    val p = pipeParts[0].filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 7)
                        ?: pipeParts.getOrNull(1)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(1, 7)
                        ?: currentPeriod
                    val subj = pipeParts.firstOrNull { detectDay(it) == null && it.toIntOrNull() == null } ?: cleanedLine
                    val teach = pipeParts.getOrNull(2) ?: pipeParts.getOrNull(1) ?: "Кўрсатилмаган"
                    val rm = pipeParts.lastOrNull { it.contains("хона", true) || it.contains("кабинет", true) } ?: ""
                    result.add(
                        ScheduleEntry(
                            id = baseId + idx,
                            shift = shift,
                            day = d,
                            period = p,
                            className = targetClass,
                            subject = subj,
                            teacher = teach,
                            room = rm
                        )
                    )
                } else {
                    // Блокли OCR сатр: масалан "Matematika" ёки "AXMATOVA G.F."
                    val prev = result.lastOrNull()
                    val isTeacherLike = cleanedLine.matches(Regex(""".*[A-ZА-ЯЁЎҚҒҲ]{2,}.*""")) &&
                        !cleanedLine.contains("Кабинет", true) &&
                        !cleanedLine.contains("хона", true)
                    val isRoomLike = cleanedLine.contains("Кабинет", true) || cleanedLine.contains("хона", true)

                    if (prev != null && prev.day == currentDay && prev.period == currentPeriod && isRoomLike) {
                        result[result.lastIndex] = prev.copy(room = cleanedLine)
                    } else if (prev != null && prev.day == currentDay && prev.period == currentPeriod &&
                        prev.teacher == "Кўрсатилмаган" && isTeacherLike
                    ) {
                        result[result.lastIndex] = prev.copy(teacher = cleanedLine)
                    } else {
                        result.add(
                            ScheduleEntry(
                                id = baseId + idx,
                                shift = shift,
                                day = currentDay,
                                period = currentPeriod,
                                className = targetClass,
                                subject = cleanedLine,
                                teacher = "Кўрсатилмаган",
                                room = if (st.isNotEmpty()) "$st–$en" else ""
                            )
                        )
                    }
                }
            }
        }

        return Pair(result, if (timesChanged) baseTimes else null)
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            isRecognizing = true
            try {
                val inputImage = InputImage.fromFilePath(context, uri)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        extractedText = visionText.text
                        isRecognizing = false
                        Toast.makeText(context, "Расмдан матн ўқилди", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        isRecognizing = false
                        Toast.makeText(context, "Расмни ўқишда хато: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            } catch (e: Exception) {
                isRecognizing = false
                Toast.makeText(context, "Файл очилмади: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Расмдан (eMaktab) импорт") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = shiftNum == 1, onClick = { shiftNum = 1 }, label = { Text("1-смена") })
                    FilterChip(selected = shiftNum == 2, onClick = { shiftNum = 2 }, label = { Text("2-смена") })
                }
                OutlinedTextField(
                    value = classNameInput,
                    onValueChange = { classNameInput = it },
                    label = { Text("Синф (масалан: 5-А)") },
                    singleLine = true
                )
                Button(
                    onClick = { imagePickerLauncher.launch("image/*") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D))
                ) {
                    Text(if (isRecognizing) "Расм ўқилмоқда..." else "Галереядан расм танлаш")
                }
                OutlinedTextField(
                    value = extractedText,
                    onValueChange = { extractedText = it },
                    modifier = Modifier.height(170.dp),
                    label = { Text("Расмдан ўқилган матн (текшириб импорт қилинг)") }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val targetClass = classNameInput.trim().ifEmpty { defaultClass }
                    val (parsed, newTimes) = parseExtractedOcrText(extractedText, targetClass, shiftNum)
                    onImport(parsed, newTimes)
                }
            ) {
                Text("Жадвалга қўшиш")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Бекор қилиш")
            }
        }
    )
}

@Composable
private fun EmptyInfoCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
    ) {
        Text(
            text = text,
            color = Color(0xFF64748B),
            fontSize = 14.sp,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
fun EntryEditorDialog(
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
    var shiftNum by remember(initial) { mutableIntStateOf(initial?.shift ?: defaultShift) }
    var day by remember(initial) { mutableStateOf(initial?.day ?: defaultDay) }
    var periodText by remember(initial) { mutableStateOf((initial?.period ?: defaultPeriod).toString()) }
    var className by remember(initial) { mutableStateOf(initial?.className ?: defaultClass) }
    var subject by remember(initial) { mutableStateOf(initial?.subject ?: "") }
    var teacher by remember(initial) {
        mutableStateOf(if (initial?.teacher == "Кўрсатилмаган") "" else (initial?.teacher ?: ""))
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
        title = { Text(if (initial != null) "Дарсни таҳрирлаш" else "Янги дарс қўшиш") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = shiftNum == 1, onClick = { shiftNum = 1 }, label = { Text("1-смена") })
                    FilterChip(selected = shiftNum == 2, onClick = { shiftNum = 2 }, label = { Text("2-смена") })
                }
                OutlinedTextField(
                    value = className,
                    onValueChange = { className = it },
                    label = { Text("Синф (масалан: 5-А)") },
                    supportingText = { Text("Мавжуд: ${classesList.take(6).joinToString(", ")}") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = day,
                    onValueChange = { day = it },
                    label = { Text("Ҳафта куни") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = periodText,
                    onValueChange = { periodText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Дарс соати (1–7)") },
                    supportingText = {
                        Text("Вақти: ${pTime.startTime}–${pTime.endTime} • Танаффус: ${pTime.breakMinutes} дақ")
                    },
                    singleLine = true
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Фан номи") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("Ўқитувчи Ф.И.Ш.") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("Синф хонаси") },
                    singleLine = true
                )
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
                                day = day.trim().ifEmpty { "Душанба" },
                                period = p,
                                className = className.trim(),
                                subject = subject.trim(),
                                teacher = teacher.trim().ifEmpty { "Кўрсатилмаган" },
                                room = room.trim()
                            )
                        )
                    }
                }
            ) {
                Text("Сақлаш")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Бекор қилиш")
            }
        }
    )
}

@Composable
fun BellAndBreakDialog(
    initialShift: Int,
    shift1Times: List<PeriodTime>,
    shift2Times: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (List<PeriodTime>, List<PeriodTime>) -> Unit
) {
    var editShift by remember { mutableIntStateOf(initialShift) }
    val s1 = remember {
        mutableStateListOf<PeriodTime>().apply {
            PERIODS.forEach { p ->
                add(shift1Times.find { it.period == p } ?: DEFAULT_SHIFT_1_TIMES.first { it.period == p })
            }
        }
    }
    val s2 = remember {
        mutableStateListOf<PeriodTime>().apply {
            PERIODS.forEach { p ->
                add(shift2Times.find { it.period == p } ?: DEFAULT_SHIFT_2_TIMES.first { it.period == p })
            }
        }
    }
    val list = if (editShift == 2) s2 else s1

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Дарс бошланиш, тугаш ва танаффус вақти") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = editShift == 1, onClick = { editShift = 1 }, label = { Text("1-смена") })
                    FilterChip(selected = editShift == 2, onClick = { editShift = 2 }, label = { Text("2-смена") })
                }
                Column(
                    modifier = Modifier
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    list.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("${item.period}-д:", fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                            OutlinedTextField(
                                value = item.startTime,
                                onValueChange = { list[idx] = item.copy(startTime = it) },
                                label = { Text("Бош") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = item.endTime,
                                onValueChange = { list[idx] = item.copy(endTime = it) },
                                label = { Text("Туг") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = item.breakMinutes.toString(),
                                onValueChange = { txt ->
                                    val b = txt.filter { it.isDigit() }.toIntOrNull() ?: 0
                                    list[idx] = item.copy(breakMinutes = b)
                                },
                                label = { Text("Тан") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(s1.toList(), s2.toList()) }) {
                Text("Сақлаш")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Бекор қилиш")
            }
        }
    )
}

@Composable
fun AutoScheduleDialog(
    existingEntries: List<ScheduleEntry>,
    defaultShift: Int,
    defaultClass: String,
    onDismiss: () -> Unit,
    onGenerate: (List<ScheduleEntry>, Int, Boolean) -> Unit
) {
    var shiftNum by remember { mutableIntStateOf(defaultShift) }
    var classesInput by remember { mutableStateOf(defaultClass) }
    var maxLessonsText by remember { mutableStateOf("6") }
    var replaceShift by remember { mutableStateOf(false) }
    var subjectsInput by remember {
        mutableStateOf(
            "Математика | Каримова М.А. | 12-хона | 4\n" +
                "Она тили | Расулов Ж.Т. | 14-хона | 3\n" +
                "Инглиз тили | Алиева Н.С. | 18-хона | 3\n" +
                "Физика | Ҳамидов Т.Д. | 21-хона | 2\n" +
                "Тарих | Қодиров С.Б. | 10-хона | 2"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Автоматик жадвал тузиш") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = shiftNum == 1, onClick = { shiftNum = 1 }, label = { Text("1-смена") })
                    FilterChip(selected = shiftNum == 2, onClick = { shiftNum = 2 }, label = { Text("2-смена") })
                }
                OutlinedTextField(
                    value = classesInput,
                    onValueChange = { classesInput = it },
                    label = { Text("Синфлар (вергул билан: 5-А, 5-Б)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = maxLessonsText,
                    onValueChange = { maxLessonsText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Кунлик макс. дарс (1–7)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = subjectsInput,
                    onValueChange = { subjectsInput = it },
                    modifier = Modifier.height(145.dp),
                    label = { Text("Фан | Ўқитувчи | Хона | Ҳафталик соат") }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { replaceShift = !replaceShift }
                ) {
                    Checkbox(checked = replaceShift, onCheckedChange = { replaceShift = it })
                    Text("$shiftNum-сменадаги эски жадвални алмаштириш", fontSize = 13.sp)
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
                        val teach = parts[1].ifEmpty { "Кўрсатилмаган" }
                        val rm = parts.getOrNull(2)?.takeIf { !it.all { ch -> ch.isDigit() } } ?: ""
                        val hrsStr = if (parts.getOrNull(2)?.all { ch -> ch.isDigit() } == true) {
                            parts[2]
                        } else {
                            parts.getOrNull(3) ?: "2"
                        }
                        val hrs = hrsStr.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 14) ?: 2
                        if (subj.isBlank()) null else LoadSpec(subj, teach, rm, hrs)
                    }

                    val maxPerDay = maxLessonsText.toIntOrNull()?.coerceIn(1, 7) ?: 6
                    val occupied = if (replaceShift) {
                        existingEntries.filterNot { it.shift == shiftNum }.toMutableList()
                    } else {
                        existingEntries.toMutableList()
                    }
                    val generated = mutableListOf<ScheduleEntry>()
                    var idGen = System.currentTimeMillis()

                    for (cls in classList) {
                        for (load in loads) {
                            var placed = 0
                            var dayIdx = 0
                            var guard = 0
                            while (placed < load.hrs && guard < 220) {
                                guard++
                                val day = DAYS[dayIdx % DAYS.size]
                                dayIdx++
                                val sameDaySameSubj = occupied.any {
                                    it.shift == shiftNum && it.day == day &&
                                        it.className.equals(cls, true) && it.subject.equals(load.subj, true)
                                }
                                if (sameDaySameSubj && guard < 60) continue

                                for (period in 1..maxPerDay) {
                                    val clsBusy = occupied.any {
                                        it.shift == shiftNum && it.day == day && it.period == period &&
                                            it.className.equals(cls, true)
                                    }
                                    val teachBusy = load.teach != "Кўрсатилмаган" && occupied.any {
                                        it.shift == shiftNum && it.day == day && it.period == period &&
                                            it.teacher.equals(load.teach, true)
                                    }
                                    if (!clsBusy && !teachBusy) {
                                        val entry = ScheduleEntry(
                                            id = idGen++,
                                            shift = shiftNum,
                                            day = day,
                                            period = period,
                                            className = cls,
                                            subject = load.subj,
                                            teacher = load.teach,
                                            room = load.room
                                        )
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
            ) {
                Text("Тузиш")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Бекор қилиш")
            }
        }
    )
}

@Composable
fun BackupAndDbDialog(
    entriesJson: String,
    onDismiss: () -> Unit,
    onRestore: (String) -> Unit
) {
    var jsonText by remember(entriesJson) { mutableStateOf(entriesJson) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Захиралаш ва база (JSON)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Маълумотлар телефон базасида автоматик сақланади. Нусхалаб сақланг ёки тикланг:",
                    fontSize = 12.sp,
                    color = Color(0xFF475569)
                )
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { jsonText = it },
                    modifier = Modifier.height(170.dp),
                    label = { Text("Захира JSON матни") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onRestore(jsonText) }) {
                Text("Тиклаш")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ёпиш")
            }
        }
    )
}

@Composable
fun AdminPinDialog(
    isUnlocked: Boolean,
    currentPin: String,
    onDismiss: () -> Unit,
    onUnlock: (String) -> Unit,
    onChangePin: (String) -> Unit,
    onLock: () -> Unit,
    onClearAll: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf(currentPin) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Администратор бошқаруви") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isUnlocked) {
                    Text(
                        text = "Админ режимига кириш учун PIN-код киритинг (бошланғич код: 1234).",
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("PIN-код") },
                        singleLine = true
                    )
                } else {
                    Text("Админ режими очиқ.", fontWeight = FontWeight.SemiBold, color = Color(0xFF15803D))
                    OutlinedTextField(
                        value = newPinInput,
                        onValueChange = { newPinInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Янги PIN-код (камида 4 рақам)") },
                        singleLine = true
                    )
                    TextButton(onClick = { onChangePin(newPinInput) }) {
                        Text("PIN-кодни янгилаш")
                    }
                    TextButton(onClick = onClearAll) {
                        Text("Барча жадвалларни тозалаш", color = Color(0xFFDC2626))
                    }
                }
            }
        },
        confirmButton = {
            if (!isUnlocked) {
                TextButton(onClick = { onUnlock(pinInput) }) {
                    Text("Кириш")
                }
            } else {
                TextButton(onClick = onLock) {
                    Text("Қулфлаш")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Бекор қилиш")
            }
        }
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
                day = obj.optString("day", "Душанба"),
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
