package com.nuvio.app.features.plugins.runtime.dom

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.LeafNode
import com.fleeksoft.ksoup.select.CombiningEvaluator
import com.fleeksoft.ksoup.select.Elements
import com.fleeksoft.ksoup.select.Evaluator
import com.fleeksoft.ksoup.select.NodeEvaluator
import com.fleeksoft.ksoup.select.QueryParser
import com.fleeksoft.ksoup.select.StructuralEvaluator
import com.nuvio.app.features.plugins.runtime.ensurePluginRunActive
import com.nuvio.app.features.plugins.runtime.host.HostModule
import kotlin.random.Random

/** Most text one page may have to be parsed: twice the largest page `fetch` returns (1 MB). */
internal const val MAX_PLUGIN_HTML_CHARS = 2 * 1024 * 1024

/** Most text of parsed pages kept at once. A parsed page can take about 48 bytes of heap per character. */
private const val MAX_CACHED_HTML_CHARS = 8 * 1024 * 1024
private const val MAX_CACHED_ELEMENTS = 500_000
private const val MAX_ELEMENT_TEXT_CHARS = 8 * 1024 * 1024

/** A page, selection or text larger than a plugin may hold in the app's memory (NUVIO-BUG-188). */
private class DomLimitException(message: String) : IllegalStateException(message)

internal class DomBridge : HostModule {
    private val documentCache = mutableMapOf<String, Document>()
    private val elementCache = mutableMapOf<String, Element>()
    /** Loaded pages, oldest first, with the length of their HTML. */
    private val loadedDocs = ArrayDeque<Pair<String, Int>>()
    private var idCounter = 0
    private val containsRegex = Regex(""":contains\([\"']([^\"']+)[\"']\)""")

    override fun register(runtime: QuickJs) {
        runtime.function("__cheerio_load") { args ->
            val html = args.getOrNull(0)?.toString() ?: ""
            if (html.length > MAX_PLUGIN_HTML_CHARS) {
                throw DomLimitException("A page to parse may have at most $MAX_PLUGIN_HTML_CHARS characters")
            }
            val docId = "doc_${idCounter++}_${Random.nextInt(0, Int.MAX_VALUE)}"
            evictOldestDocuments(incomingChars = html.length)
            documentCache[docId] = Ksoup.parse(html)
            loadedDocs.addLast(docId to html.length)
            docId
        }

        runtime.function("__cheerio_select") { args ->
            val docId = args.getOrNull(0)?.toString() ?: ""
            var selector = args.getOrNull(1)?.toString() ?: ""
            val doc = documentCache[docId] ?: return@function "[]"
            try {
                selector = selector.replace(containsRegex, ":contains($1)")
                val elements = if (selector.isEmpty()) Elements() else doc.select(boundedSelector(selector) ?: return@function "[]")
                val ids = elements.mapIndexed { index, el ->
                    val id = "$docId:$index:${el.hashCode()}"
                    cacheElement(id, el)
                    id
                }
                "[" + ids.joinToString(",") { "\"${it.replace("\"", "\\\"")}\"" } + "]"
            } catch (limit: DomLimitException) {
                throw limit
            } catch (_: Exception) {
                "[]"
            }
        }

        runtime.function("__cheerio_find") { args ->
            val docId = args.getOrNull(0)?.toString() ?: ""
            val elementId = args.getOrNull(1)?.toString() ?: ""
            var selector = args.getOrNull(2)?.toString() ?: ""
            val element = elementCache[elementId] ?: return@function "[]"
            try {
                selector = selector.replace(containsRegex, ":contains($1)")
                val elements = element.select(boundedSelector(selector) ?: return@function "[]")
                val ids = elements.mapIndexed { index, el ->
                    val id = "$docId:find:$index:${el.hashCode()}"
                    cacheElement(id, el)
                    id
                }
                "[" + ids.joinToString(",") { "\"${it.replace("\"", "\\\"")}\"" } + "]"
            } catch (limit: DomLimitException) {
                throw limit
            } catch (_: Exception) {
                "[]"
            }
        }

        runtime.function("__cheerio_text") { args ->
            val elementIds = args.getOrNull(1)?.toString() ?: ""
            buildString {
                var first = true
                for (id in elementIds.splitToSequence(",")) {
                    val text = elementCache[id]?.text() ?: continue
                    // One element's text can be asked for many times over in a short list of ids.
                    if (length + text.length > MAX_ELEMENT_TEXT_CHARS) {
                        throw DomLimitException("Element text may have at most $MAX_ELEMENT_TEXT_CHARS characters")
                    }
                    if (!first) append(' ')
                    first = false
                    append(text)
                }
            }
        }

        runtime.function("__cheerio_html") { args ->
            val docId = args.getOrNull(0)?.toString() ?: ""
            val elementId = args.getOrNull(1)?.toString() ?: ""
            if (elementId.isEmpty()) {
                documentCache[docId]?.html() ?: ""
            } else {
                elementCache[elementId]?.html() ?: ""
            }
        }

        runtime.function("__cheerio_inner_html") { args ->
            val elementId = args.getOrNull(1)?.toString() ?: ""
            elementCache[elementId]?.html() ?: ""
        }

        runtime.function("__cheerio_attr") { args ->
            val elementId = args.getOrNull(1)?.toString() ?: ""
            val attrName = args.getOrNull(2)?.toString() ?: ""
            val value = elementCache[elementId]?.attr(attrName)
            if (value.isNullOrEmpty()) "__UNDEFINED__" else value
        }

        runtime.function("__cheerio_next") { args ->
            val docId = args.getOrNull(0)?.toString() ?: ""
            val elementId = args.getOrNull(1)?.toString() ?: ""
            val element = elementCache[elementId] ?: return@function "__NONE__"
            val next = element.nextElementSibling() ?: return@function "__NONE__"
            val nextId = "$docId:next:${next.hashCode()}"
            cacheElement(nextId, next)
            nextId
        }

        runtime.function("__cheerio_prev") { args ->
            val docId = args.getOrNull(0)?.toString() ?: ""
            val elementId = args.getOrNull(1)?.toString() ?: ""
            val element = elementCache[elementId] ?: return@function "__NONE__"
            val prev = element.previousElementSibling() ?: return@function "__NONE__"
            val prevId = "$docId:prev:${prev.hashCode()}"
            cacheElement(prevId, prev)
            prevId
        }
    }

    fun clear() {
        documentCache.clear()
        elementCache.clear()
        loadedDocs.clear()
    }

    private fun cacheElement(id: String, element: Element) {
        if (elementCache.size >= MAX_CACHED_ELEMENTS && id !in elementCache) {
            throw DomLimitException("At most $MAX_CACHED_ELEMENTS selected elements may be kept")
        }
        elementCache[id] = element
    }

    /** Makes room for a page of [incomingChars], within the count and text limits. */
    private fun evictOldestDocuments(incomingChars: Int) {
        while (
            loadedDocs.size >= MAX_CACHED_DOCUMENTS ||
            (loadedDocs.isNotEmpty() && loadedDocs.sumOf { it.second } + incomingChars > MAX_CACHED_HTML_CHARS)
        ) {
            val (evictedId, _) = loadedDocs.removeFirst()
            documentCache.remove(evictedId)
            val staleKeys = elementCache.keys.filter { it.startsWith("$evictedId:") }
            staleKeys.forEach { elementCache.remove(it) }
        }
    }

    private companion object {
        const val MAX_CACHED_DOCUMENTS = 8
    }
}

/**
 * Parses a plugin's selector into one whose matching stops when the plugin run times out
 * (NUVIO-BUG-149). ksoup runs its regex extensions (`:matches`, `:matchesOwn`,
 * `:matchesWholeText`, `:matchesWholeOwnText`) on text it builds itself, where a pattern can
 * backtrack for hours and no timeout reaches it. Cheerio has none of them, so a selector using one
 * matches nothing. Cheerio's `[attr~=word]` stays, matched as plain text instead of as a regex.
 * Returns null for a refused selector.
 */
internal fun boundedSelector(selector: String): Evaluator? {
    val parsed = QueryParser.parse(selector)
    if (parsed.anyEvaluator { it.matchesTextByRegex() }) return null
    parsed.anyEvaluator { evaluator ->
        if (evaluator is Evaluator.AttributeWithValueMatching) {
            evaluator.regex = Regex(Regex.escape(evaluator.regex.pattern))
        }
        false
    }
    return DeadlineEvaluator(parsed)
}

private fun Evaluator.matchesTextByRegex(): Boolean =
    this is Evaluator.Matches ||
        this is Evaluator.MatchesOwn ||
        this is Evaluator.MatchesWholeText ||
        this is Evaluator.MatchesWholeOwnText ||
        this is NodeEvaluator.MatchesValue

/** Visits this evaluator and every evaluator nested in it; true when [predicate] holds for one. */
private fun Evaluator.anyEvaluator(predicate: (Evaluator) -> Boolean): Boolean {
    if (predicate(this)) return true
    return when (this) {
        is CombiningEvaluator -> evaluators.any { it.anyEvaluator(predicate) }
        is StructuralEvaluator.ImmediateParentRun ->
            evaluator.anyEvaluator(predicate) || evaluators.any { it.anyEvaluator(predicate) }
        is StructuralEvaluator -> evaluator.anyEvaluator(predicate)
        else -> false
    }
}

/** Checks for a timed-out plugin run before each element it tests. */
private class DeadlineEvaluator(private val inner: Evaluator) : Evaluator() {
    override fun matches(root: Element, element: Element): Boolean {
        ensurePluginRunActive()
        return inner.matches(root, element)
    }

    override fun matches(root: Element, leafNode: LeafNode): Boolean {
        ensurePluginRunActive()
        return inner.matches(root, leafNode)
    }

    override fun wantsNodes(): Boolean = inner.wantsNodes()

    override fun reset() = inner.reset()

    override fun cost(): Int = inner.cost()

    override fun toString(): String = inner.toString()
}
