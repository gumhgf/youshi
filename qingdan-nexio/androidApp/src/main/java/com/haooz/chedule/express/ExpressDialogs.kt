// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.miuix.Text

/**
 * 手动添加 / 粘贴解析对话框（0.8.0）。
 *
 * 与电费页同款写法：`Dialog { Card { … } }`（不是 material3 AlertDialog），
 * 保证圆角、底色、按钮风格与 App 其它弹窗一致。
 *
 * 两个入口共用：
 * - **粘贴解析**：任意文本丢给 [SmsPickupParser]，命中则预填（码/公司/驿站可改）；
 * - **手动添加**：直接填。
 */
@Composable
fun ExpressAddDialog(
    onDismiss: () -> Unit,
    onConfirm: (code: String, carrier: String, station: String, note: String) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    var raw by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var carrier by remember { mutableStateOf("") }
    var station by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var parsedOnce by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.defaultColors(),
            insideMargin = PaddingValues(20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "添加取件码",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                )
                Text(
                    text = "可以直接粘贴整条短信自动提取，也可以手填。",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant,
                )
                TextField(
                    value = raw,
                    onValueChange = { raw = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "粘贴短信内容（可选）",
                    maxLines = 3,
                )
                Text(
                    text = "从粘贴内容提取",
                    fontSize = 13.sp,
                    color = scheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val r = SmsPickupParser.parse(raw, System.currentTimeMillis())
                            if (r != null) {
                                code = r.code
                                if (carrier.isBlank()) carrier = r.carrier
                                if (station.isBlank()) station = r.station
                            }
                            parsedOnce = true
                        }
                        .padding(vertical = 2.dp),
                )
                if (parsedOnce) {
                    Text(
                        text = if (code.isBlank()) "没提取到取件码，请手动填写" else "已填入 $code",
                        fontSize = 11.sp,
                        color = if (code.isBlank()) scheme.error else scheme.onSurfaceVariant,
                    )
                }
                TextField(
                    value = code,
                    onValueChange = { code = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "取件码（必填）",
                    singleLine = true,
                )
                TextField(
                    value = carrier,
                    onValueChange = { carrier = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "快递公司（可选）",
                    singleLine = true,
                )
                TextField(
                    value = station,
                    onValueChange = { station = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "驿站（可选）",
                    singleLine = true,
                )
                TextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "备注（可选）",
                    singleLine = true,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExpressPill("取消", filled = false, modifier = Modifier.weight(1f)) { onDismiss() }
                    ExpressPill(
                        text = "保存",
                        filled = true,
                        enabled = code.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) { onConfirm(code.trim(), carrier.trim(), station.trim(), note.trim()) }
                }
            }
        }
    }
}

/** 删除二次确认（与清单页删除口径一致：显式确认）。 */
@Composable
fun ExpressDeleteDialog(code: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            colors = CardDefaults.defaultColors(),
            insideMargin = PaddingValues(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "删除取件码",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                )
                Text(
                    text = "确定删除 $code 吗？删除后不会被短信重新扫出来。",
                    fontSize = 13.sp,
                    color = scheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExpressPill("取消", filled = false, modifier = Modifier.weight(1f)) { onDismiss() }
                    ExpressPill("删除", filled = true, modifier = Modifier.weight(1f)) { onConfirm() }
                }
            }
        }
    }
}

/** 胶囊按钮：形态与电费页 AcPill 一致（本模块自用，不跨页耦合）。 */
@Composable
private fun ExpressPill(
    text: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                when {
                    !enabled -> scheme.surfaceContainerHigh
                    filled -> scheme.primary
                    else -> scheme.surface
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = when {
                !enabled -> scheme.onSurfaceVariant
                filled -> scheme.onPrimary
                else -> scheme.onSurface
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}