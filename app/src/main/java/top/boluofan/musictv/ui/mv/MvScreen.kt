package top.boluofan.musictv.ui.mv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.boluofan.musictv.data.model.DiscoverMv
import top.boluofan.musictv.ui.components.CoverImage
import top.boluofan.musictv.ui.components.sourceLabel
import top.boluofan.musictv.ui.components.tvFocusable

@Composable
fun MvScreen(
    viewModel: MvViewModel = hiltViewModel(),
    onPlay: (List<DiscoverMv>, Int) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val searchFocus = FocusRequester()

    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MV专区", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChanged,
                modifier = Modifier.weight(1f).height(58.dp).focusRequester(searchFocus),
                singleLine = true,
                placeholder = { Text("搜索歌名或歌手…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "搜索") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.confirmSearch() })
            )
            TextButton(onClick = viewModel::confirmSearch, modifier = Modifier.tvFocusable()) { Text("搜索") }
            if (state.isSearchResult) {
                TextButton(onClick = viewModel::clearSearch, modifier = Modifier.tvFocusable()) { Text("清除") }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.weight(1f)) {
            Column(
                modifier = Modifier.width(112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SourceItem("全部", state.source == "all") { viewModel.selectSource("all") }
                SourceItem("网易云", state.source == "wy") { viewModel.selectSource("wy") }
                SourceItem("酷我", state.source == "kw") { viewModel.selectSource("kw") }
                SourceItem("QQ音乐", state.source == "tx") { viewModel.selectSource("tx") }
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f).fillMaxSize()) {
                FilterRow(
                    title = "地区：",
                    options = listOf("全部" to "", "内地" to "内地", "港台" to "港台", "欧美" to "欧美", "日本" to "日本", "韩国" to "韩国"),
                    selected = state.area,
                    onSelected = viewModel::selectArea
                )
                if (state.source == "wy" || state.source == "all") {
                    FilterRow(
                        title = "频道：",
                        options = listOf("最新MV" to "first", "MV排行榜" to "toplist", "网易出品" to "exclusive"),
                        selected = state.channel,
                        onSelected = viewModel::selectChannel
                    )
                }
                Spacer(Modifier.height(10.dp))
                when {
                    state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    state.error != null && state.mvs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    }
                    else -> MvGrid(
                        mvs = state.mvs,
                        isLoadingMore = state.isLoadingMore,
                        onMvClick = { index -> onPlay(state.mvs, index) },
                        onLoadMore = viewModel::loadMore,
                        hasMore = state.hasMore && !state.isSearchResult
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .tvFocusable(cornerRadius = 12.dp, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun FilterRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelected: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontWeight = FontWeight.SemiBold)
        options.forEach { (label, value) ->
            val active = selected == value
            Box(
                modifier = Modifier.clip(RoundedCornerShape(18.dp))
                    .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    .tvFocusable(cornerRadius = 18.dp, onClick = { onSelected(value) })
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(label, color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun MvGrid(
    mvs: List<DiscoverMv>,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onMvClick: (Int) -> Unit,
    onLoadMore: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = maxOf(1, ((maxWidth + 14.dp) / 220.dp).toInt())
        val cardWidth = (maxWidth - (columns - 1) * 14.dp) / columns
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 12.dp)
        ) {
            items(mvs.size) { index ->
                // rows are formed below so every visible card remains focusable in TV layout
            }
            val rows = mvs.indices.toList().chunked(columns)
            items(rows.size) { rowIndex ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    rows[rowIndex].forEach { index ->
                        val mv = mvs[index]
                        Column(
                            modifier = Modifier.width(cardWidth).clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .tvFocusable(cornerRadius = 12.dp, onClick = { onMvClick(index) })
                                .padding(6.dp)
                        ) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                CoverImage(mv.img, mv.name, Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(mv.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(mv.artist, sourceLabel(mv.source)).joinToString(" · "),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (hasMore) {
                item {
                    TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth().tvFocusable()) {
                        Text(if (isLoadingMore) "加载中…" else "加载更多 MV（已显示 ${mvs.size} 个）")
                    }
                }
            }
        }
    }
}
