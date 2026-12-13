package dev.karasawaumi.dontforget.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

/**
 * 界面里用到的线条图标。不引入图标库，直接用路径画出来。
 * 所有图标都在 24×24 的范围里，用两像素宽的圆头线条描边；addPath 的 fill 为空时只描边，由 Icon 的 tint 上色。
 */
/** filled 不为空时，这部分路径只填充不描边，用来画实心的圆点。 */
private fun lineIcon(name: String, filled: (PathBuilder.() -> Unit)? = null, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathBuilder().apply(block).nodes,
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .apply {
            if (filled != null) {
                addPath(pathData = PathBuilder().apply(filled).nodes, fill = SolidColor(Color.Black), stroke = null)
            }
        }
        .build()

/** 以 (cx, cy) 为圆心、r 为半径画一个圆。 */
private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx + r, cy)
    arcTo(r, r, 0f, true, true, -2 * r, 0f)
    arcTo(r, r, 0f, true, true, 2 * r, 0f)
    close()
}

/** 返回：向左的箭头。 */
internal val IconBack = lineIcon("Back") {
    moveTo(14.5f, 5f); lineTo(7.5f, 12f); lineTo(14.5f, 19f)
}

/** 判断记录：带两行文字的圆角卡片。 */
internal val IconRecords = lineIcon("Records") {
    moveTo(9f, 3.5f); horizontalLineTo(18f)
    arcTo(3.5f, 3.5f, 0f, false, true, 3.5f, 3.5f)
    verticalLineTo(17.5f)
    arcTo(3.5f, 3.5f, 0f, false, true, -3.5f, 3.5f)
    horizontalLineTo(9f)
    arcTo(3.5f, 3.5f, 0f, false, true, -3.5f, -3.5f)
    verticalLineTo(7f)
    arcTo(3.5f, 3.5f, 0f, false, true, 3.5f, -3.5f)
    close()
    moveTo(8.5f, 9.5f); horizontalLineTo(15.5f)
    moveTo(8.5f, 14f); horizontalLineTo(12.5f)
}

/** 设置：三条带圆点的滑杆。 */
internal val IconSettings = lineIcon(
    name = "Settings",
    filled = {
        circle(8.5f, 7f, 3.2f)
        circle(15.5f, 12f, 3.2f)
        circle(7f, 17f, 3.2f)
    },
) {
    moveTo(3.5f, 7f); horizontalLineTo(20.5f)
    moveTo(3.5f, 12f); horizontalLineTo(20.5f)
    moveTo(3.5f, 17f); horizontalLineTo(20.5f)
}

/** 对勾。 */
internal val IconCheck = lineIcon("Check") {
    moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7f)
}

/** 叉号。 */
internal val IconClose = lineIcon("Close") {
    moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
    moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
}

/** 加号。 */
internal val IconAdd = lineIcon("Add") {
    moveTo(12f, 5f); verticalLineTo(19f)
    moveTo(5f, 12f); horizontalLineTo(19f)
}

/** 向下的箭头，表示这一组可以展开。 */
internal val IconChevron = lineIcon("Chevron") {
    moveTo(6f, 9.5f); lineTo(12f, 15.5f); lineTo(18f, 9.5f)
}

/** 提示：带感叹号的圆圈。 */
internal val IconAlert = lineIcon("Alert") {
    circle(12f, 12f, 8.5f)
    moveTo(12f, 7.5f); verticalLineTo(13f)
    moveTo(12f, 16.5f); verticalLineTo(16.6f)
}

/** 权限：小房子，表示和这台手机的感知有关。 */
internal val IconHome = lineIcon("Home") {
    moveTo(4.5f, 11f); lineTo(12f, 4f); lineTo(19.5f, 11f)
    moveTo(6.5f, 9.5f); verticalLineTo(19.5f); horizontalLineTo(17.5f); verticalLineTo(9.5f)
}
