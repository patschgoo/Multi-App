package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * What an „Abgleich“ knows (long-run 14): every entry as single fields, each with the time it was changed. Two of these
 * put together in any order give the same result, so no device is the boss and nothing has to be locked:
 *  - per field the later change counts (one device ticks a task, the other changes its date: both stay),
 *  - a deleted entry stays deleted unless it was changed after that.
 * [seen] is what this device itself last had, so the next [scan] knows what the person changed here. Pure, unit-tested.
 */
class SyncDoc {
    /**
     * One field: [v] its value as text ("" = not set), [t] when it was changed, [b] the time of the value the change was
     * made on (-1 = it came from before the Abgleich), [d] the device; [fresh] = not sent to anyone yet.
     */
    class Fld(val v: String, val t: Long, val b: Long, val d: String, val fresh: Boolean = false)

    /** One entry: its fields and the time it was deleted (0 = never). */
    class Rec(val f: HashMap<String, Fld> = HashMap(), var x: Long = 0) {
        val alive get() = f.values.any { it.t > x }
        fun values(): Map<String, String> = f.filterValues { it.v.isNotEmpty() }.mapValues { it.value.v }
        /** the last change and who made it */
        fun last(): Fld? = f.values.maxByOrNull { it.t }
    }

    /** Two devices changed the same field without knowing of each other: [old] is the value that did not win. */
    class Clash(val key: String, val field: String, val old: Fld, val now: Fld)

    val recs = HashMap<String, Rec>()
    /** what this device had after the last round: entry -> field -> short sum of the value */
    val seen = HashMap<String, Map<String, String>>()
    /** devices: id -> name, last time */
    val names = HashMap<String, Pair<String, Long>>()

    /**
     * Takes over what changed on this device. [first] = the first round (or after a restore): nothing here counts as
     * deleted or newer, entries get the time [made] (when they were last changed as far as the app knows).
     */
    fun scan(cur: Map<String, Map<String, String>>, dev: String, now: Long, first: Boolean, made: (String) -> Long = { 1L }) {
        for ((key, fields) in cur) {
            val s = seen[key]
            val sums = sums(fields)
            if (s == sums) continue
            val r = recs[key]
            if (s == null) when {
                r == null -> recs[key] = Rec(fields.mapValuesTo(HashMap()) { (_, v) ->
                    if (first) Fld(v, made(key).coerceIn(1L, now), -1, dev, true) else Fld(v, now, 0, dev, true) })
                // deleted elsewhere: an old copy here goes too; brought back from „Zuletzt gelöscht“ it lives again
                !r.alive -> if (first) {
                    val t = made(key).coerceIn(1L, now)
                    if (t > r.x) fields.forEach { (f, v) -> r.f[f] = Fld(v, t, -1, dev, true) }
                } else { val t = maxOf(now, r.x + 1); fields.forEach { (f, v) -> r.f[f] = Fld(v, t, r.x, dev, true) } }
                else -> {
                    val t = if (first) made(key).coerceIn(1L, now) else 1L
                    fields.forEach { (f, v) ->
                        val o = r.f[f]
                        if (o == null || o.v != v && wins(t, v, o)) r.f[f] = Fld(v, t, -1, dev, true)
                    }
                }
            } else {
                val rec = r ?: Rec().also { recs[key] = it }
                val dead = !rec.alive
                for (f in fields.keys + s.keys) {
                    if (sums[f] == s[f] && !(dead && f in fields)) continue
                    val o = rec.f[f]
                    val t = maxOf(now, (o?.t ?: 0L) + 1, rec.x + 1)
                    rec.f[f] = Fld(fields[f].orEmpty(), t, if (o == null) 0L else if (o.fresh) o.b else o.t, dev, true)
                }
            }
            seen[key] = sums
        }
        if (first) return
        for (key in seen.keys.filter { it !in cur }) {
            val r = recs.getOrPut(key) { Rec() }
            r.x = maxOf(now, r.x, r.f.values.maxOfOrNull { it.t } ?: 0L)
            r.f.clear()
            seen.remove(key)
        }
    }

    /** How many entries of this device would count as deleted (asked before a lot goes everywhere). */
    fun gone(cur: Set<String>): Int = seen.keys.count { it !in cur }

    private fun wins(t: Long, v: String, o: Fld) = t > o.t || t == o.t && v > o.v

    /** Puts [other] into this one. */
    fun merge(other: SyncDoc): List<Clash> {
        val out = mutableListOf<Clash>()
        for ((key, o) in other.recs) {
            val r = recs.getOrPut(key) { Rec() }
            r.x = maxOf(r.x, o.x)
            for ((f, b) in o.f) {
                val a = r.f[f]
                if (a == null) { r.f[f] = Fld(b.v, b.t, b.b, b.d); continue }
                if (a.t == b.t && a.v == b.v) continue
                val bWins = wins(b.t, b.v, a)
                val win = if (bWins) b else a
                val lose = if (bWins) a else b
                if (a.v != b.v && lose.b >= 0 && lose.t > win.b && lose.t > r.x) out += Clash(key, f, lose, win)
                if (bWins) r.f[f] = Fld(b.v, b.t, b.b, b.d)
            }
            if (!r.alive) r.f.clear()
        }
        other.names.forEach { (d, n) -> if ((names[d]?.second ?: -1L) < n.second) names[d] = n }
        return out
    }

    /** Entries this device has to change to match: value = the whole entry, null = delete it. */
    fun todo(): Map<String, Map<String, String>?> {
        val out = LinkedHashMap<String, Map<String, String>?>()
        for ((key, r) in recs) {
            val s = seen[key]
            if (!r.alive) { if (s != null) out[key] = null; continue }
            val v = r.values()
            if (s != sums(v)) out[key] = v
        }
        return out
    }

    /** [key] is on this device now as [fields] (null = gone). */
    fun done(key: String, fields: Map<String, String>?) { if (fields == null) seen.remove(key) else seen[key] = sums(fields) }

    /** Everything was sent. */
    fun sent() { for (r in recs.values) for ((k, f) in r.f.entries.filter { it.value.fresh }.map { it.key to it.value }) r.f[k] = Fld(f.v, f.t, f.b, f.d) }

    /** Forgets deletions older than half a year. */
    fun prune(now: Long) { recs.entries.removeAll { !it.value.alive && it.value.x < now - KEEP } }

    /** The same text for the same content, whatever the order it came in. */
    fun sum(): String {
        var h = 0L
        for ((k, r) in recs) {
            var e = fnv(k) * 31 + r.x
            for ((f, v) in r.f) e += (fnv(f) xor fnv(v.v) * 7) * 31 + v.t * 131
            h += e * -7046029254386353131L xor (e ushr 29)
        }
        return h.toString(36) + "." + recs.size
    }

    fun toJson(local: Boolean): JSONObject {
        val o = JSONObject().put("v", 1)
        o.put("r", JSONObject().also { rs -> recs.forEach { (k, r) ->
            rs.put(k, JSONObject().apply {
                if (r.x != 0L) put("x", r.x)
                if (r.f.isNotEmpty()) put("f", JSONObject().also { fs -> r.f.forEach { (f, v) ->
                    fs.put(f, JSONArray().put(v.v).put(v.t).put(v.b).put(v.d).apply { if (local && v.fresh) put(1) }) } })
            })
        } })
        o.put("n", JSONObject().also { n -> names.forEach { (d, p) -> n.put(d, JSONArray().put(p.first).put(p.second)) } })
        if (local) o.put("s", JSONObject().also { s -> seen.forEach { (k, m) -> s.put(k, JSONObject().also { x -> m.forEach { (f, v) -> x.put(f, v) } }) } })
        return o
    }

    companion object {
        const val KEEP = 180L * 86_400_000L
        /** the newest form this version understands */
        const val FORMAT = 1

        fun from(o: JSONObject): SyncDoc {
            if (o.optInt("v", 1) > FORMAT) error("Ein anderes Gerät hat eine neuere Version. Bitte die App hier aktualisieren.")
            val d = SyncDoc()
            o.optJSONObject("r")?.let { rs -> rs.keys().forEach { k ->
                val r = rs.getJSONObject(k)
                val rec = Rec(x = r.optLong("x"))
                r.optJSONObject("f")?.let { fs -> fs.keys().forEach { f -> val a = fs.getJSONArray(f); rec.f[f] = Fld(a.getString(0), a.getLong(1), a.getLong(2), a.getString(3), a.optInt(4) == 1) } }
                d.recs[k] = rec
            } }
            o.optJSONObject("n")?.let { n -> n.keys().forEach { k -> val a = n.getJSONArray(k); d.names[k] = a.getString(0) to a.getLong(1) } }
            o.optJSONObject("s")?.let { s -> s.keys().forEach { k -> val m = s.getJSONObject(k); d.seen[k] = m.keys().asSequence().associateWith { m.getString(it) } } }
            return d
        }

        fun fnv(s: String): Long { var h = -3750763034362895579L; for (c in s) { h = (h xor c.code.toLong()) * 1099511628211L }; return h }
        fun sums(m: Map<String, String>): Map<String, String> = m.filterValues { it.isNotEmpty() }.mapValues { fnv(it.value).toString(36) }

        /** The same number on every device (for copies and repeats that two devices make on their own). */
        fun idOf(s: String): Long = (fnv(s) xor (fnv(s) ushr 31)) and 0x3FFFFFFFFFFFFFFFL

        // ---- entries as fields ----

        /**
         * A saved entry as fields. Lists in [sets] and objects in [maps] become one field per day or name, so ticks made on
         * two devices are both kept.
         */
        fun flat(o: JSONObject, sets: Set<String> = emptySet(), maps: Set<String> = emptySet(), skip: Set<String> = emptySet()): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            o.keys().forEach { k ->
                if (k in skip || o.isNull(k)) return@forEach
                when (val v = o.get(k)) {
                    is JSONArray -> if (k in sets) for (i in 0 until v.length()) out["$k/${v.get(i)}"] = "1" else out[k] = JSONArray().put(v).toString()
                    is JSONObject -> if (k in maps) v.keys().forEach { x -> out["$k/$x"] = JSONArray().put(v.get(x)).toString() } else out[k] = JSONArray().put(v).toString()
                    else -> out[k] = JSONArray().put(v).toString()
                }
            }
            return out
        }

        fun unflat(f: Map<String, String>, sets: Set<String> = emptySet(), maps: Set<String> = emptySet()): JSONObject {
            val o = JSONObject()
            for ((k, v) in f) {
                if (v.isEmpty()) continue
                val top = k.substringBefore('/')
                when {
                    '/' in k && top in sets -> (o.optJSONArray(top) ?: JSONArray().also { o.put(top, it) }).put(k.substringAfter('/').let { it.toLongOrNull() ?: it })
                    '/' in k && top in maps -> (o.optJSONObject(top) ?: JSONObject().also { o.put(top, it) }).put(k.substringAfter('/'), JSONArray(v).get(0))
                    else -> o.put(k, JSONArray(v).get(0))
                }
            }
            return o
        }
    }
}
