package eu.kanade.tachiyomi.extension.zh.semanhua

import eu.kanade.tachiyomi.source.model.Filter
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
import kotlinx.serialization.json.JsonElement
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Response
import org.jsoup.nodes.Document

@Source
abstract class Semanhua : KeiSource() {

    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder = addInterceptor(ScrambledImageInterceptor())

    override fun Headers.Builder.configureHeaders(): Headers.Builder = set(
        "User-Agent",
        "Mozilla/5.0 (Android 14; Mobile; rv:$FIREFOX_VERSION.0) Gecko/$FIREFOX_VERSION.0 Firefox/$FIREFOX_VERSION.0",
    )

    private fun getItems(response: Response): MangasPage {
        val document = response.asJsoup()
        val elements = document.select("ul.manga-list-2>li>div>a")
        val manga = elements.map {
            SManga(
                url = it.attr("href"),
                title = it.attr("title"),
                thumbnailUrl = it.selectFirst("img")?.attr("data-original"),
            )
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
            SManga(
                url = it.attr("href"),
                title = it.attr("title"),
                thumbnailUrl = it.selectFirst("img")?.attr("data-original") ?: "",
            )
        }

        return MangasPage(
            mangas = manga,
            hasNextPage = false,
        )
    }

    // -1全部 1完本
    override suspend fun getPopularMangaList(page: Int): MangasPage = getItems(client.get("$baseUrl/booklist?page=$page&cate=全部&end=-1", Fetch.DOCUMENT))

    override suspend fun getLatestMangaList(page: Int): MangasPage = getItems(client.get("$baseUrl/booklist?page=$page&cate=全部&end=1", Fetch.DOCUMENT))

    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage = getSearchItems(client.get("$baseUrl/search?keyword=$query", Fetch.DOCUMENT))

    override suspend fun getMangaByUrl(url: HttpUrl): SManga? {
        if (url.host != baseUrl.toHttpUrl().host) return null
        return parseMangaDetails(url.encodedPath, client.get(url, Fetch.DOCUMENT).asJsoup()).apply { initialized = true }
    }

    private fun parseMangaDetails(url: String, document: Document): SManga = SManga(
        url = url,
        title = document.selectFirst("p.detail-main-info-title")!!.text(),
        thumbnailUrl = document.selectFirst("div.detail-main-cover>img")?.attr("data-original"),
        description = document.selectFirst("p.detail-desc")?.text(),
        author = document.select("p.detail-main-info-author").getOrNull(2)?.text() ?: "",
    )

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val document = client.get(getMangaUrl(manga), Fetch.DOCUMENT).asJsoup()
        return SMangaUpdate(
            manga = parseMangaDetails(manga.url, document),
            chapters = parseChapterList(document),
        )
    }

    private fun parseChapterList(document: Document): List<SChapter> {
        val chapters = document.select("#detail-list-select>li>a").map {
            SChapter(
                url = it.attr("href"),
                name = it.attr("title"),
            )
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

private const val FIREFOX_VERSION = 162
