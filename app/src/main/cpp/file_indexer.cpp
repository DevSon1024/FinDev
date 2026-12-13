#include <jni.h>
#include <string>
#include <vector>
#include <unordered_map>
#include <algorithm>
#include <chrono>
#include <shared_mutex>
#include <mutex>
#include <fstream>
#include <cstdint>
#include <dirent.h>
#include <sys/stat.h>
#include <android/log.h>

#define TAG "FileIndexerNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)

struct FileEntry {
    std::string name;
    std::string path;
    std::string ext;
    long long size;
    long long modified;
    bool isDir;
};

static std::unordered_map<std::string, FileEntry> g_index;
static std::shared_mutex g_indexMutex;
static std::vector<std::string> g_skipDirs = {"proc", "sys", "dev", "acct", "cache", "data"};
static std::vector<std::string> g_excludePatterns;

static constexpr uint32_t SNAPSHOT_MAGIC = 0x46494E44;
static constexpr uint32_t SNAPSHOT_VERSION = 1;

static std::string extractExtLower(const std::string& name, bool isDir) {
    if (isDir) return "";
    auto dot = name.rfind('.');
    if (dot == std::string::npos || dot == 0 || dot + 1 >= name.size()) return "";
    std::string ext = name.substr(dot + 1);
    std::transform(ext.begin(), ext.end(), ext.begin(), ::tolower);
    return ext;
}

static std::string escapeJson(const std::string& input) {
    std::string out;
    out.reserve(input.size() + 8);
    for (char c : input) {
        if (c == '"') out += "\\\"";
        else if (c == '\\') out += "\\\\";
        else if (static_cast<unsigned char>(c) >= 0x20) out += c;
    }
    return out;
}

static bool shouldExclude(const std::string& name, bool includeHidden, const std::vector<std::string>& excludes) {
    if (!includeHidden && !name.empty() && name[0] == '.') return true;
    for (const auto& s : g_skipDirs) {
        if (s == name) return true;
    }
    for (const auto& pat : excludes) {
        auto regex_like = [](const std::string& text, const std::string& pattern) -> bool {
            size_t t = 0, p = 0, star = std::string::npos, match = 0;
            while (t < text.size()) {
                if (p < pattern.size() && (pattern[p] == '?' || tolower(pattern[p]) == tolower(text[t]))) {
                    t++; p++;
                } else if (p < pattern.size() && pattern[p] == '*') {
                    star = p++; match = t;
                } else if (star != std::string::npos) {
                    p = star + 1; t = ++match;
                } else return false;
            }
            while (p < pattern.size() && pattern[p] == '*') p++;
            return p == pattern.size();
        };
        if (regex_like(name, pat)) return true;
    }
    return false;
}

struct ProgressContext {
    JNIEnv* env = nullptr;
    jobject listener = nullptr;
    jmethodID onProgressMethod = nullptr;
    size_t lastReportedCount = 0;
    std::chrono::steady_clock::time_point lastReportTime = std::chrono::steady_clock::now();

    void maybeEmit(size_t currentCount, bool force = false) {
        if (!env || !listener || !onProgressMethod) return;
        if (!force) {
            if (currentCount - lastReportedCount < 300) return;
            auto now = std::chrono::steady_clock::now();
            auto elapsedMs = std::chrono::duration_cast<std::chrono::milliseconds>(now - lastReportTime).count();
            if (elapsedMs < 50 && currentCount - lastReportedCount < 500) return;
            lastReportTime = now;
        }
        lastReportedCount = currentCount;
        env->CallVoidMethod(listener, onProgressMethod, static_cast<jint>(currentCount));
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        }
    }
};

static void walkDir(
        const std::string& dirPath,
        bool includeHidden,
        const std::vector<std::string>& excludes,
        std::unordered_map<std::string, FileEntry>& targetIndex,
        ProgressContext& progress) {
    DIR* dir = opendir(dirPath.c_str());
    if (!dir) return;

    struct dirent* entry;
    while ((entry = readdir(dir)) != nullptr) {
        std::string name = entry->d_name;
        if (name == "." || name == "..") continue;
        if (shouldExclude(name, includeHidden, excludes)) continue;

        std::string fullPath = dirPath + "/" + name;

        struct stat st{};
        if (lstat(fullPath.c_str(), &st) != 0) continue;
        if (S_ISLNK(st.st_mode)) continue;

        bool isDir = S_ISDIR(st.st_mode);
        std::string ext = extractExtLower(name, isDir);
        targetIndex[fullPath] = {name, fullPath, ext, st.st_size, (long long)st.st_mtime * 1000LL, isDir};
        progress.maybeEmit(targetIndex.size());

        if (isDir) walkDir(fullPath, includeHidden, excludes, targetIndex, progress);
    }
    closedir(dir);
}

static bool fuzzyMatch(const std::string& text, const std::string& pattern) {
    size_t pi = 0;
    for (char c : text) {
        if (pi < pattern.size() && tolower(c) == tolower(pattern[pi])) pi++;
    }
    return pi == pattern.size();
}

static bool matchesExtensions(const FileEntry& e, const std::vector<std::string>& exts, bool prefixMatch) {
    if (exts.empty()) return true;
    if (e.isDir || e.ext.empty()) return false;
    for (const auto& target : exts) {
        if (prefixMatch) {
            if (e.ext.rfind(target, 0) == 0) return true;
        } else {
            if (e.ext == target) return true;
        }
    }
    return false;
}

static void writeString(std::ofstream& out, const std::string& str) {
    uint32_t len = static_cast<uint32_t>(str.size());
    out.write(reinterpret_cast<const char*>(&len), sizeof(len));
    if (len > 0) out.write(str.data(), len);
}

static bool readString(std::ifstream& in, std::string& str) {
    uint32_t len = 0;
    if (!in.read(reinterpret_cast<char*>(&len), sizeof(len))) return false;
    if (len > 65536) return false;
    str.resize(len);
    if (len > 0 && !in.read(&str[0], len)) return false;
    return true;
}

extern "C" {

JNIEXPORT void JNICALL
Java_com_devson_findev_FileIndexerNative_rebuild(
        JNIEnv* env, jobject, jobjectArray dirs, jobjectArray excludes, jboolean includeHidden, jobject listener) {

    bool showHidden = (includeHidden == JNI_TRUE);
    std::vector<std::string> localExcludes;

    ProgressContext progress;
    progress.env = env;
    progress.listener = listener;
    if (listener != nullptr) {
        jclass listenerCls = env->GetObjectClass(listener);
        if (listenerCls != nullptr) {
            progress.onProgressMethod = env->GetMethodID(listenerCls, "onProgress", "(I)V");
            env->DeleteLocalRef(listenerCls);
        }
    }

    if (excludes) {
        jsize len = env->GetArrayLength(excludes);
        for (jsize i = 0; i < len; i++) {
            auto js = (jstring)env->GetObjectArrayElement(excludes, i);
            const char* s = env->GetStringUTFChars(js, nullptr);
            localExcludes.emplace_back(s);
            env->ReleaseStringUTFChars(js, s);
        }
    }

    std::unordered_map<std::string, FileEntry> newIndex;
    jsize dlen = env->GetArrayLength(dirs);
    for (jsize i = 0; i < dlen; i++) {
        auto js = (jstring)env->GetObjectArrayElement(dirs, i);
        const char* s = env->GetStringUTFChars(js, nullptr);
        walkDir(s, showHidden, localExcludes, newIndex, progress);
        env->ReleaseStringUTFChars(js, s);
    }

    size_t finalCount = newIndex.size();
    {
        std::unique_lock<std::shared_mutex> lock(g_indexMutex);
        g_excludePatterns = std::move(localExcludes);
        g_index.swap(newIndex);
    }

    progress.maybeEmit(finalCount, true);
    LOGI("Indexed %zu files", finalCount);
}

JNIEXPORT jboolean JNICALL
Java_com_devson_findev_FileIndexerNative_upsertPath(
        JNIEnv* env, jobject, jstring jPath, jboolean includeHidden) {
    const char* rawPath = env->GetStringUTFChars(jPath, nullptr);
    std::string fullPath(rawPath);
    env->ReleaseStringUTFChars(jPath, rawPath);

    struct stat st{};
    if (lstat(fullPath.c_str(), &st) != 0 || S_ISLNK(st.st_mode)) {
        std::unique_lock<std::shared_mutex> lock(g_indexMutex);
        g_index.erase(fullPath);
        return JNI_FALSE;
    }

    auto slash = fullPath.rfind('/');
    std::string name = (slash == std::string::npos) ? fullPath : fullPath.substr(slash + 1);
    bool showHidden = (includeHidden == JNI_TRUE);

    std::unique_lock<std::shared_mutex> lock(g_indexMutex);
    if (shouldExclude(name, showHidden, g_excludePatterns)) {
        g_index.erase(fullPath);
        return JNI_FALSE;
    }

    bool isDir = S_ISDIR(st.st_mode);
    std::string ext = extractExtLower(name, isDir);
    g_index[fullPath] = {name, fullPath, ext, st.st_size, (long long)st.st_mtime * 1000LL, isDir};
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_devson_findev_FileIndexerNative_removePath(JNIEnv* env, jobject, jstring jPath) {
    const char* rawPath = env->GetStringUTFChars(jPath, nullptr);
    std::string fullPath(rawPath);
    env->ReleaseStringUTFChars(jPath, rawPath);

    std::unique_lock<std::shared_mutex> lock(g_indexMutex);
    bool erased = g_index.erase(fullPath) > 0;
    std::string prefix = fullPath + "/";
    for (auto it = g_index.begin(); it != g_index.end(); ) {
        if (it->first.rfind(prefix, 0) == 0) {
            it = g_index.erase(it);
            erased = true;
        } else {
            ++it;
        }
    }
    return erased ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_devson_findev_FileIndexerNative_saveSnapshot(JNIEnv* env, jobject, jstring jSnapshotPath) {
    const char* rawPath = env->GetStringUTFChars(jSnapshotPath, nullptr);
    std::string path(rawPath);
    env->ReleaseStringUTFChars(jSnapshotPath, rawPath);

    std::ofstream out(path, std::ios::binary | std::ios::trunc);
    if (!out.is_open()) return JNI_FALSE;

    std::shared_lock<std::shared_mutex> lock(g_indexMutex);
    uint32_t magic = SNAPSHOT_MAGIC;
    uint32_t version = SNAPSHOT_VERSION;
    uint32_t count = static_cast<uint32_t>(g_index.size());
    out.write(reinterpret_cast<const char*>(&magic), sizeof(magic));
    out.write(reinterpret_cast<const char*>(&version), sizeof(version));
    out.write(reinterpret_cast<const char*>(&count), sizeof(count));

    for (const auto& [k, e] : g_index) {
        writeString(out, e.name);
        writeString(out, e.path);
        writeString(out, e.ext);
        int64_t sizeVal = static_cast<int64_t>(e.size);
        int64_t modVal = static_cast<int64_t>(e.modified);
        uint8_t isDirVal = e.isDir ? 1 : 0;
        out.write(reinterpret_cast<const char*>(&sizeVal), sizeof(sizeVal));
        out.write(reinterpret_cast<const char*>(&modVal), sizeof(modVal));
        out.write(reinterpret_cast<const char*>(&isDirVal), sizeof(isDirVal));
    }
    return out.good() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_devson_findev_FileIndexerNative_loadSnapshot(JNIEnv* env, jobject, jstring jSnapshotPath) {
    const char* rawPath = env->GetStringUTFChars(jSnapshotPath, nullptr);
    std::string path(rawPath);
    env->ReleaseStringUTFChars(jSnapshotPath, rawPath);

    std::ifstream in(path, std::ios::binary);
    if (!in.is_open()) return 0;

    uint32_t magic = 0, version = 0, count = 0;
    if (!in.read(reinterpret_cast<char*>(&magic), sizeof(magic)) ||
        !in.read(reinterpret_cast<char*>(&version), sizeof(version)) ||
        !in.read(reinterpret_cast<char*>(&count), sizeof(count))) {
        return 0;
    }
    if (magic != SNAPSHOT_MAGIC || version != SNAPSHOT_VERSION || count > 2000000) {
        return 0;
    }

    std::unordered_map<std::string, FileEntry> loaded;
    loaded.reserve(count);
    for (uint32_t i = 0; i < count; i++) {
        FileEntry e;
        int64_t sizeVal = 0, modVal = 0;
        uint8_t isDirVal = 0;
        if (!readString(in, e.name) ||
            !readString(in, e.path) ||
            !readString(in, e.ext) ||
            !in.read(reinterpret_cast<char*>(&sizeVal), sizeof(sizeVal)) ||
            !in.read(reinterpret_cast<char*>(&modVal), sizeof(modVal)) ||
            !in.read(reinterpret_cast<char*>(&isDirVal), sizeof(isDirVal))) {
            return 0;
        }
        e.size = sizeVal;
        e.modified = modVal;
        e.isDir = (isDirVal != 0);
        loaded[e.path] = std::move(e);
    }

    size_t loadedCount = loaded.size();
    {
        std::unique_lock<std::shared_mutex> lock(g_indexMutex);
        g_index.swap(loaded);
    }
    LOGI("Loaded snapshot with %zu files", loadedCount);
    return static_cast<jint>(loadedCount);
}

JNIEXPORT jint JNICALL
Java_com_devson_findev_FileIndexerNative_getFileCount(JNIEnv*, jobject) {
    std::shared_lock<std::shared_mutex> lock(g_indexMutex);
    return (jint)g_index.size();
}

JNIEXPORT jstring JNICALL
Java_com_devson_findev_FileIndexerNative_getExtensionCounts(JNIEnv* env, jobject) {
    std::unordered_map<std::string, int> counts;
    {
        std::shared_lock<std::shared_mutex> lock(g_indexMutex);
        for (const auto& [k, e] : g_index) {
            if (!e.isDir && !e.ext.empty()) {
                counts[e.ext]++;
            }
        }
    }

    std::vector<std::pair<std::string, int>> sorted(counts.begin(), counts.end());
    std::sort(sorted.begin(), sorted.end(), [](const auto& a, const auto& b) {
        if (a.second != b.second) return a.second > b.second;
        return a.first < b.first;
    });

    std::string json = "{\"extensions\":[";
    for (size_t i = 0; i < sorted.size(); i++) {
        if (i > 0) json += ',';
        json += "{\"ext\":\"" + escapeJson(sorted[i].first) + "\",\"count\":" + std::to_string(sorted[i].second) + "}";
    }
    json += "]}";
    return env->NewStringUTF(json.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_devson_findev_FileIndexerNative_search(
        JNIEnv* env, jobject, jstring jQuery, jint offset, jint maxResults, jstring jtype,
        jboolean searchInPath, jobjectArray jExtensions, jboolean prefixExtensionMatch) {

    const char* query = env->GetStringUTFChars(jQuery, nullptr);
    const char* type  = env->GetStringUTFChars(jtype, nullptr);
    std::string q(query), t(type);
    env->ReleaseStringUTFChars(jQuery, query);
    env->ReleaseStringUTFChars(jtype, type);

    std::vector<std::string> exts;
    if (jExtensions != nullptr) {
        jsize extLen = env->GetArrayLength(jExtensions);
        for (jsize i = 0; i < extLen; i++) {
            auto js = (jstring)env->GetObjectArrayElement(jExtensions, i);
            const char* s = env->GetStringUTFChars(js, nullptr);
            std::string extStr(s);
            std::transform(extStr.begin(), extStr.end(), extStr.begin(), ::tolower);
            if (!extStr.empty()) exts.push_back(extStr);
            env->ReleaseStringUTFChars(js, s);
        }
    }
    bool prefixMatch = (prefixExtensionMatch == JNI_TRUE);

    std::shared_lock<std::shared_mutex> lock(g_indexMutex);
    std::vector<const FileEntry*> matched;
    matched.reserve(512);

    if (t == "fuzzy" && !q.empty()) {
        std::string lq = q;
        std::transform(lq.begin(), lq.end(), lq.begin(), ::tolower);
        for (const auto& [k, e] : g_index) {
            if (!matchesExtensions(e, exts, prefixMatch)) continue;
            const std::string& target = searchInPath ? e.path : e.name;
            if (fuzzyMatch(target, lq)) matched.push_back(&e);
        }
        std::sort(matched.begin(), matched.end(),
            [](const FileEntry* a, const FileEntry* b){ return a->modified > b->modified; });
    } else {
        std::vector<std::string> parts;
        std::string lq = q;
        std::transform(lq.begin(), lq.end(), lq.begin(), ::tolower);
        std::string tok;
        for (char c : lq) {
            if (c == ' ') { if (!tok.empty()) { parts.push_back(tok); tok.clear(); } }
            else tok += c;
        }
        if (!tok.empty()) parts.push_back(tok);

        for (const auto& [k, e] : g_index) {
            if (!matchesExtensions(e, exts, prefixMatch)) continue;
            if (parts.empty()) {
                matched.push_back(&e);
                continue;
            }
            std::string target = searchInPath ? e.path : e.name;
            std::transform(target.begin(), target.end(), target.begin(), ::tolower);
            bool ok = true;
            for (const auto& p : parts) if (target.find(p) == std::string::npos) { ok = false; break; }
            if (ok) matched.push_back(&e);
        }
        std::sort(matched.begin(), matched.end(), [&parts](const FileEntry* a, const FileEntry* b){
            if (a->isDir != b->isDir) return a->isDir > b->isDir;
            if (parts.empty()) return a->modified > b->modified;
            return a->name.size() < b->name.size();
        });
    }

    int totalCount = static_cast<int>(matched.size());
    int startIdx = std::max(0, static_cast<int>(offset));
    int endIdx = std::min(totalCount, startIdx + std::max(0, static_cast<int>(maxResults)));

    std::string json = "{\"totalCount\":" + std::to_string(totalCount) + ",\"results\":[";
    for (int i = startIdx; i < endIdx; i++) {
        const FileEntry* e = matched[i];
        if (i > startIdx) json += ',';
        json += "{\"name\":\"" + escapeJson(e->name) + "\","
                "\"path\":\"" + escapeJson(e->path) + "\","
                "\"ext\":\"" + escapeJson(e->ext) + "\","
                "\"size\":"  + std::to_string(e->size) + ","
                "\"modified\":" + std::to_string(e->modified) + ","
                "\"isDirectory\":" + (e->isDir ? "true" : "false") + "}";
    }
    json += "]}";

    return env->NewStringUTF(json.c_str());
}

} // extern "C"
