package com.github.tvbox.osc.mobile.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.delay

internal data class SettingsSearchResult(
    val title: String,
    val path: String,
    val keywords: String = "",
    val open: () -> Unit,
)

internal class SettingsSearchLocation(val anchor: String?, val section: String? = null)

internal val LocalSettingsSearchLocation = compositionLocalOf<SettingsSearchLocation?> { null }

internal const val SettingsSearchLabel = "搜索设置"
private val queryWhitespace = Regex("[\\s\\p{Z}]+")

internal fun searchSettings(query: String, results: List<SettingsSearchResult>): List<SettingsSearchResult> {
    val terms = normalizeSettingText(query).split(queryWhitespace).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return emptyList()
    val phrase = terms.joinToString("")
    return results.mapNotNull { result ->
        val title = compactSettingText(result.title)
        val keywords = compactSettingText(result.keywords)
        val path = compactSettingText(result.path)
        if (terms.any { it !in title && it !in keywords && it !in path }) return@mapNotNull null
        val rank = when {
            title == phrase -> 0
            title.startsWith(phrase) -> 1
            phrase in title -> 2
            terms.all { it in title || it in keywords } -> 3
            else -> 4
        }
        result to rank
    }.sortedBy { it.second }.map { it.first }
}

private fun normalizeSettingText(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

private fun compactSettingText(text: String): String = normalizeSettingText(text).replace(queryWhitespace, "")

@Composable
internal fun SettingsSearchHeader(
    query: String?,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val expanded = query != null
    val focusRequester = remember { FocusRequester() }
    // 只有点击入口时才主动聚焦，从搜索结果页返回时不重新弹出键盘。
    var focusOnOpen by remember { mutableStateOf(false) }
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
            .heightIn(min = 56.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        val fieldWidth = 480.dp
        val titleSize = 30.sp
        val titleWidth = with(LocalDensity.current) { titleSize.toDp() * 2 } + 24.dp
        val showBoth = maxWidth >= fieldWidth + titleWidth
        AnimatedVisibility(
            visible = !expanded || showBoth,
            modifier = Modifier.align(Alignment.CenterStart),
            enter = fadeIn(tween(140, delayMillis = 70)),
            exit = fadeOut(tween(90)),
        ) {
            Text(
                "设置",
                fontSize = titleSize,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        AnimatedContent(
            targetState = expanded,
            contentAlignment = Alignment.CenterEnd,
            transitionSpec = {
                (fadeIn(tween(150)) togetherWith fadeOut(tween(90)))
                    .using(SizeTransform { _, _ -> tween(200) })
            },
            label = "settingsSearch",
        ) { open ->
            if (!open) {
                SettingsTopIcon(Icons.Rounded.Search, SettingsSearchLabel) {
                    focusOnOpen = true
                    onQueryChange("")
                }
            } else {
                SettingsTextField(
                    value = query.orEmpty(),
                    onValueChange = onQueryChange,
                    modifier = Modifier.widthIn(max = if (showBoth) fieldWidth else maxWidth)
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = SettingsSearchLabel },
                    placeholder = SettingsSearchLabel,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    leadingIcon = {
                        SettingsTopIcon(Icons.AutoMirrored.Rounded.ArrowBack, "收起设置搜索", onClose)
                    },
                    trailingIcon = if (query.isNullOrEmpty()) null else {
                        {
                            SettingsTopIcon(Icons.Rounded.Close, "清空设置搜索") {
                                onQueryChange("")
                                focusRequester.requestFocus()
                            }
                        }
                    },
                )
                LaunchedEffect(Unit) {
                    if (focusOnOpen) {
                        focusRequester.requestFocus()
                        focusOnOpen = false
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsSearchResults(
    query: String,
    entries: List<SettingsSearchResult>,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
) {
    val results = remember(query, entries) { searchSettings(query, entries) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(query) { listState.scrollToItem(0) }
    LazyColumn(modifier.fillMaxWidth(), state = listState, contentPadding = PaddingValues(bottom = bottomPadding)) {
        if (results.isEmpty()) {
            item {
                SettingsEmpty(Icons.Rounded.Search, title = "没有找到相关设置", detail = "试试其他关键词")
            }
        }
        itemsIndexed(results) { index, result ->
            SettingsRow(
                title = result.title,
                subtitle = result.path,
                divider = index < results.lastIndex,
                onClick = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    result.open()
                },
            )
        }
    }
}

@Composable
internal fun Modifier.settingsSearchAnchor(title: String?, fallbackFor: Set<String> = emptySet()): Modifier {
    val location = LocalSettingsSearchLocation.current
    val anchor = location?.anchor ?: return this
    if (anchor != title && anchor !in fallbackFor) return this
    val requester = remember(location) { BringIntoViewRequester() }
    var placed by remember(location) { mutableStateOf(false) }
    var highlighted by remember(location) { mutableStateOf(true) }
    LaunchedEffect(location, placed) {
        if (placed) {
            requester.bringIntoView()
            delay(1600)
            highlighted = false
        }
    }
    val alpha by animateFloatAsState(if (highlighted) 0.16f else 0f, label = "settingsSearchHighlight")
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(10.dp)
    return this
        .bringIntoViewRequester(requester)
        .onGloballyPositioned { placed = true }
        .background(accent.copy(alpha = alpha), shape)
        .border(1.dp, accent.copy(alpha = alpha * 3f), shape)
}
