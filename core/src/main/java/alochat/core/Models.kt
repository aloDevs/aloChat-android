package alochat.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNamingStrategy

object Config {
    const val API = "https://api.techaloxd.fun"
    const val WS = "wss://api.techaloxd.fun/ws"
    const val WEB = "https://xd.techaloxd.fun"
    const val MAX_UPLOAD = 5 * 1024 * 1024
    fun postLink(id: Long) = "$WEB/p/$id"
    fun userLink(handle: String) = "$WEB/u/$handle"
    fun clipLink(id: Long) = "$WEB/v/$id"
    fun chatLink(handle: String) = "$WEB/c/$handle"
    fun inviteLink(code: String) = "$WEB/j/$code"
    const val MAX_CLIP_UPLOAD = 20 * 1024 * 1024
}

val JsonX = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    namingStrategy = JsonNamingStrategy.SnakeCase
}

/** Banner on the home feed, sent from the admin app (one at a time). */
@Serializable
data class Announcement(
    val id: Long, val title: String, val body: String = "", val createdAt: String? = null,
    val startsAt: String? = null, val endsAt: String? = null, val region: String? = null, val scheduled: Boolean = false,
)

/** Features the owner can switch off (GET /flags; missing = on). */
@Serializable
data class Flags(
    val registration: Boolean = true, val posts: Boolean = true, val videos: Boolean = true,
    val stories: Boolean = true, val calls: Boolean = true, val newChats: Boolean = true,
    val streams: Boolean = true,
    val streamChat: Boolean = true,
)

@Serializable
/** [mode]: all | off | only (in [regions]) | except ([regions]). */
data class AdminFlag(val key: String, val label: String = "", val group: String = "", val enabled: Boolean = true, val mode: String = "all", val regions: List<String> = emptyList())

@Serializable
data class MonitorHour(val at: Long, val requests: Int = 0, val clientErrors: Int = 0, val serverErrors: Int = 0, val avgMs: Double = 0.0)

@Serializable
data class MonitorOnline(val at: Long, val online: Int? = null)

@Serializable
data class MonitorError(val at: Long, val method: String = "", val path: String = "", val status: Int = 0)

@Serializable
data class ServerMonitor(
    val cpuPercent: Double? = null, val cores: Int? = null, val load: List<Double> = emptyList(),
    val memTotal: Long? = null, val memAvailable: Long? = null, val swapTotal: Long? = null, val swapFree: Long? = null,
    val apiMemory: Long? = null, val diskTotal: Long? = null, val diskFree: Long? = null, val dbSize: Long? = null,
    val uptime: Long = 0, val requestsDay: Int = 0, val serverErrorsDay: Int = 0, val clientErrorsDay: Int = 0,
    val hours: List<MonitorHour> = emptyList(), val online: List<MonitorOnline> = emptyList(),
    val recentErrors: List<MonitorError> = emptyList(),
)

@Serializable
data class AnnouncementBox(val announcement: Announcement? = null)

@Serializable
data class UserBrief(
    val id: Long,
    val handle: String,
    val displayName: String? = null,
    val avatar: String? = null,
    val verified: Boolean = false,
    val banned: Boolean = false,
    val owner: Boolean = false,
    val publicKey: String? = null,
    val private: Boolean = false,
    val online: Boolean = false,
    val lastSeen: String? = null,
    val region: String? = null,
    /** Set for DM peers: their call privacy lets me call them. */
    val canCall: Boolean = false,
    /** Streaming right now (red ring around the photo). */
    val live: Boolean = false,
)

/** A live stream (OBS -> server -> HLS at [url]). */
@Serializable
data class LiveStream(
    val user: UserBrief,
    val title: String = "",
    val live: Boolean = false,
    val startedAt: String? = null,
    val viewers: Int = 0,
    val url: String = "",
)

/** My stream setup: what goes into OBS. [key] is secret. */
@Serializable
data class StreamSetup(
    val user: UserBrief,
    val title: String = "",
    val live: Boolean = false,
    val startedAt: String? = null,
    val viewers: Int = 0,
    val url: String = "",
    val server: String = "",
    val key: String = "",
    /** Streaming blocked by moderation. */
    val blocked: Boolean = false,
)

@Serializable
data class StreamChatMessage(val id: Long, val user: UserBrief, val text: String, val createdAt: String? = null)

@Serializable
data class WatchState(val live: Boolean = false, val viewers: Int = 0)

@Serializable
data class Profile(
    val id: Long,
    val handle: String,
    val displayName: String? = null,
    val avatar: String? = null,
    val verified: Boolean = false,
    val banned: Boolean = false,
    val owner: Boolean = false,
    val bio: String? = null,
    val banner: String? = null,
    val private: Boolean = false,
    val isFriend: Boolean = false,
    val requested: Boolean = false,
    val blockedByMe: Boolean = false,
    val blockedMe: Boolean = false,
    val hasStory: Boolean = false,
    val storyUnseen: Boolean = false,
    val canView: Boolean = true,
    val canMessage: Boolean = true,
    val canCall: Boolean = false,
    /** Gifts tab hidden by the person's privacy settings. */
    val giftsVisible: Boolean = true,
    /** Reported for many violations (account in read-only mode): warn before following. */
    val flagged: Boolean = false,
    val online: Boolean = false,
    val lastSeen: String? = null,
    val region: String? = null,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val postsCount: Int = 0,
    val isFollowing: Boolean = false,
    val followsYou: Boolean = false,
    val likesPublic: Boolean = false,
    val publicKey: String? = null,
    val createdAt: String? = null,
    val live: Boolean = false,
) {
    fun brief() = UserBrief(id, handle, displayName, avatar, verified, banned, owner, publicKey, live = live)
}

@Serializable
data class BanInfo(val banned: Boolean = false, val appeal: String = "none", val deleteAt: String? = null)

@Serializable
data class Me(
    val id: Long,
    val handle: String,
    val username: String? = null,
    val displayName: String? = null,
    val bio: String? = null,
    val avatar: String? = null,
    val banner: String? = null,
    val verified: Boolean = false,
    val owner: Boolean = false,
    val likesPublic: Boolean = false,
    val private: Boolean = false,
    val dmPolicy: String = "everyone",
    val privacy: PrivacySettings = PrivacySettings(),
    /** Two-step login: a code in the aloChat service chat is needed on new devices. */
    val twofa: Boolean = false,
    /** "chat" (code in the aloChat chat) or "pin" (own 6-digit PIN); null when two-step is off. */
    val twofaMethod: String? = null,
    val strikes: Int = 0,
    val usernameChangeAt: String? = null,
    val usernameInvalid: Boolean = false,
    val balance: Long = 0,
    val createdAt: String? = null,
    val publicKey: String? = null,
    val hasRecovery: Boolean = false,
    val ban: BanInfo = BanInfo(),
    /** Read-only mode (set by aloChat): can view, can't post, message or interact. Null = not restricted. */
    val readonly: ReadOnlyState? = null,
) {
    fun brief() = UserBrief(id, handle, displayName, avatar, verified, false, owner, publicKey)
}

/** [until] null = until aloChat lifts it. */
@Serializable
data class ReadOnlyState(val until: String? = null)

@Serializable
data class MediaItem(
    val id: String,
    val kind: String,
    val url: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val size: Long = 0,
    val expired: Boolean = false,
    /** Original file name for "file" attachments. */
    val name: String? = null,
)

/** Who voted for one poll option. */
@Serializable
data class PollVoters(val option: Int, val users: List<UserBrief> = emptyList())

@Serializable
data class Post(
    val id: Long,
    val author: UserBrief,
    val text: String = "",
    val createdAt: String,
    val editedAt: String? = null,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val shareCount: Int = 0,
    val viewCount: Int = 0,
    val liked: Boolean = false,
    val pinned: Boolean = false,
    val region: String? = null,
    val blocked: Boolean = false,
    val poll: PollInfo? = null,
    val media: List<MediaItem> = emptyList(),
)

@Serializable
data class PollOption(val text: String, val votes: Int = 0)

@Serializable
data class PollInfo(val options: List<PollOption>, val total: Int = 0, val voted: Int? = null)

@Serializable
data class SoundRef(val id: Long, val title: String, val artist: String = "")

@Serializable
data class Sound(
    val id: Long,
    val title: String,
    val artist: String = "",
    val url: String,
    val durationMs: Long = 0,
    val uses: Int = 0,
)

@Serializable
data class Playlist(val id: Long, val name: String, val sounds: List<Sound> = emptyList())

@Serializable
data class Reaction(val userId: Long, val emoji: String, val user: UserBrief? = null)

@Serializable
data class Pinned(val posts: List<Post> = emptyList(), val clips: List<Clip> = emptyList())

@Serializable
data class Clip(
    val id: Long,
    val kind: String,
    val author: UserBrief,
    val caption: String = "",
    val createdAt: String,
    val editedAt: String? = null,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val shareCount: Int = 0,
    val viewCount: Int = 0,
    val liked: Boolean = false,
    val pinned: Boolean = false,
    val region: String? = null,
    val blocked: Boolean = false,
    val sound: SoundRef? = null,
    val media: List<MediaItem> = emptyList(),
)

@Serializable
data class StrikeInfo(
    val id: Long,
    val reason: String = "",
    val summary: String = "",
    val createdAt: String,
    val expiresAt: String,
    val revokedAt: String? = null,
    val active: Boolean = false,
)

@Serializable
data class AccountStatus(
    val active: Int = 0,
    val limit: Int = 8,
    val warningAt: Int = 6,
    val level: String = "good",
    val strikes: List<StrikeInfo> = emptyList(),
)

@Serializable
data class FollowRequestUser(
    val id: Long,
    val handle: String,
    val displayName: String? = null,
    val avatar: String? = null,
    val verified: Boolean = false,
    val requestedAt: String? = null,
) {
    fun brief() = UserBrief(id, handle, displayName, avatar, verified)
}

@Serializable
data class Comment(
    val id: Long,
    val postId: Long? = null,
    val clipId: Long? = null,
    val parentId: Long? = null,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val blocked: Boolean = false,
    val liked: Boolean = false,
    val author: UserBrief,
    val text: String = "",
    val createdAt: String,
    val editedAt: String? = null,
    val media: List<MediaItem> = emptyList(),
)

/** What a comment of mine was left on ("Your activity"). */
@Serializable
data class CommentTarget(val type: String, val id: Long, val text: String = "", val author: UserBrief? = null, val thumb: MediaItem? = null)

@Serializable
data class MyComment(
    val id: Long,
    val text: String = "",
    val createdAt: String,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val parentId: Long? = null,
    val blocked: Boolean = false,
    val media: List<MediaItem> = emptyList(),
    val target: CommentTarget? = null,
)

@Serializable
data class Message(
    val reactions: List<Reaction> = emptyList(),
    val id: Long,
    val conversationId: Long,
    val senderId: Long,
    val body: String,
    val createdAt: String,
    val editedAt: String? = null,
    /** Set while the message waits in the sender's queue (not delivered yet). */
    val scheduledAt: String? = null,
    val media: List<MediaItem> = emptyList(),
)

@Serializable
data class Conversation(
    val id: Long,
    val saved: Boolean = false,
    val pinned: Boolean = false,
    val pinPos: Long = 0,
    val muted: Boolean = false,
    val canMessage: Boolean = true,
    val peer: UserBrief,
    val lastMessage: Message? = null,
    val unread: Int = 0,
    val myRead: Long = 0,
    val peerRead: Long = 0,
    /** Your messages waiting to be sent here. */
    val scheduled: Int = 0,
)

@Serializable
data class AppNotification(
    val id: Long,
    val type: String,
    val actor: UserBrief? = null,
    val postId: Long? = null,
    val clipId: Long? = null,
    val ticketId: Long? = null,
    /** A mention in a group. */
    val chatId: Long? = null,
    val strike: Boolean = false,
    val strikeId: Long? = null,
    val text: String? = null,
    val read: Boolean = false,
    val createdAt: String,
)

@Serializable
data class AdminUser(
    val id: Long,
    val balance: Long = 0,
    val handle: String,
    val username: String? = null,
    val displayName: String? = null,
    val bio: String? = null,
    val avatar: String? = null,
    val banner: String? = null,
    val verified: Boolean = false,
    val banned: Boolean = false,
    val owner: Boolean = false,
    val private: Boolean = false,
    val strikes: Int? = null,
    val region: String? = null,
    val sessions: List<DeviceSession> = emptyList(),
    /** Streaming right now. */
    val live: Boolean = false,
    val streamBlocked: Boolean = false,
    val bannedAt: String? = null,
    val readonly: Boolean = false,
    val readonlyUntil: String? = null,
    val appealRejectedAt: String? = null,
    val deleteAt: String? = null,
    val createdAt: String? = null,
    val postsCount: Int? = null,
)

@Serializable
data class TicketMessage(val id: Long, val staff: Boolean, val text: String, val createdAt: String)

@Serializable
data class Ticket(
    val id: Long,
    val kind: String,
    val subject: String,
    val status: String,
    val noticeId: Long? = null,
    val strikeId: Long? = null,
    val createdAt: String,
    val updatedAt: String,
    val user: AdminUser? = null,
    val messages: List<TicketMessage>? = null,
)

@Serializable
data class SessionInfo(
    val id: Long,
    val device: String,
    val ip: String,
    val createdAt: String,
    val lastSeen: String,
    val current: Boolean,
)

@Serializable
data class Release(
    val app: String,
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val sha256: String,
    val size: Long,
    val changelog: String = "",
    val createdAt: String? = null,
)

@Serializable
data class AuthResult(
    val token: String,
    val me: Me,
    val encKeyPw: String? = null,
    val encKeyRec: String? = null,
    val reactivated: Boolean = false,
)

@Serializable
data class LikeState(val liked: Boolean, val likeCount: Int)

@Serializable
data class Stats(
    val users: Int = 0,
    val banned: Int = 0,
    val posts: Int = 0,
    val comments: Int = 0,
    val mediaBytes: Long = 0,
    val diskTotal: Long = 0,
    val diskFree: Long = 0,
    val openTickets: Int = 0,
    val openReports: Int = 0,
    val online: Int = 0,
)

@Serializable
data class Report(
    val id: Long,
    val targetType: String,
    val targetId: Long,
    val reason: String = "",
    val status: String,
    val createdAt: String,
    val reporter: AdminUser,
    val target: JsonElement? = null,
)

@Serializable
data class AdminPost(
    val id: Long,
    val author: UserBrief,
    val authorAdmin: AdminUser,
    val text: String = "",
    val createdAt: String,
    val editedAt: String? = null,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val blocked: Boolean = false,
    val region: String? = null,
    val media: List<MediaItem> = emptyList(),
)

@Serializable
data class AdminComment(
    val id: Long,
    /** A comment is on a post or on a video (the other one is null). */
    val postId: Long? = null,
    val clipId: Long? = null,
    val author: UserBrief,
    val authorAdmin: AdminUser,
    val text: String = "",
    val createdAt: String,
    val editedAt: String? = null,
    val blocked: Boolean = false,
    val media: List<MediaItem> = emptyList(),
)

@Serializable
data class AdminClip(
    val id: Long,
    val kind: String,
    val author: UserBrief,
    val authorAdmin: AdminUser,
    val caption: String = "",
    val createdAt: String,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val blocked: Boolean = false,
    val region: String? = null,
    val media: List<MediaItem> = emptyList(),
)
@Serializable
data class DeviceSession(
    val device: String = "",
    val model: String? = null,
    val os: String? = null,
    val appVersion: String? = null,
    val timezone: String? = null,
    val ip: String = "",
    val lastSeen: String? = null,
)

@Serializable
data class Story(
    val id: Long,
    val author: UserBrief,
    val createdAt: String,
    val expiresAt: String,
    val viewCount: Int = 0,
    val seen: Boolean = false,
    val liked: Boolean = false,
    val media: List<MediaItem> = emptyList(),
)

@Serializable
data class StoryGroup(val author: UserBrief, val stories: List<Story>, val allSeen: Boolean = false)

@Serializable
data class TagPage(val tag: String, val count: Int = 0, val posts: List<Post> = emptyList(), val clips: List<Clip> = emptyList())

@Serializable
data class StoryViewer(
    val id: Long,
    val handle: String,
    val displayName: String? = null,
    val avatar: String? = null,
    val verified: Boolean = false,
    val viewedAt: String? = null,
    val liked: Boolean = false,
) {
    fun brief() = UserBrief(id, handle, displayName, avatar, verified)
}
@Serializable
data class GiftType(
    val id: Long,
    val name: String,
    val emoji: String,
    val image: String? = null,
    val price: Long,
    val upgradePrice: Long,
    val supply: Int? = null,
    val sold: Int = 0,
    val active: Boolean = true,
)

@Serializable
data class GiftAttr(val name: String, val rarity: Double = 0.0)

@Serializable
data class GiftHistoryItem(val kind: String, val from: UserBrief? = null, val to: UserBrief? = null, val createdAt: String? = null)

@Serializable
data class Gift(
    val id: Long,
    val type: GiftType,
    val number: Int,
    val message: String = "",
    val sender: UserBrief? = null,
    val owner: UserBrief? = null,
    val upgraded: Boolean = false,
    val hidden: Boolean = false,
    /** Pinned to the top of the owner's profile (up to 3). */
    val pinned: Boolean = false,
    val model: GiftAttr? = null,
    val backdrop: GiftAttr? = null,
    val symbol: GiftAttr? = null,
    val createdAt: String? = null,
    val history: List<GiftHistoryItem> = emptyList(),
)

@Serializable
data class WalletTx(val id: Long, val amount: Long, val kind: String, val note: String = "", val createdAt: String? = null)

@Serializable
data class Wallet(val balance: Long = 0, val history: List<WalletTx> = emptyList())
/** Who may: everyone | friends (mutual follows) | nobody. */
@Serializable
data class PrivacySettings(
    val messages: String = "everyone",
    val calls: String = "nobody",
    val seen: String = "everyone",
    val groups: String = "everyone",
    val mentions: String = "everyone",
    val gifts: String = "everyone",
)

/** A message in the "aloChat" service chat (login codes, important notices). */
@Serializable
data class ServiceMessage(val id: Long, val kind: String = "info", val text: String, val createdAt: String? = null, val read: Boolean = false)

@Serializable
data class ServicePage(val messages: List<ServiceMessage> = emptyList(), val unread: Int = 0)

/** A System notice with its appeal state. */
@Serializable
data class NoticeAppeal(val ticketId: Long, val status: String, val outcome: String? = null)

@Serializable
data class NoticeDetail(val notice: AppNotification, val appeal: NoticeAppeal? = null, val canAppeal: Boolean = false)

@Serializable
data class PromoKeyItem(
    val code: String,
    val amount: Long,
    val createdAt: String? = null,
    val redeemedBy: Long? = null,
    val redeemedAt: String? = null,
    val uses: Int = 0,
    val maxUses: Int = 1,
    /** "each": every activation gets [amount]; "split": [amount] is shared, the remainder goes to the first ones. */
    val mode: String = "each",
)

@Serializable
data class EconomyStats(val totalBalance: Long = 0, val gifts: Long = 0, val upgraded: Long = 0, val keysUnused: Long = 0)
@Serializable
data class ShareTarget(
    val id: Long,
    val handle: String,
    val displayName: String? = null,
    val avatar: String? = null,
    val verified: Boolean = false,
    val publicKey: String? = null,
    val friend: Boolean = false,
) {
    fun brief() = UserBrief(id, handle, displayName, avatar, verified)
}
// ---------------- groups & channels ----------------

object ChatRights {
    const val CHANGE_INFO = 1
    const val DELETE_MESSAGES = 2
    const val BAN_USERS = 4
    const val INVITE_USERS = 8
    const val PIN_MESSAGES = 16
    const val POST_MESSAGES = 32
    const val EDIT_MESSAGES = 64
    const val ADD_ADMINS = 128
    const val ALL = 255
}

@Serializable
data class ChatBrief(
    val id: Long,
    val kind: String,
    val title: String,
    val handle: String? = null,
    val public: Boolean = false,
    val avatar: String? = null,
    val memberCount: Int = 0,
    val about: String = "",
    val blocked: Boolean = false,
    /** Badge given by aloChat. */
    val verified: Boolean = false,
) {
    val channel get() = kind == "channel"
}

@Serializable
data class ChatMe(
    val member: Boolean = false,
    val role: String? = null,
    val rights: Int = 0,
    val muted: Boolean = false,
    val pinned: Boolean = false,
    val pinPos: Long = 0,
    val restrictedUntil: String? = null,
    val requested: Boolean = false,
    val banned: Boolean = false,
) {
    fun can(right: Int) = rights and right != 0
    val admin get() = role == "owner" || role == "admin"
    /** Only the chat's own owner deletes it in the app (aloChat moderation lives in the admin app). */
    val canDelete get() = role == "owner"
}

@Serializable
data class ChatInfo(
    val id: Long,
    val kind: String,
    val title: String,
    val handle: String? = null,
    val public: Boolean = false,
    val avatar: String? = null,
    val memberCount: Int = 0,
    val about: String = "",
    val blocked: Boolean = false,
    val verified: Boolean = false,
    val ownerId: Long = 0,
    val slowMode: Int = 0,
    val signatures: Boolean = false,
    val linked: ChatBrief? = null,
    val me: ChatMe = ChatMe(),
    val unread: Int = 0,
    val lastMessage: ChatMsg? = null,
    val pinnedMessage: ChatMsg? = null,
    val approval: Boolean = false,
    /** Scheduled posts in the queue (only for those who can schedule). */
    val scheduled: Int = 0,
) {
    val channel get() = kind == "channel"
    fun brief() = ChatBrief(id, kind, title, handle, public, avatar, memberCount, about, blocked, verified)
}

@Serializable
data class ChatReply(val id: Long, val name: String = "", val text: String = "")

@Serializable
data class ChatFwd(val userId: Long? = null, val chatId: Long? = null, val name: String = "", val messageId: Long? = null)

@Serializable
data class ChatShare(val type: String, val id: Long)

@Serializable
data class ChatPollOption(val text: String, val votes: Int = 0)

@Serializable
data class ChatPoll(
    val question: String,
    val multiple: Boolean = false,
    val options: List<ChatPollOption> = emptyList(),
    val voters: Int = 0,
    val voted: List<Int> = emptyList(),
)

@Serializable
data class ChatMirror(val chat: ChatBrief, val message: ChatMsg)

@Serializable
data class ChatMsg(
    val id: Long,
    val chatId: Long,
    val sender: UserBrief? = null,
    val senderId: Long? = null,
    val text: String = "",
    val createdAt: String,
    val editedAt: String? = null,
    val scheduledAt: String? = null,
    val reply: ChatReply? = null,
    val threadId: Long? = null,
    val fwd: ChatFwd? = null,
    val share: ChatShare? = null,
    val poll: ChatPoll? = null,
    val voice: Boolean = false,
    /** Round video message (the single video in media). */
    val round: Boolean = false,
    val voiceMs: Long? = null,
    val wave: List<Int>? = null,
    val signature: String? = null,
    val views: Int = 0,
    val commentCount: Int = 0,
    val mirror: ChatMirror? = null,
    val media: List<MediaItem> = emptyList(),
    val reactions: List<Reaction> = emptyList(),
    val mine: Boolean = false,
)

@Serializable
data class ChatMemberInfo(val user: UserBrief, val role: String = "member", val rights: Int = 0, val joinedAt: String? = null, val restrictedUntil: String? = null)

@Serializable
data class ChatInviteInfo(
    val code: String,
    val approval: Boolean = false,
    val uses: Int = 0,
    val usageLimit: Int? = null,
    val expiresAt: String? = null,
    val revoked: Boolean = false,
    val createdAt: String? = null,
)

@Serializable
data class ChatUserEntry(val user: UserBrief, val createdAt: String? = null)

@Serializable
data class CommentsPage(
    val post: ChatMsg,
    val channel: ChatBrief,
    val groupId: Long? = null,
    val rootId: Long? = null,
    val messages: List<ChatMsg> = emptyList(),
)

@Serializable
data class InviteJoin(val joined: Boolean = false, val requested: Boolean = false, val chat: ChatInfo? = null)