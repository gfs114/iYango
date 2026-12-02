package com.gfs.iyango.feature.main.ai

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 校园 AI 助理机器人图标（24x24 矢量，适配浅/深色主题着色）。
 */
internal val AiRobotIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "AiRobot",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        ) {
            moveTo(10.5f, 3.6f)
            arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13.5f, 3.6f)
            arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 10.5f, 3.6f)
            close()

            moveTo(11.2f, 4.8f)
            lineTo(12.8f, 4.8f)
            lineTo(12.8f, 7.2f)
            lineTo(11.2f, 7.2f)
            close()

            moveTo(8f, 7f)
            lineTo(16f, 7f)
            quadTo(19f, 7f, 19f, 10f)
            lineTo(19f, 16.5f)
            quadTo(19f, 19.5f, 16f, 19.5f)
            lineTo(8f, 19.5f)
            quadTo(5f, 19.5f, 5f, 16.5f)
            lineTo(5f, 10f)
            quadTo(5f, 7f, 8f, 7f)
            close()

            moveTo(5f, 11.2f)
            lineTo(3.5f, 11.2f)
            quadTo(2.5f, 11.2f, 2.5f, 12.2f)
            lineTo(2.5f, 14.3f)
            quadTo(2.5f, 15.3f, 3.5f, 15.3f)
            lineTo(5f, 15.3f)
            close()

            moveTo(19f, 11.2f)
            lineTo(20.5f, 11.2f)
            quadTo(21.5f, 11.2f, 21.5f, 12.2f)
            lineTo(21.5f, 14.3f)
            quadTo(21.5f, 15.3f, 20.5f, 15.3f)
            lineTo(19f, 15.3f)
            close()

            moveTo(7.8f, 12f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 10.6f, 12f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 7.8f, 12f)
            close()

            moveTo(13.4f, 12f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.2f, 12f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13.4f, 12f)
            close()

            moveTo(9.8f, 15.4f)
            lineTo(14.2f, 15.4f)
            arcTo(0.8f, 0.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 14.2f, 17f)
            lineTo(9.8f, 17f)
            arcTo(0.8f, 0.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9.8f, 15.4f)
            close()
        }
    }.build()
}

internal val AiMicIcon: ImageVector by lazy {
    ImageVector.Builder("AiMic", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 14f)
            curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
            verticalLineTo(5f)
            curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
            curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
            verticalLineTo(11f)
            curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
            close()
            moveTo(17.3f, 11f)
            curveTo(17.3f, 14f, 14.76f, 16.1f, 12f, 16.1f)
            curveTo(9.24f, 16.1f, 6.7f, 14f, 6.7f, 11f)
            horizontalLineTo(5f)
            curveTo(5f, 14.41f, 7.72f, 17.23f, 11f, 17.72f)
            verticalLineTo(21f)
            horizontalLineTo(13f)
            verticalLineTo(17.72f)
            curveTo(16.28f, 17.23f, 19f, 14.41f, 19f, 11f)
            horizontalLineTo(17.3f)
            close()
        }
    }.build()
}

internal val AiGlobeIcon: ImageVector by lazy {
    ImageVector.Builder("AiGlobe", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 3f)
            arcTo(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 3f)
            close()
            moveTo(3.5f, 9f)
            lineTo(20.5f, 9f)
            moveTo(3.5f, 15f)
            lineTo(20.5f, 15f)
            moveTo(12f, 3f)
            curveTo(9.4f, 6.2f, 9.4f, 17.8f, 12f, 21f)
            moveTo(12f, 3f)
            curveTo(14.6f, 6.2f, 14.6f, 17.8f, 12f, 21f)
        }
    }.build()
}

internal val AiSparkIcon: ImageVector by lazy {
    ImageVector.Builder("AiSpark", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            lineTo(14.2f, 8.8f)
            lineTo(21f, 11f)
            lineTo(14.2f, 13.2f)
            lineTo(12f, 20f)
            lineTo(9.8f, 13.2f)
            lineTo(3f, 11f)
            lineTo(9.8f, 8.8f)
            close()
        }
    }.build()
}

internal val AiSpeakerIcon: ImageVector by lazy {
    ImageVector.Builder("AiSpeaker", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 9f)
            verticalLineTo(15f)
            horizontalLineTo(7f)
            lineTo(12f, 20f)
            verticalLineTo(4f)
            lineTo(7f, 9f)
            horizontalLineTo(3f)
            close()
            moveTo(16.5f, 12f)
            curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
            verticalLineTo(16.02f)
            curveTo(15.48f, 15.29f, 16.5f, 13.77f, 16.5f, 12f)
            close()
            moveTo(14f, 3.23f)
            verticalLineTo(5.29f)
            curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
            curveTo(19f, 15.17f, 16.89f, 17.85f, 14f, 18.71f)
            verticalLineTo(20.77f)
            curveTo(18.01f, 19.86f, 21f, 16.28f, 21f, 12f)
            curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f)
            close()
        }
    }.build()
}

internal val AiVoiceChatIcon: ImageVector by lazy {
    ImageVector.Builder("AiVoiceChat", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(4f, 10f)
            lineTo(4f, 14f)
            moveTo(8f, 6f)
            lineTo(8f, 18f)
            moveTo(12f, 3.5f)
            lineTo(12f, 20.5f)
            moveTo(16f, 7f)
            lineTo(16f, 17f)
            moveTo(20f, 10f)
            lineTo(20f, 14f)
        }
    }.build()
}

internal val AiUndoIcon: ImageVector by lazy {
    ImageVector.Builder("AiUndo", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12.5f, 8f)
            curveTo(9.85f, 8f, 7.45f, 9f, 5.6f, 10.6f)
            lineTo(2f, 7f)
            verticalLineTo(16f)
            horizontalLineTo(11f)
            lineTo(7.38f, 12.38f)
            curveTo(8.77f, 11.22f, 10.54f, 10.5f, 12.5f, 10.5f)
            curveTo(16.04f, 10.5f, 19.05f, 12.81f, 20.1f, 16f)
            lineTo(22.47f, 15.22f)
            curveTo(21.08f, 11.03f, 17.15f, 8f, 12.5f, 8f)
            close()
        }
    }.build()
}

internal val AiChevronDownIcon: ImageVector by lazy {
    ImageVector.Builder("AiChevronDown", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(7.41f, 8.59f)
            lineTo(12f, 13.17f)
            lineTo(16.59f, 8.59f)
            lineTo(18f, 10f)
            lineTo(12f, 16f)
            lineTo(6f, 10f)
            close()
        }
    }.build()
}

internal val AiCameraIcon: ImageVector by lazy {
    ImageVector.Builder("AiCamera", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 7.5f)
            lineTo(7.5f, 7.5f)
            lineTo(9.2f, 5f)
            lineTo(14.8f, 5f)
            lineTo(16.5f, 7.5f)
            lineTo(20f, 7.5f)
            quadTo(21.5f, 7.5f, 21.5f, 9f)
            lineTo(21.5f, 18.5f)
            quadTo(21.5f, 20f, 20f, 20f)
            lineTo(4f, 20f)
            quadTo(2.5f, 20f, 2.5f, 18.5f)
            lineTo(2.5f, 9f)
            quadTo(2.5f, 7.5f, 4f, 7.5f)
            close()
            moveTo(12f, 10f)
            arcTo(3.5f, 3.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 10f)
            close()
        }
    }.build()
}

internal val AiSearchIcon: ImageVector by lazy {
    ImageVector.Builder("AiSearch", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(10.5f, 4f)
            arcTo(6.5f, 6.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 10.49f, 4f)
            close()
            moveTo(15.5f, 15.5f)
            lineTo(20.5f, 20.5f)
        }
    }.build()
}

internal val AiEditPenIcon: ImageVector by lazy {
    ImageVector.Builder("AiEditPen", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 20f)
            lineTo(8.5f, 19f)
            lineTo(19.2f, 8.3f)
            lineTo(15.7f, 4.8f)
            lineTo(5f, 15.5f)
            close()
            moveTo(13.8f, 6.7f)
            lineTo(17.3f, 10.2f)
        }
    }.build()
}

internal val AiShareOutIcon: ImageVector by lazy {
    ImageVector.Builder("AiShareOut", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 15f)
            lineTo(12f, 4f)
            moveTo(8f, 8f)
            lineTo(12f, 4f)
            lineTo(16f, 8f)
            moveTo(5f, 13f)
            lineTo(5f, 19f)
            lineTo(19f, 19f)
            lineTo(19f, 13f)
        }
    }.build()
}

internal val AiTuneIcon: ImageVector by lazy {
    ImageVector.Builder("AiTune", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(4f, 7f)
            lineTo(14f, 7f)
            moveTo(18f, 7f)
            lineTo(20f, 7f)
            moveTo(16f, 5f)
            lineTo(16f, 9f)
            moveTo(4f, 12f)
            lineTo(7f, 12f)
            moveTo(11f, 12f)
            lineTo(20f, 12f)
            moveTo(9f, 10f)
            lineTo(9f, 14f)
            moveTo(4f, 17f)
            lineTo(13f, 17f)
            moveTo(17f, 17f)
            lineTo(20f, 17f)
            moveTo(15f, 15f)
            lineTo(15f, 19f)
        }
    }.build()
}
