package com.yuan.kongqidanmu

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var permissionState: TextView
    private lateinit var sizeValue: TextView
    private lateinit var speedValue: TextView
    private lateinit var alphaValue: TextView
    private lateinit var tracksValue: TextView
    private lateinit var textList: LinearLayout
    private lateinit var newText: EditText
    private lateinit var densityValue: TextView
    private lateinit var themeButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        val themeMode = Prefs.themeMode(this)
        when (themeMode) {
            1 -> setTheme(android.R.style.Theme_Material)
            2 -> setTheme(android.R.style.Theme_Material_Light)
            else -> setTheme(android.R.style.Theme_DeviceDefault_DayNight)
        }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        permissionState = findViewById(R.id.permissionState)
        sizeValue = findViewById(R.id.sizeValue)
        speedValue = findViewById(R.id.speedValue)
        alphaValue = findViewById(R.id.alphaValue)
        tracksValue = findViewById(R.id.tracksValue)
        densityValue = findViewById(R.id.densityValue)
        textList = findViewById(R.id.textList)
        newText = findViewById(R.id.newText)
        themeButton = findViewById(R.id.btnTheme)
        themeButton.setOnClickListener { showThemeDialog() }

        findViewById<Button>(R.id.permOverlay).setOnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
findViewById<Button>(R.id.permNotification).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "请先开启悬浮窗权限", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            DanmuService.start(this)
            Toast.makeText(this, "弹幕已开启", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnStop).setOnClickListener {
            DanmuService.stop(this)
            Toast.makeText(this, "弹幕已关闭", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnAddText).setOnClickListener {
            addText()
        }

        findViewById<Button>(R.id.btnImport).setOnClickListener {
            pickImportFile()
        }

        setupSliders()
        renderTextList()
    }

    private fun setupSliders() {
        val seekSize = findViewById<SeekBar>(R.id.seekSize)
        val seekSpeed = findViewById<SeekBar>(R.id.seekSpeed)
        val seekAlpha = findViewById<SeekBar>(R.id.seekAlpha)
        val seekTracks = findViewById<SeekBar>(R.id.seekTracks)

        val size = Prefs.size(this)
        seekSize.progress = size.toInt() - 12
        sizeValue.text = "${size.toInt()}sp"
        seekSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val v = progress + 12
                sizeValue.text = "${v}sp"
                Prefs.saveSize(this@MainActivity, v.toFloat())
                sendRefresh()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val speed = Prefs.speed(this)
        seekSpeed.progress = speed.toInt() - 30
        speedValue.text = "${speed.toInt()} px/s"
        seekSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val v = progress + 30
                speedValue.text = "${v} px/s"
                Prefs.saveSpeed(this@MainActivity, v.toFloat())
                sendRefresh()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val alpha = Prefs.alpha(this)
        seekAlpha.progress = (alpha * 100).toInt()
        alphaValue.text = "${(alpha * 100).toInt()}%"
        seekAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                alphaValue.text = "$progress%"
                Prefs.saveAlpha(this@MainActivity, progress / 100f)
                sendRefresh()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val tracks = Prefs.tracks(this)
        seekTracks.progress = tracks - 1
        tracksValue.text = "$tracks 条"
        seekTracks.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val v = progress + 1
                tracksValue.text = "$v 条"
                Prefs.saveTracks(this@MainActivity, v)
                sendRefresh()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val density = Prefs.density(this)
        val seekDensity = findViewById<SeekBar>(R.id.seekDensity)
        seekDensity.progress = density
        densityValue.text = "$density%"
        seekDensity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                densityValue.text = "$progress%"
                Prefs.saveDensity(this@MainActivity, progress)
                sendRefresh()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
    }

    private fun pickImportFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/*"))
        }
        try {
            startActivityForResult(intent, REQ_IMPORT)
        } catch (e: Exception) {
            Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_IMPORT || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        importTexts(uri)
    }

    private fun importTexts(uri: Uri) {
        try {
            val lines = contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readLines()
            } ?: return
            val imported = lines.map { it.trim() }.filter { it.isNotEmpty() }
            if (imported.isEmpty()) {
                Toast.makeText(this, "文件里没有可用文案", Toast.LENGTH_SHORT).show()
                return
            }
            val existing = Prefs.readTexts(this)
            val merged = LinkedHashSet(existing)
            var added = 0
            for (line in imported) {
                if (merged.add(line)) added++
            }
            if (added == 0) {
                Toast.makeText(this, "文案都已存在，无需导入", Toast.LENGTH_SHORT).show()
                return
            }
            Prefs.saveTexts(this, merged.toList())
            renderTextList()
            sendRefresh()
            Toast.makeText(this, "已导入 $added 条文案", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "导入失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addText() {
        val value = newText.text.toString().trim()
        if (value.isEmpty()) {
            Toast.makeText(this, "先输入文案", Toast.LENGTH_SHORT).show()
            return
        }
        val texts = Prefs.readTexts(this)
        texts.add(value)
        Prefs.saveTexts(this, texts)
        newText.setText("")
        renderTextList()
        sendRefresh()
        Toast.makeText(this, "已添加", Toast.LENGTH_SHORT).show()
    }

    private fun renderTextList() {
        textList.removeAllViews()
        val texts = Prefs.readTexts(this)
        for (text in texts) {
            val row = TextView(this)
            row.text = "• $text"
            row.textSize = 15f
            row.setPadding(4, 14, 4, 14)
            row.setOnLongClickListener {
                val list = Prefs.readTexts(this)
                list.remove(text)
                Prefs.saveTexts(this, list)
                renderTextList()
                sendRefresh()
                Toast.makeText(this, "已删除", Toast.LENGTH_SHORT).show()
                true
            }
            textList.addView(row)
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionState()
        renderTextList()
        themeButton.text = themeLabel(Prefs.themeMode(this))
    }

    private fun themeLabel(mode: Int): String = when (mode) {
        1 -> "深色"
        2 -> "浅色"
        else -> "跟随系统"
    }

    private fun applyThemeMode(mode: Int) {
        Prefs.saveThemeMode(this, mode)
        recreate()
    }

    private fun showThemeDialog() {
        val labels = arrayOf("跟随系统", "深色", "浅色")
        val current = Prefs.themeMode(this)
        AlertDialog.Builder(this)
            .setTitle("选择主题")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                dialog.dismiss()
                if (which != Prefs.themeMode(this)) applyThemeMode(which)
                else themeButton.text = themeLabel(which)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        updatePermissionState()
    }

    private fun updatePermissionState() {
        val overlay = Settings.canDrawOverlays(this)
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        permissionState.text = "悬浮窗：${if (overlay) "已开启" else "未开启"}    通知：${if (notification) "已开启" else "未开启"}"
    }

    private fun sendRefresh() {
        DanmuService.refresh(this)
    }

    companion object {
        private const val REQ_IMPORT = 2001
    }
}
