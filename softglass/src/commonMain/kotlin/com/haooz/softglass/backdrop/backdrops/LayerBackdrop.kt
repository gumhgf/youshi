package com.haooz.softglass.backdrop.backdrops

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Density
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.internal.InverseLayerScope

private val DefaultOnDraw: ContentDrawScope.() -> Unit = { drawContent() }

/** @param recordScale 采样层录制分辨率比例；纯采样层可降到 1 以下省 blit 面积，上屏层不要降。 */
@Composable
fun rememberLayerBackdrop(
    graphicsLayer: GraphicsLayer = rememberGraphicsLayer(),
    recordScale: Float = 1f,
    onDraw: ContentDrawScope.() -> Unit = DefaultOnDraw,
): LayerBackdrop = remember(graphicsLayer, recordScale, onDraw) {
    LayerBackdrop(graphicsLayer, recordScale, onDraw)
}

@Stable
class LayerBackdrop internal constructor(
    val graphicsLayer: GraphicsLayer,
    val recordScale: Float = 1f,
    internal val onDraw: ContentDrawScope.() -> Unit,
) : GlassBackdrop {

    internal val contentOnlyCapture: Boolean = onDraw === DefaultOnDraw

    override val isCoordinatesDependent: Boolean = true

    /**
     * 录制版本号。
     *
     * 做成快照状态：采样节点在 draw 期读它，任何一层重录（滚动、翻页、切主 tab 后按
     * recordKey 重录）都会让玻璃重新采样——采样节点自己位置不变的场景（底栏 / 顶栏 /
     * 设置按钮）否则会一直停在旧像素上。
     */
    override var contentVersion: Int
        get() = contentVersionState.intValue
        internal set(value) {
            contentVersionState.intValue = value
        }

    private val contentVersionState = mutableIntStateOf(0)

    /**
     * 正在把自身内容录制进 [graphicsLayer] 的过程中。
     *
     * 用于断开「录制内容里又对同一 backdrop 调 drawBackdrop → drawLayer(本层)」造成的
     * RenderNode 自引用（部分 hwui 会无限递归 prepareTreeImpl → RenderThread 爆栈闪退）。
     * 录制期间内部元素跳过采样自身图层（只画底色），录制完成后正常。
     */
    internal var isRecordingContent: Boolean = false

    /** 正在把本层作为内容「直绘」（contentOnlyCapture 的 drawLayer(graphicsLayer) 路径）过程中。 */
    internal var isDrawingContentLayer: Boolean = false

    internal var layerCoordinates: LayoutCoordinates? by mutableStateOf(null)

    private var inverseLayerScope: InverseLayerScope? = null

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val coordinates = coordinates ?: return
        val layerCoordinates = layerCoordinates ?: return
        // 重入保护（fork 兜底，勿删）：正在录制本层内容、或正在直绘本层时，内部元素不得再绘制本层（否则 RenderNode 自引用成环，跨品牌闪退）。
        if (isRecordingContent || isDrawingContentLayer) return
        val offset = try {
            layerCoordinates.localPositionOf(coordinates)
        } catch (_: Exception) {
            // 跨窗口（Popup / Dialog）时 localPositionOf 不可用：窗口内坐标各自从窗口左上角算起，
            // 直接相减会带上弹窗窗口的屏幕偏移，必须用屏幕坐标对齐。
            coordinates.positionOnScreen() - layerCoordinates.positionOnScreen()
        }
        // 采样层 = 节点尺寸 + 2*padding，节点自身的图层变换按节点尺寸求值
        val pad = ((density as? GlassEffectScope)?.padding ?: 0f).toInt().toFloat()
        val nodeSize = Size(
            (size.width - 2f * pad).coerceAtLeast(1f),
            (size.height - 2f * pad).coerceAtLeast(1f),
        )
        withTransform({
            if (layerBlock != null) {
                with(obtainInverseLayerScope()) {
                    prepare(nodeSize, density, layerBlock)
                    applyInverseLayerTransform()
                }
            }
            translate(-offset.x, -offset.y)
            if (recordScale != 1f) {
                scale(1f / recordScale, 1f / recordScale, Offset.Zero)
            }
        }) {
            drawLayer(graphicsLayer)
        }
    }

    private fun obtainInverseLayerScope(): InverseLayerScope =
        inverseLayerScope?.apply { reset() } ?: InverseLayerScope().also { inverseLayerScope = it }
}
