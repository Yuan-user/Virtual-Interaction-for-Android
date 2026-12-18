package com.yuan.kongqidanmu

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.random.Random

class DanmuService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: FrameLayout? = null
    private val items = mutableListOf<Item>()
    private var laneIndex = 0
    private var laneHeight = 0
    private var trackCount = 6
    private var screenHeight = 0
    private var nextSpawnAt = 0L
    private var spawnGapMs = 260f

    private val handler = Handler(Looper.getMainLooper())
    private var paused = false
    private var currentSpeed = 120f

    private class Item(val tv: TextView, var x: Float, var width: Float) {
        var lane: Int = 0
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!paused) {
                val overlay = overlayView
                if (overlay != null) {
                    val width = overlay.width
                    val dt = currentSpeed / 60f
                    val iterator = items.iterator()
                    while (iterator.hasNext()) {
                        val item = iterator.next()
                        item.x -= dt
                        if (item.tv.width > 0) item.width = item.tv.width.toFloat()
                        if (item.x + item.width < 0f) {
                            overlay.removeView(item.tv)
                            iterator.remove()
                        } else {
                            item.tv.translationX = item.x
                        }
                    }
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now >= nextSpawnAt) {
                        if (fillLanes(width)) {
                            nextSpawnAt = now + spawnGapMs.toLong()
                        }
                    }
                }
            }
            handler.postDelayed(this, 16L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        screenHeight = dm.heightPixels
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        currentSpeed = Prefs.speed(this)
        trackCount = Prefs.tracks(this).coerceAtLeast(1)
        laneHeight = computeLaneHeight()
        spawnGapMs = computeSpawnGapMs()
        addOverlay()
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> paused = true
            ACTION_RESUME -> paused = false
            ACTION_REFRESH -> applySettings()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        removeOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun computeLaneHeight(): Int {
        val dm = resources.displayMetrics
        val scaled = Prefs.size(this) * dm.scaledDensity
        return (scaled * 1.6f).toInt().coerceAtLeast((26 * dm.density).toInt())
    }

    private fun addOverlay() {
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START

        val frame = FrameLayout(this)
        frame.setBackgroundColor(Color.TRANSPARENT)
        frame.clipChildren = false

        windowManager.addView(frame, lp)
        overlayView = frame
        items.clear()
        laneIndex = 0
    }

    private fun removeOverlay() {
        val v = overlayView ?: return
        try {
            windowManager.removeView(v)
        } catch (_: Exception) {
        }
        overlayView = null
        items.clear()
    }

    private fun applySettings() {
        val overlay = overlayView ?: return
        currentSpeed = Prefs.speed(this)
        val newTracks = Prefs.tracks(this).coerceAtLeast(1)
        val sizeSp = Prefs.size(this)
        laneHeight = computeLaneHeight()
        spawnGapMs = computeSpawnGapMs()
        for (item in items) {
            item.tv.textSize = sizeSp
            item.tv.alpha = Prefs.alpha(this)
            item.tv.translationY = laneY(item.lane)
        }
        if (newTracks != trackCount) {
            trackCount = newTracks
            val iterator = items.iterator()
            while (iterator.hasNext()) {
                val item = iterator.next()
                if (item.lane >= trackCount) {
                    overlay.removeView(item.tv)
                    iterator.remove()
                }
            }
        }
    }

    private fun computeSpawnGapMs(): Float {
        val density = Prefs.density(this).coerceIn(0, 100)
        val base = (3000f / currentSpeed * 1000f / 3f)
        val scale = resources.displayMetrics.density / 2.75f
        return (base * (1.0f - density * 0.85f / 100f) * scale).coerceAtLeast(40f)
    }

    private fun laneY(lane: Int): Float = (lane * laneHeight).toFloat() + (laneHeight * 0.35f)

    private fun fillLanes(width: Int): Boolean {
        if (width <= 0) return false
        // 最上方不遮挡状态栏
        val topMargin = (26 * resources.displayMetrics.density).toInt()

        val laneOccupied = arrayOfNulls<Item>(trackCount)
        for (item in items) {
            if (item.lane in 0 until trackCount) {
                val cur = laneOccupied[item.lane]
                if (cur == null || item.x > cur.x) laneOccupied[item.lane] = item
            }
        }

        // 随机选择空闲轨道，避免按顺序生成形成“斜塔”式斜线
        val free = ArrayList<Int>(trackCount)
        for (lane in 0 until trackCount) {
            val occupied = laneOccupied[lane]
            if (occupied == null || occupied.x + occupied.width <= width - 60f) {
                free.add(lane)
            }
        }
        if (free.isEmpty()) return false
        val lane = free[Random.nextInt(free.size)]
        spawn(lane, width, topMargin)
        return true
    }

    private fun spawn(lane: Int, width: Int, topMargin: Int) {
        val overlay = overlayView ?: return
        val tv = TextView(this)
        tv.setTextColor(Color.WHITE)
        tv.setShadowLayer(4f, 0f, 2f, Color.BLACK)
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.includeFontPadding = false
        tv.textSize = Prefs.size(this)
        tv.alpha = Prefs.alpha(this)
        tv.setPadding(8, 6, 8, 6)
        tv.text = pickRandomText()

        // 先用文本宽度预估弹幕宽度（tv.width 要等布局后才有效）
        val paint = tv.paint
        val textW = paint.measureText(tv.text.toString()) + tv.paddingLeft + tv.paddingRight
        val estimatedWidth = textW.toFloat()

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        overlay.addView(tv, lp)

        val x = width.toFloat()
        tv.translationX = x
        tv.translationY = topMargin + laneY(lane)
        val item = Item(tv, x, estimatedWidth)
        item.lane = lane
        items.add(item)
    }

    private fun pickRandomText(): String {
        val all = Prefs.readTexts(this)
        if (all.isEmpty()) return "..."
        val next = all[Random.nextInt(all.size)]
        Prefs.saveCurrentText(this, next)
        return next
    }

    private fun createChannel() {
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Virtual Interaction",
            NotificationManager.IMPORTANCE_LOW
        )
        ch.description = "Virtual Interaction 运行状态"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DanmuService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("Virtual Interaction 运行中")
            .setContentText("点击打开，或点“关闭弹幕”停止")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(
                Notification.Action.Builder(null, "关闭弹幕", stopIntent).build()
            )
            .build()
    }

    companion object {
        const val CHANNEL_ID = "danmu_running"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.yuan.kongqidanmu.STOP"
        const val ACTION_REFRESH = "com.yuan.kongqidanmu.REFRESH"
        const val ACTION_PAUSE = "com.yuan.kongqidanmu.PAUSE"
        const val ACTION_RESUME = "com.yuan.kongqidanmu.RESUME"

        fun start(context: Context) {
            val i = Intent(context, DanmuService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        fun refresh(context: Context) {
            val i = Intent(context, DanmuService::class.java).setAction(ACTION_REFRESH)
            context.startService(i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DanmuService::class.java))
        }

        fun forceStop(context: Context) {
            context.stopService(Intent(context, DanmuService::class.java))
        }
    }
}
