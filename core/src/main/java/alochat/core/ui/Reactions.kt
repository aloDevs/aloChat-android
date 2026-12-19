package alochat.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import alochat.core.Reaction
import alochat.core.UserBrief
import kotlin.math.roundToInt

/** Reactions offered in chats (":cursed:" is the custom image reaction). */
val ChatReactions = listOf(":cursed:", "❤️", "👍", "😁", "🥰", "🤗", "😱", "😭", "👎", "🤡", "💩", "🐓")

/** A person can keep up to this many different reactions on one message (server drops the oldest). */
const val MAX_MY_REACTIONS = 3

/** Path for toggling [emoji] on a message: DELETE ?emoji= when it's already yours, PUT otherwise. */
fun reactionCall(base: String, reactions: List<Reaction>, meId: Long, emoji: String): Pair<Boolean, String> {
    val mine = reactions.any { it.userId == meId && it.emoji == emoji }
    return if (mine) true to "$base/reaction?emoji=${android.net.Uri.encode(emoji)}" else false to "$base/reaction"
}

/**
 * Channel reactions arrive anonymous (user_id 0). Marks the viewer's own ones again: from the event when they
 * reacted themselves ([by] == me), otherwise keeps what was already known.
 */
fun withMine(anon: List<Reaction>, old: List<Reaction>, meId: Long, by: Long?, byEmojis: List<String>?): List<Reaction> {
    val mine = (if (by == meId && byEmojis != null) byEmojis else old.filter { it.userId == meId }.map { it.emoji }).toMutableSet()
    return anon.map { r -> if (r.userId == 0L && mine.remove(r.emoji)) r.copy(userId = meId) else r }
}

/** Draws a reaction: the custom image or an emoji. */
@Composable
fun ReactionGlyph(key: String, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 20.dp) {
    if (key == ":cursed:") {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(alochat.core.R.drawable.react_cursed), "Cursed laugh",
            modifier = modifier.size(size),
        )
    } else {
        val sp = with(LocalDensity.current) { (size * 0.82f).toSp() }
        Text(key, fontSize = sp, modifier = modifier, lineHeight = sp)
    }
}

/**
 * iOS-style message menu: a floating capsule of reactions that pop in one by one,
 * with a rounded card of actions under it. Placed below the message, or above it near the screen bottom.
 */
@Composable
fun MessageMenu(
    visible: Boolean,
    onDismiss: () -> Unit,
    onReact: ((String) -> Unit)?,
    actions: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    if (!visible) return
    val margin = with(LocalDensity.current) { 12.dp.roundToPx() }
    androidx.compose.ui.window.Popup(
        popupPositionProvider = remember {
            object : androidx.compose.ui.window.PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                    layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize,
                ): IntOffset {
                    val x = anchorBounds.left.coerceIn(margin, (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin))
                    val below = anchorBounds.bottom + margin / 2
                    val y = if (below + popupContentSize.height <= windowSize.height - margin) below
                    else (anchorBounds.top - popupContentSize.height - margin / 2).coerceAtLeast(margin)
                    return IntOffset(x, y)
                }
            }
        },
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
    ) {
        val appear = remember { Animatable(0.85f) }
        androidx.compose.runtime.LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f)) }
        androidx.compose.foundation.layout.Column(
            Modifier.graphicsLayer { scaleX = appear.value; scaleY = appear.value; alpha = ((appear.value - 0.85f) / 0.15f).coerceIn(0f, 1f) },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onReact != null) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        Modifier.androidxHScroll().padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChatReactions.forEachIndexed { i, e -> PopReaction(e, i) { onReact(e) } }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 8.dp,
                modifier = Modifier.width(230.dp),
            ) {
                androidx.compose.foundation.layout.Column(Modifier.padding(vertical = 6.dp), content = actions)
            }
        }
    }
}

@Composable
private fun Modifier.androidxHScroll(): Modifier =
    this.then(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()))

@Composable
private fun PopReaction(key: String, index: Int, onClick: () -> Unit) {
    val scale = remember { Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(index * 22L)
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 600f))
    }
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by androidx.compose.animation.core.animateFloatAsState(if (pressed) 1.35f else 1f, spring(dampingRatio = 0.5f), label = "press")
    Box(
        Modifier.size(44.dp).graphicsLayer { scaleX = scale.value * press; scaleY = scale.value * press }
            .clip(CircleShape).clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { ReactionGlyph(key, size = 30.dp) }
}

/**
 * Reaction chips under a message: emoji plus the avatars of who reacted, or the emoji and a count when more
 * than 3 people picked it. Tap toggles your reaction, long press opens the full list.
 * [anonymous] (channels): always emoji + count, no list of who reacted.
 */
@OptIn(ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ReactionChips(
    reactions: List<Reaction>,
    meId: Long,
    content: Color,
    onToggle: (emoji: String, mine: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onOpenUser: (Long) -> Unit = {},
    anonymous: Boolean = false,
) {
    if (reactions.isEmpty()) return
    var sheet by remember { mutableStateOf<String?>(null) }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        reactions.groupBy { it.emoji }.forEach { (emoji, list) ->
            val mine = list.any { it.userId == meId }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) else content.copy(alpha = 0.1f),
                modifier = Modifier.combinedClickable(
                    // a reaction from the old set can only be taken back, not added (the server rejects it)
                    onClick = { if (mine || emoji in ChatReactions) onToggle(emoji, mine) },
                    onLongClick = if (anonymous) null else ({ sheet = emoji }),
                ),
            ) {
                Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    ReactionGlyph(emoji, size = 18.dp)
                    Spacer(Modifier.width(4.dp))
                    if (!anonymous && list.size <= 3 && list.all { it.user != null }) {
                        Box(Modifier.height(18.dp).width((18 + (list.size - 1) * 11).dp)) {
                            list.forEachIndexed { i, r ->
                                Avatar(
                                    r.user?.avatar, 18.dp,
                                    Modifier.offset(x = (i * 11).dp).border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
                                )
                            }
                        }
                        Spacer(Modifier.width(2.dp))
                    } else {
                        Text("${list.size}", style = MaterialTheme.typography.labelLarge, color = content, modifier = Modifier.padding(end = 4.dp))
                    }
                }
            }
        }
    }
    sheet?.let { start -> ReactionListSheet(reactions, start, onOpenUser = { sheet = null; onOpenUser(it) }) { sheet = null } }
}

/** Who reacted with what; tabs per emoji plus "All". */
@Composable
fun ReactionListSheet(reactions: List<Reaction>, startEmoji: String?, onOpenUser: (Long) -> Unit, onDismiss: () -> Unit) {
    val emojis = reactions.map { it.emoji }.distinct()
    val tabs = listOf<String?>(null) + emojis
    var tab by remember { mutableIntStateOf(tabs.indexOf(startEmoji).coerceAtLeast(0)) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 16.dp) {
            tabs.forEachIndexed { i, e ->
                val n = if (e == null) reactions.size else reactions.count { it.emoji == e }
                Tab(tab == i, { tab = i }, text = {
                    if (e == null) Text("All $n") else Row(verticalAlignment = Alignment.CenterVertically) { ReactionGlyph(e, size = 18.dp); Text(" $n") }
                })
            }
        }
        val shown = tabs[tab]?.let { e -> reactions.filter { it.emoji == e } } ?: reactions
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            items(shown, key = { "${it.userId}-${it.emoji}" }) { r ->
                val u = r.user ?: UserBrief(r.userId, "user${r.userId}")
                ListItem(
                    leadingContent = { Avatar(u.avatar, 40.dp) },
                    headlineContent = { UserName(u) },
                    supportingContent = { Text("@${u.handle}") },
                    trailingContent = { ReactionGlyph(r.emoji, size = 26.dp) },
                    modifier = Modifier.clickable { onOpenUser(u.id) },
                )
            }
        }
    }
}

/**
 * Message bubble body: [top] (quote, media, cards…), the text/time [footer], then [bottom] (reactions).
 * The bubble is as wide as its widest part, and the footer is stretched to that width so the time
 * always sits at the right edge — without making short bubbles wider.
 */
@Composable
fun BubbleLayout(top: @Composable () -> Unit, footer: @Composable () -> Unit, bottom: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(contents = listOf(top, footer, bottom)) { (tops, foots, bots), c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val tp = tops.map { it.measure(loose) }
        val bp = bots.map { it.measure(loose) }
        val w0 = (tp + bp).maxOfOrNull { it.width } ?: 0
        val fp = foots.map { it.measure(loose.copy(minWidth = w0.coerceAtMost(c.maxWidth))) }
        val w = maxOf(w0, fp.maxOfOrNull { it.width } ?: 0, c.minWidth)
        val h = (tp + fp + bp).sumOf { it.height }
        layout(w, h) {
            var y = 0
            (tp + fp + bp).forEach { p -> p.placeRelative(0, y); y += p.height }
        }
    }
}

/**
 * Date of the messages at the top of the screen, shown while scrolling (fades out after). For reverse-layout
 * chat lists: the top visible item is the one with the highest index. [dateOf] maps an item key to its time.
 * [hasChip] says whether an item starts with its own [DateChip]; like Telegram, the pill hides while such a
 * chip is on screen at the top (or right under the pill), so the two never overlap.
 * The pill must be placed at the top edge of the list's content (just inside its top content padding).
 */
@Composable
fun FloatingDate(
    list: androidx.compose.foundation.lazy.LazyListState,
    dateOf: (Any) -> String?,
    modifier: Modifier = Modifier,
    hasChip: (Any) -> Boolean = { false },
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val slack = with(density) { 8.dp.toPx() }  // DateChip's own vertical padding
    val zone = with(density) { 48.dp.toPx() }  // the pill and a little room under it
    val chipFn by androidx.compose.runtime.rememberUpdatedState(hasChip)
    val topKey by remember(list) { androidx.compose.runtime.derivedStateOf { list.layoutInfo.visibleItemsInfo.maxByOrNull { it.index }?.key } }
    val chipVisible by remember(list) {
        androidx.compose.runtime.derivedStateOf {
            val info = list.layoutInfo
            val items = info.visibleItemsInfo
            val top = items.maxByOrNull { it.index }
            // reverse layout: offsets grow upwards from the bottom, so an item's top edge is offset + size;
            // the top edge of the visible content is the viewport end minus the top (after) padding
            val limit = info.viewportEndOffset - info.afterContentPadding
            items.any { x ->
                val far = x.offset + x.size
                chipFn(x.key) && far - slack <= limit && (x === top || far >= limit - zone)
            }
        }
    }
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(list.isScrollInProgress) {
        if (list.isScrollInProgress) shown = true else { kotlinx.coroutines.delay(1200); shown = false }
    }
    val iso = topKey?.let(dateOf)
    androidx.compose.animation.AnimatedVisibility(
        shown && iso != null && !chipVisible, modifier,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)),
    ) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 2.dp) {
            Text(
                alochat.core.dayLabel(iso), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

/** Centered date pill between messages of different days. */
@Composable
fun DateChip(iso: String?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(
                alochat.core.dayLabel(iso), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

/** Drag a message to the left to reply to it (like Telegram). */
@Composable
fun SwipeToReply(onReply: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val limit = with(LocalDensity.current) { 72.dp.toPx() }
    var armed by remember { mutableStateOf(false) }
    Box(modifier) {
        val progress = (-offset.value / limit).coerceIn(0f, 1f)
        Icon(
            Icons.AutoMirrored.Rounded.Reply, null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(24.dp)
                .alpha(progress).graphicsLayer { scaleX = 0.6f + 0.4f * progress; scaleY = 0.6f + 0.4f * progress },
        )
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (armed) onReply()
                            armed = false
                            scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.6f)) }
                        },
                        onDragCancel = { armed = false; scope.launch { offset.animateTo(0f) } },
                    ) { change, dx ->
                        val next = (offset.value + dx * 0.7f).coerceIn(-limit, 0f)
                        val nowArmed = next <= -limit * 0.8f
                        if (nowArmed && !armed) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        armed = nowArmed
                        scope.launch { offset.snapTo(next) }
                        change.consume()
                    }
                },
            content = content,
        )
    }
}
