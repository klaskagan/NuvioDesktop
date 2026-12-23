// Java strings for native text, shared by the player bridges (NUVIO-BUG-159).
//
// JNI's own UTF calls (NewStringUTF, GetStringUTFChars) speak Java's "modified UTF-8": a character
// outside the BMP, such as an emoji in a track or chapter name, is two 3-byte surrogates there.
// Passing them the standard UTF-8 that mpv uses broke the text, and with it the whole track list,
// so audio and subtitle switching did nothing for that file. Go through UTF-16 instead.
//
// Bytes that are not valid UTF-8 (a mislabelled title) become U+FFFD, never a failed call.
// NativeSharedHelpersTest covers it.
#pragma once

#include <cstddef>
#include <cstdint>
#include <jni.h>
#include <string>
#include <vector>

inline std::vector<jchar> nuvioUtf8ToUtf16(const std::string &text) {
    std::vector<jchar> out;
    out.reserve(text.size());
    const size_t size = text.size();
    size_t i = 0;
    while (i < size) {
        const auto lead = static_cast<unsigned char>(text[i]);
        if (lead < 0x80) {
            out.push_back(lead);
            i++;
            continue;
        }
        const int extra = lead >= 0xF0 && lead <= 0xF4 ? 3 : lead >= 0xE0 && lead < 0xF0 ? 2 : lead >= 0xC2 && lead < 0xE0 ? 1 : 0;
        uint32_t code = extra == 3 ? lead & 0x07 : extra == 2 ? lead & 0x0F : lead & 0x1F;
        size_t next = i + 1;
        int read = 0;
        while (read < extra && next < size && (static_cast<unsigned char>(text[next]) & 0xC0) == 0x80) {
            code = (code << 6) | (static_cast<unsigned char>(text[next]) & 0x3F);
            next++;
            read++;
        }
        const bool valid = extra > 0 && read == extra &&
            !(extra == 2 && (code < 0x800 || (code >= 0xD800 && code <= 0xDFFF))) &&
            !(extra == 3 && (code < 0x10000 || code > 0x10FFFF));
        if (!valid) {
            out.push_back(0xFFFD);
        } else if (code >= 0x10000) {
            code -= 0x10000;
            out.push_back(static_cast<jchar>(0xD800 + (code >> 10)));
            out.push_back(static_cast<jchar>(0xDC00 + (code & 0x3FF)));
        } else {
            out.push_back(static_cast<jchar>(code));
        }
        i = next;
    }
    return out;
}

inline std::string nuvioUtf16ToUtf8(const jchar *chars, size_t size) {
    std::string out;
    out.reserve(size);
    for (size_t i = 0; i < size; i++) {
        uint32_t code = chars[i];
        if (code >= 0xD800 && code <= 0xDFFF) {
            const bool pair = code < 0xDC00 && i + 1 < size && chars[i + 1] >= 0xDC00 && chars[i + 1] <= 0xDFFF;
            code = pair ? 0x10000 + ((code - 0xD800) << 10) + (chars[++i] - 0xDC00) : 0xFFFD;
        }
        if (code < 0x80) {
            out.push_back(static_cast<char>(code));
        } else if (code < 0x800) {
            out.push_back(static_cast<char>(0xC0 | (code >> 6)));
            out.push_back(static_cast<char>(0x80 | (code & 0x3F)));
        } else if (code < 0x10000) {
            out.push_back(static_cast<char>(0xE0 | (code >> 12)));
            out.push_back(static_cast<char>(0x80 | ((code >> 6) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | (code & 0x3F)));
        } else {
            out.push_back(static_cast<char>(0xF0 | (code >> 18)));
            out.push_back(static_cast<char>(0x80 | ((code >> 12) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | ((code >> 6) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | (code & 0x3F)));
        }
    }
    return out;
}

inline jstring nuvioNewJavaString(JNIEnv *env, const std::string &utf8) {
    const std::vector<jchar> chars = nuvioUtf8ToUtf16(utf8);
    static const jchar empty = 0;
    return env->NewString(chars.empty() ? &empty : chars.data(), static_cast<jsize>(chars.size()));
}

inline std::string nuvioJavaStringUtf8(JNIEnv *env, jstring text) {
    if (!text) return {};
    const jchar *chars = env->GetStringChars(text, nullptr);
    if (!chars) return {};
    std::string out = nuvioUtf16ToUtf8(chars, static_cast<size_t>(env->GetStringLength(text)));
    env->ReleaseStringChars(text, chars);
    return out;
}
