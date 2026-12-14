package com.haooz.chedule.campus.power

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.campus.CampusTextAction
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.theme.NexioTheme

@Composable
internal fun PowerBalanceCard(
    source: String,
    title: String,
    value: String,
    unit: String,
    description: String,
    status: String,
    loading: Boolean,
    onRefresh: () -> Unit,
    deviceAction: String,
    onDevice: () -> Unit,
    low: Boolean = false,
) {
    val scheme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 14.sp, color = scheme.onSurface, modifier = Modifier.weight(1f))
                Text(source, fontSize = 11.sp, color = scheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(value, fontSize = 46.sp, fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"), color = if (low) scheme.error else scheme.onSurface)
                Text(unit, fontSize = 13.sp, color = scheme.onSurfaceVariant)
            }
            Text(description, fontSize = 13.sp, color = scheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(status, fontSize = 11.sp, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                CampusTextAction(if (loading) "刷新中" else "刷新数据", enabled = !loading, onClick = onRefresh)
            }
            Row {
                CampusTextAction("$deviceAction ›", enabled = !loading, onClick = onDevice)
            }
        }
    }
}
