package lan.home.foreman

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/** The server in use, on the home screen. It shows numbers only, no names of people or titles. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { show(c); Watch.arrange(c); Watch.soon(c) }
    override fun onDisabled(c: Context) = Watch.arrange(c)
    override fun onReceive(c: Context, i: Intent) { if (i.action == REFRESH) { show(c, true); Watch.soon(c) } else super.onReceive(c, i) }

    companion object {
        private const val REFRESH = "lan.home.foreman.REFRESH"
        private fun ids(c: Context) = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, Widget::class.java))
        fun used(c: Context) = ids(c).isNotEmpty()

        /** The dot's colour and the line next to it, from the last look. */
        fun line(s: Saved?, last: org.json.JSONObject?): Pair<Int, String> = when {
            s == null -> 0xFF9696A0.toInt() to "No server yet"
            s.session == null -> 0xFF9696A0.toInt() to "Signed out"
            last == null -> 0xFF9696A0.toInt() to "Not checked yet"
            !last.b("up") && !last.b("fair") -> 0xFF9696A0.toInt() to "Not reachable from here"
            !last.b("up") -> 0xFFFFB4AB.toInt() to "Not reachable"
            last.b("restart") -> 0xFFFFBE78.toInt() to "Restart needed"
            else -> 0xFF79D9C5.toInt() to "Running"
        }

        fun show(c: Context, busy: Boolean = false) {
            val ids = ids(c); if (ids.isEmpty()) return
            val app = Hub.app(c); val s = app.server; val last = s?.let { Watch.last(c, it.id) }
            val (color, text) = line(s, last); val up = last?.b("up") == true && s?.session != null
            val v = RemoteViews(c.packageName, R.layout.widget)
            v.setTextViewText(R.id.name, s?.name ?: "Foreman")
            v.setTextViewText(R.id.status, if (busy) tr("Checking…") else tr(text)); v.setInt(R.id.dot, "setColorFilter", color)
            fun number(id: Int, label: Int, n: Long, name: String) { v.setTextViewText(id, if (up) "%,d".format(n) else "–"); v.setTextViewText(label, tr(name)) }
            number(R.id.n1, R.id.l1, last?.i("watching") ?: 0, "Watching"); number(R.id.n2, R.id.l2, last?.i("requests") ?: 0, "To approve"); number(R.id.n3, R.id.l3, last?.i("issues") ?: 0, "Problems")
            val at = last?.s("at")?.let(::instant)?.atZone(java.time.ZoneId.systemDefault())?.format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))
            v.setTextViewText(R.id.at, at.orEmpty()); v.setViewVisibility(R.id.at, if (at == null) View.GONE else View.VISIBLE)
            v.setContentDescription(R.id.refresh, tr("Refresh"))
            v.setOnClickPendingIntent(R.id.refresh, PendingIntent.getBroadcast(c, 0, Intent(c, Widget::class.java).setAction(REFRESH), PendingIntent.FLAG_IMMUTABLE))
            val id = s?.id.orEmpty()
            for ((view, route) in listOf(R.id.root to "home", R.id.c1 to "live", R.id.c2 to "requests", R.id.c3 to "issues")) v.setOnClickPendingIntent(view, Watch.open(c, id, route))
            AppWidgetManager.getInstance(c).updateAppWidget(ids, v)
        }
    }
}
