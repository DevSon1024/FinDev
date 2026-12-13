#include <jni.h>
#include <string>
#include <vector>
#include <unordered_map>
#include <algorithm>
#include <chrono>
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
static std::vector<std::string> g_skipDirs = {"proc", "sys", "dev", "acct", "cache", "data"};
static std::vector<std::string> g_excludePatterns;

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

static bool shouldExclude(const std::string& name, bool includeHidden) {
    if (!includeHidden && !name.empty() && name[0] == '.') return true;
    for (auto& s : g_skipDirs)
        if (s == name) return true;
    for (auto& pat : g_excludePatterns) {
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

static void walkDir(const std::string& dirPath, bool includeHidden, ProgressContext& progress) {
    DIR* dir = opendir(dirPath.c_str());
    if (!dir) return;

    struct dirent* entry;
    while ((entry = readdir(dir)) != nullptr) {
        std::string name = entry->d_name;
        if (name == "." || name == "..") continue;
        if (shouldExclude(name, includeHidden)) continue;

        std::string fullPath = dirPath + "/" + name;

        struct stat st{};
        if (stat(fullPath.c_str(), &st) != 0) continue;

        bool isDir = S_ISDIR(st.st_mode);
        std::string ext = extractExtLower(name, isDir);
        g_index[fullPath] = {name, fullPath, ext, st.st_size, (long long)st.st_mtime * 1000LL, isDir};
        progress.maybeEmit(g_index.size());

        if (isDir) walkDir(fullPath, includeHidden, progress);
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

extern "C" {

JNIEXPORT void JNICALL
Java_com_devson_findev_FileIndexerNative_rebuild(
        JNIEnv* env, jobject, jobjectArray dirs, jobjectArray excludes, jboolean includeHidden, jobject listener) {

    g_index.clear();
    g_excludePatterns.clear();
    bool showHidden = (includeHidden == JNI_TRUE);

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
            g_excludePatterns.emplace_back(s);
            env->ReleaseStringUTFChars(js, s);
        }
    }

    jsize dlen = env->GetArrayLength(dirs);
    for (jsize i = 0; i < dlen; i++) {
        auto js = (jstring)env->GetObjectArrayElement(dirs, i);
        const char* s = env->GetStringUTFChars(js, nullptr);
        walkDir(s, showHidden, progress);
        env->ReleaseStringUTFChars(js, s);
    }

    progress.maybeEmit(g_index.size(), true);
    LOGI("Indexed %zu files", g_index.size());
}

JNIEXPORT jint JNICALL
Java_com_devson_findev_FileIndexerNative_getFileCount(JNIEnv*, jobject) {
    return (jint)g_index.size();
}

JNIEXPORT jstring JNICALL
Java_com_devson_findev_FileIndexerNative_getExtensionCounts(JNIEnv* env, jobject) {
    std::unordered_map<std::string, int> counts;
    for (const auto& [k, e] : g_index) {
        if (!e.isDir && !e.ext.empty()) {
            counts[e.ext]++;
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
        JNIEnv* env, jobject, jstring jQuery, jint maxResults, jstring jtype,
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

    std::string json = "{\"results\":[";
    int count = 0;
    for (auto* e : matched) {
        if (count >= maxResults) break;
        if (count > 0) json += ',';
        json += "{\"name\":\"" + escapeJson(e->name) + "\","
                "\"path\":\"" + escapeJson(e->path) + "\","
                "\"ext\":\"" + escapeJson(e->ext) + "\","
                "\"size\":"  + std::to_string(e->size) + ","
                "\"modified\":" + std::to_string(e->modified) + ","
                "\"isDirectory\":" + (e->isDir ? "true" : "false") + "}";
        count++;
    }
    json += "]}";

    return env->NewStringUTF(json.c_str());
}

} // extern "C"
