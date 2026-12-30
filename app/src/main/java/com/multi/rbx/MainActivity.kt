package com.multi.rbx

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.text.InputType
import android.view.*
import android.widget.*
import kotlin.concurrent.thread

private val BLUE = Color.parseColor("#2563EB")
private val INK = Color.parseColor("#111827")
private val GRAY = Color.parseColor("#6B7280")
private val BG = Color.parseColor("#F5F6F8")
private val SOFT = Color.parseColor("#EEF0F4")

class MainActivity : Activity() {
    private var editing = -1
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { if (editing < 0) home(); handler.postDelayed(this, 5000) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = BG
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        thread {
            if (!Root.run("id").contains("uid=0")) runOnUiThread { toast("กรุณาอนุญาต root ให้แอปนี้") }
            else Root.run("settings put global enable_freeform_support 1")
        }
    }
    override fun onResume() { super.onResume(); if (editing < 0) handler.post(tick) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }
    override fun onBackPressed() { if (editing >= 0) { editing = -1; home() } else super.onBackPressed() }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    private fun shape(c: Int, r: Int = 14) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    private fun text(t: String, size: Float = 15f, c: Int = INK, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(c); if (bold) typeface = Typeface.DEFAULT_BOLD }
    private fun col() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun card() = col().apply { background = shape(Color.WHITE); setPadding(dp(14), dp(12), dp(14), dp(12)) }
    private fun weight() = LinearLayout.LayoutParams(0, -2, 1f)
    private fun gap(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    private fun chip(t: String, on: Boolean, f: () -> Unit) = text(t, 14f, if (on) Color.WHITE else INK, true).apply {
        gravity = Gravity.CENTER; background = shape(if (on) BLUE else SOFT, 10)
        setPadding(dp(12), dp(10), dp(12), dp(10)); setOnClickListener { f() } }

    private fun setRunning(items: List<Int>, on: Boolean) {
        val l = Store.load(this)
        if (on && items.any { l[it].link.isBlank() }) toast("จอที่ยังไม่มีลิงก์แมพจะไม่ถูกเปิด")
        items.forEach {
            l[it].running = on && l[it].link.isNotBlank()
            if (!on) getSharedPreferences("live", 0).edit().remove("r_${l[it].pkg}:${l[it].user}")
                .remove("t_${l[it].pkg}:${l[it].user}").apply()
        }
        Store.save(this, l)
        if (l.any { it.running }) startForegroundService(Intent(this, Watcher::class.java))
        else stopService(Intent(this, Watcher::class.java))
        if (!on) thread { items.forEach { Root.stop(l[it]) } }
        home()
    }

    private fun home() {
        val l = Store.load(this)
        val live = getSharedPreferences("live", 0)
        val root = FrameLayout(this).apply { setBackgroundColor(BG); fitsSystemWindows = true }
        val page = col().apply { setPadding(dp(14), dp(14), dp(14), dp(90)) }
        val head = row()
        head.addView(text("Sessions", 26f, bold = true), weight())
        head.addView(chip("▶ Start all", false) { setRunning(l.indices.toList(), true) })
        head.addView(chip("■ Stop all", false) { setRunning(l.indices.toList(), false) },
            LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8) })
        page.addView(head)
        val m = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(m)
        val gb = 1073741824f
        page.addView(text("${l.size} จอ, กำลังเปิด ${l.count { it.running }}     RAM %.1f/%.1f GB"
            .format((m.totalMem - m.availMem) / gb, m.totalMem / gb), 13f, GRAY), gap(6))

        val columns = if (resources.configuration.screenWidthDp >= 600) 3 else 2
        var line = row()
        l.forEachIndexed { i, s ->
            if (i % columns == 0) { line = row(); page.addView(line, gap(10)) }
            val key = "${s.pkg}:${s.user}"
            val ram = live.getInt("r_$key", 0)
            val since = live.getLong("t_$key", 0L)
            val c = card().apply { setPadding(dp(8), dp(8), dp(8), dp(4)) }
            val tile = FrameLayout(this).apply { background = shape(SOFT, 10) }
            val icon = ImageView(this)
            try { icon.setImageDrawable(packageManager.getApplicationIcon(s.pkg)) } catch (e: Exception) {}
            tile.addView(icon, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
            tile.addView(text(if (s.running) "กำลังเปิด" else "แตะเพื่อเริ่ม", 12f, GRAY),
                FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(8) })
            if (ram > 0) tile.addView(text("%.1f GB".format(ram / 1024f), 12f, Color.WHITE, true).apply {
                background = shape(INK, 6); setPadding(dp(6), dp(2), dp(6), dp(2))
            }, FrameLayout.LayoutParams(-2, -2, Gravity.END).apply { setMargins(0, dp(6), dp(6), 0) })
            tile.setOnClickListener { if (s.link.isBlank()) settings(i) else if (!s.running) setRunning(listOf(i), true) }
            c.addView(tile, LinearLayout.LayoutParams(-1, dp(110)))
            val foot = row()
            val mins = if (since > 0) (System.currentTimeMillis() - since) / 60000 else -1
            val label = if (mins < 0) s.name else "${s.name}  ${if (mins >= 60) "${mins / 60}h " else ""}${mins % 60}m"
            foot.addView(text("● ", 12f, if (since > 0) Color.parseColor("#16A34A") else Color.LTGRAY))
            foot.addView(text(label, 13f, bold = true).apply { maxLines = 1 }, weight())
            foot.addView(text("⋮", 22f, GRAY).apply {
                setPadding(dp(10), dp(4), dp(6), dp(4))
                setOnClickListener { v -> PopupMenu(this@MainActivity, v).apply {
                    menu.add("ตั้งค่า"); menu.add(if (s.running) "Stop" else "Start"); menu.add("ลบ")
                    setOnMenuItemClickListener {
                        when (it.title) {
                            "ตั้งค่า" -> settings(i)
                            "Start" -> setRunning(listOf(i), true)
                            "Stop" -> setRunning(listOf(i), false)
                            else -> { setRunning(listOf(i), false)
                                Store.save(this@MainActivity, Store.load(this@MainActivity).also { x -> x.removeAt(i) }); home() }
                        }
                        true
                    }
                }.show() }
            })
            c.addView(foot)
            line.addView(c, weight().apply { marginEnd = dp(10) })
        }
        repeat((columns - l.size % columns) % columns) { line.addView(View(this), weight().apply { marginEnd = dp(10) }) }
        if (l.isEmpty()) page.addView(text("ยังไม่มีจอ กด + เพื่อเพิ่ม", 15f, GRAY), gap(40))
        root.addView(ScrollView(this).apply { addView(page) })
        root.addView(text("+", 30f, Color.WHITE).apply {
            gravity = Gravity.CENTER; background = shape(BLUE, 30); elevation = dp(6).toFloat()
            setOnClickListener { add() }
        }, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(20), dp(20)) })
        setContentView(root)
    }

    private fun add() {
        val l = Store.load(this)
        val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.loadLabel(packageManager).contains("roblox", true) || it.activityInfo.packageName.contains("roblox", true) }
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .filter { a -> l.none { it.pkg == a.first && it.user == 0 } }
        val names = apps.map { "${it.second}\n${it.first}" } + "ใส่ชื่อแพ็กเกจเอง"
        AlertDialog.Builder(this).setTitle("เพิ่มจอ: เลือกตัวเกม")
            .setItems(names.toTypedArray()) { _, k ->
                l.add(Session("Roblox #${l.size + 1}", apps.getOrNull(k)?.first ?: "", 0, "", 0, 0, true))
                Store.save(this, l); settings(l.lastIndex)
            }.show()
    }

    private fun settings(i: Int) {
        editing = i
        handler.removeCallbacks(tick)
        val l = Store.load(this)
        val s = l[i]
        val page = col().apply { setPadding(dp(14), dp(14), dp(14), dp(30)) }
        fun input(v: String, hint: String, number: Boolean = false) = EditText(this).apply {
            setText(v); this.hint = hint; textSize = 15f; setSingleLine()
            if (number) inputType = InputType.TYPE_CLASS_NUMBER }
        fun section(title: String): LinearLayout {
            page.addView(text(title, 13f, GRAY, true), gap(18))
            return card().also { page.addView(it, gap(6)) }
        }
        val name = input(s.name, "ชื่อจอ")
        val pkg = input(s.pkg, "com.roblox.client")
        val user = input("${s.user}", "0", true)
        val link = input(s.link, "Game ID, ลิงก์เกม หรือเซิร์ฟส่วนตัว")
        var ramValue = s.ramMb
        val custom = input(if (s.ramMb > 0) "${s.ramMb}" else "", "กำหนดเอง (MB)", true)

        section("จอ").apply { addView(name); addView(pkg); addView(text("User ID (เครื่องหลัก = 0)", 12f, GRAY)); addView(user) }
        val perf = section("ประสิทธิภาพ")
        perf.addView(text("ลิมิต RAM", bold = true))
        val chips = row()
        fun drawChips() {
            chips.removeAllViews()
            listOf("Off" to 0, "1 GB" to 1024, "1.5 GB" to 1536, "2 GB" to 2048).forEach { (t, v) ->
                chips.addView(chip(t, ramValue == v) { custom.setText(if (v > 0) "$v" else ""); ramValue = v; drawChips() },
                    weight().apply { marginEnd = dp(6) })
            }
        }
        drawChips()
        perf.addView(chips, gap(8)); perf.addView(custom)
        val fpsText = text("", bold = true)
        fun showFps(v: Int) { fpsText.text = "ลิมิต FPS: ${if (v == 0) "Off" else "$v"}" }
        val bar = SeekBar(this).apply { max = 60; progress = s.fps.coerceIn(0, 60) }
        showFps(bar.progress)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: SeekBar, v: Int, u: Boolean) = showFps(v)
            override fun onStartTrackingTouch(b: SeekBar) {}
            override fun onStopTrackingTouch(b: SeekBar) {}
        })
        perf.addView(fpsText, gap(12)); perf.addView(bar)
        val auto = section("AUTO REJOIN")
        val rejoin = Switch(this).apply { text = "เข้าใหม่เมื่อเกมปิด"; textSize = 15f; isChecked = s.rejoin }
        auto.addView(rejoin); auto.addView(link)

        page.addView(chip("บันทึก", true) {
            val p = pkg.text.toString().trim()
            val u = user.text.toString().toIntOrNull() ?: 0
            val url = link.text.toString().trim()
            when {
                !p.matches(Regex("[A-Za-z0-9_.]+")) -> toast("ชื่อแพ็กเกจไม่ถูกต้อง")
                url.isNotEmpty() && !url.matches(Regex("\\d+|https://www\\.roblox\\.com/.*|roblox://.*")) -> toast("ลิงก์ไม่ถูกต้อง")
                l.withIndex().any { it.index != i && it.value.pkg == p && it.value.user == u } -> toast("ตัวเกมนี้ถูกใช้ในจออื่นแล้ว")
                else -> {
                    val now = Store.load(this)
                    now[i] = Session(name.text.toString(), p, u, url, custom.text.toString().toIntOrNull() ?: 0,
                        bar.progress, rejoin.isChecked, now[i].running)
                    Store.save(this, now); editing = -1; home(); handler.postDelayed(tick, 5000)
                }
            }
        }, gap(20))
        val top = chip("←  ${s.name}", false) { editing = -1; home(); handler.postDelayed(tick, 5000) }
        page.addView(top, 0)
        setContentView(ScrollView(this).apply { setBackgroundColor(BG); fitsSystemWindows = true; addView(page) })
    }
}
