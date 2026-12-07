#include <jni.h>
#include <string>
#include <vector>
#include <unordered_map>
#include <algorithm>
#include <mutex>
#include <cctype>

struct TrieNode {
    std::unordered_map<char, TrieNode*> children;
    int freq = 0;
    bool isEnd = false;
};

static TrieNode* enRoot = new TrieNode();
static TrieNode* bnRoot = new TrieNode();
static std::unordered_map<std::string, std::unordered_map<std::string, int>> bigramMap;
static std::mutex engineMutex;

static std::string toLowerAscii(const std::string& s) {
    std::string out = s;
    for (char& c : out) {
        if (c >= 'A' && c <= 'Z') c = c + ('a' - 'A');
    }
    return out;
}

static void insertWordInternal(TrieNode* root, const std::string& word, int freq) {
    if (word.empty() || word.size() > 64) return;
    TrieNode* curr = root;
    for (unsigned char ch : word) {
        char c = static_cast<char>(ch);
        auto it = curr->children.find(c);
        if (it == curr->children.end()) {
            TrieNode* node = new TrieNode();
            curr->children[c] = node;
            curr = node;
        } else {
            curr = it->second;
        }
    }
    curr->isEnd = true;
    curr->freq += freq;
}

static void dfsCollect(TrieNode* node, std::string& current, std::vector<std::pair<std::string, int>>& results, int maxScan) {
    if (!node || results.size() >= static_cast<size_t>(maxScan)) return;
    if (node->isEnd) {
        results.push_back({current, node->freq});
    }
    for (auto& kv : node->children) {
        current.push_back(kv.first);
        dfsCollect(kv.second, current, results, maxScan);
        current.pop_back();
        if (results.size() >= static_cast<size_t>(maxScan)) return;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_rifad_riboard_NativeDictEngine_nativeInsertWord(
        JNIEnv* env, jobject, jstring jWord, jint freq, jboolean isBangla) {
    if (!jWord) return;
    const char* cStr = env->GetStringUTFChars(jWord, nullptr);
    if (!cStr) return;
    std::string word(cStr);
    env->ReleaseStringUTFChars(jWord, cStr);

    std::lock_guard<std::mutex> lock(engineMutex);
    if (isBangla) {
        insertWordInternal(bnRoot, word, freq);
    } else {
        insertWordInternal(enRoot, toLowerAscii(word), freq);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_rifad_riboard_NativeDictEngine_nativeInsertBulk(
        JNIEnv* env, jobject, jobjectArray jWords, jboolean isBangla) {
    if (!jWords) return;
    jsize len = env->GetArrayLength(jWords);
    std::lock_guard<std::mutex> lock(engineMutex);
    TrieNode* targetRoot = isBangla ? bnRoot : enRoot;

    for (jsize i = 0; i < len; ++i) {
        jstring jStr = (jstring)env->GetObjectArrayElement(jWords, i);
        if (!jStr) continue;
        const char* cStr = env->GetStringUTFChars(jStr, nullptr);
        if (cStr) {
            std::string w(cStr);
            env->ReleaseStringUTFChars(jStr, cStr);
            if (isBangla) insertWordInternal(targetRoot, w, 10);
            else insertWordInternal(targetRoot, toLowerAscii(w), 10);
        }
        env->DeleteLocalRef(jStr);
    }
}
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_rifad_riboard_NativeDictEngine_nativeGetSuggestions(
        JNIEnv* env, jobject, jstring jPrefix, jboolean isBangla, jint limit) {
    jclass stringClass = env->FindClass("java/lang/String");
    if (!jPrefix) return env->NewObjectArray(0, stringClass, nullptr);

    const char* cStr = env->GetStringUTFChars(jPrefix, nullptr);
    if (!cStr) return env->NewObjectArray(0, stringClass, nullptr);
    std::string prefix(cStr);
    env->ReleaseStringUTFChars(jPrefix, cStr);

    std::lock_guard<std::mutex> lock(engineMutex);
    TrieNode* curr = isBangla ? bnRoot : enRoot;
    std::string searchKey = isBangla ? prefix : toLowerAscii(prefix);

    for (unsigned char ch : searchKey) {
        auto it = curr->children.find(static_cast<char>(ch));
        if (it == curr->children.end()) {
            return env->NewObjectArray(0, stringClass, nullptr);
        }
        curr = it->second;
    }

    std::vector<std::pair<std::string, int>> matches;
    std::string temp = searchKey;
    dfsCollect(curr, temp, matches, 250);

    std::sort(matches.begin(), matches.end(), [](const auto& a, const auto& b) {
        return a.second > b.second;
    });

    std::vector<std::string> finalWords;
    for (const auto& item : matches) {
        if (item.first != searchKey) {
            finalWords.push_back(item.first);
            if (finalWords.size() >= static_cast<size_t>(limit)) break;
        }
    }

    jobjectArray ret = env->NewObjectArray(finalWords.size(), stringClass, nullptr);
    for (size_t i = 0; i < finalWords.size(); ++i) {
        jstring s = env->NewStringUTF(finalWords[i].c_str());
        env->SetObjectArrayElement(ret, i, s);
        env->DeleteLocalRef(s);
    }
    return ret;
}

extern "C" JNIEXPORT void JNICALL
Java_com_rifad_riboard_NativeDictEngine_nativeLearnBigram(
        JNIEnv* env, jobject, jstring jPrev, jstring jNext) {
    if (!jPrev || !jNext) return;
    const char* pStr = env->GetStringUTFChars(jPrev, nullptr);
    const char* nStr = env->GetStringUTFChars(jNext, nullptr);
    if (pStr && nStr) {
        std::string prev = toLowerAscii(pStr);
        std::string next(nStr);
        std::lock_guard<std::mutex> lock(engineMutex);
        bigramMap[prev][next] += 1;
    }
    if (pStr) env->ReleaseStringUTFChars(jPrev, pStr);
    if (nStr) env->ReleaseStringUTFChars(jNext, nStr);
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_rifad_riboard_NativeDictEngine_nativeGetNextWords(
        JNIEnv* env, jobject, jstring jPrev, jint limit) {
    jclass stringClass = env->FindClass("java/lang/String");
    if (!jPrev) return env->NewObjectArray(0, stringClass, nullptr);

    const char* pStr = env->GetStringUTFChars(jPrev, nullptr);
    if (!pStr) return env->NewObjectArray(0, stringClass, nullptr);
    std::string prev = toLowerAscii(pStr);
    env->ReleaseStringUTFChars(jPrev, pStr);

    std::lock_guard<std::mutex> lock(engineMutex);
    auto it = bigramMap.find(prev);
    if (it == bigramMap.end()) {
        return env->NewObjectArray(0, stringClass, nullptr);
    }

    std::vector<std::pair<std::string, int>> list(it->second.begin(), it->second.end());
    std::sort(list.begin(), list.end(), [](const auto& a, const auto& b) {
        return a.second > b.second;
    });

    size_t count = std::min(list.size(), static_cast<size_t>(limit));
    jobjectArray ret = env->NewObjectArray(count, stringClass, nullptr);
    for (size_t i = 0; i < count; ++i) {
        jstring s = env->NewStringUTF(list[i].first.c_str());
        env->SetObjectArrayElement(ret, i, s);
        env->DeleteLocalRef(s);
    }
    return ret;
}
