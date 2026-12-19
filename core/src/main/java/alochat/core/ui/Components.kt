package alochat.core.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import alochat.core.MediaItem
import alochat.core.UserBrief
import alochat.core.name

@Composable
fun Avatar(url: Any?, size: Dp, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val m = modifier
        .size(size)
        .clip(CircleShape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
    if (url == null) {
        Box(m.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(size * 0.6f),
            )
        }
    } else {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = m.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
    }
}

val LiveRed = Color(0xFFFF2D55)

/** Small red "LIVE" tag. */
@Composable
fun LiveTag(modifier: Modifier = Modifier, small: Boolean = false) {
    Surface(color = LiveRed, contentColor = Color.White, shape = RoundedCornerShape(6.dp), modifier = modifier) {
        Text(
            "LIVE", fontWeight = FontWeight.Bold, maxLines = 1,
            style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = if (small) 4.dp else 6.dp, vertical = 1.dp),
        )
    }
}

/** A photo that gets a red ring and a LIVE tag while the person streams; [onLive] then opens the stream. */
@Composable
fun LiveAvatar(url: Any?, size: Dp, live: Boolean, modifier: Modifier = Modifier, onLive: () -> Unit = {}, onClick: (() -> Unit)? = null) {
    if (!live) {
        Avatar(url, size, modifier, onClick)
        return
    }
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        Avatar(url, size - 6.dp, Modifier.border(2.dp, LiveRed, CircleShape).padding(3.dp), onClick = onLive)
        LiveTag(Modifier.offset(y = 6.dp), small = size < 64.dp)
    }
}

/** Display name with the verified badge — use it everywhere a person's name is shown. */
@Composable
fun UserName(
    user: UserBrief, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleSmall, color: Color = Color.Unspecified,
    small: Boolean = false, badge: Dp = if (small) 12.dp else 16.dp,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            user.name(),
            style = style,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (user.verified) {
            Spacer(Modifier.width(if (small) 2.dp else 4.dp))
            Icon(
                Icons.Rounded.Verified,
                contentDescription = "Verified",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(badge),
            )
        }
    }
}

const val VERIFIED_INLINE = "verified"

/** The verified badge inside an annotated string (a name in the middle of a line); pass [verifiedInline] as inlineContent. */
fun AnnotatedString.Builder.appendVerified() {
    append(" ")
    appendInlineContent(VERIFIED_INLINE, "✓")
}

/** Name + badge for an annotated string: `append(name)` then the badge when verified. */
fun AnnotatedString.Builder.appendName(user: UserBrief) {
    append(user.name())
    if (user.verified) appendVerified()
}

@Composable
fun verifiedInline(size: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit(1.1f, androidx.compose.ui.unit.TextUnitType.Em)): Map<String, androidx.compose.foundation.text.InlineTextContent> {
    val tint = MaterialTheme.colorScheme.primary
    return mapOf(
        VERIFIED_INLINE to androidx.compose.foundation.text.InlineTextContent(
            androidx.compose.ui.text.Placeholder(size, size, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter)
        ) { Icon(Icons.Rounded.Verified, "Verified", tint = tint, modifier = Modifier.fillMaxSize()) }
    )
}

/** A group/channel title with the verified badge (same look as [UserName]). */
@Composable
fun VerifiedTitle(
    text: String,
    verified: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = style, fontWeight = fontWeight, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (verified) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.Verified, "Verified", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(if (style.fontSize.value > 20) 22.dp else 16.dp))
        }
    }
}

@Composable
fun Handle(handle: String, modifier: Modifier = Modifier) {
    Text(
        "@$handle",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

private val linkRegex = Regex("""https?://[^\s<>"]+|(?<![\w#])#[^\s#@.,!?;:()\[\]{}"'«»]{1,63}|(?<![\w@])@[^\s@#,!?;:()\[\]{}"'«»]{4,32}""")

/** Handles taps on #tags ("tag") and @mentions ("user"). Provided by the app. */
val LocalLinkHandler = androidx.compose.runtime.staticCompositionLocalOf<(String, String) -> Unit> { { _, _ -> } }

/**
 * Formatting: **bold**, *italic*, __underline__, ~~strike~~, `code` and ```code block```.
 * Code is "copyable": a tap copies it (handler type "copy"), like monospace text in Telegram.
 */
private val fmtRegex = Regex("""```\n?([\s\S]+?)\n?```|\*\*(.+?)\*\*|__(.+?)__|~~(.+?)~~|`([^`\n]+?)`|(?<![\w*])\*(?![\s*])(.+?)(?<![\s*])\*(?![\w*])""")

@Composable
fun linkify(text: String): AnnotatedString {
    val color = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val handler = LocalLinkHandler.current
    return remember(text, color, handler) {
        buildAnnotatedString {
            fun links(part: String) {
                var last = 0
                for (m in linkRegex.findAll(part)) {
                    append(part.substring(last, m.range.first))
                    val value = m.value.trimEnd('.', ',', ')', '!', '?')
                    val style = TextLinkStyles(SpanStyle(color = color))
                    when (value.first()) {
                        '#' -> pushLink(LinkAnnotation.Clickable(value, style) { handler("tag", value.drop(1)) })
                        '@' -> pushLink(LinkAnnotation.Clickable(value, style) { handler("user", value.drop(1)) })
                        else -> pushLink(LinkAnnotation.Url(value, style))
                    }
                    append(value)
                    pop()
                    append(m.value.substring(value.length))
                    last = m.range.last + 1
                }
                append(part.substring(last))
            }
            var last = 0
            for (m in fmtRegex.findAll(text)) {
                links(text.substring(last, m.range.first))
                val code = m.groups[1]?.value ?: m.groups[5]?.value
                if (code != null) {
                    // copyable: tap copies the code
                    pushLink(LinkAnnotation.Clickable("copy", TextLinkStyles(SpanStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, background = codeBg))) {
                        handler("copy", code)
                    })
                    append(code)
                    pop()
                } else {
                    val (inner, style) = when {
                        m.groups[2] != null -> m.groupValues[2] to SpanStyle(fontWeight = FontWeight.Bold)
                        m.groups[3] != null -> m.groupValues[3] to SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                        m.groups[4] != null -> m.groupValues[4] to SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                        else -> m.groupValues[6] to SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                    }
                    pushStyle(style)
                    links(inner)
                    pop()
                }
                last = m.range.last + 1
            }
            links(text.substring(last))
        }
    }
}/** How many lines long text shows before "Show more". */
object Collapse {
    const val POST = 6
    const val COMMENT = 6
    const val MESSAGE = 15
}

/** Long text folds to [collapsedLines] with "Show more", and folds back with "Show less". */
@Composable
fun ExpandableText(text: String, modifier: Modifier = Modifier, collapsedLines: Int = Collapse.POST) =
    ExpandableText(linkify(text), modifier, collapsedLines)

@Composable
fun ExpandableText(
    text: androidx.compose.ui.text.AnnotatedString,
    modifier: Modifier = Modifier,
    collapsedLines: Int = Collapse.POST,
    color: Color = Color.Unspecified,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
) {
    var expanded by rememberSaveable(text.text) { mutableStateOf(false) }
    var overflow by remember(text.text) { mutableStateOf(false) }
    Column(modifier.animateContentSize()) {
        Text(
            text,
            style = style,
            color = color,
            maxLines = if (expanded) Int.MAX_VALUE else collapsedLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { r: TextLayoutResult -> if (!expanded) overflow = r.hasVisualOverflow },
        )
        if (overflow || expanded) {
            Text(
                if (expanded) "Show less" else "Show more",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp),
            )
        }
    }
}
const val MEDIA_EXPIRED_TITLE = "Media unavailable"
const val MEDIA_EXPIRED_TEXT = "This media was removed."

@Composable
fun MediaUnavailable(modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.BrokenImage, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text(MEDIA_EXPIRED_TITLE, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            MEDIA_EXPIRED_TEXT,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Grid for up to 4 attachments. [model] maps an item to something Coil can load (URL, bytes, file). */
@Composable
fun MediaGrid(
    media: List<MediaItem>,
    modifier: Modifier = Modifier,
    model: (MediaItem) -> Any? = { it.url },
    onOpen: (Int) -> Unit,
) {
    if (media.isEmpty()) return
    if (media.all { it.expired }) {
        MediaUnavailable(modifier)
        return
    }
    val shape = RoundedCornerShape(16.dp)
    val gap = 4.dp
    Box(modifier.fillMaxWidth().clip(shape)) {
        when (media.size) {
            1 -> {
                val m = media[0]
                val ratio = if (m.width != null && m.height != null && m.height > 0) {
                    (m.width.toFloat() / m.height).coerceIn(0.66f, 1.9f)
                } else 16f / 10f
                MediaTile(m, model(m), Modifier.fillMaxWidth().aspectRatio(ratio)) { onOpen(0) }
            }
            2 -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                media.forEachIndexed { i, m -> MediaTile(m, model(m), Modifier.weight(1f).aspectRatio(0.8f)) { onOpen(i) } }
            }
            3 -> Row(Modifier.aspectRatio(1.5f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                MediaTile(media[0], model(media[0]), Modifier.weight(1f).fillMaxSize()) { onOpen(0) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                    MediaTile(media[1], model(media[1]), Modifier.weight(1f).fillMaxWidth()) { onOpen(1) }
                    MediaTile(media[2], model(media[2]), Modifier.weight(1f).fillMaxWidth()) { onOpen(2) }
                }
            }
            else -> Column(Modifier.aspectRatio(1.2f), verticalArrangement = Arrangement.spacedBy(gap)) {
                for (row in 0..1) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (col in 0..1) {
                            val i = row * 2 + col
                            MediaTile(media[i], model(media[i]), Modifier.weight(1f).fillMaxSize()) { onOpen(i) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Long press inside a message bubble (photos, cards, files) is passed to the enclosing message instead of being
 * swallowed: in chats it selects the message (a tap on the bubble opens its menu).
 */
val LocalLongPress = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

/** clickable that also reports a long press to the enclosing message ([LocalLongPress]: select it). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Modifier.tapOrHold(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val hold = LocalLongPress.current
    return this.combinedClickable(enabled = enabled, onClick = onClick, onLongClick = hold)
}

@Composable
private fun MediaTile(m: MediaItem, model: Any?, modifier: Modifier, onClick: () -> Unit) {
    if (m.expired) {
        Box(
            modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.BrokenImage, MEDIA_EXPIRED_TITLE, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        return
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh).tapOrHold(onClick = onClick)) {
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            LoadingIndicator(Modifier.align(Alignment.Center))
        }
        if (m.kind == "video") {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.Center).size(48.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White, modifier = Modifier.padding(10.dp))
            }
        }
        if (m.kind == "gif") {
            Text(
                "GIF",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
@android.annotation.SuppressLint("ModifierParameter") // full-screen states fill by default on purpose
fun LoadingBox(modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier, contentAlignment = Alignment.Center) { LoadingIndicator() }
}

@Composable
@android.annotation.SuppressLint("ModifierParameter") // full-screen states fill by default on purpose
fun MessageBox(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier.fillMaxSize(),
    text: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (text != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction, shapes = ButtonDefaults.shapes()) { Text(action) }
        }
    }
}

@Composable
@android.annotation.SuppressLint("ModifierParameter") // full-screen states fill by default on purpose
fun ErrorBox(message: String, modifier: Modifier = Modifier.fillMaxSize(), onRetry: () -> Unit) =
    MessageBox(Icons.Rounded.ErrorOutline, message, modifier, action = "Retry", onAction = onRetry)

/** Calls [onNearEnd] when the list is scrolled close to its last item. */
@Composable
fun LazyListState.OnNearEnd(buffer: Int = 4, onNearEnd: () -> Unit) {
    val cb by rememberUpdatedState(onNearEnd)
    val near by remember {
        derivedStateOf {
            val last = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            layoutInfo.totalItemsCount > 0 && last >= layoutInfo.totalItemsCount - buffer
        }
    }
    LaunchedEffect(near) { if (near) cb() }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier, shapes = ButtonDefaults.shapes()) { Text(text) }
}

/**
 * Pull-to-refresh used everywhere. The indicator sits below [indicatorTop] (e.g. a top bar) and stays
 * visible for at least a moment so a fast refresh is still noticeable.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RefreshBox(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorTop: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    var hold by remember { mutableStateOf(false) }
    LaunchedEffect(hold) { if (hold) { kotlinx.coroutines.delay(800); hold = false } }
    val shown = refreshing || hold
    val state = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = shown,
        onRefresh = { hold = true; onRefresh() },
        modifier = modifier,
        state = state,
        indicator = {
            androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.LoadingIndicator(
                state = state, isRefreshing = shown,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = indicatorTop),
            )
        },
        content = content,
    )
}

/** Makes non-scrolling content (empty/error states) fill the screen and still accept a pull to refresh. */
@Composable
fun ScrollFill(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize()) {
        val h = maxHeight
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(h), contentAlignment = Alignment.Center) { content() }
        }
    }
}