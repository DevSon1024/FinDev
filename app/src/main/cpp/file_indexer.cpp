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
    long long size;
    long long modified;
    bool isDir;
};

// Global index
static std::unordered_map<std::string, FileEntry> g_index;
static std::vector<std::string> g_skipDirs = {"proc", "sys", "dev", "acct", "cache", "data"};
static std::vector<std::string> g_excludePatterns;

static bool shouldExclude(const std::string& name, bool includeHidden) {
    if (!includeHidden && !name.empty() && name[0] == '.') return true;
    for (auto& s : g_skipDirs)
        if (s == name) return true;
    for (auto& pat : g_excludePatterns) {
        // simple wildcard: * matches any sequence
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
        g_index[fullPath] = {name, fullPath, st.st_size, (long long)st.st_mtime * 1000LL, isDir};
        progress.maybeEmit(g_index.size());

        if (isDir) walkDir(fullPath, includeHidden, progress);
    }
    closedir(dir);
}

// Fuzzy match: subsequence
static bool fuzzyMatch(const std::string& text, const std::string& pattern) {
    size_t pi = 0;
    for (char c : text) {
        if (pi < pattern.size() && tolower(c) == tolower(pattern[pi])) pi++;
    }
    return pi == pattern.size();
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

// Returns JSON string for search results
JNIEXPORT jstring JNICALL
Java_com_devson_findev_FileIndexerNative_search(
        JNIEnv* env, jobject, jstring jQuery, jint maxResults, jstring jtype, jboolean searchInPath) {

    const char* query = env->GetStringUTFChars(jQuery, nullptr);
    const char* type  = env->GetStringUTFChars(jtype, nullptr);
    std::string q(query), t(type);
    env->ReleaseStringUTFChars(jQuery, query);
    env->ReleaseStringUTFChars(jtype, type);

    std::vector<const FileEntry*> matched;
    matched.reserve(512);

    if (t == "fuzzy") {
        std::string lq = q;
        std::transform(lq.begin(), lq.end(), lq.begin(), ::tolower);
        for (auto& [k, e] : g_index) {
            const std::string& target = searchInPath ? e.path : e.name;
            if (fuzzyMatch(target, lq)) matched.push_back(&e);
        }
        std::sort(matched.begin(), matched.end(),
            [](const FileEntry* a, const FileEntry* b){ return a->modified > b->modified; });
    } else {
        // string: split by space, all parts must match
        std::vector<std::string> parts;
        std::string lq = q;
        std::transform(lq.begin(), lq.end(), lq.begin(), ::tolower);
        std::string tok;
        for (char c : lq) {
            if (c == ' ') { if (!tok.empty()) { parts.push_back(tok); tok.clear(); } }
            else tok += c;
        }
        if (!tok.empty()) parts.push_back(tok);

        for (auto& [k, e] : g_index) {
            std::string target = searchInPath ? e.path : e.name;
            std::transform(target.begin(), target.end(), target.begin(), ::tolower);
            bool ok = true;
            for (auto& p : parts) if (target.find(p) == std::string::npos) { ok = false; break; }
            if (ok) matched.push_back(&e);
        }
        std::sort(matched.begin(), matched.end(), [](const FileEntry* a, const FileEntry* b){
            if (a->isDir != b->isDir) return a->isDir > b->isDir;
            return a->name.size() < b->name.size();
        });
    }

    // Build JSON manually (avoid dependency)
    std::string json = "{\"results\":[";
    int count = 0;
    for (auto* e : matched) {
        if (count >= maxResults) break;
        if (count > 0) json += ',';
        json += "{\"name\":\"" + e->name + "\","
                "\"path\":\"" + e->path + "\","
                "\"size\":"  + std::to_string(e->size) + ","
                "\"modified\":" + std::to_string(e->modified) + ","
                "\"isDirectory\":" + (e->isDir ? "true" : "false") + "}";
        count++;
    }
    json += "]}";

    return env->NewStringUTF(json.c_str());
}

} // extern "C"
