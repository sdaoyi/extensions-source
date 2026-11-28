package eu.kanade.tachiyomi.extension.zh.niaoniaohm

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
import org.jsoup.nodes.Document

@Source
abstract class Niaoniaohm :
    KeiSource(),
    ConfigurableSource {

    override val supportsLatest = true

    private val preferences: SharedPreferences = getPreferences()

    override suspend fun getPopularManga(page: Int): MangasPage = client.get("$baseUrl/comics/all/ob/hits/st/all/page/$page", Fetch.DOCUMENT).asJsoup().parseMangaList()

    override suspend fun getLatestUpdates(page: Int): MangasPage = client.get("$baseUrl/comics/all/ob/time/st/all/page/$page", Fetch.DOCUMENT).asJsoup().parseMangaList()

    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage {
        val document = client.get("$baseUrl/search/$query/page/$page", Fetch.DOCUMENT).asJsoup()
        val elements = document.select("div.imgBox li>a.ImgA")

        val manga = elements.map {
            SManga.create().apply {
                title = it.attr("title")
                thumbnail_url = it.selectFirst("img")?.attr("src")
                url = it.attr("href")
            }
        }
        val pages = document.select("div.pagination-wrap li:last-child")
        if (pages.size == 0) {
            return MangasPage(manga, false)
        }
        val nextPage = pages[0].text()
        return MangasPage(manga, nextPage == "下一页")
    }

    override suspend fun fetchMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val document = client.get(getMangaUrl(manga), Fetch.DOCUMENT).asJsoup()
        return SMangaUpdate(parseDetails(document), parseChapters(document))
    }

    private fun parseDetails(document: Document) = SManga.create().apply {
        title = document.selectFirst("div#Cover img")!!.attr("title")
        thumbnail_url = document.selectFirst("div#Cover img")!!.attr("src")
        description = document.selectFirst("p.txtDesc")!!.text()
        author = document.selectFirst("p.txtItme")!!.text()
    }

    private fun parseChapters(document: Document): List<SChapter> = document.select("div#list li>a").map {
        SChapter.create().apply {
            url = it.attr("href")
            name = it.text()
        }
    }

    override suspend fun getPageList(chapter: SChapter): List<Page> {
        val images = client.get(getChapterUrl(chapter), Fetch.DOCUMENT).asJsoup()
            .select("div.img-wrap>img").map { it.attr("data-src") }

        return images.mapIndexed { index, imageUrl ->
            Page(index, imageUrl = imageUrl)
        }
    }

    private fun Document.parseMangaList(): MangasPage {
        val elements = select("ul.col_3_1>li")
        val manga = elements.map {
            SManga.create().apply {
                title = it.selectFirst("a")!!.attr("title")
                thumbnail_url = it.selectFirst("img")!!.attr("src")
                url = it.selectFirst("a")!!.attr("href")
            }
        }
        return MangasPage(
            mangas = manga,
            hasNextPage = elements.isNotEmpty(),
        )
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
