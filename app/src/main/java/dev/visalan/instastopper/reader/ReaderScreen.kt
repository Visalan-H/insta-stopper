package dev.visalan.instastopper.reader

import androidx.compose.foundation.Image
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Slider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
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
    onBack: () -> Unit,
) {
    var barVisible by remember { mutableStateOf(false) }
    var barTick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var scale by remember { mutableFloatStateOf(1f) }
    var tx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.Background).clipToBounds()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.roundToPx() }
        val viewportHeight = maxHeight
        val heightsPx = remember(book, widthPx) {
            book.pageSizes.map { (w, h) -> ReaderMath.pageHeightPx(w, h, widthPx) }
        }
        // Changes only when zoom crosses the threshold, so pinching does not re-render every frame.
        val renderWidth by remember(widthPx) { derivedStateOf { ReaderMath.renderWidth(widthPx, scale) } }
        val page0 = ReaderMath.clampPage(startPage, book.pageCount)
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = page0,
            initialFirstVisibleItemScrollOffset = ReaderMath.offsetPx(startOffset, heightsPx.getOrElse(page0) { 1 }),
        )

        fun position(): Pair<Int, Float> {
            // The last page can never scroll its top off screen, so the end of the book counts as its bottom.
            val laidOut = listState.layoutInfo.totalItemsCount > 0
            if (laidOut && !listState.canScrollForward) return (book.pageCount - 1) to 1f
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
                    // A tap toggles the bars. A drag, a pinch, or a tap a bar already handled does not.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var tap = true
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.size > 1) tap = false
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) tap = false
                            if (!change.pressed) {
                                if (tap && !change.isConsumed) {
                                    barVisible = !barVisible
                                    onInteraction()
                                }
                                break
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    // Two fingers zoom. One finger pans sideways while zoomed and leaves the list to scroll up and down.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val fingers = event.changes.count { it.pressed }
                            if (fingers >= 2) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val c = event.calculateCentroid()
                                val old = scale
                                val raw = (old * zoom).coerceIn(1f, MAX_ZOOM)
                                val next = if (raw < 1.02f) 1f else raw
                                tx = (c.x - (c.x - tx) * (next / old) + pan.x).coerceIn(size.width * (1f - next), 0f)
                                // The list is 1/zoom as tall as the screen, so keep the point under the fingers still.
                                listState.dispatchRawDelta(c.y * (1f / old - 1f / next) - pan.y / next)
                                scale = next
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                onInteraction()
                            } else if (fingers == 1 && scale > 1f) {
                                tx = (tx + event.calculatePan().x).coerceIn(size.width * (1f - scale), 0f)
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
                    },
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().height(viewportHeight / scale),
                    verticalArrangement = Arrangement.spacedBy(GAP_DP.dp),
                ) {
                    items(book.pageCount, key = { it }) { index ->
                        PageItem(book, index, renderWidth, heightsPx[index], invert)
                    }
                }
            }


            val current by remember { derivedStateOf { listState.firstVisibleItemIndex } }
            val label = ReaderMath.pageLabel(current, book.pageCount)

            // A faint page number while scrolling, gone two seconds after the last move.
            var hintVisible by remember { mutableStateOf(false) }
            LaunchedEffect(listState) {
                snapshotFlow { listState.firstVisibleItemIndex }.collectLatest {
                    hintVisible = true
                    delay(2000)
                    hintVisible = false
                }
            }
            // Bars hide on their own after four quiet seconds.
            LaunchedEffect(barVisible, barTick) {
                if (barVisible) {
                    delay(4000)
                    barVisible = false
                }
            }

            if (hintVisible && !barVisible) {
                Text(
                    label,
                    color = Palette.TextSecondary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(16.dp)
                        .background(Palette.Surface.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            if (barVisible) {
                TopBar(
                    title, invert, { barTick++; onInvertChange(it) }, onBack,
                    Modifier.align(Alignment.TopCenter),
                )
                BottomBar(
                    label = label,
                    page = current,
                    pageCount = book.pageCount,
                    onJump = { target ->
                        barTick++
                        scope.launch { listState.scrollToItem(target) }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun PageItem(book: PdfBook, index: Int, renderWidthPx: Int, heightPx: Int, invert: Boolean) {
    var bitmap by remember(book, index) { mutableStateOf(book.cached(index)) }
    // The old bitmap stays on screen until the sharper or smaller one is ready.
    LaunchedEffect(book, index, renderWidthPx) {
        if (bitmap?.width != book.fitWidth(index, renderWidthPx)) book.render(index, renderWidthPx)?.let { bitmap = it }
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
private fun TopBar(
    title: String,
    invert: Boolean,
    onInvertChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Palette.Surface)
            .border(1.dp, Palette.Outline)
            .statusBarsPadding()
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp)
            .pointerInput(Unit) { detectTapGestures { } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) { Text("Back", color = Palette.TextPrimary) }
        Text(title, color = Palette.TextPrimary, maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        Text("Night pages", color = Palette.TextSecondary, modifier = Modifier.padding(end = 8.dp))
        Switch(
            checked = invert,
            onCheckedChange = onInvertChange,
            modifier = Modifier.padding(end = 8.dp),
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
private fun BottomBar(
    label: String,
    page: Int,
    pageCount: Int,
    onJump: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Palette.Surface)
            .border(1.dp, Palette.Outline)
            .navigationBarsPadding()
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .pointerInput(Unit) { detectTapGestures { } },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = Palette.TextPrimary)
        if (pageCount > 1) {
            Slider(
                value = page.toFloat(),
                onValueChange = { onJump(ReaderMath.sliderToPage(it, pageCount)) },
                valueRange = 0f..(pageCount - 1).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Palette.TextPrimary,
                    activeTrackColor = Palette.TextPrimary,
                    inactiveTrackColor = Palette.Outline,
                ),
            )
        }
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
