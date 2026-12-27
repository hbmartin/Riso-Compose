@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso.showcase

import androidx.compose.runtime.Immutable
import java.util.Locale

internal const val LONG_UNBROKEN_TOKEN =
    "https://example.org/archive/2026/riso-compose-eink-reference-identifier-0123456789abcdef0123456789abcdef"
internal const val DUPLICATE_TITLE = "Notes on Monochrome Typography"
internal const val THREE_LINE_TITLE =
    "Designing Calm E-Ink Reading Interfaces for Long-Form Technical Reference Manuals and Offline Field Notes"
internal const val RTL_ARTICLE_TITLE = "ملاحظات حول الطباعة والقراءة على الشاشات الورقية"

private const val GENERATED_ARTICLE_START = 8
private const val TOTAL_SAMPLE_ARTICLES = 25
private const val SAVED_INTERVAL = 4
private val DEFAULT_TOPIC = "Reading Note" to "Archive · 4 min read"

@Immutable
internal data class ArticleParagraph(val id: String, val text: String)

@Immutable
internal data class Article(
    val id: String,
    val title: String,
    val supporting: String,
    val isSaved: Boolean,
    val paragraphs: List<ArticleParagraph>,
)

internal enum class ArticleFilter {
    All,
    Saved,
    Unread,
    ;

    fun accepts(article: Article): Boolean = when (this) {
        All -> true
        Saved -> article.isSaved
        Unread -> !article.isSaved
    }
}

// What the undo bar says, the removed article, and the articles that came after it.
@Immutable
internal data class ArticleUndo(val message: String, val article: Article, val followingIds: List<String>)

// Puts the removed article back in its place, and keeps everything that changed since.
internal fun List<Article>.restore(undo: ArticleUndo): List<Article> {
    if (any { it.id == undo.article.id }) return this
    val following = undo.followingIds.toSet()
    val index = indexOfFirst { it.id in following }.takeIf { it >= 0 } ?: size
    return take(index) + undo.article + drop(index)
}

internal fun filterArticles(articles: List<Article>, query: String, filter: ArticleFilter): List<Article> {
    val needle = query.trim()
    return articles.filter { article ->
        val isQueryMatch = needle.isEmpty() ||
            article.title.contains(needle, ignoreCase = true) ||
            article.supporting.contains(needle, ignoreCase = true) ||
            article.paragraphs.any { paragraph -> paragraph.text.contains(needle, ignoreCase = true) }
        filter.accepts(article) && isQueryMatch
    }
}

private val GENERATED_TOPICS = listOf(
    "Page Turns Without Motion" to "Display Notes · 5 min read",
    "Static Focus Rings on Paper Screens" to "Accessibility · 4 min read",
    "Dither-Free Contrast Scales" to "Visual Craft · 6 min read",
    "Offline Reading Queues" to "Sync Patterns · 7 min read",
    "Stable Anchors During Background Updates" to "Lists · 5 min read",
    "Keyboard Navigation on Portable Tablets" to "Input · 6 min read",
    "Volume Keys and System Fallback" to "Hardware · 3 min read",
    "Two-Pane Breakpoints for Wide Readers" to "Adaptive Layout · 5 min read",
    "Confirmation Without Accidental Deletes" to "Safety · 4 min read",
)

private val TALL_PASSAGE = buildString {
    append("A single uninterrupted passage can easily grow taller than two viewports on a handheld e-ink reader. ")
    append("When a paged column encounters a row taller than its viewport, it slices that row cleanly across ")
    append("consecutive pages while keeping the reported item range steady until the reader moves on to the next ")
    append("paragraph. ")
    append("First section: paper displays hold an image with zero power between turns, so stillness is the ")
    append("default state. Every animation, spinner, or blinking caret forces unnecessary waveform cycles that ")
    append("leave ghosting behind and shorten battery life. ")
    append("Second section: paging replaces continuous scrolling with discrete screenfuls. Readers orient ")
    append("themselves spatially on a fixed page instead of chasing drifting lines under a thumb. ")
    append("Third section: long technical manuals often contain dense quotations, statutory clauses, or ")
    append("unbroken transcripts that cannot be split by the app author in advance. Stepping through slices ")
    append("forward and backward must never loop, skip the ending, or stop on a blank trailing page. ")
    append("Fourth section: resizing the window or rotating from portrait to landscape keeps the reader inside ")
    append("the same paragraph, settling cleanly onto a valid slice boundary for the new viewport height. ")
    append("Fifth section: final sentence at the very end of the tall passage so readers can verify every ")
    append("word remains reachable.")
}

private val RTL_PARAGRAPHS = listOf(
    "تعتمد شاشات الحبر الإلكتروني على الإضاءة المحيطة وتحتاج إلى تباين واضح بين النص والخلفية دون حركات متكررة.",
    "عند قلب الصفحات في نص عربي يجب أن تحافظ الأزرار وحلقات التركيز على الاتجاه الصحيح من اليمين إلى اليسار.",
    "يظل موضع القراءة ثابتاً عند تغيير حجم النافذة أو تدوير الجهاز حتى يكمل القارئ الفقرة دون فقدان سطره.",
    "ينبغي أن تبقى أهداف اللمس كبيرة وواضحة حتى مع تكبير الخط إلى ضعف حجمه الطبيعي على الأجهزة اللوحية.",
    "تسمح مفاتيح تقليب الصفحات بتصفح المقالة دون تحريك القائمة الجانبية المجاورة عند تفعيل لوحين متجاورين.",
    "عند إلغاء إجراء الحذف يعود التركيز إلى العنصر الأصلي دون فقدان الصفحة الحالية أو تعديل البيانات.",
    "خاتمة المقالة المرجعية في الصفحة الأخيرة للتحقق من اكتمال التنقل بين الصفحات في الاتجاه من اليمين إلى اليسار.",
)

private val STANDARD_SECTION_TEMPLATES = listOf(
    "explains how paging state stays hoisted above adaptive pane branches so returning from the reader restores the " +
        "exact list anchor.",
    "describes physical key routing: only one visible pager handles Page Up, Page Down, or volume keys at a time, " +
        "and an exhausted pager passes volume keys on.",
    "covers accessible controls, ensuring every interactive surface retains at least a 48dp touch target and a " +
        "static high-contrast focus ring.",
    "notes how destructive actions stay separated from reading controls behind an explicit confirmation step and a " +
        "persistent undo bar.",
    "verifies that opening an article on a wide tablet turns hardware page keys over to the reader pane while " +
        "touching the collection returns ownership to the list.",
    "highlights why every control relies on opaque colors, persistent outlines, and bold weights rather than gray " +
        "shades or accent hues.",
    "discusses preserving reader position across rotation and split-screen resizes by keying the reader pager to " +
        "the selected article identifier.",
    "reminds developers to keep messages static until state transitions so screen readers are never flooded with " +
        "repeated identical announcements.",
    "checks that a final short page settles cleanly without loops, wraparound, or a blank trailing screen.",
)

internal fun List<Article>.findById(id: String?): Article? = id?.let { target -> firstOrNull { it.id == target } }

internal fun sampleArticles(): List<Article> = openingArticles() + edgeCaseArticles() + generatedArticles()

private fun openingArticles(): List<Article> = listOf(
    Article(
        id = "art-01",
        title = "Field Guide to E-Ink Page Turns",
        supporting = "Editorial · 6 min read",
        isSaved = true,
        paragraphs = standardParagraphs(id = "art-01", includeTall = true),
    ),
    Article(
        id = "art-02",
        title = DUPLICATE_TITLE,
        supporting = "Issue 12 · 4 min read",
        isSaved = true,
        paragraphs = standardParagraphs(id = "art-02", includeTall = false),
    ),
    Article(
        id = "art-03",
        title = THREE_LINE_TITLE,
        supporting = "Design Notes · 8 min read",
        isSaved = false,
        paragraphs = standardParagraphs(id = "art-03", includeTall = false),
    ),
)

private fun edgeCaseArticles(): List<Article> = listOf(
    Article(
        id = "art-04",
        title = "Archive Reference and Long Identifiers",
        supporting = "Reference · $LONG_UNBROKEN_TOKEN",
        isSaved = false,
        paragraphs = listOf(
            ArticleParagraph(
                id = "art-04-p1",
                text = "Unbroken identifiers must wrap inside narrow panes without clipping neighboring controls.",
            ),
            ArticleParagraph(id = "art-04-p2", text = LONG_UNBROKEN_TOKEN),
        ) + standardParagraphs(id = "art-04-body", includeTall = false),
    ),
    Article(
        id = "art-05",
        title = RTL_ARTICLE_TITLE,
        supporting = "مقالة مرجعية · ٥ دقائق",
        isSaved = false,
        paragraphs = RTL_PARAGRAPHS.mapIndexed { index, text ->
            ArticleParagraph(id = "art-05-p${index + 1}", text = text)
        },
    ),
    Article(
        id = "art-06",
        title = "Long Passage Without Artificial Breaks",
        supporting = "Deep Read · 10 min read",
        isSaved = true,
        paragraphs = listOf(
            ArticleParagraph(id = "art-06-p1", text = "Opening summary before the multi-viewport passage."),
            ArticleParagraph(id = "art-06-p2", text = TALL_PASSAGE),
            ArticleParagraph(
                id = "art-06-p3",
                text = "Closing note on the final short page after the tall passage.",
            ),
        ),
    ),
    Article(
        id = "art-07",
        title = DUPLICATE_TITLE,
        supporting = "Issue 19 · 6 min read",
        isSaved = false,
        paragraphs = standardParagraphs(id = "art-07", includeTall = false),
    ),
)

private fun generatedArticles(): List<Article> = (GENERATED_ARTICLE_START..TOTAL_SAMPLE_ARTICLES).map { number ->
    val id = "art-%02d".format(Locale.ROOT, number)
    val topicIndex = (number - GENERATED_ARTICLE_START) % GENERATED_TOPICS.size
    val topic = GENERATED_TOPICS.getOrNull(topicIndex) ?: DEFAULT_TOPIC
    Article(
        id = id,
        title = "${topic.first} #$number",
        supporting = topic.second,
        isSaved = number % SAVED_INTERVAL == 0,
        paragraphs = standardParagraphs(id = id, includeTall = false),
    )
}

internal fun insertedArticle(sequence: Int): Article {
    val id = "art-new-$sequence"
    return Article(
        id = id,
        title = "Inserted Note #$sequence",
        supporting = "Added live · 2 min read",
        isSaved = false,
        paragraphs = standardParagraphs(id = id, includeTall = false),
    )
}

private fun standardParagraphs(id: String, includeTall: Boolean): List<ArticleParagraph> = buildList {
    add(
        ArticleParagraph(
            id = "$id-p1",
            text = "Introduction for $id. Clear borders, opaque surfaces, and predictable page turns keep long " +
                "reading sessions legible on monochrome e-ink screens.",
        ),
    )
    if (includeTall) {
        add(ArticleParagraph(id = "$id-p2", text = TALL_PASSAGE))
    } else {
        STANDARD_SECTION_TEMPLATES.forEachIndexed { index, body ->
            val section = index + 2
            add(ArticleParagraph(id = "$id-p$section", text = "Section $section of $id $body"))
        }
    }
    add(ArticleParagraph(id = "$id-end", text = "Conclusion of $id on the final page of the article."))
}
