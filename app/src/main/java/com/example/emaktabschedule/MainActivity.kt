package com.example.emaktabschedule
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.UploadFile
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ScheduleEntry(
    val id: Long,
    val shift: Int, // 1 = 1-smena, 2 = 2-smena
    val day: String,
    val period: Int, // 1..7
    val className: String,
    val subject: String,
    val teacher: String
)

data class PeriodTime(
    val period: Int,
    val startTime: String,
    val endTime: String
)

private val DAYS = listOf("Dushanba", "Seshanba", "Chorshanba", "Payshanba", "Juma", "Shanba")
private val PERIODS = (1..7).toList()

private val DEFAULT_SHIFT_1_TIMES = listOf(
    PeriodTime(1, "08:00", "08:45"),
    PeriodTime(2, "08:55", "09:40"),
    PeriodTime(3, "09:50", "10:35"),
    PeriodTime(4, "10:45", "11:30"),
    PeriodTime(5, "11:40", "12:25"),
    PeriodTime(6, "12:35", "13:20"),
    PeriodTime(7, "13:30", "14:15")
)

private val DEFAULT_SHIFT_2_TIMES = listOf(
    PeriodTime(1, "13:30", "14:15"),
    PeriodTime(2, "14:25", "15:10"),
    PeriodTime(3, "15:20", "16:05"),
    PeriodTime(4, "16:15", "17:00"),
    PeriodTime(5, "17:10", "17:55"),
    PeriodTime(6, "18:05", "18:50"),
    PeriodTime(7, "19:00", "19:45")
)

private val PERIOD_COLORS = listOf(
    Color(0xFF0F766E),
    Color(0xFF1D4ED8),
    Color(0xFFD97706),
    Color(0xFF7C3AED),
    Color(0xFF0369A1),
    Color(0xFF4338CA),
    Color(0xFFBE185D)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF1E3A8A),
                    secondary = Color(0xFF0F766E),
                    background = Color(0xFFF4F6FA),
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
    var shift1Times by remember {
        mutableStateOf(loadPeriodTimes(prefs.getString("shift1_times_json", null), DEFAULT_SHIFT_1_TIMES))
    }
    var shift2Times by remember {
        mutableStateOf(loadPeriodTimes(prefs.getString("shift2_times_json", null), DEFAULT_SHIFT_2_TIMES))
    }

    var selectedShift by remember { mutableIntStateOf(1) }
    var selectedDay by remember { mutableStateOf(DAYS.first()) }
    var selectedSection by remember { mutableIntStateOf(0) } // 0: Umumiy, 1: O'qituvchi, 2: Fan, 3: Dars soati
    var selectedClass by remember { mutableStateOf<String?>(null) }
    var selectedTeacher by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    var showDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ScheduleEntry?>(null) }
    var dialogDefaultPeriod by remember { mutableIntStateOf(1) }

    var showImportDialog by remember { mutableStateOf(false) }
    var showClearDayDialog by remember { mutableStateOf(false) }
    var showBellTimesDialog by remember { mutableStateOf(false) }
    var showAutoGenerateDialog by remember { mutableStateOf(false) }

    fun saveEntries(updated: List<ScheduleEntry>) {
        entries = updated
        prefs.edit().putString("entries_json", encodeEntries(updated)).apply()
    }

    fun saveShift1Times(updated: List<PeriodTime>) {
        shift1Times = updated
        prefs.edit().putString("shift1_times_json", encodePeriodTimes(updated)).apply()
    }

    fun saveShift2Times(updated: List<PeriodTime>) {
        shift2Times = updated
        prefs.edit().putString("shift2_times_json", encodePeriodTimes(updated)).apply()
    }

    fun activeTimesForShift(shift: Int): List<PeriodTime> {
        return if (shift == 2) shift2Times else shift1Times
    }

    fun getTimeForPeriod(shift: Int, period: Int): PeriodTime {
        val list = activeTimesForShift(shift)
        val defaults = if (shift == 2) DEFAULT_SHIFT_2_TIMES else DEFAULT_SHIFT_1_TIMES
        return list.find { it.period == period } ?: defaults.first { it.period == period }
    }

    val shiftDayEntries = entries.filter { it.shift == selectedShift && it.day == selectedDay }

    val availableClasses = remember(shiftDayEntries) {
        shiftDayEntries.map { it.className.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    val availableTeachers = remember(shiftDayEntries) {
        shiftDayEntries.map { it.teacher.trim() }
            .filter { it.isNotEmpty() && it != "Ko'rsatilmagan" }
            .distinct()
            .sorted()
    }

    val filteredEntries = shiftDayEntries.filter { item ->
        val matchesClassChip = selectedClass == null || item.className.equals(selectedClass, ignoreCase = true)
        val matchesTeacherChip = selectedTeacher == null || item.teacher.equals(selectedTeacher, ignoreCase = true)
        val matchesSearch = searchQuery.isBlank() ||
            item.className.contains(searchQuery.trim(), ignoreCase = true) ||
            item.teacher.contains(searchQuery.trim(), ignoreCase = true) ||
            item.subject.contains(searchQuery.trim(), ignoreCase = true)
        matchesClassChip && matchesTeacherChip && matchesSearch
    }

    fun hasConflict(entry: ScheduleEntry): Boolean {
        val sameSlot = shiftDayEntries.filter { it.period == entry.period && it.id != entry.id }
        val teacherConflict = entry.teacher.isNotBlank() &&
            entry.teacher != "Ko'rsatilmagan" &&
            sameSlot.any { it.teacher.equals(entry.teacher, ignoreCase = true) }
        val classConflict = sameSlot.any { it.className.equals(entry.className, ignoreCase = true) }
        return teacherConflict || classConflict
    }

    fun exportToExcelCsv() {
        if (entries.isEmpty()) {
            Toast.makeText(context, "Eksport qilish uchun jadval bo'sh", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "eMaktab_Umumiy_Jadval.csv")

            val sortedEntries = entries.sortedWith(
                compareBy(
                    { it.shift },
                    { DAYS.indexOf(it.day).let { idx -> if (idx == -1) 99 else idx } },
                    { it.period },
                    { it.className }
                )
            )

            val sb = StringBuilder()
            sb.append("\uFEFF")
            sb.append("Smena;Kun;Soat;Boshlanish;Tugash;Sinf;Fan;O'qituvchi\n")
            sortedEntries.forEach { item ->
                val pTime = getTimeForPeriod(item.shift, item.period)
                val smena = "${item.shift}-smena"
                val day = item.day.replace(";", ",")
                val cls = item.className.replace(";", ",")
                val subj = item.subject.replace(";", ",")
                val teach = item.teacher.replace(";", ",")
                sb.append("$smena;$day;${item.period}-soat;${pTime.startTime};${pTime.endTime};$cls;$subj;$teach\n")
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
                putExtra(Intent.EXTRA_SUBJECT, "eMaktab Umumiy Jadval")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Excel faylni yuborish yoki saqlash"))
        } catch (e: Exception) {
            Toast.makeText(context, "Eksport xatosi: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E3A8A),
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                title = {
                    Text(
                        text = "eMaktab Jadval",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                },
                actions = {
                    IconButton(onClick = { showAutoGenerateDialog = true }) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = "Avtomatik jadval tuzish")
                    }
                    IconButton(onClick = { showBellTimesDialog = true }) {
                        Icon(Icons.Default.Schedule, contentDescription = "Dars vaqtlari")
                    }
                    IconButton(onClick = { showImportDialog = true }) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Matndan import")
                    }
                    IconButton(onClick = { exportToExcelCsv() }) {
                        Icon(Icons.Default.TableView, contentDescription = "Excelga eksport")
                    }
                    if (shiftDayEntries.isNotEmpty()) {
                        IconButton(onClick = { showClearDayDialog = true }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Kunni tozalash")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingEntry = null
                    dialogDefaultPeriod = 1
                    showDialog = true
                },
                containerColor = Color(0xFF0F766E),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = "Ruchnoy dars qo'shish")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF4F6FA))
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // 1. Smena (1-smena / 2-smena) + Kunlar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1, 2).forEach { shiftNum ->
                    val isShiftSelected = selectedShift == shiftNum
                    FilterChip(
                        selected = isShiftSelected,
                        onClick = {
                            selectedShift = shiftNum
                            selectedClass = null
                            selectedTeacher = null
                        },
                        label = {
                            Text(
                                text = "$shiftNum-smena",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF1E3A8A),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White,
                            labelColor = Color(0xFF1E293B)
                        )
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Surface(
                    color = Color(0xFF0F766E),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "$selectedDay • ${filteredEntries.size} ta",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 2. Hafta kunlari
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DAYS.forEach { day ->
                    val isSelected = day == selectedDay
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedDay = day
                            selectedClass = null
                            selectedTeacher = null
                        },
                        label = {
                            Text(
                                text = day,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF0F766E),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White,
                            labelColor = Color(0xFF1E293B)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = Color(0xFFCBD5E1)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 3. Bo'limlar: Umumiy | O'qituvchi | Fan | Dars soati
            val sections = listOf("Umumiy", "O'qituvchi", "Fan", "Dars soati")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sections.forEachIndexed { index, title ->
                    val isSecSelected = selectedSection == index
                    FilterChip(
                        selected = isSecSelected,
                        onClick = { selectedSection = index },
                        label = {
                            Text(
                                text = title,
                                fontWeight = if (isSecSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF4338CA),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White,
                            labelColor = Color(0xFF334155)
                        )
                    )
                }
            }

            // 4. Sinf va O'qituvchi tezkor filtrlari (Umumiy va Dars soati bo'limlarida)
            if (selectedSection == 0 || selectedSection == 3) {
                if (availableClasses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedClass == null,
                            onClick = { selectedClass = null },
                            label = { Text("Barcha sinf") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF1E3A8A),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White,
                                labelColor = Color(0xFF334155)
                            )
                        )
                        availableClasses.forEach { cls ->
                            val isClsSelected = selectedClass.equals(cls, ignoreCase = true)
                            FilterChip(
                                selected = isClsSelected,
                                onClick = {
                                    selectedClass = if (isClsSelected) null else cls
                                },
                                label = { Text(cls) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF1E3A8A),
                                    selectedLabelColor = Color.White,
                                    containerColor = Color.White,
                                    labelColor = Color(0xFF334155)
                                )
                            )
                        }
                    }
                }

                if (availableTeachers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedTeacher == null,
                            onClick = { selectedTeacher = null },
                            label = { Text("Barcha o'qituvchi") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF0F766E),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White,
                                labelColor = Color(0xFF334155)
                            )
                        )
                        availableTeachers.forEach { teacher ->
                            val isTeacherSelected = selectedTeacher.equals(teacher, ignoreCase = true)
                            FilterChip(
                                selected = isTeacherSelected,
                                onClick = {
                                    selectedTeacher = if (isTeacherSelected) null else teacher
                                },
                                label = { Text(teacher) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF0F766E),
                                    selectedLabelColor = Color.White,
                                    containerColor = Color.White,
                                    labelColor = Color(0xFF334155)
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 5. Qidiruv satri
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text("Sinf, o'qituvchi yoki fan qidirish") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 6. Tanlangan bo'lim ko'rinishi
            when (selectedSection) {
                0 -> {
                    // UMUMIY MAKTAB JADVALI (1-7 soat, barcha sinflar bir oynada)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(PERIODS) { period ->
                            val badgeColor = PERIOD_COLORS[(period - 1) % PERIOD_COLORS.size]
                            val pTime = getTimeForPeriod(selectedShift, period)
                            val matchesInPeriod = filteredEntries
                                .filter { it.period == period }
                                .sortedBy { it.className }

                            if (matchesInPeriod.isEmpty()) {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            editingEntry = null
                                            dialogDefaultPeriod = period
                                            showDialog = true
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        PeriodBadge(
                                            period = period,
                                            startTime = pTime.startTime,
                                            endTime = pTime.endTime,
                                            color = Color(0xFF94A3B8)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "Bo'sh soat ($selectedShift-smena • qo'shish uchun bosing)",
                                            color = Color(0xFF64748B),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            } else {
                                matchesInPeriod.forEach { item ->
                                    val conflict = hasConflict(item)
                                    ScheduleCardItem(
                                        item = item,
                                        startTime = pTime.startTime,
                                        endTime = pTime.endTime,
                                        badgeColor = badgeColor,
                                        conflict = conflict,
                                        onClick = {
                                            editingEntry = item
                                            showDialog = true
                                        },
                                        onDelete = {
                                            saveEntries(entries.filterNot { it.id == item.id })
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // O'QITUVCHI BO'LIMI
                    val teacherGroups = filteredEntries
                        .groupBy { it.teacher.ifBlank { "Ko'rsatilmagan" } }
                        .toSortedMap()

                    if (teacherGroups.isEmpty()) {
                        EmptySectionCard("Ushbu kun va smenada o'qituvchi darslari topilmadi")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 80.dp)
                        ) {
                            items(teacherGroups.entries.toList()) { (teacherName, teacherLessons) ->
                                val sortedLessons = teacherLessons.sortedBy { it.period }
                                val anyConflict = sortedLessons.any { hasConflict(it) }
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(
                                        1.dp,
                                        if (anyConflict) Color(0xFFDC2626) else Color(0xFFE2E8F0)
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = teacherName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = Color(0xFF0F172A)
                                            )
                                            Surface(
                                                color = Color(0xFFEEF2FF),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = "${sortedLessons.size} soat",
                                                    color = Color(0xFF1E3A8A),
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        sortedLessons.forEach { lesson ->
                                            val pTime = getTimeForPeriod(lesson.shift, lesson.period)
                                            val cfl = hasConflict(lesson)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 3.dp)
                                                    .clickable {
                                                        editingEntry = lesson
                                                        showDialog = true
                                                    },
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${lesson.period}-soat (${pTime.startTime}-${pTime.endTime}) • ${lesson.className}",
                                                    color = if (cfl) Color(0xFFDC2626) else Color(0xFF334155),
                                                    fontWeight = if (cfl) FontWeight.Bold else FontWeight.Normal,
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    text = lesson.subject,
                                                    color = Color(0xFF0F766E),
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // FAN BO'LIMI
                    val subjectGroups = filteredEntries
                        .groupBy { it.subject.ifBlank { "Fan ko'rsatilmagan" } }
                        .toSortedMap()

                    if (subjectGroups.isEmpty()) {
                        EmptySectionCard("Ushbu kun va smenada fanlar topilmadi")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 80.dp)
                        ) {
                            items(subjectGroups.entries.toList()) { (subjectName, subjectLessons) ->
                                val sortedLessons = subjectLessons.sortedBy { it.period }
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = subjectName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = Color(0xFF0F172A)
                                            )
                                            Surface(
                                                color = Color(0xFFECFDF5),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = "${sortedLessons.size} dars",
                                                    color = Color(0xFF0F766E),
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        sortedLessons.forEach { lesson ->
                                            val pTime = getTimeForPeriod(lesson.shift, lesson.period)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 3.dp)
                                                    .clickable {
                                                        editingEntry = lesson
                                                        showDialog = true
                                                    },
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${lesson.className} • ${lesson.period}-soat (${pTime.startTime}-${pTime.endTime})",
                                                    color = Color(0xFF334155),
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    text = lesson.teacher,
                                                    color = Color(0xFF475569),
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // DARS SOATI BO'LIMI (1-7 soat vaqtlari va shu soatdagi barcha sinflar)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(PERIODS) { period ->
                            val pTime = getTimeForPeriod(selectedShift, period)
                            val slotLessons = filteredEntries
                                .filter { it.period == period }
                                .sortedBy { it.className }
                            val badgeColor = PERIOD_COLORS[(period - 1) % PERIOD_COLORS.size]

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editingEntry = null
                                        dialogDefaultPeriod = period
                                        showDialog = true
                                    },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(badgeColor)
                                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = "$period-soat",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${pTime.startTime} - ${pTime.endTime}",
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF1E293B),
                                                fontSize = 14.sp
                                            )
                                        }
                                        Text(
                                            text = "${slotLessons.size} ta dars",
                                            color = Color(0xFF64748B),
                                            fontSize = 12.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (slotLessons.isEmpty()) {
                                        Text(
                                            text = "Bu soatda dars yo'q (qo'shish uchun bosing)",
                                            color = Color(0xFF64748B),
                                            fontSize = 13.sp
                                        )
                                    } else {
                                        slotLessons.forEach { lesson ->
                                            val cfl = hasConflict(lesson)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 2.dp)
                                                    .clickable {
                                                        editingEntry = lesson
                                                        showDialog = true
                                                    },
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${lesson.className}: ${lesson.subject}",
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (cfl) Color(0xFFDC2626) else Color(0xFF0F172A),
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    text = lesson.teacher,
                                                    color = Color(0xFF475569),
                                                    fontSize = 13.sp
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
    }

    if (showDialog) {
        ScheduleEntryDialog(
            initialEntry = editingEntry,
            defaultShift = selectedShift,
            defaultDay = selectedDay,
            defaultPeriod = dialogDefaultPeriod,
            shift1Times = shift1Times,
            shift2Times = shift2Times,
            onDismiss = {
                showDialog = false
                editingEntry = null
            },
            onSave = { savedItem ->
                val updated = if (editingEntry != null) {
                    entries.map { if (it.id == savedItem.id) savedItem else it }
                } else {
                    entries + savedItem
                }
                saveEntries(updated)
                selectedShift = savedItem.shift
                selectedDay = savedItem.day
                showDialog = false
                editingEntry = null
            }
        )
    }

    if (showBellTimesDialog) {
        BellTimesDialog(
            initialShift = selectedShift,
            shift1Times = shift1Times,
            shift2Times = shift2Times,
            onDismiss = { showBellTimesDialog = false },
            onSave = { s1, s2 ->
                saveShift1Times(s1)
                saveShift2Times(s2)
                showBellTimesDialog = false
                Toast.makeText(context, "1- va 2-smena vaqtlari saqlandi", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAutoGenerateDialog) {
        AutoScheduleDialog(
            existingEntries = entries,
            defaultShift = selectedShift,
            onDismiss = { showAutoGenerateDialog = false },
            onGenerate = { generatedList, shiftForGen, replaceShift ->
                val finalEntries = if (replaceShift) {
                    entries.filterNot { it.shift == shiftForGen } + generatedList
                } else {
                    entries + generatedList
                }
                saveEntries(finalEntries)
                selectedShift = shiftForGen
                showAutoGenerateDialog = false
                Toast.makeText(
                    context,
                    "$shiftForGen-smena uchun ${generatedList.size} ta dars tuzildi!",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    if (showImportDialog) {
        BulkImportDialog(
            defaultShift = selectedShift,
            defaultDay = selectedDay,
            onDismiss = { showImportDialog = false },
            onImport = { importedList ->
                if (importedList.isNotEmpty()) {
                    saveEntries(entries + importedList)
                    selectedShift = importedList.first().shift
                    selectedDay = importedList.first().day
                    Toast.makeText(
                        context,
                        "${importedList.size} ta dars qo'shildi",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                showImportDialog = false
            }
        )
    }

    if (showClearDayDialog) {
        AlertDialog(
            onDismissRequest = { showClearDayDialog = false },
            title = { Text("$selectedShift-smena • $selectedDay jadvalini tozalash") },
            text = {
                Text("$selectedShift-smena, $selectedDay kunidagi barcha (${shiftDayEntries.size} ta) darslar o'chirilsinmi?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        saveEntries(entries.filterNot { it.shift == selectedShift && it.day == selectedDay })
                        selectedClass = null
                        selectedTeacher = null
                        showClearDayDialog = false
                        Toast.makeText(context, "Jadval tozalandi", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Ha, o'chirish", color = Color(0xFFDC2626))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDayDialog = false }) {
                    Text("Bekor qilish")
                }
            }
        )
    }
}

@Composable
private fun PeriodBadge(
    period: Int,
    startTime: String,
    endTime: String,
    color: Color
) {
    Column(
        modifier = Modifier
            .width(86.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(color)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "$period-soat",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
        Text(
            text = "$startTime-$endTime",
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 11.sp
        )
    }
}

@Composable
private fun ScheduleCardItem(
    item: ScheduleEntry,
    startTime: String,
    endTime: String,
    badgeColor: Color,
    conflict: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (conflict) Color(0xFFFEF2F2) else Color.White
        ),
        border = BorderStroke(
            width = if (conflict) 1.5.dp else 1.dp,
            color = if (conflict) Color(0xFFDC2626) else Color(0xFFE2E8F0)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PeriodBadge(
                period = item.period,
                startTime = startTime,
                endTime = endTime,
                color = if (conflict) Color(0xFFDC2626) else badgeColor
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${item.className} • ${item.subject}",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    if (conflict) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Soat mos kelmadi",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = "O'qituvchi: ${item.teacher}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF475569)
                )
                if (conflict) {
                    Text(
                        text = "Diqqat: Shu kun va soatda takrorlanish bor!",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFDC2626),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "O'chirish",
                    tint = Color(0xFF64748B)
                )
            }
        }
    }
}

@Composable
private fun EmptySectionCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Text(
            text = message,
            color = Color(0xFF64748B),
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun BellTimesDialog(
    initialShift: Int,
    shift1Times: List<PeriodTime>,
    shift2Times: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (List<PeriodTime>, List<PeriodTime>) -> Unit
) {
    var editShift by remember { mutableIntStateOf(initialShift) }
    val s1List = remember {
        mutableStateListOf<PeriodTime>().apply {
            PERIODS.forEach { p ->
                add(shift1Times.find { it.period == p } ?: DEFAULT_SHIFT_1_TIMES.first { it.period == p })
            }
        }
    }
    val s2List = remember {
        mutableStateListOf<PeriodTime>().apply {
            PERIODS.forEach { p ->
                add(shift2Times.find { it.period == p } ?: DEFAULT_SHIFT_2_TIMES.first { it.period == p })
            }
        }
    }

    val activeList = if (editShift == 2) s2List else s1List

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dars vaqtlari (1- va 2-smena)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = editShift == 1,
                        onClick = { editShift = 1 },
                        label = { Text("1-smena") }
                    )
                    FilterChip(
                        selected = editShift == 2,
                        onClick = { editShift = 2 },
                        label = { Text("2-smena") }
                    )
                }
                Column(
                    modifier = Modifier
                        .heightIn(max = 330.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeList.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${item.period}-soat:",
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(56.dp)
                            )
                            OutlinedTextField(
                                value = item.startTime,
                                onValueChange = { activeList[index] = item.copy(startTime = it) },
                                label = { Text("Boshlash") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = item.endTime,
                                onValueChange = { activeList[index] = item.copy(endTime = it) },
                                label = { Text("Tugash") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(s1List.toList(), s2List.toList()) }) {
                Text("Saqlash")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Bekor qilish")
            }
        }
    )
}

@Composable
fun AutoScheduleDialog(
    existingEntries: List<ScheduleEntry>,
    defaultShift: Int,
    onDismiss: () -> Unit,
    onGenerate: (List<ScheduleEntry>, Int, Boolean) -> Unit
) {
    var shiftNum by remember { mutableIntStateOf(defaultShift) }
    var classesInput by remember { mutableStateOf("7-A, 7-B, 8-A") }
    var subjectsInput by remember {
        mutableStateOf(
            "Matematika | Karimova M.A. | 4\n" +
                "Ona tili | Rasulov J.T. | 3\n" +
                "Ingliz tili | Aliyeva N.S. | 3\n" +
                "Fizika | Hamidov T.D. | 2\n" +
                "Tarix | Qodirov S.B. | 2"
        )
    }
    var maxLessonsPerDayText by remember { mutableStateOf("6") }
    var replaceShift by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Avtomatik jadval tuzish") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = shiftNum == 1,
                        onClick = { shiftNum = 1 },
                        label = { Text("1-smena") }
                    )
                    FilterChip(
                        selected = shiftNum == 2,
                        onClick = { shiftNum = 2 },
                        label = { Text("2-smena") }
                    )
                }
                OutlinedTextField(
                    value = classesInput,
                    onValueChange = { classesInput = it },
                    label = { Text("Sinflar (7-A, 7-B, 8-A)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = maxLessonsPerDayText,
                    onValueChange = { maxLessonsPerDayText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Kunlik maksimal dars soati (1-7)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subjectsInput,
                    onValueChange = { subjectsInput = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp),
                    label = { Text("Fan | O'qituvchi | Haftalik soat") }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { replaceShift = !replaceShift }
                ) {
                    Checkbox(
                        checked = replaceShift,
                        onCheckedChange = { replaceShift = it }
                    )
                    Text(
                        text = "$shiftNum-smenadagi eski jadvalni yangilash",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val classList = classesInput.split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }

                    data class SubjectLoad(val subject: String, val teacher: String, val weeklyHours: Int)

                    val loads = subjectsInput.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .mapNotNull { line ->
                            val parts = line.split("|").map { it.trim() }
                            if (parts.size < 2) return@mapNotNull null
                            val subj = parts[0]
                            val teach = parts[1].ifEmpty { "Ko'rsatilmagan" }
                            val hrs = parts.getOrNull(2)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(1, 14) ?: 2
                            if (subj.isBlank()) null else SubjectLoad(subj, teach, hrs)
                        }

                    val maxPerDay = maxLessonsPerDayText.toIntOrNull()?.coerceIn(1, 7) ?: 6
                    val occupied = if (replaceShift) {
                        existingEntries.filterNot { it.shift == shiftNum }.toMutableList()
                    } else {
                        existingEntries.toMutableList()
                    }
                    val newlyGenerated = mutableListOf<ScheduleEntry>()
                    var idCounter = System.currentTimeMillis()

                    for (cls in classList) {
                        for (load in loads) {
                            var placed = 0
                            var dayOffset = 0
                            var safety = 0
                            while (placed < load.weeklyHours && safety < 200) {
                                safety++
                                val day = DAYS[dayOffset % DAYS.size]
                                dayOffset++

                                val alreadyTodayForClass = occupied.any {
                                    it.shift == shiftNum &&
                                        it.day == day &&
                                        it.className.equals(cls, true) &&
                                        it.subject.equals(load.subject, true)
                                }
                                if (alreadyTodayForClass && safety < 60) continue

                                for (period in 1..maxPerDay) {
                                    val classBusy = occupied.any {
                                        it.shift == shiftNum &&
                                            it.day == day &&
                                            it.period == period &&
                                            it.className.equals(cls, true)
                                    }
                                    val teacherBusy = load.teacher != "Ko'rsatilmagan" && occupied.any {
                                        it.shift == shiftNum &&
                                            it.day == day &&
                                            it.period == period &&
                                            it.teacher.equals(load.teacher, true)
                                    }
                                    if (!classBusy && !teacherBusy) {
                                        val entry = ScheduleEntry(
                                            id = idCounter++,
                                            shift = shiftNum,
                                            day = day,
                                            period = period,
                                            className = cls,
                                            subject = load.subject,
                                            teacher = load.teacher
                                        )
                                        occupied.add(entry)
                                        newlyGenerated.add(entry)
                                        placed++
                                        break
                                    }
                                }
                            }
                        }
                    }

                    onGenerate(newlyGenerated, shiftNum, replaceShift)
                }
            ) {
                Text("Tuzish")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Bekor qilish")
            }
        }
    )
}

@Composable
fun BulkImportDialog(
    defaultShift: Int,
    defaultDay: String,
    onDismiss: () -> Unit,
    onImport: (List<ScheduleEntry>) -> Unit
) {
    var rawText by remember {
        mutableStateOf(
            "$defaultShift | $defaultDay | 1 | 7-A | Matematika | Karimova M.A.\n" +
                "$defaultShift | $defaultDay | 2 | 7-A | Ona tili | Rasulov J.T."
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Matndan ommaviy import") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Format: Smena(1/2) | Kun | Soat | Sinf | Fan | O'qituvchi",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF475569)
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    label = { Text("Jadval matni") }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val baseId = System.currentTimeMillis()
                    val parsed = rawText.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .mapIndexedNotNull { idx, line ->
                            val parts = line.split("|").map { it.trim() }
                            if (parts.size < 5) return@mapIndexedNotNull null
                            val shift = parts[0].filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 2) ?: defaultShift
                            val day = parts[1].ifEmpty { defaultDay }
                            val period = parts[2].filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 7) ?: 1
                            val className = parts[3]
                            val subject = parts[4]
                            val teacher = parts.getOrNull(5)?.ifEmpty { "Ko'rsatilmagan" } ?: "Ko'rsatilmagan"
                            if (className.isBlank() || subject.isBlank()) null
                            else ScheduleEntry(
                                id = baseId + idx,
                                shift = shift,
                                day = day,
                                period = period,
                                className = className,
                                subject = subject,
                                teacher = teacher
                            )
                        }
                    onImport(parsed)
                }
            ) {
                Text("Qo'shish")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Bekor qilish")
            }
        }
    )
}

@Composable
fun ScheduleEntryDialog(
    initialEntry: ScheduleEntry?,
    defaultShift: Int,
    defaultDay: String,
    defaultPeriod: Int,
    shift1Times: List<PeriodTime>,
    shift2Times: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (ScheduleEntry) -> Unit
) {
    var shiftNum by remember(initialEntry) { mutableIntStateOf(initialEntry?.shift ?: defaultShift) }
    var day by remember(initialEntry) { mutableStateOf(initialEntry?.day ?: defaultDay) }
    var periodText by remember(initialEntry) {
        mutableStateOf((initialEntry?.period ?: defaultPeriod).toString())
    }
    var className by remember(initialEntry) { mutableStateOf(initialEntry?.className ?: "") }
    var subject by remember(initialEntry) { mutableStateOf(initialEntry?.subject ?: "") }
    var teacher by remember(initialEntry) {
        mutableStateOf(
            if (initialEntry?.teacher == "Ko'rsatilmagan") "" else (initialEntry?.teacher ?: "")
        )
    }

    val currentPeriodNum = periodText.toIntOrNull()?.coerceIn(1, 7) ?: 1
    val selectedTime = if (shiftNum == 2) {
        shift2Times.find { it.period == currentPeriodNum } ?: DEFAULT_SHIFT_2_TIMES.first { it.period == currentPeriodNum }
    } else {
        shift1Times.find { it.period == currentPeriodNum } ?: DEFAULT_SHIFT_1_TIMES.first { it.period == currentPeriodNum }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialEntry != null) "Darsni tahrirlash (Ruchnoy)" else "Ruchnoy dars kiritish")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = shiftNum == 1,
                        onClick = { shiftNum = 1 },
                        label = { Text("1-smena") }
                    )
                    FilterChip(
                        selected = shiftNum == 2,
                        onClick = { shiftNum = 2 },
                        label = { Text("2-smena") }
                    )
                }
                OutlinedTextField(
                    value = day,
                    onValueChange = { day = it },
                    label = { Text("Kun (Dushanba - Shanba)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = periodText,
                    onValueChange = { periodText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Dars soati (1 - 7)") },
                    supportingText = {
                        Text("Smena vaqti: ${selectedTime.startTime} - ${selectedTime.endTime}")
                    },
                    singleLine = true
                )
                OutlinedTextField(
                    value = className,
                    onValueChange = { className = it },
                    label = { Text("Sinf (masalan: 7-A)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Fan nomi") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("O'qituvchi F.I.Sh.") },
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
                                id = initialEntry?.id ?: System.currentTimeMillis(),
                                shift = shiftNum,
                                day = day.ifBlank { "Dushanba" }.trim(),
                                period = p,
                                className = className.trim(),
                                subject = subject.trim(),
                                teacher = teacher.trim().ifEmpty { "Ko'rsatilmagan" }
                            )
                        )
                    }
                }
            ) {
                Text("Saqlash")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Bekor qilish")
            }
        }
    )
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
                day = obj.optString("day", "Dushanba"),
                period = obj.optInt("period", 1).coerceIn(1, 7),
                className = obj.optString("className", ""),
                subject = obj.optString("subject", ""),
                teacher = obj.optString("teacher", "")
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
                endTime = obj.optString("endTime", defaults[i % 7].endTime)
            )
        }
        if (loaded.size == 7) loaded else defaults
    } catch (_: Exception) {
        defaults
    }
}
