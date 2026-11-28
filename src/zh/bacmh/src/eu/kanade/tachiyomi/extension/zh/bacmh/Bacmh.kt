package eu.kanade.tachiyomi.extension.zh.bacmh

import android.content.SharedPreferences
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import keiyoushi.annotation.Source
import keiyoushi.network.Fetch
import keiyoushi.network.get
import keiyoushi.source.KeiSource
import keiyoushi.source.SMangaUpdate
import keiyoushi.utils.asJsoup
import keiyoushi.utils.getPreferences
import kotlinx.serialization.json.JsonElement
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document

@Source
abstract class Bacmh :
    KeiSource(),
    ConfigurableSource {

    override fun Headers.Builder.configureHeaders() = set("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36")

    override val supportsLatest = true

    private val preferences: SharedPreferences = getPreferences()

    private fun Document.parseMangaList(): MangasPage {
        val elements = select(".home-truyendecu .each_truyen>a")
        val manga = elements.map {
            SManga.create().apply {
                title = it.attr("title")
                thumbnail_url = it.selectFirst("img")!!.attr("src")
                url = it.attr("href")
            }
        }
        return MangasPage(
            mangas = manga,
            hasNextPage = elements.isNotEmpty(),
        )
    }

    override suspend fun getPopularManga(page: Int): MangasPage {
        val url = if (page < 2) "$baseUrl/popular/index.html" else "$baseUrl/popular/index_$page.html"
        return client.get(url, Fetch.DOCUMENT).asJsoup().parseMangaList()
    }

    override suspend fun getLatestUpdates(page: Int): MangasPage {
        val url = if (page < 2) "$baseUrl/release/index.html" else "$baseUrl/release/index_$page.html"
        return client.get(url, Fetch.DOCUMENT).asJsoup().parseMangaList()
    }

    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage {
        val searchUrl = "$baseUrl/e/search/index.php".toHttpUrl().newBuilder()
            .addQueryParameter("keyboard", query)
            .addQueryParameter("show", "title,writer,byr")
            .addQueryParameter("searchget", "1")
            .build()

        var document = client.get(searchUrl, Fetch.DOCUMENT).asJsoup()

        if (page > 1) {
            val searchId = document.select("a[href*='searchid=']").first()
                ?.attr("href")?.substringAfter("searchid=")
            if (searchId != null) {
                val pageUrl = "$baseUrl/e/search/result/index.php".toHttpUrl().newBuilder()
                    .addQueryParameter("page", (page - 1).toString())
                    .addQueryParameter("searchid", searchId)
                    .build()
                document = client.get(pageUrl, Fetch.DOCUMENT).asJsoup()
            }
        }

        return document.parseMangaList()
    }

    override suspend fun fetchMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val document = client.get(getMangaUrl(manga), Fetch.DOCUMENT).asJsoup()
        return SMangaUpdate(parseDetails(document), parseChapters(manga))
    }

    private fun parseDetails(document: Document) = SManga.create().apply {
        title = document.selectFirst("h3[itemprop='name']")!!.attr("title")
        thumbnail_url = document.selectFirst("img[itemprop='image']")!!.attr("src")
        description = document.selectFirst("div[itemprop='description']")!!.text()
        author = document.selectFirst("a[itemprop='author']")!!.text()
    }

    private suspend fun parseChapters(manga: SManga): List<SChapter> {
        val chapters = mutableListOf<SChapter>()
        var page = 1
        var hasNext = true
        while (hasNext) {
            val pageUrl = if (page < 2) getMangaUrl(manga) else "${getMangaUrl(manga)}?p=$page"
            val document = client.get(pageUrl, Fetch.DOCUMENT).asJsoup()
            val list = document.select("ul.list-chapter>li>a").map { element ->
                SChapter.create().apply {
                    url = element.attr("href")
                    name = element.text()
                }
            }
            chapters.addAll(list)
            val pagination = document.select("#pagination li.active a")
            hasNext = pagination.isNotEmpty() && pagination.none { it.text() == "Last" }
            page++
        }
        return chapters.reversed()
    }

    override suspend fun getPageList(chapter: SChapter): List<Page> {
        val images = client.get(getChapterUrl(chapter), Fetch.DOCUMENT).asJsoup()
            .select(".chapter-content>img").map { it.attr("data-original") }

        return images.mapIndexed { index, imageUrl ->
            Page(index, imageUrl = imageUrl)
        }
    }

    override fun getFilterList(data: JsonElement?) = FilterList(
        Filter.Header("提示：搜尋時篩選無效"),
        StatusFilter(),
    )

    private abstract class UriPartFilter(name: String, values: Array<String>) : Filter.Select<String>(name, values) {
        abstract fun toUriPart(): String
    }

    private class StatusFilter : UriPartFilter("狀態", arrayOf("全部", "連載中", "已完結")) {
        override fun toUriPart() = when (state) {
            1 -> "&continued=true"
            2 -> "&continued=false"
            else -> ""
        }
    }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {}
}
