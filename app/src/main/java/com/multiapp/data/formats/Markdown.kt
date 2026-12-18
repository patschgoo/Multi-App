package com.multiapp.data.formats

import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer

/** Markdown to HTML (CommonMark with tables, ~~strike~~ and - [ ] task lists). Raw HTML in the text is shown as text. */
object Markdown {
    private val ext = listOf(TablesExtension.create(), StrikethroughExtension.create(), TaskListItemsExtension.create())
    private val parser = Parser.builder().extensions(ext).build()
    private val renderer = HtmlRenderer.builder().extensions(ext).escapeHtml(true).sanitizeUrls(true).build()

    fun toHtml(md: String): String {
        var n = 0
        // headings get ids, so the contents can jump to them
        return renderer.render(parser.parse(md)).replace(Regex("<h([1-6])>")) { m -> "<h${m.groupValues[1]} id=\"md${n++}\">" }
    }
}
