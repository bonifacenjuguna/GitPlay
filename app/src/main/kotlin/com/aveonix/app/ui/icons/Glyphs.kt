package com.aveonix.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.aveonix.core.FileKind

/** Aveonix's own line icons: one stroke weight, no icon library to carry. */
object Glyphs {
    val Home = glyph("home", "M4 10.5L12 4l8 6.5V18a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2zM10 20v-5h4v5")
    val Browse = glyph("browse", "M3 8a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2zM3 11h18")
    val Tools = glyph("tools", "M7 4a3 3 0 1 1 0 6 3 3 0 0 1 0-6zM14 4h6v6h-6zM7 14l3.5 6h-7zM14 17h6M17 14v6")
    val Menu = glyph("menu", "M4 8h16M4 16h10")
    val Back = glyph("back", "M15 5l-7 7 7 7")
    val Chevron = glyph("chevron", "M9 5l7 7-7 7")
    val Star = glyph("star", "M12 4l2.400 5 5.600 .700-4.100 3.800 1.100 5.500-5-2.800-5 2.800 1.100-5.500L4 9.700 9.600 9z")
    val Trash = glyph("trash", "M4 7h16M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M6 7l1 11a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-11M10 11v5M14 11v5")
    val Drive = glyph("drive", "M4 5h16v14H4zM4 14h16M16.500 17h.500")
    val Lock = glyph("lock", "M6 11h12v9H6zM9 11V8a3 3 0 0 1 6 0v3")

    val Sun = glyph("sun", "M12 8a4 4 0 1 1 0 8 4 4 0 0 1 0-8zM12 2v2M12 20v2M2 12h2M20 12h2M4.900 4.900l1.500 1.500M17.600 17.600l1.500 1.500M19.100 4.900l-1.500 1.500M6.400 17.600l-1.500 1.500")
    val Moon = glyph("moon", "M20 14A8 8 0 0 1 10 4a8 8 0 1 0 10 10z")
    val Amoled = glyph("amoled", "M12 3c1 5 4 8 9 9-5 1-8 4-9 9-1-5-4-8-9-9 5-1 8-4 9-9z")
    val Sort = glyph("sort", "M8 5v14M5 16l3 3 3-3M16 19V5M13 8l3-3 3 3")
    val Pie = glyph("pie", "M11 4a8 8 0 1 0 9 9h-9zM15 3a7 7 0 0 1 6 6h-6z")
    val Plus = glyph("plus", "M12 5v14M5 12h14")
    val Copy = glyph("copy", "M9 9h11v11H9zM5 15H4V4h11v1")
    val Move = glyph("move", "M3 7h6l2 2h10v10H3zM9 14h7M13 11l3 3-3 3")
    val Rename = glyph("rename", "M4 20h4L19 9l-4-4L4 16zM13 7l4 4")
    val Share = glyph("share", "M12 4v11M8 8l4-4 4 4M5 13v7h14v-7")
    val Check = glyph("check", "M5 13l4 4L19 7")
    val Close = glyph("close", "M6 6l12 12M18 6L6 18")
    val SelectAll = glyph("select_all", "M4 4h16v16H4zM8 12l3 3 5-6")

    val Search = glyph("search", "M10.500 4a6.500 6.500 0 1 1 0 13 6.500 6.500 0 0 1 0-13zM15.500 15.500L20 20")
    val More = glyph("more", "M12 5v.100M12 12v.100M12 19v.100")
    val Grid = glyph("grid", "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z")
    val Rows = glyph("rows", "M4 5h16M4 12h16M4 19h16")
    val Download = glyph("download", "M12 3v11M7 10l5 5 5-5M4 16v4h16v-4")
    val Gear = glyph("gear", "M12 3l7.8 4.5v9L12 21l-7.8-4.500v-9zM12 9a3 3 0 1 1 0 6 3 3 0 0 1 0-6z")

    private val Folder = glyph("folder", "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    private val Image = glyph("image", "M4 5h16v14H4zM4 17l5-6 4 5 2-2 5 5M16 8.500a1 1 0 1 1 0 2 1 1 0 0 1 0-2z")
    private val Video = glyph("video", "M4 10h16v10H4zM4 10L3 6l15.500-3 1 4zM8 5l2.500 3.700M13 4l2.500 3.700")
    private val Audio = glyph("audio", "M4 15v-3a8 8 0 0 1 16 0v3M4 14h4v6H6a2 2 0 0 1-2-2zM20 14h-4v6h2a2 2 0 0 0 2-2z")
    private val Document = glyph("document", "M6 3h8l4 4v14H6zM14 3v4h4M9 12h6M9 16h6")
    private val Archive = glyph("archive", "M6 3h12v18H6zM12 3v2M12 7v2M12 11v2M10.500 14h3v3.500h-3z")
    private val App = glyph("app", "M4 18a8 8 0 0 1 16 0zM7.500 11.500L5.500 8M16.500 11.500L18.500 8M9 14.500v.100M15 14.500v.100")
    private val Other = glyph("other", "M12 3a9 9 0 1 1 0 18 9 9 0 0 1 0-18zM8 12v.100M12 12v.100M16 12v.100")

    fun of(kind: FileKind): ImageVector = when (kind) {
        FileKind.FOLDER -> Folder
        FileKind.IMAGE -> Image
        FileKind.VIDEO -> Video
        FileKind.AUDIO -> Audio
        FileKind.DOCUMENT -> Document
        FileKind.ARCHIVE -> Archive
        FileKind.APP -> App
        FileKind.OTHER -> Other
    }

    private fun glyph(name: String, path: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.3f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
