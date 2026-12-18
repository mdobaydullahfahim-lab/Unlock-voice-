package com.anik.unlockvoice
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

data class Voice(val uri: String, val name: String, val weight: Int)

object Store {
    private fun p(c: Context) = c.getSharedPreferences("unlock_voice", Context.MODE_PRIVATE)

    fun loadVoices(c: Context): List<Voice> {
        return try {
            val a = JSONArray(p(c).getString("voices", "[]") ?: "[]")
            List(a.length()) {
                val o = a.getJSONObject(it)
                Voice(o.getString("uri"), o.getString("name"), o.getInt("weight"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveVoices(c: Context, list: List<Voice>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("uri", it.uri).put("name", it.name).put("weight", it.weight))
        }
        p(c).edit().putString("voices", a.toString()).apply()
    }

    fun enabled(c: Context) = p(c).getBoolean("enabled", false)
    fun setEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("enabled", v).apply()

    fun sequential(c: Context) = p(c).getBoolean("sequential", false)
    fun setSequential(c: Context, v: Boolean) = p(c).edit().putBoolean("sequential", v).apply()

    fun nextIndex(c: Context) = p(c).getInt("seq_index", 0)
    fun setNextIndex(c: Context, v: Int) = p(c).edit().putInt("seq_index", v).apply()
}

object Picker {
    fun pick(c: Context): Voice? {
        val list = Store.loadVoices(c)
        if (list.isEmpty()) return null

        if (Store.sequential(c)) {
            val i = Store.nextIndex(c) % list.size
            Store.setNextIndex(c, i + 1)
            return list[i]
        }

        val total = list.sumOf { it.weight }
        if (total <= 0) return list.random()
        var r = Random.nextInt(total)
        for (v in list) {
            r -= v.weight
            if (r < 0) return v
        }
        return list.last()
    }
}

object Player {
    private var mp: MediaPlayer? = null

    fun play(c: Context, uri: String) {
        stop()
        try {
            val player = MediaPlayer()
            mp = player
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setDataSource(c.applicationContext, Uri.parse(uri))
            player.setOnPreparedListener { it.start() }
            player.setOnCompletionListener {
                it.release()
                if (mp === it) mp = null
            }
            player.setOnErrorListener { m, _, _ ->
                m.release()
                if (mp === m) mp = null
                true
            }
            player.prepareAsync()
        } catch (e: Exception) {
            mp = null
        }
    }

    fun stop() {
        try {
            mp?.stop()
        } catch (e: Exception) {
        }
        try {
            mp?.release()
        } catch (e: Exception) {
        }
        mp = null
    }
}

class UnlockService : Service() {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) {
                Picker.pick(context)?.let { Player.play(context, it.uri) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val channelId = "unlock_voice_channel"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(channelId, "আনলক ভয়েস", NotificationManager.IMPORTANCE_MIN)
        )
        val notification: Notification = Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("আনলক ভয়েস চালু আছে")
            .setContentText("ফোন আনলক হলে ভয়েস বাজবে")
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }

        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        try {
            unregisterReceiver(receiver)
        } catch (e: Exception) {
        }
        Player.stop()
        super.onDestroy()
    }

    companion object {
        fun start(c: Context) {
            try {
                ContextCompat.startForegroundService(c, Intent(c, UnlockService::class.java))
            } catch (e: Exception) {
            }
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, UnlockService::class.java))
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && Store.enabled(context)) {
            UnlockService.start(context)
        }
    }
}
