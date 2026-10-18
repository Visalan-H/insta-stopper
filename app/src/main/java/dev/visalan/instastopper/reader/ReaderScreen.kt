package dev.visalan.instastopper.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.visalan.instastopper.ui.theme.Palette
import dev.visalan.instastopper.ui.theme.primaryButtonColors
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

/** Page colours flipped to light text on dark, softened so white lands on near black. */
private val InvertFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -0.8f, 0f, 0f, 0f, 222f,
            0f, -0.8f, 0f, 0f, 222f,
            0f, 0f, -0.8f, 0f, 222f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

private const val MAX_ZOOM = 4f
private const val GAP_DP = 8

@OptIn(FlowPreview::class)
@Composable
fun ReaderScreen(
    title: String,
    book: PdfBook,
    startPage: Int,
    startOffset: Float,
    invert: Boolean,
    onInvertChange: (Boolean) -> Unit,
    onPosition: (page: Int, offset: Float) -> Unit,
    onSave: (page: Int, offset: Float) -> Unit,
    onInteraction: () -> Unit,
) {
    var barVisible by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var tx by remember { mutableFloatStateOf(0f) }
    var ty by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.Background).clipToBounds()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.roundToPx() }
        val heightsPx = remember(book, widthPx) {
            book.pageSizes.map { (w, h) -> ReaderMath.pageHeightPx(w, h, widthPx) }
        }
        // Changes only when zoom crosses the threshold, so pinching does not re-render every frame.
        val renderScale by remember { derivedStateOf { ReaderMath.renderScale(scale) } }
        val page0 = ReaderMath.clampPage(startPage, book.pageCount)
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = page0,
            initialFirstVisibleItemScrollOffset = ReaderMath.offsetPx(startOffset, heightsPx.getOrElse(page0) { 1 }),
        )

        fun position(): Pair<Int, Float> {
            val p = listState.firstVisibleItemIndex
            return p to ReaderMath.offsetFraction(listState.firstVisibleItemScrollOffset, heightsPx.getOrElse(p) { 1 })
        }

        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .collect {
                    val (p, o) = position()
                    onPosition(p, o)
                    onInteraction()
                }
        }
        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .debounce(1000)
                .collect {
                    val (p, o) = position()
                    onSave(p, o)
                }
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            barVisible = !barVisible
                            onInteraction()
                        },
                        onDoubleTap = {
                            scale = 1f
                            tx = 0f
                            ty = 0f
                            onInteraction()
                        },
                    )
                }
                .pointerInput(Unit) {
                    // Two fingers zoom and pan. One finger is left alone so the list scrolls.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } >= 2) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val c = event.calculateCentroid()
                                val newScale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
                                val ratio = newScale / scale
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                tx = (c.x - (c.x - tx) * ratio + pan.x).coerceIn(w * (1f - newScale), 0f)
                                ty = (c.y - (c.y - ty) * ratio + pan.y).coerceIn(h * (1f - newScale), 0f)
                                scale = newScale
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                onInteraction()
                            }
                        } while (event.changes.any { it.pressed && !it.changedToUp() })
                    }
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = scale
                        translationX = tx
                        translationY = ty
                    },
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(GAP_DP.dp),
                ) {
                    items(book.pageCount, key = { it }) { index ->
                        PageItem(book, index, widthPx * renderScale, heightsPx[index], invert)
                    }
                }
            }

            if (barVisible) {
                val current by remember { derivedStateOf { listState.firstVisibleItemIndex } }
                TopBar(title, ReaderMath.pageLabel(current, book.pageCount), invert, onInvertChange)
            }
        }
    }
}

@Composable
private fun PageItem(book: PdfBook, index: Int, renderWidthPx: Int, heightPx: Int, invert: Boolean) {
    var bitmap by remember(book, index) { mutableStateOf(book.cached(index)) }
    // The old bitmap stays on screen until the sharper or smaller one is ready.
    LaunchedEffect(book, index, renderWidthPx) {
        if (bitmap?.width != renderWidthPx) book.render(index, renderWidthPx)?.let { bitmap = it }
    }
    val heightDp = with(LocalDensity.current) { heightPx.toDp() }
    val shown = bitmap
    if (shown == null) {
        Box(Modifier.fillMaxWidth().height(heightDp).background(Palette.Surface))
    } else {
        Image(
            bitmap = shown.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(heightDp),
            contentScale = ContentScale.FillBounds,
            colorFilter = if (invert) InvertFilter else null,
        )
    }
}

@Composable
private fun TopBar(title: String, pageLabel: String, invert: Boolean, onInvertChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Palette.Surface)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .pointerInput(Unit) { detectTapGestures { } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Palette.TextPrimary, maxLines = 1, modifier = Modifier.weight(1f))
        Text(pageLabel, color = Palette.TextSecondary, modifier = Modifier.padding(horizontal = 12.dp))
        Switch(
            checked = invert,
            onCheckedChange = onInvertChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Palette.Background,
                checkedTrackColor = Palette.TextPrimary,
                uncheckedThumbColor = Palette.TextSecondary,
                uncheckedTrackColor = Palette.Surface,
                uncheckedBorderColor = Palette.Outline,
            ),
        )
    }
}

@Composable
fun ReaderMessage(text: String, primaryLabel: String?, onPrimary: () -> Unit, backLabel: String, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Palette.Background).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = Palette.TextPrimary, textAlign = TextAlign.Center)
        if (primaryLabel != null) {
            Button(
                onClick = onPrimary,
                colors = primaryButtonColors(),
                modifier = Modifier.padding(top = 24.dp).fillMaxWidth(),
            ) { Text(primaryLabel) }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
            Text(backLabel, color = Palette.TextPrimary)
        }
    }
}
