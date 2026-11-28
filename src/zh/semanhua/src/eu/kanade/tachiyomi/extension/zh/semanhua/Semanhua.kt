package eu.kanade.tachiyomi.extension.zh.semanhua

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
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Response
import org.jsoup.nodes.Document

@Source
abstract class Semanhua : KeiSource() {

    override val supportsLatest = true

    override fun OkHttpClient.Builder.configureClient() = addInterceptor(ScrambledImageInterceptor())

    private fun getItems(response: Response): MangasPage {
        val document = response.asJsoup()
        val elements = document.select("ul.manga-list-2>li>div>a")
        val manga = elements.map {
            SManga.create().apply {
                title = it.attr("title")
                url = it.attr("href")
                thumbnail_url = it.selectFirst("img")?.attr("data-original")
            }
        }
        return MangasPage(
            mangas = manga,
            hasNextPage = elements.isNotEmpty(),
        )
    }

    private fun getSearchItems(response: Response): MangasPage {
        val document = response.asJsoup()

        val elements = document.select("ul.book-list > li > div.book-list-cover>a ")

        val manga = elements.map {
            SManga.create().apply {
                title = it.attr("title")
                url = it.attr("href")
                thumbnail_url = it.selectFirst("img")?.attr("data-original") ?: ""
            }
        }

        return MangasPage(
            mangas = manga,
            hasNextPage = false,
        )
    }

    // -1全部 1完本
    override suspend fun getPopularManga(page: Int): MangasPage = getItems(client.get("$baseUrl/booklist?page=$page&cate=全部&end=-1", Fetch.DOCUMENT))

    override suspend fun getLatestUpdates(page: Int): MangasPage = getItems(client.get("$baseUrl/booklist?page=$page&cate=全部&end=1", Fetch.DOCUMENT))

    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage = getSearchItems(client.get("$baseUrl/search?keyword=$query", Fetch.DOCUMENT))

    override suspend fun getMangaByUrl(url: HttpUrl): SManga? {
        if (url.host != baseUrl.toHttpUrl().host) return null
        return parseMangaDetails(client.get(url, Fetch.DOCUMENT).asJsoup())
    }

    private fun parseMangaDetails(document: Document): SManga = SManga.create().apply {
        title = document.selectFirst("p.detail-main-info-title")?.text() ?: "Unknown"
        thumbnail_url = document.selectFirst("div.detail-main-cover>img")?.attr("data-original")
        description = document.selectFirst("p.detail-desc")?.text()
        author = document.select("p.detail-main-info-author").getOrNull(2)?.text() ?: ""
    }

    override suspend fun fetchMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val document = client.get(getMangaUrl(manga), Fetch.DOCUMENT).asJsoup()
        return SMangaUpdate(
            manga = parseMangaDetails(document),
            chapters = parseChapterList(document),
        )
    }

    private fun parseChapterList(document: Document): List<SChapter> {
        val chapters = document.select("#detail-list-select>li>a").map {
            SChapter.create().apply {
                url = it.attr("href")
                name = it.attr("title")
            }
        }
        return chapters.asReversed()
    }

    override suspend fun getPageList(chapter: SChapter): List<Page> {
        val document = client.get(getChapterUrl(chapter), Fetch.DOCUMENT).asJsoup()
        val images = document.select("#cp_img>img").map { it.attr("data-original") }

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
}
