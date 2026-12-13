package com.example.ffsmartcompanion

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket

data class DeviceStats(
    val freeRamMb: Long,
    val totalRamMb: Long,
    val freeStorageGb: Long,
    val batteryPercent: Int,
    val batteryTempC: Float,
    val isCharging: Boolean,
    val isConnected: Boolean
)

data class IqTip(
    val title: String,
    val whenToUse: String,
    val smartMove: String,
    val reason: String
)

data class SensitivityProfile(
    val general: Int = 95,
    val redDot: Int = 90,
    val scope2x: Int = 85,
    val scope4x: Int = 78,
    val sniper: Int = 55,
    val freeLook: Int = 70,
    val hudNote: String = "3-Finger Claw | Fire button 52%"
)

data class MatchRecord(
    val mode: String,
    val kills: Int,
    val damage: Int,
    val won: Boolean,
    val note: String
)

data class SquadRole(
    val role: String,
    val playerName: String,
    val duty: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFFF5A1F),
                    secondary = Color(0xFF00D1B2),
                    background = Color(0xFF0E1116),
                    surface = Color(0xFF171C24),
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    FfSmartCompanionApp()
                }
            }
        }
    }
}

@Composable
fun FfSmartCompanionApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("প্রস্তুতি", "Smart IQ", "সেন্সি ও HUD", "ম্যাচ ও স্কোয়াড")

    var stats by remember { mutableStateOf(readDeviceStats(context)) }
    var pingText by remember { mutableStateOf("এখনও চেক করা হয়নি") }
    var checkingPing by remember { mutableStateOf(false) }

    var checkAppsCleared by remember { mutableStateOf(false) }
    var checkGraphicsSmooth by remember { mutableStateOf(false) }
    var checkUnplugged by remember { mutableStateOf(false) }

    var profile by remember { mutableStateOf(loadSensitivityProfile(context)) }
    var savedMessage by remember { mutableStateOf("") }

    var matches by remember { mutableStateOf(loadMatches(context)) }
    var modeInput by remember { mutableStateOf("BR Ranked") }
    var killsInput by remember { mutableStateOf("") }
    var damageInput by remember { mutableStateOf("") }
    var wonInput by remember { mutableStateOf(false) }
    var noteInput by remember { mutableStateOf("") }

    var squadRoles by remember { mutableStateOf(loadSquadRoles(context)) }
    var squadSavedMsg by remember { mutableStateOf("") }

    val iqTips = remember {
        listOf(
            IqTip(
                title = "ফোন গরম বা ফ্রেম ড্রপ শুরু হলে",
                whenToUse = "তাপমাত্রা 38°C বা তার বেশি হলে",
                smartMove = "হট-ড্রপ ও ১-ভি-৪ রাশ এড়িয়ে কভার ধরে খেলুন; ম্যাচ শেষে ফোন ঠান্ডা করুন।",
                reason = "গরম হলে প্রসেসর গতি কমিয়ে দেয়, তাই ওপেন ফাইটে গুলি মিস ও ল্যাগ বাড়ে।"
            ),
            IqTip(
                title = "ফাইনাল জোনে (Last Zone) পজিশন",
                whenToUse = "শেষ ২–৩টি সার্কেলে",
                smartMove = "আগে ফাইটে না গিয়ে উঁচু জায়গা বা শক্ত কভার নিন; অন্য স্কোয়াডগুলোর ফাইট শেষ হলে ঢুকুন।",
                reason = "থার্ড-পার্টি করলে কম রিসোর্সে বোইয়ার সম্ভাবনা অনেক বেড়ে যায়।"
            ),
            IqTip(
                title = "রাশ করার সঠিক সময়",
                whenToUse = "এনিমির ১ জন নক বা ড্যামেজড হলে",
                smartMove = "গ্লু-ওয়াল ও ইউটিলিটি (গ্রেনেড/ফ্ল্যাশ) নিয়ে টিমমেটের সাথে আলাদা অ্যাঙ্গেল থেকে ঢুকুন।",
                reason = "ক্রস-ফায়ার তৈরি করলে এনিমি একসাথে দুই দিক সামলাতে পারে না।"
            ),
            IqTip(
                title = "পিং হঠাৎ বেড়ে গেলে",
                whenToUse = "নেটওয়ার্ক রেসপন্স 120 ms-এর বেশি হলে",
                smartMove = "র‍্যাংকড শুরু না করে ওয়াই-ফাই বা মোবাইল ডেটা রিসেট দিন; চলমান ম্যাচে কভারে থাকুন।",
                reason = "হাই পিংয়ে কভার নেওয়ার পরও ড্যামেজ রেজিস্টার হতে পারে।"
            ),
            IqTip(
                title = "কম র‍্যাম ফোনে স্মুথ গেমপ্লে",
                whenToUse = "ফ্রি র‍্যাম 1200 MB-এর কম হলে",
                smartMove = "গ্রাফিক্স Smooth রাখুন, শ্যাডো বন্ধ রাখুন এবং ব্যাকগ্রাউন্ড অ্যাপ ক্লোজ করে খেলুন।",
                reason = "মেমোরি ও GPU-এর ওপর চাপ কমলে ফ্রেম রেট স্থিতিশীল থাকে।"
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = "FF Smart Companion",
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "প্রি-গেম চেক, পিং টেস্ট, গেমিং IQ, সেন্সিটিভিটি ও ম্যাচ ট্র্যাকার",
            fontSize = 12.sp,
            color = Color.LightGray
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(tabs) { index, title ->
                FilterChip(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    label = { Text(title, fontSize = 13.sp) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        val isHot = stats.batteryTempC >= 38f
                        val lowRam = stats.freeRamMb < 1200L
                        val advice = when {
                            stats.isCharging -> "চার্জার খুলে তারপর খেলা শুরু করুন।"
                            isHot -> "ফোন গরম আছে — ৩–৫ মিনিট ঠান্ডা হতে দিন।"
                            lowRam -> "ফ্রি র‍্যাম কম — ব্যাকগ্রাউন্ড অ্যাপ বন্ধ করে Smooth গ্রাফিক্সে খেলুন।"
                            else -> "ফোনের অবস্থা খেলার জন্য ভালো আছে।"
                        }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("ফোনের বর্তমান অবস্থা", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("ফ্রি র‍্যাম: ${stats.freeRamMb} MB / ${stats.totalRamMb} MB")
                                Text("ফাঁকা স্টোরেজ: ${stats.freeStorageGb} GB")
                                Text(
                                    text = "ব্যাটারি: ${stats.batteryPercent}\% \vert{} তাপমাত্রা: ${stats.batteryTempC}°C",
                                    color = if (isHot) Color(0xFFFF7B7B) else Color(0xFF6EE7B7)
                                )
                                Text("চার্জিং: ${if (stats.isCharging) "চালু" else "বন্ধ"}")
                                Text("ইন্টারনেট: ${if (stats.isConnected) "সংযুক্ত" else "সংযোগ নেই"}")
                                Text("পিং টেস্ট: $pingText", color = MaterialTheme.colorScheme.secondary)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "পরামর্শ: $advice",
                                    fontSize = 13.sp,
                                    color = Color(0xFFFFD166)
                                )
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("কখন কোন বাটন চাপবেন", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                                Text("ধাপ ১: খেলার ৫ মিনিট আগে র‍্যাম ও তাপমাত্রা আপডেট করুন।", fontSize = 12.sp, color = Color.LightGray)
                                Button(
                                    onClick = { stats = readDeviceStats(context) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("১. Refresh Stats")
                                }

                                Text("ধাপ ২: র‍্যাংকড বা কাস্টমে ঢোকার আগে নেটওয়ার্ক স্থিতিশীল কি না দেখুন।", fontSize = 12.sp, color = Color.LightGray)
                                Button(
                                    onClick = {
                                        if (!checkingPing) {
                                            checkingPing = true
                                            pingText = "চেক হচ্ছে..."
                                            scope.launch {
                                                val ms = measureTcpLatency("8.8.8.8", 53)
                                                pingText = if (ms != null) {
                                                    val tag = when {
                                                        ms < 60 -> "খুব ভালো"
                                                        ms < 120 -> "মোটামুটি"
                                                        else -> "হাই (ল্যাগ হতে পারে)"
                                                    }
                                                    "$ms ms ($tag)"
                                                } else {
                                                    "যাচাই করা যায়নি"
                                                }
                                                checkingPing = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("২. Check Ping")
                                }

                                Text("ধাপ ৩: কল বা নোটিফিকেশন থামাতে Do Not Disturb সেটিংস খুলুন।", fontSize = 12.sp, color = Color.LightGray)
                                OutlinedButton(
                                    onClick = { openSafeSettings(context, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("৩. DND Settings")
                                }

                                Text("ধাপ ৪: অপ্রয়োজনীয় ব্যাকগ্রাউন্ড অ্যাপ থামাতে অ্যাপ সেটিংসে যান।", fontSize = 12.sp, color = Color.LightGray)
                                OutlinedButton(
                                    onClick = { openSafeSettings(context, Settings.ACTION_APPLICATION_SETTINGS) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("৪. App Settings")
                                }

                                Text("ধাপ ৫: ব্রাইটনেস ফিক্স করতে ডিসপ্লে সেটিংসে যান।", fontSize = 12.sp, color = Color.LightGray)
                                OutlinedButton(
                                    onClick = { openSafeSettings(context, Settings.ACTION_DISPLAY_SETTINGS) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("৫. Display & Brightness")
                                }

                                Text("ধাপ ৬: সব চেক শেষ হলে সরাসরি গেম চালু করুন।", fontSize = 12.sp, color = Color.LightGray)
                                Button(
                                    onClick = { launchFreeFire(context) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = Color.Black
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("৬. Launch Free Fire", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("প্রি-গেম স্মুথ চেকলিস্ট", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                CheckRow("রিসেন্ট অ্যাপস ক্লিয়ার করেছি", checkAppsCleared) { checkAppsCleared = it }
                                CheckRow("গ্রাফিক্স Smooth সেট করেছি", checkGraphicsSmooth) { checkGraphicsSmooth = it }
                                CheckRow("চার্জার খুলে রেখেছি", checkUnplugged) { checkUnplugged = it }
                                Text(
                                    text = "নোট: কোনো অ্যাপ একাই হার্ডওয়্যার ল্যাগ শূন্য করতে পারে না, তবে সঠিক প্রস্তুতি ও তাপমাত্রা নিয়ন্ত্রণ ফ্রেম ড্রপ কমাতে সাহায্য করে।",
                                    fontSize = 11.sp,
                                    color = Color.LightGray
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(iqTips) { tip ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = tip.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("কখন ব্যবহার করবেন: ${tip.whenToUse}", fontSize = 12.sp, color = Color(0xFFFFD166))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("সঠিক সিদ্ধান্ত: ${tip.smartMove}", fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("কেন কাজ করে: ${tip.reason}", fontSize = 12.sp, color = Color.LightGray)
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("র‍্যাম অনুযায়ী বেসলাইন প্রিসেট", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        profile = profile.copy(general = 100, redDot = 95, scope2x = 90, scope4x = 84, sniper = 58, freeLook = 72)
                                        savedMessage = "লো-র‍্যাম প্রিসেট বসানো হয়েছে (Save চাপুন)"
                                    }) { Text("2-4 GB") }
                                    OutlinedButton(onClick = {
                                        profile = profile.copy(general = 94, redDot = 88, scope2x = 82, scope4x = 76, sniper = 54, freeLook = 68)
                                        savedMessage = "মিড-র‍্যাম প্রিসেট বসানো হয়েছে (Save চাপুন)"
                                    }) { Text("6 GB") }
                                    OutlinedButton(onClick = {
                                        profile = profile.copy(general = 88, redDot = 82, scope2x = 76, scope4x = 70, sniper = 50, freeLook = 65)
                                        savedMessage = "হাই-র‍্যাম প্রিসেট বসানো হয়েছে (Save চাপুন)"
                                    }) { Text("8+ GB") }
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("কাস্টম সেন্সিটিভিটি ও HUD নোটস", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                SensSlider("General", profile.general) { profile = profile.copy(general = it) }
                                SensSlider("Red Dot", profile.redDot) { profile = profile.copy(redDot = it) }
                                SensSlider("2x Scope", profile.scope2x) { profile = profile.copy(scope2x = it) }
                                SensSlider("4x Scope", profile.scope4x) { profile = profile.copy(scope4x = it) }
                                SensSlider("Sniper Scope", profile.sniper) { profile = profile.copy(sniper = it) }
                                SensSlider("Free Look", profile.freeLook) { profile = profile.copy(freeLook = it) }

                                OutlinedTextField(
                                    value = profile.hudNote,
                                    onValueChange = { profile = profile.copy(hudNote = it) },
                                    label = { Text("HUD ও ফায়ার বাটন নোট") },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = {
                                        saveSensitivityProfile(context, profile)
                                        savedMessage = "সেন্সিটিভিটি ও HUD ফোনে সেভ হয়েছে।"
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Save Sensitivity & HUD")
                                }
                                if (savedMessage.isNotEmpty()) {
                                    Text(savedMessage, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                val totalMatches = matches.size
                val totalKills = matches.sumOf { it.kills }
                val totalWins = matches.count { it.won }
                val avgDamage = if (totalMatches > 0) matches.sumOf { it.damage } / totalMatches else 0
                val winRate = if (totalMatches > 0) (totalWins * 100) / totalMatches else 0

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("পারফরম্যান্স সামারি", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("মোট ম্যাচ: $totalMatches \vert{} মোট কিল: $totalKills")
                                Text("গড় ড্যামেজ: $avgDamage \vert{} উইন রেট: $winRate%")
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("নতুন ম্যাচ যোগ করুন", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                OutlinedTextField(
                                    value = modeInput,
                                    onValueChange = { modeInput = it },
                                    label = { Text("মোড (যেমন: BR Ranked / CS Ranked)") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = killsInput,
                                        onValueChange = { killsInput = it.filter(Char::isDigit) },
                                        label = { Text("কিল") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = damageInput,
                                        onValueChange = { damageInput = it.filter(Char::isDigit) },
                                        label = { Text("ড্যামেজ") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                CheckRow("এই ম্যাচে Booyah / জয় পেয়েছি", wonInput) { wonInput = it }
                                OutlinedTextField(
                                    value = noteInput,
                                    onValueChange = { noteInput = it },
                                    label = { Text("ভুল বা শেখার নোট") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val entry = MatchRecord(
                                            mode = modeInput.ifBlank { "BR Ranked" },
                                            kills = killsInput.toIntOrNull() ?: 0,
                                            damage = damageInput.toIntOrNull() ?: 0,
                                            won = wonInput,
                                            note = noteInput.trim()
                                        )
                                        val updated = listOf(entry) + matches
                                        matches = updated
                                        saveMatches(context, updated)
                                        killsInput = ""
                                        damageInput = ""
                                        wonInput = false
                                        noteInput = ""
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Save Match")
                                }
                            }
                        }
                    }

                    items(matches) { m ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${m.mode} —${if (m.won) "Booyah / Win" else "Loss"}",
                                    fontWeight = FontWeight.Bold,
                                    color = if (m.won) Color(0xFF6EE7B7) else Color(0xFFFF9E7D)
                                )
                                Text("কিল: ${m.kills} \vert{} ড্যামেজ: ${m.damage}", fontSize = 13.sp)
                                if (m.note.isNotEmpty()) {
                                    Text("নোট: ${m.note}", fontSize = 12.sp, color = Color.LightGray)
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("স্কোয়াড রোল প্ল্যানার", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                squadRoles.forEachIndexed { idx, item ->
                                    OutlinedTextField(
                                        value = item.playerName,
                                        onValueChange = { newName ->
                                            squadRoles = squadRoles.toMutableList().also { list ->
                                                list[idx] = item.copy(playerName = newName)
                                            }
                                        },
                                        label = { Text("${item.role} (${item.duty})") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Button(
                                    onClick = {
                                        saveSquadRoles(context, squadRoles)
                                        squadSavedMsg = "স্কোয়াড রোল সেভ হয়েছে।"
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Save Squad Roles")
                                }
                                if (squadSavedMsg.isNotEmpty()) {
                                    Text(squadSavedMsg, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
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
private fun CheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(
            text = label,
            modifier = Modifier.padding(top = 12.dp),
            fontSize = 13.sp
        )
    }
}

@Composable
private fun SensSlider(label: String, value: Int, onChange: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("$label:$value", fontSize = 13.sp)
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 0f..100f
        )
    }
}

private fun readDeviceStats(context: Context): DeviceStats {
    val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    actManager.getMemoryInfo(memInfo)

    val freeMb = memInfo.availMem / (1024 * 1024)
    val totalMb = memInfo.totalMem / (1024 * 1024)

    val statFs = StatFs(Environment.getDataDirectory().path)
    val freeStorageGb = (statFs.availableBlocksLong * statFs.blockSizeLong) / (1024L * 1024L * 1024L)

    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
    val tempC = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

    val connManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val connected = connManager.activeNetwork != null

    return DeviceStats(
        freeRamMb = freeMb,
        totalRamMb = totalMb,
        freeStorageGb = freeStorageGb,
        batteryPercent = batteryPct,
        batteryTempC = tempC,
        isCharging = charging,
        isConnected = connected
    )
}

private suspend fun measureTcpLatency(host: String, port: Int): Long? = withContext(Dispatchers.IO) {
    try {
        val start = System.nanoTime()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 2000)
        }
        (System.nanoTime() - start) / 1_000_000
    } catch (_: Exception) {
        null
    }
}

private fun openSafeSettings(context: Context, action: String) {
    try {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun launchFreeFire(context: Context) {
    val packages = listOf("com.dts.freefireth", "com.dts.freefiremax")
    val pm = context.packageManager
    val intent = packages.firstNotNullOfOrNull { pkg -> pm.getLaunchIntentForPackage(pkg) }
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } else {
        openSafeSettings(context, Settings.ACTION_APPLICATION_SETTINGS)
    }
}

private const val PREFS_NAME = "ff_smart_companion_prefs"

private fun saveSensitivityProfile(context: Context, p: SensitivityProfile) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        .putInt("general", p.general)
        .putInt("redDot", p.redDot)
        .putInt("scope2x", p.scope2x)
        .putInt("scope4x", p.scope4x)
        .putInt("sniper", p.sniper)
        .putInt("freeLook", p.freeLook)
        .putString("hudNote", p.hudNote)
        .apply()
}

private fun loadSensitivityProfile(context: Context): SensitivityProfile {
    val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return SensitivityProfile(
        general = sp.getInt("general", 95),
        redDot = sp.getInt("redDot", 90),
        scope2x = sp.getInt("scope2x", 85),
        scope4x = sp.getInt("scope4x", 78),
        sniper = sp.getInt("sniper", 55),
        freeLook = sp.getInt("freeLook", 70),
        hudNote = sp.getString("hudNote", "3-Finger Claw | Fire button 52%") ?: ""
    )
}

private fun saveMatches(context: Context, list: List<MatchRecord>) {
    val arr = JSONArray()
    list.forEach { m ->
        arr.put(
            JSONObject()
                .put("mode", m.mode)
                .put("kills", m.kills)
                .put("damage", m.damage)
                .put("won", m.won)
                .put("note", m.note)
        )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        .putString("matches_json", arr.toString())
        .apply()
}

private fun loadMatches(context: Context): List<MatchRecord> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString("matches_json", null) ?: return emptyList()
    return try {
