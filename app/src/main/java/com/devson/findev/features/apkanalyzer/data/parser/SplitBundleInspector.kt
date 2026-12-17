package com.devson.findev.features.apkanalyzer.data.parser

import com.devson.findev.features.apkanalyzer.domain.model.PackageFormat
import com.devson.findev.features.apkanalyzer.domain.model.SplitApkInfo
import com.devson.findev.features.apkanalyzer.domain.model.SplitType
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile

data class SplitBundleInspection(
    val format: PackageFormat,
    val baseApkEntryName: String,
    val splitApks: List<SplitApkInfo>,
    val aggregatedAbis: List<String>,
    val obbFiles: List<String>,
    val bundleIconBytes: ByteArray?
)

class SplitBundleInspector {

    fun inspect(bundleFile: File, format: PackageFormat): SplitBundleInspection {
        ZipFile(bundleFile).use { zip ->
            val allEntries = zip.entries().toList()
            val apkEntries = allEntries.filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
            val obbFiles = allEntries
                .filter { !it.isDirectory && it.name.endsWith(".obb", ignoreCase = true) }
                .map { it.name }

            val baseEntryName = resolveBaseApkEntryName(zip, apkEntries.map { it.name })
                ?: throw IllegalStateException("No base APK found inside ${bundleFile.name}")

            val splits = apkEntries.map { entry ->
                val fileName = entry.name.substringAfterLast('/')
                val type = classifySplit(fileName, entry.name == baseEntryName)
                SplitApkInfo(
                    fileName = fileName,
                    splitType = type,
                    sizeBytes = entry.size.coerceAtLeast(0L)
                )
            }.sortedWith(compareBy<SplitApkInfo> { it.splitType.ordinal }.thenBy { it.fileName })

            val abis = linkedSetOf<String>()
            for (split in splits) {
                if (split.splitType == SplitType.ABI) {
                    detectAbiFromFileName(split.fileName)?.let { abis.add(it) }
                }
            }

            val iconEntry = allEntries.firstOrNull {
                !it.isDirectory && (it.name.equals("icon.png", ignoreCase = true) || it.name.equals("icon.webp", ignoreCase = true))
            }
            val iconBytes = iconEntry?.let { zip.getInputStream(it).use { stream -> stream.readBytes() } }

            return SplitBundleInspection(
                format = format,
                baseApkEntryName = baseEntryName,
                splitApks = splits,
                aggregatedAbis = abis.toList(),
                obbFiles = obbFiles,
                bundleIconBytes = iconBytes
            )
        }
    }

    fun extractBaseApk(bundleFile: File, baseEntryName: String, destFile: File) {
        ZipFile(bundleFile).use { zip ->
            val entry = zip.getEntry(baseEntryName)
                ?: throw IllegalStateException("Base APK entry '$baseEntryName' not found")
            destFile.parentFile?.mkdirs()
            zip.getInputStream(entry).use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
    }

    private fun resolveBaseApkEntryName(zip: ZipFile, apkNames: List<String>): String? {
        zip.getEntry("manifest.json")?.let { entry ->
            runCatching {
                val json = JSONObject(zip.getInputStream(entry).bufferedReader().readText())
                val splitApks = json.optJSONArray("split_apks")
                if (splitApks != null) {
                    for (i in 0 until splitApks.length()) {
                        val obj = splitApks.optJSONObject(i) ?: continue
                        if (obj.optString("id") == "base") {
                            val file = obj.optString("file")
                            if (file.isNotEmpty() && apkNames.contains(file)) return file
                        }
                    }
                }
            }
        }

        return apkNames.firstOrNull {
            val name = it.substringAfterLast('/').lowercase()
            name == "base.apk" || name == "base-master.apk"
        } ?: apkNames.firstOrNull {
            val name = it.substringAfterLast('/').lowercase()
            !name.startsWith("config.") && !name.contains("split_config.")
        } ?: apkNames.firstOrNull()
    }

    private fun classifySplit(fileName: String, isBase: Boolean): SplitType {
        if (isBase) return SplitType.BASE
        val lower = fileName.lowercase()
        return when {
            detectAbiFromFileName(lower) != null -> SplitType.ABI
            lower.contains("ldpi") || lower.contains("mdpi") || lower.contains("hdpi") ||
                lower.contains("xhdpi") || lower.contains("xxhdpi") || lower.contains("xxxhdpi") ||
                lower.contains("tvdpi") -> SplitType.DENSITY
            Regex(".*config\\.[a-z]{2}(_[a-z]{2})?\\.apk$").matches(lower) -> SplitType.LANGUAGE
            else -> SplitType.FEATURE
        }
    }

    private fun detectAbiFromFileName(fileName: String): String? {
        val lower = fileName.lowercase()
        return when {
            lower.contains("arm64_v8a") || lower.contains("arm64-v8a") -> "arm64-v8a"
            lower.contains("armeabi_v7a") || lower.contains("armeabi-v7a") -> "armeabi-v7a"
            lower.contains("x86_64") -> "x86_64"
            lower.contains("x86") -> "x86"
            else -> null
        }
    }
}
