package com.ayman.galart

import android.content.Intent
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** When the launcher crashed twice within a minute: a list of apps and a way out, with none of its own art behind it. */
object PlainScreen {
    fun make(a: HomeActivity): View {
        val d = a.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val pm = a.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo }.sortedBy { it.first.lowercase() }
        fun button(t: String, run: () -> Unit) = Button(a).apply { text = t; isAllCaps = false; setOnClickListener { run() } }
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK); layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(px(16), px(48), px(16), px(40))
            addView(TextView(a).apply { text = "GalArt وقف مرّتين ورا بعضهم، هاذي شاشة بسيطة باش تليفونك يبقى يخدم."; setTextColor(Color.WHITE); textDirection = View.TEXT_DIRECTION_RTL; textSize = 16f; setPadding(0, 0, 0, px(8)) })
            addView(button("بدّل الشاشة الرئيسية") { runCatching { a.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) } })
            addView(button("عاود جرّب GalArt") { (a.application as App).guard.clear(); a.recreate() })
            addView(ListView(a).apply {
                adapter = object : ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, apps.map { it.first }) {
                    override fun getView(i: Int, v: View?, p: ViewGroup): View = super.getView(i, v, p).also { (it as TextView).setTextColor(Color.WHITE) }
                }
                onItemClickListener = AdapterView.OnItemClickListener { _, _, i, _ ->
                    val x = apps[i].second
                    runCatching { a.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(x.packageName, x.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)) }
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }
}
