package alochat.app

import alochat.core.ui.LocalSnack
import alochat.core.ui.act

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import alochat.core.ApiException
import alochat.core.Comment
import alochat.core.JsonX
import alochat.core.LikeState
import alochat.core.Ok
import alochat.core.Post
import alochat.core.json
import alochat.core.relativeTime
import alochat.core.type
import alochat.core.ui.Avatar
import alochat.core.ui.ErrorBox
import alochat.core.ui.ExpandableText
import alochat.core.ui.Handle
import alochat.core.ui.LoadingBox
import alochat.core.ui.MediaGrid
import alochat.core.ui.MediaViewer
import alochat.core.ui.MessageBox
import alochat.core.ui.UserName
import alochat.core.ui.ViewerItem

class PostVm(private val app: AloApp, val postId: Long) : ViewModel() {
    var post by mutableStateOf<Post?>(null)
    var error by mutableStateOf<String?>(null)
    var gone by mutableStateOf(false)
    val comments = mutableStateListOf<Comment>()
    var commentsLoaded by mutableStateOf(false)
    var refreshing by mutableStateOf(false)

    init {
        load()
        viewModelScope.launch { app.realtime.events.collect { handle(it) } }
    }

    fun load(pull: Boolean = false) {
        refreshing = pull
        viewModelScope.launch {
            try {
                post = app.api.get("/posts/$postId")
                error = null
                val first: List<Comment> = app.api.get("/posts/$postId/comments")
                comments.clear()
                comments.addAll(first)
                commentsLoaded = true
                // fetch the rest in pages of 50
                var last = first
                while (last.size == 50) {
                    last = app.api.get("/posts/$postId/comments?after=${last.last().id}")
                    comments.addAll(last)
                }
            } catch (e: ApiException) {
                if (e.code == 404) gone = true else error = e.message
            } finally {
                refreshing = false
            }
        }
    }

    private fun handle(ev: JsonObject) {
        val p = post ?: return
        when (ev.type) {
            "post.update" -> if (ev.long("post_id") == postId) post = p.copy(text = ev.str("text") ?: p.text, editedAt = ev.str("edited_at"))
            "post.delete" -> if (ev.long("post_id") == postId) gone = true
            "post.likes" -> if (ev.long("post_id") == postId) post = p.copy(likeCount = ev.int("like_count"))
            "comment.new" -> if (ev["post_id"].toString() == postId.toString()) {
                val c = JsonX.decodeFromJsonElement(Comment.serializer(), ev["comment"]!!)
                if (comments.none { it.id == c.id }) comments.add(c)
                post = p.copy(commentCount = ev.int("comment_count"))
            }
            "comment.likes" -> {
                val i = comments.indexOfFirst { it.id == ev.long("comment_id") }
                if (i >= 0) comments[i] = comments[i].copy(likeCount = ev.int("like_count"))
            }
            "comment.update" -> if (ev["post_id"].toString() == postId.toString()) {
                val i = comments.indexOfFirst { it.id == ev.long("comment_id") }
                if (i >= 0) comments[i] = comments[i].copy(text = ev.str("text") ?: "", editedAt = ev.str("edited_at"))
            }
            "comment.delete" -> if (ev["post_id"].toString() == postId.toString()) {
                comments.removeAll { it.id == ev.long("comment_id") }
                post = p.copy(commentCount = ev.int("comment_count"))
            }
            "user.banned", "user.gone" -> {
                val uid = ev.long("user_id")
                if (p.author.id == uid) gone = true
                comments.removeAll { it.author.id == uid }
            }
        }
    }

    fun toggleLike() {
        val p = post ?: return
        val liked = !p.liked
        post = p.copy(liked = liked, likeCount = p.likeCount + if (liked) 1 else -1)
        viewModelScope.launch {
            runCatching {
                if (liked) app.api.post<LikeState>("/posts/$postId/like") else app.api.delete<LikeState>("/posts/$postId/like")
            }.onSuccess { s -> post = post?.copy(liked = s.liked, likeCount = s.likeCount) }
                .onFailure { post = p }
        }
    }

    fun addComment(c: Comment) {
        if (comments.none { it.id == c.id }) comments.add(c)
        c.parentId?.let { pid ->
            val i = comments.indexOfFirst { it.id == pid }
            if (i >= 0) comments[i] = comments[i].copy(replyCount = comments[i].replyCount + 1)
        }
    }

    fun toggleCommentLike(c: Comment) {
        val liked = !c.liked
        val i = comments.indexOfFirst { it.id == c.id }
        if (i >= 0) comments[i] = c.copy(liked = liked, likeCount = c.likeCount + if (liked) 1 else -1)
        viewModelScope.launch {
            runCatching {
                if (liked) app.api.post<LikeState>("/comments/${c.id}/like") else app.api.delete<LikeState>("/comments/${c.id}/like")
            }
        }
    }

    /** Top-level comments, each followed by its replies. */
    fun threaded(): List<Comment> {
        val replies = comments.filter { it.parentId != null }.groupBy { it.parentId }
        return comments.filter { it.parentId == null }.flatMap { listOf(it) + replies[it.id].orEmpty() }
    }
}

@Composable
fun PostScreen(postId: Long, nav: Nav) {
    val app = LocalContext.current.xd
    val vm: PostVm = viewModel(key = "post-$postId") { PostVm(app, postId) }
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val att = rememberAttachments(snack)
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    val text = field.text
    var sending by remember { mutableStateOf(false) }
    var replyTo by remember { mutableStateOf<Comment?>(null) }

    Scaffold(
        topBar = { BackTopBar("Post", nav::back) },
        bottomBar = {
            if (vm.post != null && !vm.gone) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.navigationBarsPadding().imePadding()) {
                        replyTo?.let { r ->
                            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Replying to @${r.author.handle}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                IconButton(onClick = { replyTo = null }) { Icon(Icons.Rounded.Close, "Cancel") }
                            }
                        }
                        AttachmentStrip(att, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
                        FormatBar(field, { field = it })
                        MentionSuggestions(field, { q -> searchPeople(app, q) }) { field = it }
                        Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = att.launch, enabled = !att.full && !sending) {
                                Icon(Icons.Rounded.AddPhotoAlternate, "Add media")
                            }
                            TextField(
                                value = field,
                                onValueChange = { if (it.text.length <= alochat.core.Limits.COMMENT) field = it },
                                placeholder = { Text(localized(alochat.app.R.string.add_a_comment)) },
                                maxLines = 5,
                                shape = RoundedCornerShape(24.dp),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                colors = TextFieldDefaults.colors(
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(4.dp))
                            FilledIconButton(
                                onClick = {
                                    sending = true
                                    scope.act(snack) {
                                        try {
                                            val ids = uploadPlain(app, att.items.toList())
                                            val c: Comment = app.api.post(
                                                "/posts/$postId/comments",
                                                json("text" to text, "media_ids" to ids, "parent_id" to replyTo?.id),
                                            )
                                            vm.addComment(c)
                                            replyTo = null
                                            field = androidx.compose.ui.text.input.TextFieldValue("")
                                            att.clear()
                                        } finally {
                                            sending = false
                                        }
                                    }
                                },
                                enabled = !sending && (text.isNotBlank() || att.items.isNotEmpty()),
                            ) {
                                if (sending) LoadingIndicator(Modifier.size(20.dp))
                                else Icon(Icons.AutoMirrored.Rounded.Send, "Send")
                            }
                        }
                    }
                }
            }
        },
    ) { pad ->
        val post = vm.post
        when {
            vm.gone -> MessageBox(Icons.Rounded.SearchOff, "Post not available", Modifier.fillMaxSize().padding(pad))
            vm.error != null && post == null -> ErrorBox(vm.error!!, Modifier.fillMaxSize().padding(pad)) { vm.load() }
            post == null -> LoadingBox(Modifier.fillMaxSize().padding(pad))
            else -> alochat.core.ui.RefreshBox(vm.refreshing, { vm.load(pull = true) }, indicatorTop = pad.calculateTopPadding()) {
              LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 16.dp)) {
                item(key = "post") {
                    PostCard(
                        post = post,
                        onOpen = null,
                        onAuthor = { nav.profile(post.author.id) },
                        onOpenUser = nav::profile,
                        onLike = vm::toggleLike,
                        onEdited = { vm.post = it },
                        onDeleted = { nav.back() },
                        expanded = true,
                        onVote = { i ->
                            scope.act(snack) {
                                vm.post = if (post.poll?.voted == i) app.api.delete("/posts/$postId/vote")
                                else app.api.post("/posts/$postId/vote", json("option" to i))
                            }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
                if (vm.commentsLoaded && vm.comments.isEmpty()) {
                    item { MessageBox(Icons.Outlined.ChatBubbleOutline, "No comments yet", Modifier.fillMaxWidth().padding(top = 24.dp)) }
                }
                items(vm.threaded(), key = { "c${it.id}" }) { c ->
                    CommentItem(c, postAuthorId = post.author.id, nav = nav, onReply = { replyTo = c }, onLike = { vm.toggleCommentLike(c) })
                }
              }
            }
        }
    }
}

@Composable
fun CommentItem(c: Comment, postAuthorId: Long, nav: Nav, onReply: () -> Unit, onLike: () -> Unit) {
    val app = LocalContext.current.xd
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val meId = currentMe()?.id
    val mine = c.author.id == meId
    val canDelete = mine || postAuthorId == meId
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<Int?>(null) }

    Row(Modifier.fillMaxWidth().padding(start = if (c.parentId != null) 60.dp else 16.dp, end = 4.dp, top = 12.dp)) {
        Avatar(c.author.avatar, if (c.parentId != null) 28.dp else 36.dp, onClick = { nav.profile(c.author.id) })
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            UserName(c.author)
            Row {
                Handle(c.author.handle, Modifier.weight(1f, fill = false))
                Text(
                    " · ${relativeTime(c.createdAt)}${if (c.editedAt != null) " · edited" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (c.text.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                ExpandableText(c.text, collapsedLines = alochat.core.ui.Collapse.COMMENT)
            }
            if (c.media.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                MediaGrid(c.media, onOpen = { viewer = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Reply",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onReply).padding(vertical = 6.dp, horizontal = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onLike, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (c.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Like",
                        tint = if (c.liked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (c.likeCount > 0) Text("${c.likeCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, "More", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (c.text.isNotEmpty()) MenuItem("Copy text", Icons.Rounded.ContentCopy) { menu = false; ctx.copyText(c.text) }
                if (mine) MenuItem("Edit", Icons.Rounded.Edit) { menu = false; editing = true }
                if (canDelete) MenuItem("Delete", Icons.Rounded.Delete) { menu = false; deleting = true }
                if (!mine) MenuItem("Report", Icons.Rounded.Flag) { menu = false; reporting = true }
            }
        }
    }
    if (editing) {
        TextInputDialog(localized(alochat.app.R.string.edit_comment), c.text, maxLength = alochat.core.Limits.COMMENT, allowEmpty = c.media.isNotEmpty(), onConfirm = { t ->
            scope.act(snack) { app.api.patch<Comment>("/comments/${c.id}", json("text" to t)) }
        }, onDismiss = { editing = false })
    }
    if (deleting) {
        ConfirmDialog("Delete comment?", null, "Delete", onConfirm = {
            scope.act(snack) { app.api.delete<Ok>("/comments/${c.id}") }
        }, onDismiss = { deleting = false })
    }
    if (reporting) {
        ReportDialog(onReport = { r ->
            scope.act(snack) {
                app.api.post<Ok>("/reports", json("target_type" to "comment", "target_id" to c.id, "reason" to r))
                snack.showSnackbar(localized(alochat.app.R.string.reported))
            }
        }, onDismiss = { reporting = false })
    }
    viewer?.let { start -> MediaViewer(c.media.map { ViewerItem(it.url, it.kind == "video", c.author.handle) }, start) { viewer = null } }
}

@Suppress("unused")
@Composable
private fun KeepAlive(onDispose: () -> Unit) = DisposableEffect(Unit) { onDispose { onDispose() } }
