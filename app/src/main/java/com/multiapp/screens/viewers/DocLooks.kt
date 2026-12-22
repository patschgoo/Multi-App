package com.multiapp.screens.viewers

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.formats.Sheets

// ------------------------------------------------------------------------------------------------ tables

private val NUMBER = Regex("^[-+]?[\\d.,' ]*\\d([.,]\\d+)?\\s*(%|€|\\$|£|EUR|USD)?$")

/** Numbers, amounts and percentages are right-aligned like in a spreadsheet app. */
fun isNumberCell(s: String) = s.isNotBlank() && s.length < 30 && NUMBER.matches(s.trim())

/**
 * A spreadsheet grid: column letters and row numbers, the top row and (optionally) the first column stay put while
 * scrolling, numbers are right-aligned.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SheetGrid(rows: List<List<String>>, header: List<String>?, freezeFirst: Boolean, modifier: Modifier = Modifier) {
    val cols = maxOf(rows.maxOfOrNull { it.size } ?: 0, header?.size ?: 0)
    val h: ScrollState = rememberScrollState()
    var shown by remember { mutableStateOf<String?>(null) }
    val line = MaterialTheme.colorScheme.outlineVariant
    val headBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val frozenBg = MaterialTheme.colorScheme.surfaceContainerLow
    val bg = MaterialTheme.colorScheme.surface
    @Composable fun cell(t: String, w: Int, head: Boolean = false, frozen: Boolean = false, right: Boolean = false, onClick: (() -> Unit)? = null) {
        Text(t, Modifier.width(w.dp).height(34.dp).background(if (head) headBg else if (frozen) frozenBg else bg).border(0.5.dp, line)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 6.dp, vertical = 7.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, textAlign = if (right) TextAlign.End else TextAlign.Start,
            fontWeight = if (head) FontWeight.Medium else FontWeight.Normal)
    }
    val widths = remember(rows, header) {
        (0 until cols).map { c ->
            val len = maxOf(header?.getOrNull(c)?.length ?: 0, rows.take(200).maxOfOrNull { it.getOrNull(c)?.length ?: 0 } ?: 0)
            (len * 8 + 16).coerceIn(56, 260)
        }
    }
    val numW = (rows.size.toString().length * 9 + 18).coerceAtLeast(40)
    val fixed = if (freezeFirst && cols > 1) 1 else 0
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        stickyHeader {
            Column {
                Row {
                    cell("", numW, true)
                    for (c in 0 until fixed) cell(Sheets.colName(c), widths[c], true)
                    Row(Modifier.horizontalScroll(h)) { for (c in fixed until cols) cell(Sheets.colName(c), widths[c], true) }
                }
                if (header != null) Row {
                    cell("1", numW, true)
                    for (c in 0 until fixed) cell(header.getOrNull(c) ?: "", widths[c], true)
                    Row(Modifier.horizontalScroll(h)) { for (c in fixed until cols) cell(header.getOrNull(c) ?: "", widths[c], true, right = isNumberCell(header.getOrNull(c) ?: "")) }
                }
            }
        }
        itemsIndexed(rows) { i, r ->
            Row {
                cell("${i + 1 + if (header != null) 1 else 0}", numW, true)
                for (c in 0 until fixed) { val v = r.getOrNull(c) ?: ""; cell(v, widths[c], frozen = true, right = isNumberCell(v), onClick = if (v.length > 12) ({ shown = v }) else null) }
                Row(Modifier.horizontalScroll(h)) {
                    for (c in fixed until cols) { val v = r.getOrNull(c) ?: ""; cell(v, widths[c], right = isNumberCell(v), onClick = if (v.length > 12) ({ shown = v }) else null) }
                }
            }
        }
    }
    shown?.let { t ->
        AlertDialog(onDismissRequest = { shown = null }, confirmButton = { TextButton(onClick = { shown = null }) { Text("Schließen") } },
            text = { SelectionContainer { Text(t, Modifier.verticalScroll(rememberScrollState())) } })
    }
}

/** Each row as a card: the column titles (first row, or letters) on the left, the values on the right. Good for narrow lists on a phone. */
@Composable
fun SheetCards(rows: List<List<String>>, header: List<String>?, modifier: Modifier = Modifier) {
    val cols = maxOf(rows.maxOfOrNull { it.size } ?: 0, header?.size ?: 0)
    LazyColumn(modifier, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(rows) { i, r ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val title = r.firstOrNull { it.isNotBlank() } ?: "Zeile ${i + 1}"
                    Text(title, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    for (c in 0 until cols) {
                        val v = r.getOrNull(c) ?: ""
                        if (v.isBlank() || v == title) continue
                        Row(verticalAlignment = Alignment.Top) {
                            Text(header?.getOrNull(c)?.takeIf { it.isNotBlank() } ?: Sheets.colName(c), Modifier.width(110.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(v, Modifier.weight(1f), fontSize = 14.sp, textAlign = if (isNumberCell(v)) TextAlign.End else TextAlign.Start)
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ Word: page view

/** CSS for the page view: A4 sheets on a grey desk. [pageBg]/[pageFg] follow the reading theme. */
fun pageCss(pageBg: String, pageFg: String, desk: String) = """
    html body.ma-pg{padding:10px 0 30px !important;background:$desk !important;margin:0 !important}
    #ma-outer{overflow:hidden;position:relative}
    #ma-pages{width:794px;transform-origin:0 0;position:absolute;top:0}
    .ma-page{width:794px;min-height:1123px;box-sizing:border-box;padding:90px 80px 70px;background-color:$pageBg !important;color:$pageFg !important;
             margin:0 0 22px;box-shadow:0 2px 10px #0007;position:relative;line-height:1.45}
    .ma-pc{min-height:950px}
    .ma-no{position:absolute;bottom:26px;left:0;right:0;text-align:center;font-size:13px;opacity:.55}
""".trimIndent()

/** Moves the document into A4 pages (a new page when one is full), numbers them and scales them to the screen width. */
const val PAGE_JS = """
(function(){
  var H=950,done=false;
  function build(){
    if(done)return;done=true;
    document.body.classList.add('ma-pg');
    var kids=[].slice.call(document.body.childNodes).filter(function(n){
      return !(n.nodeType==1&&(n.tagName=='SCRIPT'||n.tagName=='STYLE'||(n.classList&&n.classList.contains('ma-next'))));});
    var outer=document.createElement('div');outer.id='ma-outer';
    var wrap=document.createElement('div');wrap.id='ma-pages';outer.appendChild(wrap);
    document.body.insertBefore(outer,document.body.firstChild);
    var cur;
    function page(){var p=document.createElement('div');p.className='ma-page';cur=document.createElement('div');cur.className='ma-pc';p.appendChild(cur);wrap.appendChild(p);}
    page();
    kids.forEach(function(n){
      if(n.nodeType==3&&!n.textContent.trim()){return;}
      cur.appendChild(n);
      if(cur.scrollHeight>H&&cur.childNodes.length>1){
        cur.removeChild(n);
        var last=cur.lastChild,keep=last&&last.nodeType==1&&/^H[1-6]$/.test(last.tagName)&&cur.childNodes.length>1;
        if(keep)cur.removeChild(last);
        page();if(keep)cur.appendChild(last);cur.appendChild(n);}
    });
    var pages=wrap.children,n=pages.length;
    for(var i=0;i<n;i++){var f=document.createElement('div');f.className='ma-no';f.textContent='Seite '+(i+1)+' von '+n;pages[i].appendChild(f);}
    function fit(){
      var s=Math.min(1,(innerWidth-16)/794);
      wrap.style.transform='scale('+s+')';
      wrap.style.left=Math.max(0,(innerWidth-794*s)/2)+'px';
      outer.style.height=(wrap.offsetHeight*s)+'px';
      window.maScale=s;
    }
    fit();addEventListener('resize',fit);
    function rep(){
      var s=window.maScale||1,y=scrollY+innerHeight/3,k=1;
      for(var i=0;i<n;i++){if(pages[i].offsetTop*s<=y)k=i+1;}
      MA.page(k,n);
    }
    addEventListener('scroll',rep);rep();
  }
  window.maBuildPages=build;
  if(document.readyState=='complete')build();else addEventListener('load',build);
})();
"""

// ------------------------------------------------------------------------------------------------ slides

/** CSS for one slide at a time ("ma-one") and the full-screen show ("ma-show"). */
fun slideCss(deskBg: String) = """
    body.ma-one .slide,body.ma-show .slide{display:none}
    body.ma-one .slide.ma-cur{display:block;min-height:calc((100vw - 40px) * 9 / 16);margin:8px 0 120px}
    html body.ma-show{background:#000 !important;padding:0 !important;margin:0 !important}
    body.ma-show .slide.ma-cur{display:flex;flex-direction:column;justify-content:center;min-height:100vh;box-sizing:border-box;margin:0;border:none;border-radius:0;
       padding:24px 28px;background-color:#fff !important;color:#111 !important;font-size:1.25em}
    body.ma-show .slide.ma-cur *{color:#111 !important}
    body.ma-show .ma-next{display:none}
    body.ma-all{background:$deskBg}
""".trimIndent()

/** Slide navigation: maMode('one'|'all'|'show'), maSlide(i), swipe left and right; reports the slide titles and the current slide. */
const val SLIDE_JS = """
(function(){
  var cur=0,list=[];
  function slides(){return [].slice.call(document.querySelectorAll('.slide'));}
  window.maSlide=function(i){
    list=slides();if(!list.length)return;
    cur=Math.max(0,Math.min(list.length-1,i));
    list.forEach(function(s,k){s.classList.toggle('ma-cur',k==cur);});
    if(!document.body.classList.contains('ma-all'))scrollTo(0,0);else list[cur].scrollIntoView();
    MA.slide(cur,list.length);
  };
  window.maMode=function(m){
    document.body.classList.remove('ma-one','ma-all','ma-show');
    document.body.classList.add('ma-'+m);
    maSlide(cur);
  };
  var sx=0,sy=0;
  addEventListener('touchstart',function(e){sx=e.touches[0].clientX;sy=e.touches[0].clientY;},{passive:true});
  addEventListener('touchend',function(e){
    if(document.body.classList.contains('ma-all'))return;
    var dx=e.changedTouches[0].clientX-sx,dy=e.changedTouches[0].clientY-sy;
    if(Math.abs(dx)>60&&Math.abs(dx)>Math.abs(dy)*1.5)maSlide(cur+(dx<0?1:-1));
  },{passive:true});
  document.addEventListener('DOMContentLoaded',function(){
    list=slides();
    MA.slides(JSON.stringify(list.map(function(s){var h=s.querySelector('.slideno');return h?h.textContent:'';})));
  });
})();
"""

// ------------------------------------------------------------------------------------------------ info

/** Words and reading time of a book's text (about 230 words a minute). */
fun wordCount(html: String): Int =
    html.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ").replace(Regex("<[^>]+>"), " ")
        .replace(Regex("&[a-zA-Z#0-9]+;"), " ").split(Regex("\\s+")).count { it.any(Char::isLetterOrDigit) }

fun readingMinutes(words: Int) = maxOf(1, (words + 115) / 230)

/** The card above an opened document: tidy title, pages or slides, words, reading time, size and where reading stopped. */
@Composable
fun DocInfoCard(title: String, facts: List<String>, last: String?, fg: androidx.compose.ui.graphics.Color, onStart: () -> Unit, onClose: () -> Unit) {
    androidx.compose.material3.Surface(
        color = fg.copy(alpha = .07f), shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 6.dp),
    ) {
        Column(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 6.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(top = 4.dp)) {
                    Text(title, color = fg, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(facts.joinToString(" · "), color = fg.copy(alpha = .7f), fontSize = 13.sp)
                    last?.let { Text(it, color = fg.copy(alpha = .7f), fontSize = 13.sp) }
                }
                androidx.compose.material3.IconButton(onClick = onClose) {
                    androidx.compose.material3.Icon(Icons.Rounded.Close, "Infokarte schließen", tint = fg.copy(alpha = .7f))
                }
            }
            if (last != null) Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onStart) { Text("Von vorn") }
                TextButton(onClick = onClose) { Text("Weiter") }
            }
        }
    }
}

/** Slide numbers and titles in a row under the current slide; tap one to jump there. */
@Composable
fun SlideStrip(titles: List<String>, cur: Int, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color, chrome: Boolean, onPick: (Int) -> Unit) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(cur) { if (cur >= 0) state.animateScrollToItem(maxOf(0, cur - 1)) }
    androidx.compose.material3.Surface(color = bg.copy(alpha = .96f), shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        androidx.compose.foundation.lazy.LazyRow(
            state = state,
            modifier = if (chrome) Modifier else Modifier.navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(titles.size) { i ->
                val sel = i == cur
                val t = titles[i].replace(Regex("^(?:Folie|Slide) \\d+:?\\s*"), "")
                Column(
                    Modifier.width(104.dp).height(60.dp)
                        .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else fg.copy(alpha = .25f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .clickable { onPick(i) }.padding(6.dp),
                ) {
                    Text("${i + 1}", color = if (sel) MaterialTheme.colorScheme.primary else fg.copy(alpha = .7f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(t.ifBlank { "Folie ${i + 1}" }, color = fg, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
