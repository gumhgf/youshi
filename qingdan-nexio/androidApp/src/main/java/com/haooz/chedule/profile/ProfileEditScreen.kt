// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.data.platform.showToast
import com.haooz.chedule.qingdan.QingdanWidthLimited
import com.haooz.chedule.qingdan.qingdanDocPadding
import com.haooz.chedule.qingdan.qingdanDocScroll
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.theme.NexioTheme
import kotlinx.coroutines.launch

/**
 * 编辑资料页：昵称输入 + 预置头像网格 + 从相册选择。
 *
 * 草稿态：选预置头像/相册图只改本地预览，点「保存」才提交到 [UserProfile]
 * 并立即生效（无需重启）；「取消」直接返回，不写入任何东西。
 */
@Composable
fun ProfileEditScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scheme = NexioTheme.colorScheme
    val scope = rememberCoroutineScope()

    // 首次使用处加载：进入本页即保证资料已就绪（幂等）。
    LaunchedEffect(Unit) { UserProfile.load(context) }

    var draftNickname by remember { mutableStateOf(UserProfile.nickname) }
    var draftAvatarKey by remember { mutableStateOf(UserProfile.avatarPath) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var decoding by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        decoding = true
        scope.launch {
            val image = UserProfile.loadAvatarPreview(context, uri)
            decoding = false
            if (image == null) {
                showToast("图片解析失败，请换一张")
            } else {
                pickedUri = uri
                pickedBitmap = image
                // 相册图优先于预置头像；保存时统一落盘。
                draftAvatarKey = null
            }
        }
    }

    val previewPath = if (pickedUri == null) draftAvatarKey else null
    val previewBitmap = when {
        pickedUri != null -> pickedBitmap
        draftAvatarKey == UserProfile.avatarPath -> UserProfile.avatarBitmap
        else -> null
    }

    fun commit() {
        if (saving || draftNickname.isBlank()) return
        saving = true
        scope.launch {
            runCatching {
                UserProfile.setNickname(context, draftNickname)
                val picked = pickedUri
                if (picked != null) {
                    UserProfile.setAvatarFromUri(context, picked)
                } else {
                    val key = draftAvatarKey
                    if (key != null && key.startsWith(AVATAR_PRESET_PREFIX) &&
                        key != UserProfile.avatarPath
                    ) {
                        UserProfile.setAvatarPreset(context, key.removePrefix(AVATAR_PRESET_PREFIX))
                    }
                }
            }.onFailure {
                showToast("保存失败，请重试")
            }
            saving = false
            onBack()
        }
    }

    DocumentPageScaffold(title = "编辑资料", onBack = onBack) { scrollBehavior, _ ->
        QingdanWidthLimited {
            LazyColumn(
                Modifier.fillMaxSize().qingdanDocScroll(scrollBehavior),
                contentPadding = qingdanDocPadding(hasSmallTitle = true),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // ── 预览 ──────────────────────────────────────────
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatarPreview(
                            size = 72.dp,
                            path = previewPath,
                            bitmap = previewBitmap,
                            nickname = draftNickname,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("头像预览", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                            Text(
                                "选一个内置头像，或从相册挑一张",
                                fontSize = 12.sp,
                                color = scheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }

                // ── 昵称 ──────────────────────────────────────────
                item {
                    SectionCard {
                        Text("昵称", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(scheme.surface)
                                .border(1.dp, scheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        ) {
                            BasicTextField(
                                value = draftNickname,
                                onValueChange = { draftNickname = it.take(24) },
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 15.sp, color = scheme.onSurface),
                                cursorBrush = SolidColor(scheme.primary),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    if (draftNickname.isEmpty()) {
                                        Text(
                                            "输入昵称",
                                            fontSize = 15.sp,
                                            color = scheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    inner()
                                },
                            )
                        }
                    }
                }

                // ── 预置头像 ──────────────────────────────────────
                item {
                    SectionCard {
                        Text("内置头像", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                        Spacer(Modifier.height(12.dp))
                        UserAvatarPresets.chunked(3).forEachIndexed { index, row ->
                            if (index > 0) Spacer(Modifier.height(14.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                row.forEach { preset ->
                                    val key = AVATAR_PRESET_PREFIX + preset.id
                                    val selected = pickedUri == null && draftAvatarKey == key
                                    Box(
                                        Modifier
                                            .size(58.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (selected) {
                                                    Modifier.border(3.dp, scheme.primary, CircleShape)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .clickable {
                                                pickedUri = null
                                                pickedBitmap = null
                                                draftAvatarKey = key
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        UserAvatarPreview(
                                            size = 50.dp,
                                            path = key,
                                            bitmap = null,
                                            nickname = draftNickname,
                                        )
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.size(58.dp)) }
                            }
                        }
                    }
                }

                // ── 相册 ──────────────────────────────────────────
                item {
                    SectionCard {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("从相册选择", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                                Text(
                                    if (decoding) "正在处理图片…" else "自动裁剪为方形头像，最长边不超过 512px",
                                    fontSize = 12.sp,
                                    color = scheme.onSurfaceVariantSummary,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            PillButton(
                                label = if (decoding) "处理中" else "选择图片",
                                filled = false,
                                enabled = !decoding && !saving,
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                            )
                        }
                    }
                }

                // ── 保存 / 取消 ───────────────────────────────────
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PillButton(
                            label = "取消",
                            filled = false,
                            enabled = !saving,
                            modifier = Modifier.weight(1f),
                            onClick = onBack,
                        )
                        PillButton(
                            label = if (saving) "保存中…" else "保存",
                            filled = true,
                            enabled = !saving && draftNickname.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            onClick = { commit() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val scheme = NexioTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun PillButton(
    label: String,
    filled: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    val background = when {
        !enabled -> scheme.surfaceContainer
        filled -> scheme.primary
        else -> scheme.surfaceContainerHigh
    }
    val textColor = when {
        !enabled -> scheme.onSurfaceVariantSummary
        filled -> scheme.onPrimary
        else -> scheme.onSurface
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = textColor)
    }
}
