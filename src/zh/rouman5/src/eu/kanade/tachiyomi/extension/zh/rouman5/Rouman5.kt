package eu.kanade.tachiyomi.extension.zh.rouman5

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
import keiyoushi.source.model.getUrlWithoutDomain
import keiyoushi.utils.asJsoup
import kotlinx.serialization.json.JsonElement
import okhttp3.OkHttpClient
import okhttp3.Response
import org.jsoup.nodes.Document

@Source
abstract class Rouman5 : KeiSource() {

    override fun OkHttpClient.Builder.configureClient() = addInterceptor(ScrambledImageInterceptor())

    private fun getItems(response: Response): MangasPage {
        val document = response.asJsoup()
        val elements = document.select("li.hl-list-item")
        val manga = elements.map { element ->
            val link = element.selectFirst("a")!!
            SManga(
                url = link.attr("href"),
                title = link.attr("title"),
                thumbnailUrl = link.attr("data-original"),
            )
        }
        return MangasPage(
            mangas = manga,
            hasNextPage = elements.isNotEmpty(),
        )
    }
    override suspend fun getPopularMangaList(page: Int): MangasPage = getItems(client.get("$baseUrl/bookcatalog/all/ob/hits/st/all/page/$page", Fetch.DOCUMENT))

    override suspend fun getLatestMangaList(page: Int): MangasPage = getItems(client.get("$baseUrl/bookcatalog/all/ob/time/st/all/page/$page", Fetch.DOCUMENT))

    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage = getItems(client.get("$baseUrl/searchbook/$query/page/$page", Fetch.DOCUMENT))

    override suspend fun getMangaUpdate(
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

    private fun parseMangaDetails(document: Document): SManga = SManga(
        url = getUrlWithoutDomain(document.location()),
        title = document.selectFirst("h1.hl-dc-title")!!.text(),
        thumbnailUrl = document.selectFirst("div.hl-dc-pic>span")!!.attr("data-original"),
        description = document.selectFirst("div.hl-data-xs>span:nth-of-type(4)")!!.text(),
        author = document.selectFirst("div.hl-data-xs>span:nth-of-type(2)")!!.text(),
    )

    private fun parseChapterList(document: Document): List<SChapter> = document.select("a.module-play-list-link").map {
        SChapter(
            url = it.attr("href"),
            name = it.text(),
        )
    }.asReversed()

    override suspend fun getPageList(chapter: SChapter): List<Page> {
        val document = client.get(getChapterUrl(chapter), Fetch.DOCUMENT).asJsoup()
        val images = document.select(".img-wrap img").map { it.attr("data-src") }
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
