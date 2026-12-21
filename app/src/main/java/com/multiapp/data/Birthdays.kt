package com.multiapp.data

import com.multiapp.data.NotifLook.look

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneOffset

/** Contact birthdays, read live from the phone's contacts and shown as yearly all-day entries. */
object Birthdays {
    const val COLOR = 0xFFE5A100.toInt()
    private const val PREFS = "birthdays"

    fun allowed(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun enabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", true)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        Store.calVersion++
        runCatching { scheduleRemind(ctx) }
    }

    private data class B(val name: String, val day: MonthDay, val year: Int?, val contact: Long? = null)

    private var cache: List<B>? = null
    private var cacheAt = 0L

    private fun load(ctx: Context): List<B> {
        cache?.takeIf { System.currentTimeMillis() - cacheAt < 60_000 }?.let { return it }
        val out = mutableListOf<B>()
        runCatching {
            ctx.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE, ContactsContract.Data.CONTACT_ID),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: continue
                    parse(c.getString(1) ?: continue)?.let { (d, y) -> out += B(name, d, y, if (c.isNull(2)) null else c.getLong(2)) }
                }
            }
        }
        return out.distinctBy { it.name to it.day }.also { cache = it; cacheAt = System.currentTimeMillis() }
    }

    /** "1990-05-17", "--05-17", "19900517", "17.05.1990" → (day, year?) */
    private fun parse(s: String): Pair<MonthDay, Int?>? = runCatching {
        val t = s.trim()
        when {
            t.startsWith("--") -> MonthDay.of(t.substring(2, 4).toInt(), t.substring(5, 7).toInt()) to null
            Regex("""\d{4}-\d{2}-\d{2}.*""").matches(t) -> MonthDay.of(t.substring(5, 7).toInt(), t.substring(8, 10).toInt()) to t.take(4).toInt()
            Regex("""\d{8}""").matches(t) -> MonthDay.of(t.substring(4, 6).toInt(), t.substring(6, 8).toInt()) to t.take(4).toInt()
            Regex("""\d{1,2}\.\d{1,2}\.\d{4}""").matches(t) -> t.split('.').let { MonthDay.of(it[1].toInt(), it[0].toInt()) to it[2].toInt() }
            else -> null
        }
    }.getOrNull()

    /** Contacts whose name contains [q], with their next birthday (for the search on the start page). */
    fun search(ctx: Context, q: String): List<Pair<String, LocalDate>> {
        if (!enabled(ctx) || !allowed(ctx)) return emptyList()
        val today = LocalDate.now()
        return load(ctx).filter { it.name.contains(q, true) }.map { b ->
            val d = b.day.atYear(today.year)
            b.name to (if (d.isBefore(today)) b.day.atYear(today.year + 1) else d)
        }.sortedBy { it.second }
    }

    /** Birthdays between [from] and [toExclusive] as all-day events (ids are negative). */
    fun events(ctx: Context, from: LocalDate, toExclusive: LocalDate): List<Ev> {
        if (!enabled(ctx) || !allowed(ctx)) return emptyList()
        val list = load(ctx)
        if (list.isEmpty()) return emptyList()
        val out = mutableListOf<Ev>()
        var d = from
        while (d.isBefore(toExclusive)) {
            list.forEach { b ->
                val match = b.day.atYear(d.year) == d // Feb 29 falls on Feb 28 in other years
                if (match && (b.year == null || b.year <= d.year)) {
                    val age = b.year?.let { d.year - it }?.takeIf { it > 0 }
                    val start = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    out += Ev(-(b.name.hashCode().toLong() and 0xFFFFFFF) - 1, "🎂 ${b.name}" + (age?.let { " ($it)" } ?: ""),
                        start, start + 86_400_000L, true, "Geburtstag", COLOR)
                }
            }
            d = d.plusDays(1)
        }
        return out
    }

    // ---------------------------------------------------------------- reminders (picked together 9A)

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    /** Erinnern: on unless switched off */
    fun remindOn(ctx: Context) = sp(ctx).getBoolean("remind", true)
    /** days before (0 = on the day) */
    fun remindDays(ctx: Context) = sp(ctx).getInt("remindDays", 1)
    /** minutes after midnight */
    fun remindTime(ctx: Context) = sp(ctx).getInt("remindTime", 9 * 60)

    fun setRemind(ctx: Context, on: Boolean = remindOn(ctx), days: Int = remindDays(ctx), time: Int = remindTime(ctx)) {
        sp(ctx).edit().putBoolean("remind", on).putInt("remindDays", days.coerceIn(0, 14)).putInt("remindTime", time.coerceIn(0, 1439)).apply()
        scheduleRemind(ctx)
    }

    /** „morgen“, „heute“, „in 3 Tagen“ */
    fun whenText(days: Int) = when (days) { 0 -> "heute"; 1 -> "morgen"; 2 -> "übermorgen"; else -> "in $days Tagen" }

    data class Due(val name: String, val date: LocalDate, val age: Int?, val contact: Long?)

    /** Birthdays on [d] (Feb 29 falls on Feb 28 in other years). */
    fun on(ctx: Context, d: LocalDate): List<Due> {
        if (!enabled(ctx) || !allowed(ctx)) return emptyList()
        return load(ctx).filter { it.day.atYear(d.year) == d && (it.year == null || it.year <= d.year) }
            .map { Due(it.name, d, it.year?.let { y -> d.year - y }?.takeIf { a -> a > 0 }, it.contact) }
    }

    private const val CH = "birthdays"
    private const val CODE = 0x6B00

    private fun pi(ctx: Context, action: String, code: Int, extra: (android.content.Intent) -> Unit = {}) = android.app.PendingIntent.getBroadcast(ctx, code,
        android.content.Intent(ctx, BirthdayReceiver::class.java).setAction(action).also(extra),
        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)

    /** The daily check at the chosen time (only while birthdays are shown and reminders are on). */
    fun scheduleRemind(ctx: Context) {
        val am = ctx.getSystemService(android.app.AlarmManager::class.java) ?: return
        val p = pi(ctx, "check", CODE)
        am.cancel(p)
        if (!remindOn(ctx) || !enabled(ctx) || !allowed(ctx)) return
        val t = remindTime(ctx)
        val now = java.time.LocalDateTime.now()
        var at = LocalDate.now().atTime(t / 60, t % 60)
        if (!at.isAfter(now)) at = at.plusDays(1)
        am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), p)
    }

    /** Shows today's reminders: „Anna hat morgen Geburtstag“ with Gratulieren and Geschenk-Aufgabe. */
    fun notifyDue(ctx: Context) {
        if (!remindOn(ctx)) return
        val n = remindDays(ctx)
        val day = LocalDate.now().plusDays(n.toLong())
        val list = on(ctx, day)
        if (list.isEmpty()) return
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java) ?: return
        nm.createNotificationChannel(android.app.NotificationChannel(CH, "Geburtstage", android.app.NotificationManager.IMPORTANCE_DEFAULT))
        val hide = AppLock.hidesAll(ctx)
        list.forEachIndexed { i, b ->
            val id = CODE + 1 + (b.name.hashCode() and 0xFFF)
            val open = android.app.PendingIntent.getActivity(ctx, id,
                OwnIntents.sign(ctx, android.content.Intent(ctx, com.multiapp.MainActivity::class.java).putExtra("open", "KALENDER")
                    .setData(android.net.Uri.parse("multiapp://open/birthday/$i")).addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            val b0 = androidx.core.app.NotificationCompat.Builder(ctx, CH)
                .look(NotifLook.Kind.EVENT)
                .setContentTitle(if (hide) "Geburtstag ${whenText(n)}" else "${b.name} hat ${whenText(n)} Geburtstag")
                .setContentText(if (hide) "Multi-App" else b.age?.let { if (n == 0) "wird heute $it" else "wird $it" } ?: day.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d. MMMM", java.util.Locale.GERMANY)))
                .setContentIntent(open)
                .setAutoCancel(true)
            if (b.contact != null) b0.addAction(0, "Gratulieren", android.app.PendingIntent.getActivity(ctx, id + 0x100,
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, b.contact))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE))
            b0.addAction(0, "Geschenk-Aufgabe", pi(ctx, "gift", id + 0x200) {
                it.putExtra("name", b.name).putExtra("day", day.toEpochDay()).putExtra("nid", id)
            })
            runCatching { androidx.core.app.NotificationManagerCompat.from(ctx).notify(id, b0.build()) }
        }
    }

    /** „Geschenk für Anna“, due the day before the birthday (or today when that has passed). */
    fun giftTask(ctx: Context, name: String, day: LocalDate) {
        val due = maxOf(day.minusDays(1), LocalDate.now())
        Store.upsertTask(Task(title = "Geschenk für $name", due = due.toEpochDay()))
        Store.flushSync()
    }
}

/** The daily birthday check and the „Geschenk-Aufgabe“ button. */
class BirthdayReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: android.content.Intent) {
        Store.load(ctx)
        when (intent.action) {
            "gift" -> {
                val name = intent.getStringExtra("name") ?: return
                Birthdays.giftTask(ctx, name, LocalDate.ofEpochDay(intent.getLongExtra("day", LocalDate.now().toEpochDay())))
                androidx.core.app.NotificationManagerCompat.from(ctx).cancel(intent.getIntExtra("nid", 0))
                com.multiapp.ui.toast(ctx, "Aufgabe „Geschenk für $name“ angelegt")
            }
            else -> {
                runCatching { Birthdays.notifyDue(ctx) }
                Birthdays.scheduleRemind(ctx)
            }
        }
    }
}
