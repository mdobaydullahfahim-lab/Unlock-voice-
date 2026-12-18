package com.anik.unlockvoice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

private val Bg = Color(0xFFF6F2EC)
private val Ink = Color(0xFF1F1D1A)
private val Muted = Color(0xFF8A847B)
private val Accent = Color(0xFFB0794A)
private val Line = Color(0xFFE4DDD2)
private val CardBg = Color(0xFFFFFFFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

private fun displayName(c: Context, uri: Uri): String {
    var name = "ভয়েস"
    try {
        c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cur ->
                if (cur.moveToFirst()) name = cur.getString(0) ?: name
            }
    } catch (e: Exception) {
    }
    return name.substringBeforeLast('.')
}

@Composable
fun App() {
    val ctx = LocalContext.current

    val fontFamily = remember {
        try {
            FontFamily(Typeface.createFromAsset(ctx.assets, "anik_bangla.ttf"))
        } catch (e: Exception) {
            FontFamily.Default
        }
    }

    val voices = remember { mutableStateListOf<Voice>().apply { addAll(Store.loadVoices(ctx)) } }
    var enabled by remember { mutableStateOf(Store.enabled(ctx)) }
    var sequential by remember { mutableStateOf(Store.sequential(ctx)) }

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { u ->
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    u, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
            }
            if (voices.none { it.uri == u.toString() }) {
                voices.add(Voice(u.toString(), displayName(ctx, u), 50))
            }
        }
        Store.saveVoices(ctx, voices.toList())
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (enabled) UnlockService.start(ctx)
    }

    val totalWeight = voices.sumOf { it.weight }

    ProvideTextStyle(TextStyle(fontFamily = fontFamily, color = Ink)) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Bg)
                .statusBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 22.dp, vertical = 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text("আনলক ভয়েস", fontSize = 32.sp, color = Ink)
                    Spacer(Modifier.height(4.dp))
                    Text("ফোন খুললেই বাজবে আপনার পছন্দের ভয়েস", fontSize = 14.sp, color = Muted)
                }
            }

            item {
                val cardColor by animateColorAsState(
                    if (enabled) Ink else CardBg, tween(450), label = "card"
                )
                val textColor by animateColorAsState(
                    if (enabled) Color.White else Ink, tween(450), label = "text"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(cardColor)
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (enabled) "চালু আছে" else "বন্ধ আছে",
                            fontSize = 20.sp, color = textColor
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (enabled) "আনলক করলেই ভয়েস বাজবে" else "চালু করলে কাজ শুরু হবে",
                            fontSize = 13.sp,
                            color = textColor.copy(alpha = 0.65f)
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            Store.setEnabled(ctx, it)
                            if (it) UnlockService.start(ctx) else UnlockService.stop(ctx)
                        },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = Accent,
                            checkedThumbColor = Color.White,
                            checkedBorderColor = Color.Transparent,
                            uncheckedTrackColor = Line,
                            uncheckedThumbColor = Color.White,
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModePill("শতকরা হার", !sequential) {
                        sequential = false
                        Store.setSequential(ctx, false)
                    }
                    ModePill("ক্রমানুসারে", sequential) {
                        sequential = true
                        Store.setSequential(ctx, true)
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ভয়েসসমূহ (${voices.size})", fontSize = 15.sp, color = Muted,
                        modifier = Modifier.weight(1f))
                    AnimatedVisibility(
                        visible = voices.size > 1 && !sequential,
                        enter = fadeIn(), exit = fadeOut()
                    ) {
                        Text(
                            "সমান করুন", fontSize = 14.sp, color = Accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    for (i in voices.indices) voices[i] = voices[i].copy(weight = 50)
                                    Store.saveVoices(ctx, voices.toList())
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (voices.isEmpty()) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("এখনো কোনো ভয়েস যোগ করা হয়নি", fontSize = 14.sp, color = Muted)
                    }
                }
            }

            items(voices, key = { it.uri }) { v ->
                val index = voices.indexOfFirst { it.uri == v.uri }
                val pct = if (totalWeight <= 0) 100 / voices.size.coerceAtLeast(1)
                else (v.weight * 100f / totalWeight).roundToInt()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardBg)
                        .animateContentSize(tween(350))
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            v.name, fontSize = 16.sp, maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "▶", fontSize = 18.sp, color = Accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { Player.play(ctx, v.uri) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        Text(
                            "✕", fontSize = 16.sp, color = Muted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (index >= 0) {
                                        voices.removeAt(index)
                                        Store.saveVoices(ctx, voices.toList())
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = !sequential,
                        enter = fadeIn(tween(300)) + expandVertically(tween(300)),
                        exit = fadeOut(tween(200)) + shrinkVertically(tween(300))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Slider(
                                value = v.weight.toFloat(),
                                onValueChange = {
                                    if (index >= 0) voices[index] = v.copy(weight = it.roundToInt())
                                },
                                onValueChangeFinished = {
                                    Store.saveVoices(ctx, voices.toList())
                                },
                                valueRange = 0f..100f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = Accent,
                                    activeTrackColor = Accent,
                                    inactiveTrackColor = Line
                                )
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("$pct%", fontSize = 15.sp, color = Ink)
                        }
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(Accent)
                        .clickable { picker.launch(arrayOf("audio/*")) }
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("＋  ভয়েস যোগ করুন", fontSize = 16.sp, color = Color.White)
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Text(
                        "ছোট টিপস: ফোনের ব্যাটারি সেটিংসে এই অ্যাপকে \"Unrestricted\" করে দিন, নইলে ফোন অ্যাপটি বন্ধ করে দিতে পারে।",
                        fontSize = 12.sp, color = Muted
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "ব্যাটারি সেটিং খুলুন", fontSize = 14.sp, color = Accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                try {
                                    ctx.startActivity(
                                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATIONS_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (e: Exception) {
                                }
                            }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Ink else Color.Transparent, tween(350), label = "pillbg")
    val fg by animateColorAsState(if (selected) Color.White else Muted, tween(350), label = "pillfg")
    val border by animateColorAsState(if (selected) Ink else Line, tween(350), label = "pillborder")
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 1.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 14.sp, color = fg)
    }
}
