package top.boluofan.musictv.ui.mv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.boluofan.musictv.data.api.ApiClient
import top.boluofan.musictv.data.model.DiscoverMv
import javax.inject.Inject

data class MvUiState(
    val source: String = "all",
    val area: String = "",
    val channel: String = "first",
    val query: String = "",
    val isSearchResult: Boolean = false,
    val mvs: List<DiscoverMv> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class MvViewModel @Inject constructor() : ViewModel() {
    private val _uiState = MutableStateFlow(MvUiState())
    private var requestJob: Job? = null
    val uiState: StateFlow<MvUiState> = _uiState.asStateFlow()

    init { loadPage(reset = true) }

    fun onQueryChanged(value: String) {
        _uiState.value = _uiState.value.copy(query = value)
    }

    /** 只在用户确认搜索时调用；输入过程不会请求接口。 */
    fun confirmSearch() {
        val keyword = _uiState.value.query.trim()
        if (keyword.isBlank()) return
        val state = _uiState.value
        _uiState.value = state.copy(isLoading = true, isLoadingMore = false, isSearchResult = true, mvs = emptyList(), hasMore = false, error = null)
        requestJob?.cancel()
        requestJob = viewModelScope.launch {
            runCatching { searchMvs(keyword, state.source) }.fold(
                onSuccess = { items ->
                    _uiState.value = _uiState.value.copy(
                        mvs = items,
                        isLoading = false,
                        error = if (items.isEmpty()) "没有找到相关 MV" else null
                    )
                },
                onFailure = { e ->
                    _uiState.value = _uiState.value.copy(isLoading = false, error = e.message ?: "MV 搜索失败")
                }
            )
        }
    }

    fun selectSource(source: String) {
        if (_uiState.value.source == source) return
        _uiState.value = _uiState.value.copy(
            source = source,
            area = if (source == "kw") "" else _uiState.value.area,
            channel = if (source == "kw") "first" else _uiState.value.channel
        )
        if (_uiState.value.isSearchResult && _uiState.value.query.isNotBlank()) confirmSearch()
        else loadPage(reset = true)
    }

    fun selectArea(area: String) {
        if (_uiState.value.area == area) return
        _uiState.value = _uiState.value.copy(area = area, isSearchResult = false)
        loadPage(reset = true)
    }

    fun selectChannel(channel: String) {
        if (_uiState.value.channel == channel) return
        _uiState.value = _uiState.value.copy(channel = channel, source = "wy", isSearchResult = false)
        loadPage(reset = true)
    }

    fun clearSearch() {
        _uiState.value = _uiState.value.copy(query = "", isSearchResult = false)
        loadPage(reset = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore || state.isSearchResult) return
        loadPage(reset = false)
    }

    private fun loadPage(reset: Boolean) {
        val state = _uiState.value
        val page = if (reset) 1 else state.page + 1
        requestJob?.cancel()
        _uiState.value = state.copy(
            page = if (reset) 1 else state.page,
            isLoading = reset,
            isLoadingMore = !reset,
            error = null,
            mvs = if (reset) emptyList() else state.mvs
        )
        requestJob = viewModelScope.launch {
            runCatching {
                ApiClient.getMusicApi().getDiscoverMvs(
                    kind = "mvs",
                    source = state.source,
                    area = state.area,
                    type = state.channel,
                    page = page
                ).list.orEmpty()
            }.fold(
                onSuccess = { incoming ->
                    val current = _uiState.value
                    val merged = if (reset) incoming else current.mvs + incoming
                    val unique = merged.distinctBy { "${it.source}:${it.id}" }
                    _uiState.value = current.copy(
                        mvs = unique,
                        page = page,
                        hasMore = incoming.size >= PAGE_SIZE,
                        isLoading = false,
                        isLoadingMore = false,
                        error = if (unique.isEmpty()) "该筛选条件下暂无 MV" else null
                    )
                },
                onFailure = { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        error = e.message ?: "MV 列表加载失败"
                    )
                }
            )
        }
    }

    private suspend fun searchMvs(keyword: String, selectedSource: String): List<DiscoverMv> = withContext(Dispatchers.IO) {
        val sources = if (selectedSource == "all") SEARCH_SOURCES else listOf(selectedSource)
        val api = ApiClient.getMusicApi()
        val songsBySource = coroutineScope {
            sources.map { source ->
                async {
                    source to api.search(
                        name = keyword,
                        source = source,
                        page = 1,
                        limit = 20,
                        type = "song",
                        pages = 2
                    ).items.take(MAX_SONGS_PER_SOURCE)
                }
            }.awaitAll().toMap()
        }
        val semaphore = Semaphore(3)
        val results = coroutineScope {
            songsBySource.flatMap { (source, songs) ->
                songs.map { song ->
                    async {
                        semaphore.withPermit {
                            runCatching {
                                api.getSongMvs(
                                    source = source,
                                    songmid = song.songId.takeIf { it.isNotBlank() },
                                    name = song.name.orEmpty(),
                                    singer = song.singer
                                ).list.orEmpty().map { mv ->
                                    DiscoverMv(
                                        id = mv.id,
                                        name = mv.name.ifBlank { song.name.orEmpty() },
                                        artist = mv.artist ?: song.singer,
                                        img = mv.cover ?: song.picUrl,
                                        duration = mv.duration,
                                        source = mv.source
                                    )
                                }
                            }.getOrDefault(emptyList())
                        }
                    }
                }
            }.awaitAll().flatten()
        }
        results.distinctBy { "${it.source}:${it.id}" }.take(MAX_MV_SEARCH_RESULTS)
    }

    companion object {
        private const val PAGE_SIZE = 12
        private const val MAX_SONGS_PER_SOURCE = 12
        private const val MAX_MV_SEARCH_RESULTS = 60
        private val SEARCH_SOURCES = listOf("wy", "kw", "tx")
    }
}
