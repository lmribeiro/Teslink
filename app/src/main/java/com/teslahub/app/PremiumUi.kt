package com.teslahub.app

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/** Presentation-only components. All service decisions remain in their existing controllers. */
object PremiumUi {
    class Shell(private val body: LinearLayout, private val scroll: ScrollView, private val fixed: FrameLayout) {
        fun show(page: LinearLayout) {
            fixed.removeAllViews(); fixed.visibility = View.GONE; scroll.visibility = View.VISIBLE
            body.removeAllViews()
            (page.parent as? android.view.ViewGroup)?.removeView(page)
            body.addView(page, LinearLayout.LayoutParams(-1, -2))
            scroll.scrollTo(0, 0)
        }
        fun showFixed(page: View) {
            body.removeAllViews(); scroll.visibility = View.GONE
            (page.parent as? android.view.ViewGroup)?.removeView(page)
            fixed.removeAllViews(); fixed.addView(page, FrameLayout.LayoutParams(-1, -1)); fixed.visibility = View.VISIBLE
        }
    }

    fun shell(a: Activity): Shell {
        val p = DriveUi.colors(a)
        a.window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(p.bg))
        WindowCompat.setDecorFitsSystemWindows(a.window, false)
        a.window.statusBarColor = Color.TRANSPARENT
        a.window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(a.window, a.window.decorView).apply {
            isAppearanceLightStatusBars = !p.dark
            isAppearanceLightNavigationBars = !p.dark
        }
        val root = FrameLayout(a).apply { setBackgroundColor(p.bg) }
        val scroll = ScrollView(a).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
        }
        val body = object : LinearLayout(a) {
            init { orientation = VERTICAL }
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val width = minOf(View.MeasureSpec.getSize(widthMeasureSpec), DriveUi.dp(a, 660))
                super.onMeasure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), heightMeasureSpec)
            }
        }
        scroll.addView(body, FrameLayout.LayoutParams(-1, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        val fixed = FrameLayout(a).apply { visibility = View.GONE }
        root.addView(fixed, FrameLayout.LayoutParams(-1, -1))
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val edge = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(edge.left, edge.top, edge.right, edge.bottom)
            insets
        }
        a.setContentView(root)
        ViewCompat.requestApplyInsets(root)
        return Shell(body, scroll, fixed)
    }

    fun page(c: Context) = DriveUi.column(c).apply {
        val pad = DriveUi.dp(c, if (c.resources.configuration.screenWidthDp >= 600) 28 else 20)
        setPadding(pad, DriveUi.dp(c, 16), pad, DriveUi.dp(c, 24))
    }

    fun divider(c: Context, parent: LinearLayout) {
        parent.addView(View(c).apply { setBackgroundColor(DriveUi.colors(c).border) },
            LinearLayout.LayoutParams(-1, DriveUi.dp(c, 1)).apply { topMargin = DriveUi.dp(c, 12); bottomMargin = DriveUi.dp(c, 4) })
    }

    fun section(c: Context, parent: LinearLayout, title: String): LinearLayout {
        parent.addView(DriveUi.text(c, title, 20f, bold = true).apply { ViewCompat.setAccessibilityHeading(this, true) })
        DriveUi.gap(c, parent, 12)
        return compactCard(c, parent)
    }

    fun compactCard(c: Context, parent: LinearLayout) = DriveUi.card(c, parent).apply {
        setPadding(DriveUi.dp(c, 12), DriveUi.dp(c, 4), DriveUi.dp(c, 12), DriveUi.dp(c, 4))
        (layoutParams as LinearLayout.LayoutParams).bottomMargin = DriveUi.dp(c, 24)
    }

    fun navigationRow(c: Context, card: LinearLayout, name: String, detail: String, glyph: String, action: () -> Unit) {
        val p = DriveUi.colors(c)
        if (card.childCount > 0) card.addView(View(c).apply { setBackgroundColor(p.border) },
            LinearLayout.LayoutParams(-1, DriveUi.dp(c, 1)).apply { marginStart = DriveUi.dp(c, 52) })
        val row = DriveUi.row(c).apply {
            minimumHeight = DriveUi.dp(c, 76)
            setPadding(DriveUi.dp(c, 4), DriveUi.dp(c, 14), DriveUi.dp(c, 4), DriveUi.dp(c, 14))
            isClickable = true; isFocusable = true
            background = DriveUi.interactive(c, Color.TRANSPARENT)
            setOnClickListener { action() }
        }
        row.addView(icon(c, glyph, p.muted), LinearLayout.LayoutParams(DriveUi.dp(c, 24), DriveUi.dp(c, 24)).apply { marginEnd = DriveUi.dp(c, 20) })
        val labels = DriveUi.column(c)
        labels.addView(DriveUi.text(c, name, 15f, bold = true))
        DriveUi.gap(c, labels, 4)
        labels.addView(DriveUi.text(c, detail, 13f, p.muted))
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(icon(c, "chevron", p.muted), LinearLayout.LayoutParams(DriveUi.dp(c, 20), DriveUi.dp(c, 20)).apply { marginStart = DriveUi.dp(c, 4) })
        card.addView(row, LinearLayout.LayoutParams(-1, -2))
    }

    fun icon(c: Context, name: String, color: Int = DriveUi.colors(c).text) = OutlineIcon(c, name, color).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun iconButton(c: Context, name: String, description: String, action: () -> Unit) =
        FrameLayout(c).apply {
            minimumHeight = DriveUi.dp(c, 48); minimumWidth = DriveUi.dp(c, 48)
            val art = icon(c, name)
            addView(art, FrameLayout.LayoutParams(DriveUi.dp(c, 23), DriveUi.dp(c, 23), Gravity.CENTER))
            contentDescription = description; isClickable = true; isFocusable = true
            background = DriveUi.interactive(c, Color.TRANSPARENT)
            setOnClickListener { action() }
        }

    fun title(c: Context, parent: LinearLayout, value: String, back: (() -> Unit)? = null) {
        val row = DriveUi.row(c)
        if (back != null) row.addView(iconButton(c, "back", "Back", back), LinearLayout.LayoutParams(DriveUi.dp(c, 48), DriveUi.dp(c, 48)))
        row.minimumHeight = DriveUi.dp(c, 56)
        row.addView(DriveUi.text(c, value, 28f, bold = true).apply { ViewCompat.setAccessibilityHeading(this, true) }, LinearLayout.LayoutParams(0, -2, 1f))
        parent.addView(row)
        DriveUi.gap(c, parent, 20)
    }

    fun controlHeader(c: Context, card: LinearLayout, name: String, glyph: String,
                      action: (() -> Unit)? = null): Pair<LinearLayout, TextView> {
        val row = DriveUi.row(c)
        row.minimumHeight = DriveUi.dp(c, 56)
        val art = FrameLayout(c).apply {
            background = DriveUi.round(c, DriveUi.colors(c).secondary, 12)
            addView(icon(c, glyph), FrameLayout.LayoutParams(DriveUi.dp(c, 22), DriveUi.dp(c, 22), Gravity.CENTER))
        }
        row.addView(art, LinearLayout.LayoutParams(DriveUi.dp(c, 40), DriveUi.dp(c, 40)).apply { marginEnd = DriveUi.dp(c, 12) })
        val labels = DriveUi.column(c)
        labels.addView(DriveUi.text(c, name, 15f, bold = true))
        DriveUi.gap(c, labels, 4)
        val status = DriveUi.text(c, "", 13f, DriveUi.colors(c).muted)
        labels.addView(status)
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(row, LinearLayout.LayoutParams(-1, -2))
        if (action != null) row.addView(iconButton(c, "chevron", "$name settings", action), LinearLayout.LayoutParams(DriveUi.dp(c, 48), DriveUi.dp(c, 48)))
        return row to status
    }

    fun available(button: Button, enabled: Boolean) { button.isEnabled = enabled; button.alpha = if (enabled) 1f else .55f }

    fun statusColor(c: Context, tone: StatusTone): Int = DriveUi.colors(c).let { p ->
        when (tone) { StatusTone.ACTIVE -> p.good; StatusTone.WAITING -> p.warning; StatusTone.INACTIVE -> p.muted; StatusTone.ERROR -> p.error }
    }

    fun status(view: TextView, text: String, tone: StatusTone) {
        view.text = text
        view.setTextColor(statusColor(view.context, tone))
    }
}

enum class StatusTone { ACTIVE, WAITING, INACTIVE, ERROR }

/** Resolution-independent outline icons drawn as native vectors; no extra font or dependency. */
class OutlineIcon(context: Context, var glyph: String, var tint: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.65f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = minOf(width, height) / 24f
        canvas.save()
        canvas.translate((width - scale * 24f) / 2f, (height - scale * 24f) / 2f)
        canvas.scale(scale, scale)
        paint.color = tint
        fun line(vararg points: Float) {
            val path = Path().apply { moveTo(points[0], points[1]); for (i in 2 until points.size step 2) lineTo(points[i], points[i+1]) }
            canvas.drawPath(path, paint)
        }
        fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float) = canvas.drawRoundRect(l,t,r,b,radius,radius,paint)
        fun circle(x: Float, y: Float, r: Float) = canvas.drawCircle(x,y,r,paint)
        when(glyph) {
            "settings" -> {
                val path = Path()
                for (i in 0 until 40) {
                    val angle = (i * Math.PI / 20) - Math.PI / 2
                    val radius = if (i % 5 in 1..3) 10f else 8f
                    val x = 12f + (kotlin.math.cos(angle)*radius).toFloat()
                    val y = 12f + (kotlin.math.sin(angle)*radius).toFloat()
                    if (i == 0) path.moveTo(x,y) else path.lineTo(x,y)
                }
                path.close(); canvas.drawPath(path,paint); circle(12f,12f,3.8f)
            }
            "wifi" -> {
                canvas.drawArc(1f,5f,23f,28f,225f,90f,false,paint)
                canvas.drawArc(5f,10f,19f,24f,225f,90f,false,paint)
                canvas.drawArc(9f,15f,15f,21f,225f,90f,false,paint)
                paint.style=Paint.Style.FILL; circle(12f,20f,1.3f); paint.style=Paint.Style.STROKE
            }
            "phone" -> { rect(6f,2f,18f,22f,2f); line(10f,19f,14f,19f) }
            "display" -> { rect(2f,4f,22f,17f,2.4f); line(8f,21f,16f,21f) }
            "link" -> { canvas.rotate(-45f,12f,12f); rect(1.5f,8f,11.5f,16f,4f); rect(12.5f,8f,22.5f,16f,4f); line(7f,12f,17f,12f) }
            "help" -> { circle(12f,12f,10f); canvas.drawArc(8.5f,6f,15.5f,13f,180f,235f,false,paint); line(12f,13f,12f,15f); circle(12f,18f,.6f) }
            "chevron" -> line(9f,6f,15f,12f,9f,18f)
            "back" -> line(15f,5f,8f,12f,15f,19f)
            "check" -> line(5f,12f,10f,17f,20f,7f)
            "pause" -> { circle(12f,12f,9f); line(10f,8f,10f,16f); line(14f,8f,14f,16f) }
            "dot" -> { paint.style=Paint.Style.FILL; circle(12f,12f,5f); paint.style=Paint.Style.STROKE }
            "car" -> { line(3f,11f,5f,5f,19f,5f,21f,11f); rect(2f,11f,22f,19f,2f); line(5f,19f,5f,21f); line(19f,19f,19f,21f); line(5f,15f,8f,15f); line(16f,15f,19f,15f) }
            "search" -> { circle(10f,10f,6f); line(14.5f,14.5f,21f,21f) }
            "battery" -> { rect(2f,6f,20f,18f,2f); line(22f,10f,22f,14f); line(5f,9f,5f,15f,13f,15f,13f,9f,5f,9f) }
            "bluetooth" -> { line(12f,2f,12f,22f,19f,15f,5f,5f); line(12f,2f,19f,9f,5f,19f) }
            "projection" -> { rect(2f,4f,22f,17f,2.4f); line(8f,21f,16f,21f); line(10f,7f,15f,10.5f,10f,14f,10f,7f) }
            "terminal" -> { rect(2f,3f,22f,21f,2.5f); line(2f,8f,22f,8f); for (x in listOf(5f,8f,11f)) circle(x,5.5f,.5f); line(6f,12f,9f,15f,6f,18f); line(12f,18f,17f,18f) }
            "refresh" -> { canvas.drawArc(3f,3f,21f,21f,195f,155f,false,paint); canvas.drawArc(3f,3f,21f,21f,15f,155f,false,paint); line(16f,4f,21f,5f,21f,10f); line(3f,14f,3f,19f,8f,20f) }
            "navigation" -> line(12f,3f,22f,21f,12f,16f,2f,21f,12f,3f)
            "code" -> { line(8f,6f,2f,12f,8f,18f); line(16f,6f,22f,12f,16f,18f); line(14f,3f,10f,21f) }
        }
        canvas.restore()
    }
}
