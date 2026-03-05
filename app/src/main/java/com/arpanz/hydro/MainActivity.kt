package com.arpanz.hydro

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.glance.appwidget.updateAll

val HydroBlue = Color(0xFF2196F3)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Create notification channel on app start
        WaterReceiver.createNotificationChannel(this)

        setContent {
            val navController = rememberNavController()
            val context = LocalContext.current
            val prefs = context.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)
            val isFirstRun = !prefs.getBoolean("setupComplete", false)
            val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            MaterialTheme(colorScheme = lightColorScheme(primary = HydroBlue)) {
                NavHost(navController, startDestination = if (isFirstRun) "setup" else "main") {
                    composable("setup") { SetupScreen { navController.navigate("main") { popUpTo("setup") { inclusive = true } } } }
                    composable("main") { HydroScreen(navController) }
                    composable("stats") { StatsScreen(navController) }
                    composable("settings") { SettingsScreen(navController) }
                }
            }
        }
    }
}

// --- ALL COMPOSABLES DEFINED BELOW TO PREVENT UNRESOLVED REFERENCES ---

@Composable
fun BottomNavigationBar(navController: androidx.navigation.NavController, currentRoute: String) {
    NavigationBar {
        NavigationBarItem(
            selected = currentRoute == "main",
            onClick = { navController.navigate("main") { launchSingleTop = true } },
            icon = { Icon(Icons.Default.Home, null) },
            label = { Text("Home") }
        )
        NavigationBarItem(
            selected = currentRoute == "stats",
            onClick = { navController.navigate("stats") { launchSingleTop = true } },
            icon = { Icon(Icons.Default.DateRange, null) },
            label = { Text("Stats") }
        )
        NavigationBarItem(
            selected = currentRoute == "settings",
            onClick = { navController.navigate("settings") { launchSingleTop = true } },
            icon = { Icon(Icons.Default.Settings, null) },
            label = { Text("Settings") }
        )
    }
}

@Composable
fun SetupScreen(onComplete: () -> Unit) {
    var weightInput by remember { mutableStateOf("75") }
    var wakeInput by remember { mutableStateOf("8") }
    var sleepInput by remember { mutableStateOf("23") }
    var sensitivityInput by remember { mutableStateOf("1.0") }
    val context = LocalContext.current

    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "Welcome to Hydro",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = HydroBlue
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "Your biological hydration companion",
            fontSize = 14.sp,
            color = Color.Gray
        )

        Spacer(Modifier.height(32.dp))

        // Weight Input
        Text(
            "Your Weight (kg)",
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = weightInput,
            onValueChange = { weightInput = it },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = KeyboardType.Number
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            placeholder = { Text("e.g., 75") }
        )

        Spacer(Modifier.height(16.dp))

        // Wake Time Input
        Text(
            "Wake Time (hour, 0-23)",
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = wakeInput,
            onValueChange = { wakeInput = it },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = KeyboardType.Number
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            placeholder = { Text("e.g., 8 for 8:00 AM") }
        )

        Spacer(Modifier.height(16.dp))

        // Sleep Time Input
        Text(
            "Sleep Time (hour, 0-23)",
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = sleepInput,
            onValueChange = { sleepInput = it },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = KeyboardType.Number
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            placeholder = { Text("e.g., 23 for 11:00 PM") }
        )

        Spacer(Modifier.height(16.dp))

        // Sensitivity Input
        Text(
            "Drain Sensitivity (0.8 - 1.2)",
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Lower = slower drain, Higher = faster drain",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = sensitivityInput,
            onValueChange = { sensitivityInput = it },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = KeyboardType.Decimal
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            placeholder = { Text("1.0") }
        )

        Spacer(Modifier.height(32.dp))

        Button(
            onClick = {
                val prefs = context.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)
                prefs.edit()
                    .putFloat("weight", weightInput.toFloatOrNull() ?: 75f)
                    .putInt("wakeHour", wakeInput.toIntOrNull() ?: 8)
                    .putInt("sleepHour", sleepInput.toIntOrNull() ?: 23)
                    .putFloat("sensitivity", sensitivityInput.toFloatOrNull() ?: 1.0f)
                    .putBoolean("setupComplete", true)
                    .apply()
                onComplete()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Start Hydrating")
        }
    }
}

// Debounce helper for notification scheduling
private var notificationJob: kotlinx.coroutines.Job? = null

fun debounceNotification(
    scope: kotlinx.coroutines.CoroutineScope,
    context: Context,
    criticalTime: Long
) {
    notificationJob?.cancel()
    notificationJob = scope.launch {
        kotlinx.coroutines.delay(500) // 500ms debounce
        scheduleNotification(context, criticalTime)
    }
}

@Composable
fun HydroScreen(navController: androidx.navigation.NavController) {
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = context.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)
    // Load user settings
    val weight = prefs.getFloat("weight", 75f).toDouble()
    val sensitivity = prefs.getFloat("sensitivity", 1.0f).toDouble()
    val wakeHour = prefs.getInt("wakeHour", 8)
    val sleepHour = prefs.getInt("sleepHour", 23)

    // State
    var currentBalance by remember { mutableDoubleStateOf(prefs.getFloat("balance", 0f).toDouble()) }
    var lastUpdate by remember { mutableLongStateOf(prefs.getLong("last_time", System.currentTimeMillis())) }
    var previousBalance by remember { mutableDoubleStateOf(0.0) }
    var hasUndoState by remember { mutableStateOf(false) }
    var showCustomDialog by remember { mutableStateOf(false) }

    // Apply retroactive drain when screen loads
    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        if (now > lastUpdate) {
            val oldBalance = currentBalance
            val oldTime = lastUpdate

            val newBalance = HydroEngine.calculateCurrentBalance(
                currentBalance, lastUpdate, now, weight, sensitivity, wakeHour, sleepHour
            )

            // Track dehydration time that occurred while app was closed
            HistoryManager.updateDehydrationTime(
                prefs = prefs,
                previousBalance = oldBalance,
                previousTime = oldTime,
                now = now,
                currentBalance = newBalance,
                weight = weight,
                sensitivity = sensitivity,
                wakeHour = wakeHour,
                sleepHour = sleepHour
            )

            currentBalance = newBalance
            lastUpdate = now
            prefs.edit()
                .putFloat("balance", currentBalance.toFloat())
                .putLong("last_time", lastUpdate)
                .apply()
        }
    }

    // Live drain timer - updates every 15 seconds while app is open
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000) // 15 seconds
            val now = System.currentTimeMillis()
            val oldBalance = currentBalance
            val oldTime = lastUpdate

            val newBalance = HydroEngine.calculateCurrentBalance(
                currentBalance, lastUpdate, now, weight, sensitivity, wakeHour, sleepHour
            )

            // Track dehydration time
            HistoryManager.updateDehydrationTime(
                prefs = prefs,
                previousBalance = oldBalance,
                previousTime = oldTime,
                now = now,
                currentBalance = newBalance,
                weight = weight,
                sensitivity = sensitivity,
                wakeHour = wakeHour,
                sleepHour = sleepHour
            )

            currentBalance = newBalance
            lastUpdate = now
            prefs.edit()
                .putFloat("balance", currentBalance.toFloat())
                .putLong("last_time", lastUpdate)
                .apply()
        }
    }

    // Calculate display values
    val drainRate = HydroEngine.getCurrentRate(weight, sensitivity, wakeHour, sleepHour)
    val criticalTime = HydroEngine.calculateCriticalTime(
        currentBalance, System.currentTimeMillis(), weight, sensitivity, wakeHour, sleepHour
    )

    // Schedule notification whenever balance changes
    val scope = rememberCoroutineScope()
    LaunchedEffect(currentBalance) {
        prefs.edit()
            .putFloat("balance", currentBalance.toFloat())
            .putLong("last_time", lastUpdate)
            .commit()
        debounceNotification(scope, context, criticalTime)

        // OLD: HydroWidget().updateAll(context)
        // NEW: pushes data into Glance state, then re-renders
        HydroWidget.refreshAll(context)
    }

    fun addWater(amount: Int) {
        // Haptic feedback
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)

        val now = System.currentTimeMillis()
        val oldBalance = currentBalance
        val oldTime = lastUpdate

        previousBalance = currentBalance
        hasUndoState = true
        currentBalance += amount
        lastUpdate = now

        // Update history using new HistoryManager
        HistoryManager.logDrink(
            prefs = prefs,
            amount = amount,
            currentBalance = currentBalance,
            previousBalance = oldBalance,
            previousTime = oldTime,
            now = now,
            weight = weight,
            sensitivity = sensitivity,
            wakeHour = wakeHour,
            sleepHour = sleepHour
        )

        // Play sound
        try {
            MediaPlayer.create(context, R.raw.sound_drink).apply {
                setOnCompletionListener { it.release() }
                start()
            }
        } catch (e: Exception) { /* Handle missing file */ }
    }

    Scaffold(bottomBar = { BottomNavigationBar(navController, "main") }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {

// Drain rate display with current bracket - recalculates with each tick
            val currentMinuteOfDay = remember(lastUpdate) {
                val calendar = Calendar.getInstance()
                calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
            }

            val currentBracket = remember(currentMinuteOfDay, wakeHour, sleepHour) {
                val brackets = HydroEngine.getTimeBrackets(wakeHour, sleepHour)
                HydroEngine.getBracketForMinute(currentMinuteOfDay, brackets)
            }

            val bracketEmoji = when (currentBracket.name) {
                "morning" -> "🌅"
                "midday" -> "☀️"
                "afternoon" -> "🌤️"
                "night" -> "🌙"
                else -> "💧"
            }

            val bracketLabel = when (currentBracket.name) {
                "morning" -> "Early Day (0.8x)"
                "midday" -> "Peak Active (1.5x)"
                "afternoon" -> "Evening (1.0x)"
                "night" -> "Sleep (0.25x)"
                else -> ""
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(color = HydroBlue.copy(alpha = 0.1f), shape = CircleShape) {
                    Text(
                        "$bracketEmoji $bracketLabel",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        color = HydroBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Drain: ${"%.2f".format(drainRate)} ml/min",
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }

            // Mascot
            val mascotRes = when {
                currentBalance > 200 -> R.drawable.mascot_full
                currentBalance > 0 -> R.drawable.mascot_good
                currentBalance <= -300 -> R.drawable.mascot_critical
                else -> R.drawable.mascot_low
            }

            Image(
                painter = painterResource(id = mascotRes),
                contentDescription = null,
                Modifier.size(220.dp)
            )

            // Balance display
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${currentBalance.toInt()}ml",
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (currentBalance > 0) HydroBlue else Color.Red
                )

                // Status message based on balance
                val statusMessage = when {
                    currentBalance > 200 -> "Hydro is feeling great!"
                    currentBalance > 0 -> "Hydro is doing okay"
                    currentBalance > -300 -> "Hydro is getting thirsty..."
                    else -> "Hydro is struggling!"
                }
                Text(statusMessage, color = Color.Gray, fontSize = 14.sp)

                Spacer(Modifier.height(8.dp))

                val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
                val adjustedAlertTime = remember(criticalTime, wakeHour, sleepHour) {
                    adjustForSleepTime(criticalTime, wakeHour, sleepHour)
                }
                val alertTimeStr = timeFormat.format(Date(adjustedAlertTime))
                val isDuringNextSleep = adjustedAlertTime != criticalTime

                Text(
                    when {
                        currentBalance <= 0 -> "Dehydrated now!"
                        isDuringNextSleep -> "Next alert: $alertTimeStr (at wake)"
                        else -> "Next alert: $alertTimeStr"
                    },
                    color = if (currentBalance <= 0) Color.Red else Color.Gray
                )
            }

            // Drink buttons
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(100, 200, 300).forEach { amt ->
                    Button(onClick = { addWater(amt) }) {
                        Text("${amt}ml")
                    }
                }
                ElevatedButton(onClick = { showCustomDialog = true }) {
                    Text("+")
                }
            }

            // Undo button
            if (hasUndoState) {
                Button(
                    onClick = {
                        currentBalance = previousBalance
                        hasUndoState = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red.copy(alpha = 0.08f)
                    ),
                    modifier = Modifier.height(40.dp)
                ) {
                    Text("Undo Action", color = Color.Red, fontSize = 14.sp)
                }
            } else {
                Spacer(Modifier.height(40.dp))
            }
        }
    }

    // Custom amount dialog
    if (showCustomDialog) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    val amount = input.toIntOrNull() ?: 0
                    if (amount in 1..2000) {
                        addWater(amount)
                    }
                    showCustomDialog = false
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text("Cancel")
                }
            },
            title = { Text("Custom Intake") },
            text = {
                Column {
                    Text("Enter amount (1-2000 ml):", fontSize = 14.sp, color = Color.Gray)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        placeholder = { Text("e.g., 250") }
                    )
                }
            }
        )
    }
}

@Composable
fun StatsScreen(navController: androidx.navigation.NavController) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)

    // Load history - refreshes each time screen is shown
    var history by remember { mutableStateOf(HistoryManager.loadHistory(prefs)) }
    var stats by remember { mutableStateOf(HistoryManager.getStats(history)) }

    // Refresh when screen becomes visible
    LaunchedEffect(Unit) {
        history = HistoryManager.loadHistory(prefs)
        stats = HistoryManager.getStats(history)
    }

    Scaffold(bottomBar = { BottomNavigationBar(navController, "stats") }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                "Hydration Stats",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = HydroBlue
            )

            Spacer(Modifier.height(16.dp))

            // Streak Card
            Surface(
                color = HydroBlue.copy(alpha = 0.1f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔥", fontSize = 32.sp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "${stats.streak} Day Streak",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = HydroBlue
                        )
                        Text(
                            "Keep dehydration under 60 min/day",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // Today's Stats
            Text(
                "Today",
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatCard(
                    label = "Intake",
                    value = "${stats.todayIntake}ml",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatCard(
                    label = "Drinks",
                    value = "${stats.todayDrinks}",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatCard(
                    label = "Dehydrated",
                    value = "${stats.todayDehydratedMins}m",
                    valueColor = if (stats.todayDehydratedMins >= 60) Color.Red else HydroBlue,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(24.dp))

            // 7-Day Chart
            Text(
                "Last 7 Days",
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(12.dp))

            // Bar Chart
            val maxIntake = stats.last7Days.maxOfOrNull { it.totalIntakeMl } ?: 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                stats.last7Days.forEach { day ->
                    val heightFraction = if (maxIntake > 0) {
                        day.totalIntakeMl.toFloat() / maxIntake
                    } else 0f

                    val isStreakDay = day.timeDehydratedMins < 60
                    val barColor = if (isStreakDay) HydroBlue else Color.Gray.copy(alpha = 0.4f)

                    // Get day label
                    val dayLabel = try {
                        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(day.date)
                        SimpleDateFormat("EEE", Locale.getDefault()).format(date ?: Date())
                    } catch (e: Exception) {
                        "?"
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.6f)
                                .fillMaxHeight(maxOf(heightFraction, 0.05f))
                                .background(barColor, MaterialTheme.shapes.small)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            dayLabel,
                            fontSize = 10.sp,
                            color = Color.Gray
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

// 30-Day Sparkline
            Text(
                "Last 30 Days",
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(8.dp))

            val last30Days = remember(history) { HistoryManager.getLast30DaysIntake(history) }
            val maxIntake30 = last30Days.maxOrNull() ?: 1

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .background(Color.LightGray.copy(alpha = 0.1f), MaterialTheme.shapes.small)
                    .padding(8.dp)
            ) {
                if (last30Days.isEmpty() || maxIntake30 == 0) return@Canvas

                val stepX = size.width / (last30Days.size - 1).coerceAtLeast(1)
                val points = last30Days.mapIndexed { index, intake ->
                    val x = index * stepX
                    val y = size.height - (intake.toFloat() / maxIntake30 * size.height)
                    androidx.compose.ui.geometry.Offset(x, y)
                }

                // Draw line
                for (i in 0 until points.size - 1) {
                    drawLine(
                        color = HydroBlue,
                        start = points[i],
                        end = points[i + 1],
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Draw dots
                points.forEach { point ->
                    drawCircle(
                        color = HydroBlue,
                        radius = 3.dp.toPx(),
                        center = point
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // Overall Stats
            Text(
                "Overall",
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(8.dp))

            if (stats.bestDayIntake > 0) {
                Text(
                    "Best day: ${stats.bestDayIntake}ml (${formatDate(stats.bestDayDate)})",
                    fontSize = 14.sp
                )
            }

            if (stats.averageIntake > 0) {
                Text(
                    "Daily average: ${stats.averageIntake}ml",
                    fontSize = 14.sp
                )
            }

            Spacer(Modifier.height(32.dp))

            // Legend
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(12.dp)
                        .background(HydroBlue, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text("Streak day (<60 min dehydrated)", fontSize = 12.sp, color = Color.Gray)
            }

            Spacer(Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(12.dp)
                        .background(Color.Gray.copy(alpha = 0.4f), CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text("Streak broken (≥60 min dehydrated)", fontSize = 12.sp, color = Color.Gray)
            }
        }
    }
}

@Composable
fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = HydroBlue
) {
    Surface(
        color = Color.LightGray.copy(alpha = 0.2f),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor
            )
            Text(
                label,
                fontSize = 12.sp,
                color = Color.Gray
            )
        }
    }
}

fun formatDate(dateString: String): String {
    return try {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateString)
        SimpleDateFormat("MMM d", Locale.getDefault()).format(date ?: Date())
    } catch (e: Exception) {
        dateString
    }
}

@Composable
fun SettingsScreen(navController: androidx.navigation.NavController) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)

    // Load current settings
    var weightInput by remember { mutableStateOf(prefs.getFloat("weight", 75f).toString()) }
    var wakeInput by remember { mutableStateOf(prefs.getInt("wakeHour", 8).toString()) }
    var sleepInput by remember { mutableStateOf(prefs.getInt("sleepHour", 23).toString()) }
    var sensitivityInput by remember { mutableStateOf(prefs.getFloat("sensitivity", 1.0f).toString()) }

    var showRestoreDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    Scaffold(bottomBar = { BottomNavigationBar(navController, "settings") }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                "Settings",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = HydroBlue
            )

            Spacer(Modifier.height(24.dp))

            // === BODY SETTINGS ===
            Text(
                "Body Settings",
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(12.dp))

            // Weight
            Text("Weight (kg)", fontWeight = FontWeight.Medium)
            OutlinedTextField(
                value = weightInput,
                onValueChange = { weightInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Number
                ),
                singleLine = true
            )

            // Wake Time
            Text("Wake Time (hour, 0-23)", fontWeight = FontWeight.Medium)
            OutlinedTextField(
                value = wakeInput,
                onValueChange = { wakeInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Number
                ),
                singleLine = true,
                placeholder = { Text("e.g., 8 for 8:00 AM") }
            )

            // Sleep Time
            Text("Sleep Time (hour, 0-23)", fontWeight = FontWeight.Medium)
            OutlinedTextField(
                value = sleepInput,
                onValueChange = { sleepInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Number
                ),
                singleLine = true,
                placeholder = { Text("e.g., 23 for 11:00 PM") }
            )

            // Sensitivity
            Text("Drain Sensitivity", fontWeight = FontWeight.Medium)
            Text(
                "0.8 = slower drain, 1.0 = normal, 1.2 = faster drain",
                fontSize = 12.sp,
                color = Color.Gray
            )
            OutlinedTextField(
                value = sensitivityInput,
                onValueChange = { sensitivityInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 16.dp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Decimal
                ),
                singleLine = true
            )

            Spacer(Modifier.height(16.dp))

            // === DATA MANAGEMENT ===
            Text(
                "Data Management",
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(12.dp))

            // Export Button
            OutlinedButton(
                onClick = {
                    val backup = createBackupString(prefs)
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Hydro Backup", backup))
                    Toast.makeText(context, "Backup copied to clipboard!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("📤 Export Backup to Clipboard")
            }

            Spacer(Modifier.height(8.dp))

            // Import Button
            OutlinedButton(
                onClick = { showRestoreDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("📥 Import Backup from Clipboard")
            }

            Spacer(Modifier.height(8.dp))

            // Reset Button
            OutlinedButton(
                onClick = { showResetConfirmDialog = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color.Red
                )
            ) {
                Text("🗑️ Reset All Data")
            }

            Spacer(Modifier.height(32.dp))

            // Save Button
            Button(
                onClick = {
                    // Validate inputs
                    val weight = weightInput.toFloatOrNull()
                    val wake = wakeInput.toIntOrNull()
                    val sleep = sleepInput.toIntOrNull()
                    val sensitivity = sensitivityInput.toFloatOrNull()

                    if (weight == null || weight < 20 || weight > 300) {
                        Toast.makeText(context, "Weight must be between 20-300 kg", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (wake == null || wake < 0 || wake > 23) {
                        Toast.makeText(context, "Wake hour must be 0-23", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (sleep == null || sleep < 0 || sleep > 23) {
                        Toast.makeText(context, "Sleep hour must be 0-23", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (sensitivity == null || sensitivity < 0.5f || sensitivity > 2.0f) {
                        Toast.makeText(context, "Sensitivity must be between 0.5-2.0", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (wake == sleep) {
                        Toast.makeText(context, "Wake and sleep time cannot be the same", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    prefs.edit()
                        .putFloat("weight", weight)
                        .putInt("wakeHour", wake)
                        .putInt("sleepHour", sleep)
                        .putFloat("sensitivity", sensitivity)
                        .apply()

                    Toast.makeText(context, "Settings saved!", Toast.LENGTH_SHORT).show()
                    navController.navigate("main") {
                        popUpTo("main") { inclusive = true }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("💾 Save Settings")
            }

            Spacer(Modifier.height(16.dp))

            // App info
            Text(
                "Hydro v1.0 - Biological Hydration Tracker",
                fontSize = 12.sp,
                color = Color.Gray,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }

    // Restore Dialog
    if (showRestoreDialog) {
        var restoreCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text("Import Backup") },
            text = {
                Column {
                    Text(
                        "Paste your backup code below:",
                        fontSize = 14.sp,
                        color = Color.Gray
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = restoreCode,
                        onValueChange = { restoreCode = it },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 5
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val success = restoreFromBackupString(restoreCode, prefs)
                    if (success) {
                        Toast.makeText(context, "Backup restored! Restarting...", Toast.LENGTH_SHORT).show()
                        showRestoreDialog = false
                        // Refresh the screen
                        navController.navigate("settings") {
                            popUpTo("settings") { inclusive = true }
                        }
                    } else {
                        Toast.makeText(context, "Invalid backup code", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Reset Confirmation Dialog
    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text("Reset All Data?") },
            text = {
                Text("This will delete all your hydration history and settings. This cannot be undone!")
            },
            confirmButton = {
                TextButton(onClick = {
                    prefs.edit().clear().apply()
                    Toast.makeText(context, "All data reset!", Toast.LENGTH_SHORT).show()
                    showResetConfirmDialog = false
                    // Go back to setup
                    navController.navigate("setup") {
                        popUpTo(0) { inclusive = true }
                    }
                }) {
                    Text("Reset", color = Color.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

fun createBackupString(prefs: android.content.SharedPreferences): String {
    val history = HistoryManager.loadHistory(prefs)

    val data = mapOf(
        "weight" to prefs.getFloat("weight", 75f),
        "wakeHour" to prefs.getInt("wakeHour", 8),
        "sleepHour" to prefs.getInt("sleepHour", 23),
        "sensitivity" to prefs.getFloat("sensitivity", 1.0f),
        "balance" to prefs.getFloat("balance", 0f),
        "last_time" to prefs.getLong("last_time", 0L),
        "history_v2" to Gson().toJson(history),
        "backup_version" to 3
    )
    return "HYDRO_V3|${Gson().toJson(data)}"
}

fun restoreFromBackupString(backup: String, prefs: android.content.SharedPreferences): Boolean {
    return try {
        when {
            backup.startsWith("HYDRO_V3|") -> {
                val json = backup.substringAfter("HYDRO_V3|")
                val type = object : TypeToken<Map<String, Any>>() {}.type
                val data: Map<String, Any> = Gson().fromJson(json, type)

                prefs.edit()
                    .putFloat("weight", (data["weight"] as? Double)?.toFloat() ?: 75f)
                    .putInt("wakeHour", (data["wakeHour"] as? Double)?.toInt() ?: 8)
                    .putInt("sleepHour", (data["sleepHour"] as? Double)?.toInt() ?: 23)
                    .putFloat("sensitivity", (data["sensitivity"] as? Double)?.toFloat() ?: 1.0f)
                    .putFloat("balance", (data["balance"] as? Double)?.toFloat() ?: 0f)
                    .putLong("last_time", (data["last_time"] as? Double)?.toLong() ?: System.currentTimeMillis())
                    .putString("history_v2", data["history_v2"] as? String ?: "{}")
                    .putBoolean("setupComplete", true)
                    .apply()
                true
            }
            backup.startsWith("HYDRO_V2|") -> {
                val json = backup.substringAfter("HYDRO_V2|")
                val type = object : TypeToken<Map<String, Any>>() {}.type
                val data: Map<String, Any> = Gson().fromJson(json, type)

                prefs.edit()
                    .putFloat("weight", (data["weight"] as? Double)?.toFloat() ?: 75f)
                    .putInt("wakeHour", (data["wakeHour"] as? Double)?.toInt() ?: 8)
                    .putInt("sleepHour", (data["sleepHour"] as? Double)?.toInt() ?: 23)
                    .putFloat("sensitivity", (data["sensitivity"] as? Double)?.toFloat() ?: 1.0f)
                    .putFloat("balance", (data["balance"] as? Double)?.toFloat() ?: 0f)
                    .putLong("last_time", (data["last_time"] as? Double)?.toLong() ?: System.currentTimeMillis())
                    .putString("history", data["history"] as? String ?: "{}")
                    .putBoolean("setupComplete", true)
                    .apply()
                true
            }
            backup.startsWith("HYDRO_V1|") -> {
                val json = backup.substringAfter("HYDRO_V1|")
                prefs.edit().putString("history", json).apply()
                true
            }
            else -> false
        }
    } catch (e: Exception) {
        false
    }
}

fun scheduleNotification(context: Context, triggerTime: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, WaterReceiver::class.java)
    val pendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    // Cancel any existing alarm first
    alarmManager.cancel(pendingIntent)

    // Only schedule if trigger time is in the future
    val now = System.currentTimeMillis()
    if (triggerTime <= now) {
        return
    }

    // Check if trigger time falls during sleep hours
    val prefs = context.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)
    val wakeHour = prefs.getInt("wakeHour", 8)
    val sleepHour = prefs.getInt("sleepHour", 23)

    val adjustedTriggerTime = adjustForSleepTime(triggerTime, wakeHour, sleepHour)

    // Check if we can schedule exact alarms (Android 12+)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, adjustedTriggerTime, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, adjustedTriggerTime, pendingIntent)
        }
    } else {
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, adjustedTriggerTime, pendingIntent)
    }
}

/**
 * If the trigger time falls during sleep hours, push it to wake time.
 */
fun adjustForSleepTime(triggerTime: Long, wakeHour: Int, sleepHour: Int): Long {
    val calendar = Calendar.getInstance()
    calendar.timeInMillis = triggerTime

    val triggerHour = calendar.get(Calendar.HOUR_OF_DAY)

    // Check if trigger time is during sleep
    // Sleep time can wrap around midnight (e.g., sleep at 23, wake at 8)
    val isDuringSleep = if (sleepHour > wakeHour) {
        // Normal case: sleep 23, wake 8 → sleep is 23-24 and 0-8
        triggerHour >= sleepHour || triggerHour < wakeHour
    } else {
        // Unusual case: sleep 2, wake 10 → sleep is 2-10
        triggerHour >= sleepHour && triggerHour < wakeHour
    }

    if (isDuringSleep) {
        // Push notification to wake time
        calendar.set(Calendar.HOUR_OF_DAY, wakeHour)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)

        // If wake time today has passed, schedule for tomorrow
        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }

        return calendar.timeInMillis
    }

    return triggerTime
}