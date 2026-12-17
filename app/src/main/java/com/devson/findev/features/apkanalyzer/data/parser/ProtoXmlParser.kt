package com.devson.findev.features.apkanalyzer.data.parser

import com.devson.findev.features.apkanalyzer.domain.model.AxmlAttribute
import com.devson.findev.features.apkanalyzer.domain.model.AxmlElement

data class ProtoParsedManifest(
    val packageName: String,
    val versionCode: Long,
    val versionName: String?,
    val minSdkVersion: Int?,
    val targetSdkVersion: Int?,
    val compileSdkVersion: Int?,
    val appLabel: String?,
    val installLocation: String,
    val isDebuggable: Boolean,
    val allowBackup: Boolean,
    val isTestOnly: Boolean,
    val extractNativeLibs: Boolean?,
    val usesCleartextTraffic: Boolean?,
    val isSplitApk: Boolean,
    val splitName: String?,
    val prettyXml: String,
    val rootNode: AxmlElement,
    val usesPermissions: List<String>,
    val usesFeatures: List<String>,
    val activities: List<String>,
    val services: List<String>,
    val receivers: List<String>,
    val providers: List<String>
)

/**
 * Zero-dependency protobuf wire-format decoder for aapt2's `aapt.pb.XmlNode`
 * used in Android App Bundles (`base/manifest/AndroidManifest.xml`).
 */
class ProtoXmlParser {

    fun parse(bytes: ByteArray): ProtoParsedManifest {
        val rootNode = readXmlNode(bytes, 0, bytes.size)
        val rootElement = findFirstElement(rootNode)
            ?: return ProtoParsedManifest(
                packageName = "",
                versionCode = 0L,
                versionName = null,
                minSdkVersion = null,
                targetSdkVersion = null,
                compileSdkVersion = null,
                appLabel = null,
                installLocation = "internalOnly",
                isDebuggable = false,
                allowBackup = true,
                isTestOnly = false,
                extractNativeLibs = null,
                usesCleartextTraffic = null,
                isSplitApk = false,
                splitName = null,
                prettyXml = "<!-- Unable to decode protobuf AndroidManifest.xml -->",
                rootNode = AxmlElement("manifest", emptyList(), emptyList()),
                usesPermissions = emptyList(),
                usesFeatures = emptyList(),
                activities = emptyList(),
                services = emptyList(),
                receivers = emptyList(),
                providers = emptyList()
            )

        val pkgName = rootElement.attr("package") ?: ""
        val verCode = rootElement.attr("versionCode")?.toLongOrNull() ?: 0L
        val verName = rootElement.attr("versionName")
        val compileSdk = rootElement.attr("compileSdkVersion")?.toIntOrNull()
        val installLoc = decodeInstallLocation(rootElement.attr("installLocation"))
        val splitName = rootElement.attr("split")

        val usesSdk = rootElement.children.firstOrNull { it.name == "uses-sdk" }
        val minSdk = usesSdk?.attr("minSdkVersion")?.toIntOrNull()
        val targetSdk = usesSdk?.attr("targetSdkVersion")?.toIntOrNull()

        val appNode = rootElement.children.firstOrNull { it.name == "application" }
        val appLabel = appNode?.attr("label")?.takeIf { !it.startsWith("@") }
        val isDebuggable = appNode?.attr("debuggable")?.toBooleanStrictOrNull() ?: false
        val allowBackup = appNode?.attr("allowBackup")?.toBooleanStrictOrNull() ?: true
        val isTestOnly = appNode?.attr("testOnly")?.toBooleanStrictOrNull() ?: false
        val extractNativeLibs = appNode?.attr("extractNativeLibs")?.toBooleanStrictOrNull()
        val usesCleartext = appNode?.attr("usesCleartextTraffic")?.toBooleanStrictOrNull()

        val usesPermissions = rootElement.children
            .filter { it.name == "uses-permission" || it.name == "uses-permission-sdk-23" }
            .mapNotNull { it.attr("name") }
            .distinct()

        val usesFeatures = rootElement.children
            .filter { it.name == "uses-feature" }
            .mapNotNull { it.attr("name") }
            .distinct()

        val activities = appNode?.children
            ?.filter { it.name == "activity" || it.name == "activity-alias" }
            ?.mapNotNull { it.attr("name") }
            ?: emptyList()
        val services = appNode?.children
            ?.filter { it.name == "service" }
            ?.mapNotNull { it.attr("name") }
            ?: emptyList()
        val receivers = appNode?.children
            ?.filter { it.name == "receiver" }
            ?.mapNotNull { it.attr("name") }
            ?: emptyList()
        val providers = appNode?.children
            ?.filter { it.name == "provider" }
            ?.mapNotNull { it.attr("name") }
            ?: emptyList()

        val prettyXml = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
            renderXml(rootElement, 0, this)
        }

        return ProtoParsedManifest(
            packageName = pkgName,
            versionCode = verCode,
            versionName = verName,
            minSdkVersion = minSdk,
            targetSdkVersion = targetSdk,
            compileSdkVersion = compileSdk,
            appLabel = appLabel,
            installLocation = installLoc,
            isDebuggable = isDebuggable,
            allowBackup = allowBackup,
            isTestOnly = isTestOnly,
            extractNativeLibs = extractNativeLibs,
            usesCleartextTraffic = usesCleartext,
            isSplitApk = !splitName.isNullOrBlank(),
            splitName = splitName,
            prettyXml = prettyXml,
            rootNode = rootElement,
            usesPermissions = usesPermissions,
            usesFeatures = usesFeatures,
            activities = activities,
            services = services,
            receivers = receivers,
            providers = providers
        )
    }

    private fun decodeInstallLocation(raw: String?): String = when (raw) {
        "0" -> "auto"
        "1" -> "internalOnly"
        "2" -> "preferExternal"
        else -> raw ?: "internalOnly"
    }

    private fun AxmlElement.attr(name: String): String? {
        return attributes.firstOrNull { it.name == name }?.value
    }

    private fun renderXml(node: AxmlElement, indent: Int, sb: StringBuilder) {
        val pad = "  ".repeat(indent)
        sb.append(pad).append("<").append(node.name)
        for (attr in node.attributes) {
            val prefix = if (attr.namespace?.contains("android") == true) "android:" else ""
            sb.append(" ").append(prefix).append(attr.name).append("=\"").append(escapeXml(attr.value)).append("\"")
        }
        if (node.children.isEmpty()) {
            sb.append(" />\n")
        } else {
            sb.append(">\n")
            for (child in node.children) {
                renderXml(child, indent + 1, sb)
            }
            sb.append(pad).append("</").append(node.name).append(">\n")
        }
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun findFirstElement(node: AxmlElement?): AxmlElement? {
        if (node == null) return null
        if (node.name.isNotEmpty()) return node
        return node.children.firstNotNullOfOrNull { findFirstElement(it) }
    }

    // Protobuf wire reader for aapt.pb.XmlNode
    private fun readXmlNode(buf: ByteArray, start: Int, end: Int): AxmlElement? {
        var pos = start
        var element: AxmlElement? = null
        while (pos < end) {
            val (tag, nextPos) = readVarint(buf, pos, end) ?: break
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7).toInt()
            when (wireType) {
                0 -> {
                    val (_, after) = readVarint(buf, pos, end) ?: break
                    pos = after
                }
                1 -> pos += 8
                2 -> {
                    val (len, afterLen) = readVarint(buf, pos, end) ?: break
                    val payloadEnd = (afterLen + len.toInt()).coerceAtMost(end)
                    if (fieldNumber == 1) {
                        element = readXmlElement(buf, afterLen, payloadEnd)
                    }
                    pos = payloadEnd
                }
                5 -> pos += 4
                else -> break
            }
        }
        return element
    }

    private fun readXmlElement(buf: ByteArray, start: Int, end: Int): AxmlElement {
        var pos = start
        var name = ""
        val attributes = mutableListOf<AxmlAttribute>()
        val children = mutableListOf<AxmlElement>()

        while (pos < end) {
            val (tag, nextPos) = readVarint(buf, pos, end) ?: break
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7).toInt()
            when (wireType) {
                0 -> {
                    val (_, after) = readVarint(buf, pos, end) ?: break
                    pos = after
                }
                1 -> pos += 8
                2 -> {
                    val (len, afterLen) = readVarint(buf, pos, end) ?: break
                    val payloadEnd = (afterLen + len.toInt()).coerceAtMost(end)
                    when (fieldNumber) {
                        2 -> name = String(buf, afterLen, payloadEnd - afterLen, Charsets.UTF_8)
                        3 -> attributes.add(readXmlAttribute(buf, afterLen, payloadEnd))
                        4 -> readXmlNode(buf, afterLen, payloadEnd)?.let { children.add(it) }
                    }
                    pos = payloadEnd
                }
                5 -> pos += 4
                else -> break
            }
        }
        return AxmlElement(name = name, attributes = attributes, children = children)
    }

    private fun readXmlAttribute(buf: ByteArray, start: Int, end: Int): AxmlAttribute {
        var pos = start
        var namespace = ""
        var name = ""
        var value = ""
        var compiledValue: String? = null

        while (pos < end) {
            val (tag, nextPos) = readVarint(buf, pos, end) ?: break
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7).toInt()
            when (wireType) {
                0 -> {
                    val (_, after) = readVarint(buf, pos, end) ?: break
                    pos = after
                }
                1 -> pos += 8
                2 -> {
                    val (len, afterLen) = readVarint(buf, pos, end) ?: break
                    val payloadEnd = (afterLen + len.toInt()).coerceAtMost(end)
                    when (fieldNumber) {
                        1 -> namespace = String(buf, afterLen, payloadEnd - afterLen, Charsets.UTF_8)
                        2 -> name = String(buf, afterLen, payloadEnd - afterLen, Charsets.UTF_8)
                        3 -> value = String(buf, afterLen, payloadEnd - afterLen, Charsets.UTF_8)
                        5 -> compiledValue = readCompiledItem(buf, afterLen, payloadEnd)
                    }
                    pos = payloadEnd
                }
                5 -> pos += 4
                else -> break
            }
        }
        val finalValue = value.ifEmpty { compiledValue ?: "" }
        return AxmlAttribute(
            namespace = namespace,
            name = name,
            value = finalValue
        )
    }

    private fun readCompiledItem(buf: ByteArray, start: Int, end: Int): String? {
        var pos = start
        while (pos < end) {
            val (tag, nextPos) = readVarint(buf, pos, end) ?: break
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7).toInt()
            when (wireType) {
                0 -> {
                    val (_, after) = readVarint(buf, pos, end) ?: break
                    pos = after
                }
                1 -> pos += 8
                2 -> {
                    val (len, afterLen) = readVarint(buf, pos, end) ?: break
                    val payloadEnd = (afterLen + len.toInt()).coerceAtMost(end)
                    if (fieldNumber == 1) {
                        return readValue(buf, afterLen, payloadEnd)
                    }
                    pos = payloadEnd
                }
                5 -> pos += 4
                else -> break
            }
        }
        return null
    }

    private fun readValue(buf: ByteArray, start: Int, end: Int): String? {
        var pos = start
        while (pos < end) {
            val (tag, nextPos) = readVarint(buf, pos, end) ?: break
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7).toInt()
            when (wireType) {
                0 -> {
                    val (_, after) = readVarint(buf, pos, end) ?: break
                    pos = after
                }
                1 -> pos += 8
                2 -> {
                    val (len, afterLen) = readVarint(buf, pos, end) ?: break
                    val payloadEnd = (afterLen + len.toInt()).coerceAtMost(end)
                    when (fieldNumber) {
                        1 -> return readReferenceId(buf, afterLen, payloadEnd)
                        2, 3 -> return String(buf, afterLen, payloadEnd - afterLen, Charsets.UTF_8)
                        7 -> return readPrimitive(buf, afterLen, payloadEnd)
                    }
                    pos = payloadEnd
                }
                5 -> pos += 4
                else -> break
            }
        }
        return null
    }

    private fun readReferenceId(buf: ByteArray, start: Int, end: Int): String? {
        var pos = start
        while (pos < end) {
            val (tag, nextPos) = readVarint(buf, pos, end) ?: break
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7).toInt()
            when (wireType) {
                0 -> {
                    val (v, after) = readVarint(buf, pos, end) ?: break
                    pos = after
                    if (fieldNumber == 2) return "@0x${v.toString(16)}"
                }
                1 -> pos += 8
                2 -> {
                    val (len, afterLen) = readVarint(buf, pos, end) ?: break
                    val payloadEnd = (afterLen + len.toInt()).coerceAtMost(end)
                    if (fieldNumber == 3) {
                        val sym = String(buf, afterLen, payloadEnd - afterLen, Charsets.UTF_8)
                        if (sym.isNotEmpty()) return "@$sym"
                    }
                    pos = payloadEnd
                }
                5 -> pos += 4
                else -> break
            }
        }
        return null
    }

    private fun readPrimitive(buf: ByteArray, start: Int, end: Int): String? {
        var pos = start
        while (pos < end) {
            val (tag, nextPos) = readVarint(buf, pos, end) ?: break
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7).toInt()
            when (wireType) {
                0 -> {
                    val (v, after) = readVarint(buf, pos, end) ?: break
                    pos = after
                    when (fieldNumber) {
                        3, 4 -> return v.toInt().toString()
                        5 -> return (v != 0L).toString()
                    }
                }
                1 -> pos += 8
                2 -> {
                    val (len, afterLen) = readVarint(buf, pos, end) ?: break
                    pos = (afterLen + len.toInt()).coerceAtMost(end)
                }
                5 -> pos += 4
                else -> break
            }
        }
        return null
    }

    private fun readVarint(buf: ByteArray, start: Int, end: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var pos = start
        while (pos < end && shift < 64) {
            val b = buf[pos++].toInt() and 0xFF
            result = result or ((b.toLong() and 0x7F) shl shift)
            if ((b and 0x80) == 0) return result to pos
            shift += 7
        }
        return null
    }
}
