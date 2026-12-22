package com.multiapp.screens.viewers

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Translate
import com.multiapp.ui.choice
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Highlight
import com.multiapp.data.Speaker
import com.multiapp.data.Voice
import com.multiapp.data.formats.Book
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------------------------------------ highlights, read-aloud, search (reader 3A/4A)

/** The four highlight colours: in the page (translucent, readable in Tag, Sepia and Nacht) and as dots in the menus. */
internal val HL_CSS = listOf("rgba(255,214,90,.55)", "rgba(120,210,110,.5)", "rgba(110,170,255,.5)", "rgba(245,130,180,.5)")
internal val HL_DOT = listOf(Color(0xFFFFE08A), Color(0xFFA8E6A1), Color(0xFF9ECBFF), Color(0xFFF5A3C7))
internal val HL_NAMES = listOf("Gelb", "Grün", "Blau", "Rosa")

/** While the book reader reads aloud it shows its own player; the app-wide player bar stays hidden meanwhile. */
object BookAloud {
    var covering by mutableStateOf(false)
}

/**
 * Script for every chapter: the chapter's text as one string (text nodes in order, a line break between blocks), so
 * places in it stay the same while highlights are drawn as <span>s; highlights, the sentence being read, search hits.
 */
internal val MARK_JS = """
(function(){
  var HL=${org.json.JSONArray(HL_CSS)};
  var BL=/^(P|DIV|H[1-6]|LI|UL|OL|BLOCKQUOTE|TD|TH|TR|TABLE|PRE|SECTION|ARTICLE|ASIDE|HEADER|FOOTER|FIGURE|FIGCAPTION|DT|DD|DL|BODY|HR|NAV)$/;
  function skip(e){for(;e;e=e.parentNode){if(e.nodeType!==1)continue;var n=e.nodeName.toUpperCase();if(n==='SCRIPT'||n==='STYLE'||n==='NOSCRIPT'||n==='HEAD'||n==='TITLE')return true;if(e.classList&&e.classList.contains('ma-next'))return true;}return false;}
  function blk(n){for(var e=n.parentNode;e;e=e.parentNode){if(e.nodeType===1&&BL.test(e.nodeName.toUpperCase()))return e;}return null;}
  function model(){
    var root=document.body||document.documentElement,segs=[],t='',last=null,n;
    var w=document.createTreeWalker(root,NodeFilter.SHOW_TEXT,null);
    while((n=w.nextNode())){
      if(!n.nodeValue||skip(n.parentNode))continue;
      var b=blk(n);
      if(t.length&&b!==last&&t.charAt(t.length-1)!=='\n')t+='\n';
      last=b;segs.push([n,t.length]);t+=n.nodeValue;
    }
    return {t:t,s:segs};
  }
  function wrap(s,e,cls,id){
    var m=model(),out=[];
    for(var i=0;i<m.s.length;i++){
      var n=m.s[i][0],a=m.s[i][1],len=n.nodeValue.length,b=a+len;
      if(b<=s||a>=e)continue;
      var from=Math.max(s,a)-a,to=Math.min(e,b)-a;
      if(to<len)n.splitText(to);
      if(from>0)n=n.splitText(from);
      if(!/\S/.test(n.nodeValue))continue;
      var pn=n.parentNode.nodeName.toUpperCase();
      if(pn==='TR'||pn==='TABLE'||pn==='TBODY'||pn==='UL'||pn==='OL'||pn==='SELECT')continue;
      var sp=document.createElement('span');sp.className=cls;if(id)sp.setAttribute('data-id',id);
      n.parentNode.insertBefore(sp,n);sp.appendChild(n);out.push(sp);
    }
    return out;
  }
  function unwrap(sel){
    var l=document.querySelectorAll(sel);
    for(var i=0;i<l.length;i++){var sp=l[i],p=sp.parentNode;if(!p)continue;while(sp.firstChild)p.insertBefore(sp.firstChild,sp);p.removeChild(sp);p.normalize();}
  }
  function bg(l,c){l.forEach(function(sp){sp.style.setProperty('background-color',c,'important');sp.style.setProperty('border-radius','3px','important');});}
  function show(l,always){if(!l.length)return;var r=l[0].getBoundingClientRect();if(always||r.top<60||r.bottom>innerHeight-160)scrollTo(0,Math.max(0,scrollY+r.top-innerHeight*0.3));}
  window.maMarks=function(list){
    unwrap('span.ma-hl');
    var t=model().t;
    list.forEach(function(h){
      var s=h.s,e=h.e;
      if(t.substring(s,e)!==h.t){var k=t.indexOf(h.t);if(k<0||!h.t)return;s=k;e=k+h.t.length;}
      var l=wrap(s,e,'ma-hl',String(h.id));bg(l,HL[h.c]||HL[0]);
      if(h.n)l.forEach(function(sp){sp.style.setProperty('border-bottom','2px dotted currentColor','important');});
    });
  };
  window.maSel=function(){
    var sel=getSelection();if(!sel||!sel.rangeCount||sel.isCollapsed)return null;
    var r=sel.getRangeAt(0),m=model(),s=-1,e=-1;
    for(var i=0;i<m.s.length;i++){
      var n=m.s[i][0],a=m.s[i][1],len=n.nodeValue.length;
      if(!r.intersectsNode(n))continue;
      var st=n===r.startContainer?r.startOffset:0,en=n===r.endContainer?r.endOffset:len;
      if(s<0)s=a+st;e=a+en;
    }
    if(s<0||e<=s)return null;
    var t=m.t.substring(s,e);
    while(t.length&&/\s/.test(t.charAt(0))){s++;t=t.substring(1);}
    while(t.length&&/\s/.test(t.charAt(t.length-1))){e--;t=t.substring(0,t.length-1);}
    return t?{s:s,e:e,t:t}:null;
  };
  window.maText=function(top){
    var m=model(),at=0;
    if(!top){
      var cr=document.caretRangeFromPoint&&document.caretRangeFromPoint(innerWidth/2,16),found=false;
      if(cr&&cr.startContainer&&cr.startContainer.nodeType===3){for(var i=0;i<m.s.length;i++)if(m.s[i][0]===cr.startContainer){at=m.s[i][1]+cr.startOffset;found=true;break;}}
      if(!found){for(var j=0;j<m.s.length;j++){var n=m.s[j][0];if(!/\S/.test(n.nodeValue))continue;var rg=document.createRange();rg.selectNodeContents(n);if(rg.getBoundingClientRect().bottom>4){at=m.s[j][1];break;}}}
    }
    MA.aloud(m.t,at);
  };
  window.maShowMark=function(id){var e=document.querySelector('span.ma-hl[data-id="'+id+'"]');if(e)show([e],true);};
  window.maSay=function(s,e){unwrap('span.ma-say');if(s<0)return;var l=wrap(s,e,'ma-say','');bg(l,'rgba(255,196,0,.38)');show(l,false);};
  window.maFind=function(q,k){
    unwrap('span.ma-hit');
    var t=model().t.toLowerCase(),ql=q.toLowerCase(),i=-1,c=0;
    while(true){i=t.indexOf(ql,i+1);if(i<0)return;if(c===k)break;c++;}
    var l=wrap(i,i+q.length,'ma-hit','');bg(l,'rgba(255,140,0,.6)');show(l,true);
    setTimeout(function(){unwrap('span.ma-hit');},5000);
  };
  addEventListener('click',function(e){
    var h=e.target.closest&&e.target.closest('span.ma-hl');
    if(h&&!(getSelection()&&!getSelection().isCollapsed)){e.stopImmediatePropagation();MA.mark(h.getAttribute('data-id'));}
  },true);
})();
"""

/** A place selected in the page: its place in the chapter's text and the text. */
internal data class Sel(val start: Int, val end: Int, val text: String)

internal fun parseSel(json: String?): Sel? = runCatching {
    if (json == null || json == "null") return null
    val o = org.json.JSONObject(json)
    Sel(o.getInt("s"), o.getInt("e"), o.getString("t")).takeIf { it.end > it.start && it.text.isNotBlank() }
}.getOrNull()

/** JSON for maMarks(): the highlights of one chapter. */
internal fun marksJson(list: List<Highlight>): String = org.json.JSONArray(list.map { h ->
    org.json.JSONObject().put("id", h.id.toString()).put("s", h.start).put("e", h.end).put("t", h.text).put("c", h.color).put("n", h.note.isNotBlank())
}).toString()

/**
 * The book's web view: long-pressing text keeps the usual menu (Kopieren, Teilen …) and gets „Markieren“, „Notiz“ and
 * „Nachschlagen“ in front. [onPick] gets the entry and the selection (as JSON from maSel()), then the menu closes.
 */
internal class BookWebView(c: Context) : WebView(c) {
    var onPick: ((Int, String?) -> Unit)? = null

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? =
        super.startActionMode(callback?.let { wrap(it) }, type)

    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? = super.startActionMode(callback?.let { wrap(it) })

    private fun wrap(cb: ActionMode.Callback): ActionMode.Callback = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            val r = cb.onCreateActionMode(mode, menu)
            if (onPick != null) {
                menu.add(Menu.NONE, ID_MARK, 0, "Markieren")
                menu.add(Menu.NONE, ID_NOTE, 1, "Notiz")
                menu.add(Menu.NONE, ID_LOOKUP, 2, "Nachschlagen")
            }
            return r
        }
        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = cb.onPrepareActionMode(mode, menu)
        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            val id = item.itemId
            if (id != ID_MARK && id != ID_NOTE && id != ID_LOOKUP) return cb.onActionItemClicked(mode, item)
            evaluateJavascript("JSON.stringify(maSel())") { r ->
                // the result is the JSON text as a JSON string
                val json = runCatching { org.json.JSONTokener(r).nextValue() as? String }.getOrNull()
                onPick?.invoke(id, json)
                mode.finish()
            }
            return true
        }
        override fun onDestroyActionMode(mode: ActionMode) = cb.onDestroyActionMode(mode)
        override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
            if (cb is ActionMode.Callback2) cb.onGetContentRect(mode, view, outRect) else super.onGetContentRect(mode, view, outRect)
        }
    }

    companion object {
        const val ID_MARK = 0x4D41
        const val ID_NOTE = 0x4D42
        const val ID_LOOKUP = 0x4D43
    }
}

/** „Nachschlagen“: the text to a dictionary or translator on the phone (apps that offer themselves in text menus). */
internal fun lookUp(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
        .putExtra(Intent.EXTRA_PROCESS_TEXT, text.take(2000)).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
    val all = runCatching { ctx.packageManager.queryIntentActivities(i, 0) }.getOrDefault(emptyList())
    val others = all.filter { it.activityInfo.packageName != ctx.packageName }
    if (others.isEmpty()) { toast(ctx, "Keine App zum Nachschlagen gefunden (z. B. ein Wörterbuch oder Übersetzer)"); return }
    val own = all.filter { it.activityInfo.packageName == ctx.packageName }.map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
    val start = if (others.size == 1) Intent(i).setClassName(others[0].activityInfo.packageName, others[0].activityInfo.name)
        else Intent.createChooser(i, "Nachschlagen mit").putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, own.toTypedArray())
    runCatching { ctx.startActivity(start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { toast(ctx, "Nachschlagen nicht möglich") }
}

/** „In Notiz exportieren“: a new note with every marked passage as a quote, its chapter and note. */
internal fun exportHighlights(ctx: Context, book: Book, title: String, list: List<Highlight>) {
    if (list.isEmpty()) { toast(ctx, "Noch keine Markierungen"); return }
    val body = buildString {
        append("Markierungen aus „").append(title).append("“")
        if (book.author.isNotBlank()) append(" von ").append(book.author)
        append("\n")
        list.forEach { h ->
            append("\n„").append(h.text.replace(Regex("\\s+"), " ").trim()).append("“\n")
            append("— ").append(book.chapters.getOrNull(h.chapter)?.title ?: "Kapitel ${h.chapter + 1}").append("\n")
            if (h.note.isNotBlank()) append("Notiz: ").append(h.note.trim()).append("\n")
        }
    }
    com.multiapp.data.Store.load(ctx)
    com.multiapp.data.Store.upsertNote(com.multiapp.data.Note(title = "Markierungen: $title", body = body.take(100_000)))
    com.multiapp.data.Store.save()
    toast(ctx, "Als Notiz gespeichert")
}

/** A chapter as plain text in the order the page shows it (for the search through the whole book). */
internal fun chapterText(book: Book, i: Int): String {
    val html = book.resource(book.chapters[i].path)?.toString(Charsets.UTF_8) ?: return ""
    var s = Regex("<body[^>]*>", RegexOption.IGNORE_CASE).find(html)?.let { html.substring(it.range.last + 1) } ?: html
    s = s.replace(Regex("<(script|style|head)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
    s = s.replace(Regex("</?(p|div|h[1-6]|li|blockquote|td|th|tr|pre|section|article|figcaption|dt|dd)\\b[^>]*>", RegexOption.IGNORE_CASE), "\n")
    s = s.replace(Regex("<[^>]*>"), "")
    s = s.replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it.coerceIn(0, 0x10FFFF))) } ?: "" }
        .replace(Regex("&#x([0-9a-fA-F]+);")) { m -> m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it.coerceIn(0, 0x10FFFF))) } ?: "" }
        .replace("&nbsp;", "\u00A0").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
    return s
}

/** One hit of the search through the whole book: chapter, number of the hit in that chapter, text around it. */
internal data class BookHit(val chapter: Int, val nth: Int, val snippet: String)

/** „Im ganzen Buch suchen“: every chapter, hits listed by chapter; a tap opens the place. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookSearchSheet(book: Book, start: String, onPick: (BookHit, String) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf(start) }
    var run by remember { mutableStateOf(start.trim()) }
    val hits = remember { mutableStateListOf<BookHit>() }
    var done by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(run) {
        hits.clear(); done = 0f
        if (run.isBlank()) return@LaunchedEffect
        val n = book.chapters.size
        for (c in 0 until n) {
            if (!isActive) break
            val found = withContext(Dispatchers.IO) {
                val t = runCatching { chapterText(book, c) }.getOrDefault("")
                val lower = t.lowercase(); val ql = run.lowercase()
                val out = ArrayList<BookHit>()
                var i = lower.indexOf(ql); var k = 0
                while (i >= 0 && k < 200) {
                    val s = t.substring(maxOf(0, i - 50), minOf(t.length, i + run.length + 70)).replace(Regex("\\s+"), " ").trim()
                    out += BookHit(c, k, s)
                    k++; i = lower.indexOf(ql, i + ql.length.coerceAtLeast(1))
                }
                out
            }
            hits += found
            done = (c + 1f) / n
        }
        done = 1f
    }
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp)) {
            Text("Im ganzen Buch suchen", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp))
            com.multiapp.ui.SearchBox(q, { q = it }, "Wort oder Satz", onSearch = { run = q.trim() },
                outer = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp))
            if (run.isNotBlank() && done < 1f) LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            if (run.isNotBlank() && done >= 1f && hits.isEmpty()) Text("Nichts gefunden.", modifier = Modifier.padding(vertical = 8.dp))
            if (hits.isNotEmpty()) Text("${hits.size} Treffer in ${hits.map { it.chapter }.distinct().size} ${if (hits.map { it.chapter }.distinct().size == 1) "Kapitel" else "Kapiteln"}",
                style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            items(hits.size) { idx ->
                val h = hits[idx]
                if (idx == 0 || hits[idx - 1].chapter != h.chapter)
                    Text(book.chapters.getOrNull(h.chapter)?.title ?: "Kapitel ${h.chapter + 1}", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp))
                Text("… ${h.snippet} …", maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().clickable { onPick(h, run) }.padding(horizontal = 20.dp, vertical = 8.dp))
            }
        }
    }
}

/** „Markierungen“: every marked passage with its chapter and note; tap jumps there; export into a note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HighlightsSheet(book: Book, list: List<Highlight>, onPick: (Highlight) -> Unit, onEdit: (Highlight) -> Unit,
                             onDelete: (Highlight) -> Unit, onExport: () -> Unit, onDismiss: () -> Unit) {
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Markierungen", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (list.isNotEmpty()) TextButton(onClick = onExport) { Text("In Notiz exportieren") }
        }
        if (list.isEmpty()) Text("Noch keine. Text lange drücken und „Markieren“ wählen.", color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).padding(bottom = 24.dp))
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            items(list, key = { it.id }) { h ->
                Row(Modifier.fillMaxWidth().clickable { onPick(h) }.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 4.dp).size(14.dp).background(HL_DOT[h.color.coerceIn(0, 3)], CircleShape))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("„${h.text.replace(Regex("\\s+"), " ").trim()}“", maxLines = 4, overflow = TextOverflow.Ellipsis)
                        if (h.note.isNotBlank()) Text("Notiz: ${h.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(book.chapters.getOrNull(h.chapter)?.title ?: "Kapitel ${h.chapter + 1}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { onEdit(h) }) { Text("Notiz") }
                        TextButton(onClick = { onDelete(h) }) { Text("Entfernen") }
                    }
                }
            }
        }
    }
}

/** The small card for one highlight (after „Markieren“ or a tap on it): colour, note, copy, look up, remove. */
@Composable
internal fun HighlightCard(h: Highlight, onColor: (Int) -> Unit, onNote: () -> Unit, onCopy: () -> Unit, onLookUp: () -> Unit,
                           onDelete: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 8.dp, modifier = modifier) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HL_DOT.forEachIndexed { i, c ->
                    Box(Modifier.padding(end = 10.dp).size(30.dp).background(c, CircleShape)
                        .then(if (i == h.color) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                        .clip(CircleShape).choice(HL_NAMES[i], i == h.color) { onColor(i) })
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Schließen") }
            }
            if (h.note.isNotBlank()) Text(h.note, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp, end = 10.dp))
            // equal cells, symbol with the word below (second check 23)
            Row(Modifier.fillMaxWidth().padding(end = 10.dp, top = 4.dp)) {
                val g = com.multiapp.ui.rememberFitGroup()
                @Composable
                fun cell(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 2.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                        com.multiapp.ui.FitText(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium, group = g)
                    }
                cell(Icons.Rounded.EditNote, if (h.note.isBlank()) "Notiz" else "Notiz ändern", onNote)
                cell(Icons.Rounded.ContentCopy, "Kopieren", onCopy)
                cell(Icons.Rounded.Translate, "Nachschlagen", onLookUp)
                cell(Icons.Rounded.Delete, "Entfernen", onDelete)
            }
        }
    }
}

/** Writing the note of a highlight. */
@Composable
internal fun HighlightNoteDialog(h: Highlight, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var t by remember(h.id) { mutableStateOf(h.note) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Notiz") },
        text = {
            Column {
                Text("„${h.text.replace(Regex("\\s+"), " ").trim().take(200)}“", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 8.dp))
                OutlinedTextField(t, { t = it }, minLines = 3, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Deine Gedanken dazu") })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(t.trim()) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

/** The reader's own player while the book is read aloud (picked 3A): sentence back, pause, sentence on, speed, stop. */
@Composable
internal fun AloudPanel(chapterTitle: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Surface(shape = RoundedCornerShape(18.dp), color = fg, contentColor = bg, shadowElevation = 6.dp, modifier = modifier) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { Speaker.previous() }) { Icon(Icons.Rounded.SkipPrevious, "Vorheriger Satz", tint = bg) }
            IconButton(onClick = { Speaker.toggle() }, modifier = Modifier.size(52.dp)) {
                Icon(if (Speaker.playing) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle, if (Speaker.playing) "Pause" else "Weiter lesen",
                    tint = bg, modifier = Modifier.size(40.dp))
            }
            IconButton(onClick = { Speaker.next() }) { Icon(Icons.Rounded.SkipNext, "Nächster Satz", tint = bg) }
            Text(chapterTitle.ifBlank { "Vorlesen" }, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
            // the speed as its own button, like „Tempo“ of a video
            Box(Modifier.heightIn(min = 40.dp).clip(CircleShape).border(1.dp, bg.copy(alpha = .6f), CircleShape).clickable(onClickLabel = "Tempo ändern") {
                val rates = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                val i = rates.indexOfFirst { it >= Voice.rate - 0.01f }
                Speaker.setRate(ctx, rates[if (i < 0) 0 else (i + 1) % rates.size])
            }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { Text(com.multiapp.screens.rateText(Voice.rate), color = bg, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            IconButton(onClick = { Speaker.stop() }) { Icon(Icons.Rounded.Close, "Vorlesen beenden", tint = bg) }
        }
    }
}
