package org.chmreader

import androidx.test.platform.app.InstrumentationRegistry
import org.chmreader.core.TocEntry
import org.chmreader.data.SearchIndex
import org.chmreader.data.sectionMatches
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ChineseSearchTest {
    @Test fun sectionsAndFullTextOnReopenedIndex() {
        val pages = listOf(
            Triple("关于菲菲", "Introduction", "/1.htm"),
            Triple("二", "菲菲，来了", "/2.htm"),
            Triple("三", "我叫菲菲今天到达 Reader Модуль", "/3.htm"),
            Triple("四", "Reader Модуль", "/4.htm")
        )
        val toc = pages.map { (title, _, path) -> TocEntry(path, title, path, null, 0) }
        assertEquals(listOf("/1.htm"), sectionMatches(toc, "菲菲").map { it.value.target })

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val id = UUID.randomUUID().toString()
        try {
            SearchIndex(context, id).use { index ->
                val db = index.writableDatabase
                for ((title, body, path) in pages) {
                    db.execSQL("INSERT INTO pages(title,body,path) VALUES(?,?,?)", arrayOf(title, body, path))
                    db.execSQL("INSERT INTO indexed(path) VALUES(?)", arrayOf(path))
                }
                db.execSQL("INSERT INTO state VALUES('complete',1)")
            }
            SearchIndex(context, id).use { index ->
                assertTrue(index.progress(4).complete)
                fun paths(q: String) = index.search(q).map { it.path }.toSet()
                assertEquals(setOf("/1.htm", "/2.htm", "/3.htm"), paths("菲菲"))
                assertEquals(setOf("/3.htm"), paths("菲菲 今天"))
                assertEquals(setOf("/3.htm"), paths("菲菲 reader модуль"))
                assertEquals(setOf("/3.htm"), paths("菲菲 rea мод"))
                assertTrue(paths("reader Introduction").isEmpty())
                assertEquals(setOf("/3.htm", "/4.htm"), paths("reader МОДУЛЬ"))
                assertEquals(setOf("/3.htm", "/4.htm"), paths("rea мод"))
                assertTrue(index.search("菲菲").single { it.path == "/3.htm" }.excerpt.contains("菲菲"))
                assertTrue(paths("不存在").isEmpty())
                assertTrue(paths("，").isEmpty())
            }
        } finally {
            context.deleteDatabase("search_$id.db")
        }
    }
}
