package com.arpanz.hydro

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle

private val BALANCE_KEY = floatPreferencesKey("widget_balance")
private val IS_LOW_KEY = booleanPreferencesKey("widget_is_low")

class HydroWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HydroWidget()
}

class HydroWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val glancePrefs = currentState<Preferences>()
            val balance = glancePrefs[BALANCE_KEY]?.toDouble() ?: 0.0
            val isLow = glancePrefs[IS_LOW_KEY] ?: (balance <= 0)

            // Matte dark blue when hydrated, matte dark red when thirsty
            val bgColor = if (isLow) Color(0xFF2A0D0D) else Color(0xFF0D1B2A)
            val accentColor = if (isLow) Color(0xFFEF5350) else Color(0xFF64B5F6)
            val btnBg = if (isLow) Color(0xFF4A1A1A) else Color(0xFF152D4A)

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(bgColor)
                    .cornerRadius(20.dp)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // ── Top area: tap to open app ──
                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxWidth()
                        .clickable(actionStartActivity(intent)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isLow) "❗" else "💧",
                        style = TextStyle(fontSize = 24.sp)
                    )
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = "${balance.toInt()} ml",
                        style = TextStyle(
                            color = ColorProvider(accentColor, accentColor),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Spacer(GlanceModifier.height(6.dp))

                // ── Bottom: two compact buttons that never wrap ──
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .background(btnBg)
                            .cornerRadius(10.dp)
                            .clickable(actionRunCallback<AddWater100Action>())
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "+100",
                            style = TextStyle(
                                color = ColorProvider(accentColor, accentColor),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    Spacer(GlanceModifier.width(6.dp))

                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .background(btnBg)
                            .cornerRadius(10.dp)
                            .clickable(actionRunCallback<AddWater200Action>())
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "+200",
                            style = TextStyle(
                                color = ColorProvider(accentColor, accentColor),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }

    companion object {
        suspend fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)

            val weight = prefs.getFloat("weight", 75f).toDouble()
            val sensitivity = prefs.getFloat("sensitivity", 1.0f).toDouble()
            val wakeHour = prefs.getInt("wakeHour", 8)
            val sleepHour = prefs.getInt("sleepHour", 23)
            val savedBalance = prefs.getFloat("balance", 0f).toDouble()
            val lastTime = prefs.getLong("last_time", System.currentTimeMillis())
            val now = System.currentTimeMillis()

            val currentBalance = HydroEngine.calculateCurrentBalance(
                savedBalance, lastTime, now, weight, sensitivity, wakeHour, sleepHour
            )

            val manager = GlanceAppWidgetManager(appContext)
            val ids = manager.getGlanceIds(HydroWidget::class.java)

            ids.forEach { id ->
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, id) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[BALANCE_KEY] = currentBalance.toFloat()
                        this[IS_LOW_KEY] = currentBalance <= 0
                    }
                }
                HydroWidget().update(appContext, id)
            }
        }
    }
}

// --- Widget button actions (unchanged) ---

suspend fun addWaterFromWidget(context: Context, amount: Int) {
    val prefs = context.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)

    val weight = prefs.getFloat("weight", 75f).toDouble()
    val sensitivity = prefs.getFloat("sensitivity", 1.0f).toDouble()
    val wakeHour = prefs.getInt("wakeHour", 8)
    val sleepHour = prefs.getInt("sleepHour", 23)
    val savedBalance = prefs.getFloat("balance", 0f).toDouble()
    val lastTime = prefs.getLong("last_time", System.currentTimeMillis())
    val now = System.currentTimeMillis()

    var currentBalance = HydroEngine.calculateCurrentBalance(
        savedBalance, lastTime, now, weight, sensitivity, wakeHour, sleepHour
    )

    val oldBalance = currentBalance
    currentBalance += amount

    HistoryManager.logDrink(
        prefs = prefs,
        amount = amount,
        currentBalance = currentBalance,
        previousBalance = oldBalance,
        previousTime = lastTime,
        now = now,
        weight = weight,
        sensitivity = sensitivity,
        wakeHour = wakeHour,
        sleepHour = sleepHour
    )

    prefs.edit()
        .putFloat("balance", currentBalance.toFloat())
        .putLong("last_time", now)
        .commit()

    HydroWidget.refreshAll(context)
}

class AddWater100Action : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        addWaterFromWidget(context, 100)
    }
}

class AddWater200Action : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        addWaterFromWidget(context, 200)
    }
}