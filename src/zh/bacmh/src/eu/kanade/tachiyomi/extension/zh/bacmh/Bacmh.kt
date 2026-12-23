package eu.kanade.tachiyomi.extension.zh.bacmh

import android.content.SharedPreferences
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.FilterList
import keiyoushi.annotation.Source
import keiyoushi.network.Fetch
import keiyoushi.network.get
import keiyoushi.source.KeiSource
import keiyoushi.source.model.MangasPage
import keiyoushi.source.model.Page
import keiyoushi.source.model.SChapter
import keiyoushi.source.model.SManga
import keiyoushi.source.model.SMangaUpdate
import keiyoushi.utils.asJsoup
import keiyoushi.utils.getPreferences
import kotlinx.serialization.json.JsonElement
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document
import java.util.concurrent.ConcurrentHashMap

@Source
abstract class Bacmh :
    KeiSource(),
    ConfigurableSource {

    override fun Headers.Builder.configureHeaders() = set("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36")

    private val preferences: SharedPreferences = getPreferences()
    private val searchIdCache = ConcurrentHashMap<String, String>()

    private fun Document.parseMangaList(): MangasPage {
        val elements = select(".home-truyendecu .each_truyen>a")
        val manga = elements.map {
            SManga(
                url = it.attr("href"),
                title = it.attr("title"),
            ).apply {
                thumbnailUrl = it.selectFirst("img")?.attr("src")
            }
        }
        return MangasPage(
            mangas = manga,
            hasNextPage = elements.isNotEmpty(),
        )
    }

    override suspend fun getPopularMangaList(page: Int): MangasPage {
        val url = if (page < 2) "$baseUrl/popular/index.html" else "$baseUrl/popular/index_$page.html"
        return client.get(url, Fetch.DOCUMENT).asJsoup().parseMangaList()
    }

    override suspend fun getLatestMangaList(page: Int): MangasPage {
        val url = if (page < 2) "$baseUrl/release/index.html" else "$baseUrl/release/index_$page.html"
        return client.get(url, Fetch.DOCUMENT).asJsoup().parseMangaList()
    }

    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage {
        if (page <= 1) {
            val searchUrl = "$baseUrl/e/search/index.php".toHttpUrl().newBuilder()
                .addQueryParameter("keyboard", query)
                .addQueryParameter("show", "title,writer,byr")
                .addQueryParameter("searchget", "1")
                .build()

            val document = client.get(searchUrl, Fetch.DOCUMENT).asJsoup()

            val searchId = document.select("a[href*='searchid=']")
                .firstOrNull()
                ?.absUrl("href")
                ?.toHttpUrlOrNull()
                ?.queryParameter("searchid")

            if (searchId != null) {
                searchIdCache[query] = searchId
            }

            return document.parseMangaList()
        }

        val searchId = searchIdCache[query]
            ?: return MangasPage(
                mangas = emptyList(),
                hasNextPage = false,
            )

        val pageUrl = "$baseUrl/e/search/result/index.php".toHttpUrl().newBuilder()
            .addQueryParameter("page", (page - 1).toString())
            .addQueryParameter("searchid", searchId)
            .build()

        val document = client.get(pageUrl, Fetch.DOCUMENT).asJsoup()

        return document.parseMangaList()
    }

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val document = client.get(getMangaUrl(manga), Fetch.DOCUMENT).asJsoup()
        return SMangaUpdate(
            manga = { parseDetails(manga, document) },
            chapters = { parseChapters(manga) },
        )
    }

    private fun parseDetails(manga: SManga, document: Document) = SManga(
        url = manga.url,
        title = document.selectFirst("h3[itemprop='name']")?.attr("title") ?: manga.title,
    ).apply {
        thumbnailUrl = document.selectFirst("img[itemprop='image']")?.attr("src")
        description = document.selectFirst("div[itemprop='description']")?.text()
        author = document.selectFirst("a[itemprop='author']")?.text()
    }

    private suspend fun parseChapters(manga: SManga): List<SChapter> {
        val chapters = mutableListOf<SChapter>()
        var page = 1
        var hasNext = true
        while (hasNext) {
            val pageUrl = if (page < 2) getMangaUrl(manga) else "${getMangaUrl(manga)}?p=$page"
            val document = client.get(pageUrl, Fetch.DOCUMENT).asJsoup()
            val list = document.select("ul.list-chapter>li>a").map { element ->
                SChapter(
                    url = element.attr("href"),
                    name = element.text(),
                )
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

    override fun getFilterList(data: JsonElement?) = FilterList()

    override fun setupPreferenceScreen(screen: PreferenceScreen) {}
}
