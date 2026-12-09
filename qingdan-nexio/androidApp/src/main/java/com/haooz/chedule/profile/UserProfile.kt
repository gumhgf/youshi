// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.data.storage.getStringOrNull
import com.haooz.chedule.ui.activities.main.TodayAvatarBridge
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.nexioui.theme.NexioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** 预置头像标记前缀：`avatarPath = "preset:<id>"` 时按内置图形渲染。 */
const val AVATAR_PRESET_PREFIX = "preset:"

/** 头像最长边（px）：写入磁盘前压缩到这个尺寸以内。 */
private const val MAX_AVATAR_EDGE = 512

/** 预置头像：一个底色 + 一个前景几何图形（不引图片资源，Canvas 现画）。 */
data class AvatarPreset(
    val id: String,
    val background: Color,
    val foreground: Color,
)

/** 6 个内置头像（色块 + 几何图形）。顺序即编辑器里的网格顺序。 */
val UserAvatarPresets: List<AvatarPreset> = listOf(
    AvatarPreset("mint", Color(0xFF34C759), Color.White),
    AvatarPreset("sunset", Color(0xFFFF9F0A), Color.White),
    AvatarPreset("ocean", Color(0xFF007AFF), Color.White),
    AvatarPreset("grape", Color(0xFFAF52DE), Color.White),
    AvatarPreset("lime", Color(0xFF30D158), Color.White),
    AvatarPreset("ink", Color(0xFF3A3A3C), Color.White),
)

/**
 * 本机用户资料（昵称 + 头像），进程内可观察。
 *
 * 存储口径：本项目的「SharedPreferences」自 0.4 起已收口到 [AppStorage] 的
 * SQLite 键值库（见 `SqliteStorage`），所以这里落到 **`app_preferences`**
 * 命名空间（键 `profile_nickname` / `profile_avatar`）而不是裸
 * `getSharedPreferences("user_profile")` —— 这样昵称天然进入既有备份白名单。
 *
 * 头像文件本身不在备份包里（备份只带键值 + 课表/清单附件），恢复后若原文件
 * 不在本机，[load] 会把头像标记归一为 null，即降级为默认头像。
 */
object UserProfile {

    /** 复用既有白名单命名空间，昵称随设置一起备份。 */
    private const val PREFS = "app_preferences"
    private const val KEY_NICKNAME = "profile_nickname"
    private const val KEY_AVATAR = "profile_avatar"

    private const val DEFAULT_NICKNAME = "亦尔"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var loaded = false

    @Volatile
    private var appContext: Context? = null

    /** 昵称（默认「亦尔」）。 */
    var nickname: String by mutableStateOf(DEFAULT_NICKNAME)
        private set

    /** null = 默认头像；`preset:<id>` = 预置头像；其它 = 本地头像文件的绝对路径。 */
    var avatarPath: String? by mutableStateOf<String?>(null)
        private set

    /** 当前本地头像解码后的位图（预置/默认头像时为 null）。 */
    var avatarBitmap: ImageBitmap? by mutableStateOf<ImageBitmap?>(null)
        private set

    /**
     * 首次使用处调用：读回昵称与头像标记，并在 IO 线程解码本地头像。
     * 幂等，可重复调用。
     */
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        appContext = context.applicationContext
        val store = runCatching { AppStorage.store(PREFS) }.getOrNull()
        if (store != null) {
            val savedNick = store.getStringOrNull(KEY_NICKNAME)?.trim().orEmpty()
            nickname = savedNick.ifEmpty { DEFAULT_NICKNAME }
            val rawAvatar = store.getStringOrNull(KEY_AVATAR)
            val normalized = normalizeAvatar(rawAvatar)
            avatarPath = normalized
            // 文件丢了（换机恢复 / 清理数据）就把标记也清掉，避免残留幽灵路径。
            if (rawAvatar != null && normalized == null) {
                runCatching { store.edit { remove(KEY_AVATAR) } }
            }
        }
        syncBridge()
        refreshBitmap()
    }

    /** 改昵称：立即生效并落盘。 */
    @Suppress("UNUSED_PARAMETER")
    fun setNickname(context: Context, s: String) {
        val value = s.trim().ifEmpty { DEFAULT_NICKNAME }
        nickname = value
        runCatching {
            AppStorage.store(PREFS).edit { putString(KEY_NICKNAME, value) }
        }
    }

    /** 选中预置头像：立即生效并落盘，顺带删掉旧的本地头像文件。 */
    @Suppress("UNUSED_PARAMETER")
    fun setAvatarPreset(context: Context, id: String) {
        if (UserAvatarPresets.none { it.id == id }) return
        deleteCurrentAvatarFile()
        avatarPath = AVATAR_PRESET_PREFIX + id
        avatarBitmap = null
        persistAvatar()
        syncBridge()
    }

    /** 清空为默认头像。 */
    @Suppress("UNUSED_PARAMETER")
    fun clearAvatar(context: Context) {
        deleteCurrentAvatarFile()
        avatarPath = null
        avatarBitmap = null
        persistAvatar()
        syncBridge()
    }

    /**
     * 从相册选图：复制到 `filesDir/profile/avatar_<ts>.jpg`，
     * 最长边压到 ≤512px、JPEG 质量 85，成功后再删旧文件。
     */
    suspend fun setAvatarFromUri(context: Context, uri: Uri) {
        val newFile = withContext(Dispatchers.IO) {
            val bitmap = decodeUriSampled(context, uri, MAX_AVATAR_EDGE)
                ?: error("头像解码失败")
            val dir = File(context.filesDir, "profile").apply { mkdirs() }
            val file = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            bitmap.recycle()
            file
        }
        // 先删旧文件再改状态，避免出现「旧路径已被删但 avatarPath 仍指向它」的中间态。
        val old = avatarPath
        avatarPath = newFile.absolutePath
        avatarBitmap = withContext(Dispatchers.IO) {
            runCatching { decodeFileSampled(newFile.absolutePath, MAX_AVATAR_EDGE) }.getOrNull()
        }?.asImageBitmap()
        if (old != null && !old.startsWith(AVATAR_PRESET_PREFIX) && old != newFile.absolutePath) {
            runCatching { File(old).delete() }
        }
        persistAvatar()
        syncBridge()
    }

    /** 编辑器预览用：把相册 Uri 解码成位图（不落盘、不压缩存储）。 */
    suspend fun loadAvatarPreview(context: Context, uri: Uri): ImageBitmap? =
        withContext(Dispatchers.IO) {
            runCatching { decodeUriSampled(context, uri, MAX_AVATAR_EDGE) }.getOrNull()
                ?.asImageBitmap()
        }

    private fun normalizeAvatar(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        if (raw.startsWith(AVATAR_PRESET_PREFIX)) {
            val id = raw.removePrefix(AVATAR_PRESET_PREFIX)
            return if (UserAvatarPresets.any { it.id == id }) raw else null
        }
        return if (File(raw).exists()) raw else null
    }

    private fun persistAvatar() {
        runCatching {
            AppStorage.store(PREFS).edit {
                val p = avatarPath
                if (p == null) remove(KEY_AVATAR) else putString(KEY_AVATAR, p)
            }
        }
    }

    private fun deleteCurrentAvatarFile() {
        val old = avatarPath ?: return
        if (!old.startsWith(AVATAR_PRESET_PREFIX)) {
            runCatching { File(old).delete() }
        }
    }

    private fun refreshBitmap() {
        val path = avatarPath
        if (path == null || path.startsWith(AVATAR_PRESET_PREFIX)) {
            avatarBitmap = null
            return
        }
        ioScope.launch {
            val bitmap = runCatching { decodeFileSampled(path, MAX_AVATAR_EDGE) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (avatarPath == path) avatarBitmap = bitmap?.asImageBitmap()
            }
        }
    }

    /** 把渲染器注入 ui-shared 顶栏：有无自定义头像决定顶栏是否换掉固定图标。 */
    private fun syncBridge() {
        val renderer: (@Composable (Dp, Modifier) -> Unit)? =
            if (avatarPath != null) {
                { size, modifier -> UserAvatar(size, modifier) }
            } else {
                null
            }
        TodayAvatarBridge.renderer.value = renderer
    }

    // ── 解码 ──────────────────────────────────────────────

    private fun decodeFileSampled(path: String, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(w, h, maxEdge)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun decodeUriSampled(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(w, h, maxEdge)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        bitmap = scaleDown(bitmap, maxEdge)
        bitmap = applyExifRotation(context, uri, bitmap)
        return bitmap
    }

    /** 2 的幂采样：先粗降到约 maxEdge 量级，解码后再按需精确缩放。 */
    private fun sampleSizeFor(w: Int, h: Int, maxEdge: Int): Int {
        var sample = 1
        while (maxOf(w, h) / sample > maxEdge * 2) sample *= 2
        return sample
    }

    private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val scale = maxEdge.toFloat() / longest
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled != bitmap) bitmap.recycle()
        return scaled
    }

    /** 相册图常带 EXIF 方向，不校正会横躺；用系统 ExifInterface，不引额外依赖。 */
    private fun applyExifRotation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }
}

/** 三处入口共用的统一头像渲染（含默认占位、预置图形、本地位图）。 */
@Composable
fun UserAvatar(size: Dp, modifier: Modifier = Modifier) {
    UserAvatarImpl(
        size = size,
        modifier = modifier,
        path = UserProfile.avatarPath,
        bitmap = UserProfile.avatarBitmap,
        nickname = UserProfile.nickname,
    )
}

/** 编辑器内的草稿预览：与 [UserAvatar] 同一套绘制，只是数据源换成草稿。 */
@Composable
internal fun UserAvatarPreview(
    size: Dp,
    modifier: Modifier = Modifier,
    path: String?,
    bitmap: ImageBitmap?,
    nickname: String,
) {
    UserAvatarImpl(size, modifier, path, bitmap, nickname)
}

@Composable
private fun UserAvatarImpl(
    size: Dp,
    modifier: Modifier,
    path: String?,
    bitmap: ImageBitmap?,
    nickname: String,
) {
    val scheme = NexioTheme.colorScheme
    val preset = path?.takeIf { it.startsWith(AVATAR_PRESET_PREFIX) }
        ?.removePrefix(AVATAR_PRESET_PREFIX)
        ?.let { id -> UserAvatarPresets.firstOrNull { it.id == id } }
    val background = preset?.background ?: scheme.primary
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        when {
            preset != null -> PresetAvatarArt(preset)
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = "头像",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            else -> Text(
                text = nickname.trim().take(1).ifEmpty { "亦" },
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
                color = scheme.onPrimary,
            )
        }
    }
}

@Composable
private fun PresetAvatarArt(preset: AvatarPreset) {
    Canvas(Modifier.fillMaxSize()) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val unit = minOf(w, h)
        val fg = preset.foreground
        when (preset.id) {
            "mint" -> drawCircle(fg, radius = unit * 0.18f, center = Offset(cx, cy))
            "sunset" -> drawCircle(
                fg,
                radius = unit * 0.16f,
                center = Offset(cx, cy),
                style = Stroke(width = unit * 0.075f),
            )
            "ocean" -> drawPath(
                Path().apply {
                    moveTo(cx, cy - unit * 0.22f)
                    lineTo(cx + unit * 0.24f, cy + unit * 0.18f)
                    lineTo(cx - unit * 0.24f, cy + unit * 0.18f)
                    close()
                },
                fg,
            )
            "grape" -> drawPath(
                Path().apply {
                    moveTo(cx, cy - unit * 0.26f)
                    lineTo(cx + unit * 0.26f, cy)
                    lineTo(cx, cy + unit * 0.26f)
                    lineTo(cx - unit * 0.26f, cy)
                    close()
                },
                fg,
            )
            "lime" -> {
                drawCircle(fg, radius = unit * 0.10f, center = Offset(cx - unit * 0.14f, cy))
                drawCircle(fg, radius = unit * 0.10f, center = Offset(cx + unit * 0.14f, cy))
            }
            else -> {
                drawRect(
                    fg,
                    topLeft = Offset(cx - unit * 0.22f, cy - unit * 0.16f),
                    size = androidx.compose.ui.geometry.Size(unit * 0.44f, unit * 0.11f),
                )
                drawRect(
                    fg,
                    topLeft = Offset(cx - unit * 0.22f, cy + unit * 0.05f),
                    size = androidx.compose.ui.geometry.Size(unit * 0.44f, unit * 0.11f),
                )
            }
        }
    }
}
