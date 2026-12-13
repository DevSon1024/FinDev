package com.devson.findev.ui.components

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devson.findev.model.FileItem

@Immutable
data class FileIconSpec(
    val icon: ImageVector? = null,
    val badgeText: String? = null,
    val lightBg: Color,
    val lightFg: Color,
    val darkBg: Color,
    val darkFg: Color,
    val isFallback: Boolean = false
)

private val FolderSpec = FileIconSpec(
    icon = Icons.Filled.Folder,
    lightBg = Color(0xFFFFF0D4),
    lightFg = Color(0xFFB26A00),
    darkBg = Color(0xFF3E2C12),
    darkFg = Color(0xFFFFCA6B)
)

private val ImageSpec = FileIconSpec(
    icon = Icons.Filled.Image,
    lightBg = Color(0xFFD2F4F0),
    lightFg = Color(0xFF006B63),
    darkBg = Color(0xFF103A37),
    darkFg = Color(0xFF6CE3D7)
)

private val VideoSpec = FileIconSpec(
    icon = Icons.Filled.Movie,
    lightBg = Color(0xFFEDE1FF),
    lightFg = Color(0xFF6B2FA0),
    darkBg = Color(0xFF361C4D),
    darkFg = Color(0xFFD6B5FF)
)

private val AudioSpec = FileIconSpec(
    icon = Icons.Filled.MusicNote,
    lightBg = Color(0xFFFFE0EC),
    lightFg = Color(0xFFB31E5F),
    darkBg = Color(0xFF47162B),
    darkFg = Color(0xFFFFA8CB)
)

private val ArchiveSpec = FileIconSpec(
    icon = Icons.Filled.FolderZip,
    lightBg = Color(0xFFFFE8CC),
    lightFg = Color(0xFFB85400),
    darkBg = Color(0xFF42240A),
    darkFg = Color(0xFFFFB775)
)

private val PdfSpec = FileIconSpec(
    badgeText = "PDF",
    lightBg = Color(0xFFFFDAD6),
    lightFg = Color(0xFFB3261E),
    darkBg = Color(0xFF4A1815),
    darkFg = Color(0xFFFFB4AB)
)

private val WordDocSpec = FileIconSpec(
    badgeText = "DOC",
    lightBg = Color(0xFFD8E6FF),
    lightFg = Color(0xFF0E53B3),
    darkBg = Color(0xFF132C4D),
    darkFg = Color(0xFF9AC5FF)
)

private val SpreadsheetSpec = FileIconSpec(
    badgeText = "XLS",
    lightBg = Color(0xFFD6F2DC),
    lightFg = Color(0xFF176B2C),
    darkBg = Color(0xFF12381C),
    darkFg = Color(0xFF8BE09F)
)

private val CsvSpec = FileIconSpec(
    badgeText = "CSV",
    lightBg = Color(0xFFD6F2DC),
    lightFg = Color(0xFF176B2C),
    darkBg = Color(0xFF12381C),
    darkFg = Color(0xFF8BE09F)
)

private val SlideSpec = FileIconSpec(
    badgeText = "PPT",
    lightBg = Color(0xFFFFE2D4),
    lightFg = Color(0xFFC2410C),
    darkBg = Color(0xFF471B09),
    darkFg = Color(0xFFFFB596)
)

private val TextDocSpec = FileIconSpec(
    icon = Icons.Filled.Description,
    lightBg = Color(0xFFE4E7EC),
    lightFg = Color(0xFF475467),
    darkBg = Color(0xFF282D36),
    darkFg = Color(0xFFCBD5E1)
)

private val FallbackSpec = FileIconSpec(
    icon = Icons.AutoMirrored.Filled.InsertDriveFile,
    lightBg = Color(0xFFE6E8EE),
    lightFg = Color(0xFF44474E),
    darkBg = Color(0xFF272A2F),
    darkFg = Color(0xFFC4C6D0),
    isFallback = true
)

private fun androidPkgSpec(badge: String) = FileIconSpec(
    icon = Icons.Filled.Android,
    badgeText = badge,
    lightBg = Color(0xFFD7F5DD),
    lightFg = Color(0xFF146C2E),
    darkBg = Color(0xFF11381D),
    darkFg = Color(0xFF7CE899)
)

private fun execSpec(badge: String) = FileIconSpec(
    icon = Icons.Filled.Terminal,
    badgeText = badge,
    lightBg = Color(0xFFD7F5DD),
    lightFg = Color(0xFF146C2E),
    darkBg = Color(0xFF11381D),
    darkFg = Color(0xFF7CE899)
)

private fun devBadgeSpec(
    badge: String,
    lightBg: Long,
    lightFg: Long,
    darkBg: Long,
    darkFg: Long
) = FileIconSpec(
    badgeText = badge,
    lightBg = Color(lightBg),
    lightFg = Color(lightFg),
    darkBg = Color(darkBg),
    darkFg = Color(darkFg)
)

fun getFileIconSpec(extension: String, isDirectory: Boolean): FileIconSpec {
    if (isDirectory) return FolderSpec
    return when (extension) {
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "svg", "ico" -> ImageSpec
        "mp4", "mkv", "webm", "avi", "mov", "flv", "3gp", "ts", "m4v" -> VideoSpec
        "mp3", "flac", "wav", "ogg", "m4a", "aac", "opus", "mid", "midi" -> AudioSpec
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso" -> ArchiveSpec
        "apk" -> androidPkgSpec("APK")
        "aab" -> androidPkgSpec("AAB")
        "xapk" -> androidPkgSpec("XAPK")
        "exe" -> execSpec("EXE")
        "so" -> execSpec("SO")
        "dex" -> execSpec("DEX")
        "pdf" -> PdfSpec
        "doc", "docx", "odt" -> WordDocSpec
        "xls", "xlsx" -> SpreadsheetSpec
        "csv", "tsv" -> CsvSpec
        "ppt", "pptx" -> SlideSpec
        "txt", "log", "rtf" -> TextDocSpec
        "md" -> devBadgeSpec("MD", 0xFFE4E7EC, 0xFF334155, 0xFF252B36, 0xFFCBD5E1)
        "kt" -> devBadgeSpec("KT", 0xFFEDE1FF, 0xFF6B21A8, 0xFF331B4D, 0xFFD8B4FE)
        "kts" -> devBadgeSpec("KTS", 0xFFEDE1FF, 0xFF6B21A8, 0xFF331B4D, 0xFFD8B4FE)
        "java" -> devBadgeSpec("JAVA", 0xFFFFE4D6, 0xFFB43B0A, 0xFF421A0A, 0xFFFFB596)
        "c" -> devBadgeSpec("C", 0xFFDCE8FF, 0xFF1D4ED8, 0xFF15284D, 0xFF93C5FD)
        "cpp" -> devBadgeSpec("C++", 0xFFDCE8FF, 0xFF1D4ED8, 0xFF15284D, 0xFF93C5FD)
        "h", "hpp" -> devBadgeSpec("H", 0xFFDCE8FF, 0xFF1D4ED8, 0xFF15284D, 0xFF93C5FD)
        "py" -> devBadgeSpec("PY", 0xFFFEF3C7, 0xFF92400E, 0xFF3B2C0A, 0xFFFDE68A)
        "js" -> devBadgeSpec("JS", 0xFFFEF08A, 0xFF854D0E, 0xFF3B330A, 0xFFFDE047)
        "jsx" -> devBadgeSpec("JSX", 0xFFD0F4FF, 0xFF0369A1, 0xFF0F3147, 0xFF7DD3FC)
        "tsx" -> devBadgeSpec("TSX", 0xFFD0F4FF, 0xFF0369A1, 0xFF0F3147, 0xFF7DD3FC)
        "html" -> devBadgeSpec("HTML", 0xFFFFE2D4, 0xFFC2410C, 0xFF471B09, 0xFFFDBA74)
        "css" -> devBadgeSpec("CSS", 0xFFD8EBFF, 0xFF0284C7, 0xFF0F2D47, 0xFF7DD3FC)
        "json" -> devBadgeSpec("JSON", 0xFFFEF3C7, 0xFF92400E, 0xFF382C0B, 0xFFFCD34D)
        "xml" -> devBadgeSpec("XML", 0xFFE0F2FE, 0xFF0369A1, 0xFF102E40, 0xFF7DD3FC)
        "yaml", "yml" -> devBadgeSpec("YML", 0xFFFCE7F3, 0xFF9D174D, 0xFF42152A, 0xFFF9A8D4)
        "toml" -> devBadgeSpec("TOML", 0xFFE4E7EC, 0xFF334155, 0xFF252B36, 0xFFCBD5E1)
        "gradle" -> devBadgeSpec("GRDL", 0xFFD6F5E3, 0xFF047857, 0xFF0E3829, 0xFF6EE7B7)
        "sh", "bat" -> devBadgeSpec(extension.uppercase(), 0xFFDDF5E4, 0xFF15803D, 0xFF10361D, 0xFF86EFAC)
        "sql" -> devBadgeSpec("SQL", 0xFFE0E7FF, 0xFF3730A3, 0xFF1C2147, 0xFFA5B4FC)
        "rs" -> devBadgeSpec("RS", 0xFFFFE2D4, 0xFF9A3412, 0xFF421A0B, 0xFFFDBA74)
        "go" -> devBadgeSpec("GO", 0xFFCCFBF1, 0xFF0F766E, 0xFF0E3835, 0xFF5EEAD4)
        "dart" -> devBadgeSpec("DART", 0xFFD0F4FF, 0xFF0284C7, 0xFF0E3147, 0xFF7DD3FC)
        "php" -> devBadgeSpec("PHP", 0xFFE0E7FF, 0xFF4338CA, 0xFF211E47, 0xFFA5B4FC)
        "swift" -> devBadgeSpec("SWFT", 0xFFFFE4D6, 0xFFC2410C, 0xFF451B0A, 0xFFFDBA74)
        "rb" -> devBadgeSpec("RB", 0xFFFFDAD6, 0xFFB3261E, 0xFF471513, 0xFFFFB4AB)
        else -> FallbackSpec
    }
}

@Composable
fun FileTypeIcon(
    file: FileItem,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val spec = getFileIconSpec(file.extension, file.isDirectory)
    val bgColor = when {
        spec.isFallback -> MaterialTheme.colorScheme.surfaceContainerHighest
        isDark -> spec.darkBg
        else -> spec.lightBg
    }
    val fgColor = when {
        spec.isFallback -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> spec.darkFg
        else -> spec.lightFg
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = modifier.size(42.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            when {
                spec.icon != null && spec.badgeText != null -> {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 5.dp)
                            .size(19.dp)
                    )
                    Text(
                        text = spec.badgeText,
                        color = fgColor,
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = (-0.3).sp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                    )
                }
                spec.badgeText != null -> {
                    Text(
                        text = spec.badgeText,
                        color = fgColor,
                        fontSize = if (spec.badgeText.length >= 4) 10.sp else 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1
                    )
                }
                spec.icon != null -> {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
