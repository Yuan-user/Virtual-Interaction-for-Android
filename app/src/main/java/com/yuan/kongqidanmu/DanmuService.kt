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
import android.os.SystemClock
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
    private var laneHeight = 0
    private var trackCount = 6
    private var nextSpawnAt = 0L
    private var spawnGapMs = 260f
    private var lastFrameAt = 0L
    private var frameIntervalMs = 16f

    private val handler = Handler(Looper.getMainLooper())
    private var currentSpeed = 120f

    private class Item(val tv: TextView, var x: Float, var width: Float) {
        var lane: Int = 0
        var fade = 0f
        var fadeDurationMs = 1f
        var settling = false
        var appliedAlpha = -1f
        var appliedSize = -1f
        var appliedScale = -1f
    }

    private val tick = object : Runnable {
        override fun run() {
            val overlay = overlayView
            val now = SystemClock.uptimeMillis()
            if (overlay != null) {
                val width = overlay.width
                // 以真实帧间隔计算位移，掉帧时不会“卡一下再跳回来”
                val dtMs = if (lastFrameAt == 0L) 0f
                else (now - lastFrameAt).coerceIn(0L, 100L).toFloat()
                val dt = (dtMs / 1000f * currentSpeed).coerceAtMost(currentSpeed * 0.12f)
                val iterator = items.iterator()
                while (iterator.hasNext()) {
                    val item = iterator.next()
                    item.x -= dt
                    if (item.settling) {
                        if (item.tv.width > 0) {
                            item.width = item.tv.width.toFloat()
                            item.settling = false
                        }
                    }
                    if (item.x + item.width < 0f) {
                        overlay.removeView(item.tv)
                        iterator.remove()
                    } else {
                        item.tv.translationX = item.x
                        animateIn(item, dtMs)
                    }
                }
                if (now >= nextSpawnAt) {
                    if (fillLanes(width)) {
                        nextSpawnAt = now + spawnGapMs.toLong()
                    }
                }
            }
            if (lastFrameAt != 0L) {
                // 用滑动平均跟踪真实帧间隔，自适应调度下一帧，减少掉帧/抖动
                val interval = (now - lastFrameAt).coerceIn(8L, 40L).toFloat()
                frameIntervalMs += (interval - frameIntervalMs) * 0.25f
            }
            lastFrameAt = now
            handler.postDelayed(this, frameIntervalMs.toLong().coerceIn(8L, 24L))
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        currentSpeed = Prefs.speed(this)
        trackCount = Prefs.tracks(this).coerceAtLeast(1)
        laneHeight = computeLaneHeight()
        spawnGapMs = computeSpawnGapMs()
        addOverlay()
        lastFrameAt = 0L
        frameIntervalMs = 16f
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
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
        // 硬件层绘制，减少 CPU 逐帧重绘
        frame.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)

        windowManager.addView(frame, lp)
        overlayView = frame
        items.clear()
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
        val alpha = Prefs.alpha(this)
        laneHeight = computeLaneHeight()
        spawnGapMs = computeSpawnGapMs()
        for (item in items) {
            if (item.appliedSize != sizeSp) {
                item.tv.textSize = sizeSp
                item.appliedSize = sizeSp
                // 字号变了，宽度要在下一帧重新量
                item.settling = true
            }
            if (item.appliedAlpha != alpha) {
                item.tv.alpha = alpha
                item.appliedAlpha = alpha
            }
            item.tv.translationY = laneY(item.lane)
            item.tv.translationX = item.x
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
        // 轨道越空越容易被选中，满屏时也不会反复挤在同一条上
        val free = ArrayList<Int>(trackCount)
        for (lane in 0 until trackCount) {
            val occupied = laneOccupied[lane]
            if (occupied == null || occupied.x + occupied.width <= width - 60f) {
                free.add(lane)
            }
        }
        if (free.isEmpty()) return false
        val lane = pickLane(free, laneOccupied, width)
        spawn(lane, width, topMargin)
        return true
    }

    /**
     * 在空闲轨道里做加权抽样：尾巴越靠右 / 空轨道，权重越大。
     * 这样视觉上分布更均匀，不会出现某条轨道连续接龙、另一条长时间空着。
     */
    private fun pickLane(free: List<Int>, laneOccupied: Array<Item?>, width: Int): Int {
        if (free.size == 1) return free[0]
        val weights = FloatArray(free.size)
        var total = 0f
        for (i in free.indices) {
            val occupied = laneOccupied[free[i]]
            val slack = if (occupied == null) {
                // 空轨道权重最高
                2.0f
            } else {
                val gap = width - (occupied.x + occupied.width)
                (gap / width).coerceIn(0f, 1f) + 0.15f
            }
            weights[i] = slack
            total += slack
        }
        // 按权重累积抽样
        var r = Random.nextFloat() * total
        for (i in free.indices) {
            r -= weights[i]
            if (r <= 0f) return free[i]
        }
        return free.last()
    }

    private fun spawn(lane: Int, width: Int, topMargin: Int) {
        val overlay = overlayView ?: return
        val sizeSp = Prefs.size(this)
        val alpha = Prefs.alpha(this)
        val tv = TextView(this)
        tv.setTextColor(Color.WHITE)
        tv.setShadowLayer(4f, 0f, 2f, Color.BLACK)
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.includeFontPadding = false
        tv.textSize = sizeSp
        tv.alpha = 0f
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
        // 入场动画起点：略微缩小，随后回弹到原大小
        tv.scaleX = ENTER_SCALE
        tv.scaleY = ENTER_SCALE

        val item = Item(tv, x, estimatedWidth)
        item.lane = lane
        item.settling = true
        item.fade = 0f
        // 文字越长入场淡入越长，但封顶，避免长句一直半透明
        item.fadeDurationMs = (180f + textW * 0.35f).coerceIn(180f, 460f)
        item.appliedAlpha = alpha
        item.appliedSize = sizeSp
        item.appliedScale = ENTER_SCALE
        items.add(item)
    }

    /** 每帧推进单个弹幕的入场动画：淡入 + 轻微放大回弹 */
    private fun animateIn(item: Item, dtMs: Float) {
        if (item.fade >= 1f && item.appliedScale >= 1f) return
        item.fade = (item.fade + dtMs / item.fadeDurationMs).coerceAtMost(1f)
        val eased = easeOutCubic(item.fade)
        val baseAlpha = Prefs.alpha(this)
        val targetAlpha = baseAlpha * eased
        if (targetAlpha != item.appliedAlpha) {
            item.tv.alpha = targetAlpha
            item.appliedAlpha = targetAlpha
        }
        val scale = ENTER_SCALE + (1f - ENTER_SCALE) * eased
        if (scale != item.appliedScale) {
            item.tv.scaleX = scale
            item.tv.scaleY = scale
            item.appliedScale = scale
        }
    }

    /** 先快后慢的缓出曲线，入场收尾更柔和 */
    private fun easeOutCubic(p: Float): Float {
        val q = 1f - p.coerceIn(0f, 1f)
        return 1f - q * q * q
    }
    private fun pickRandomText(): String {
        val all = Prefs.readTexts(this)
        if (all.isEmpty()) return "..."
        return all[Random.nextInt(all.size)]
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

        private const val ENTER_SCALE = 0.82f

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
