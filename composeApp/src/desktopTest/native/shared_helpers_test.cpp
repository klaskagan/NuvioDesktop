// Built and run by NativeSharedHelpersTest: the shared bridge helpers that need no player or window.
#include "../../desktopMain/native/shared/bounded_join.h"
#include "../../desktopMain/native/shared/jni_strings.h"

#include <atomic>
#include <cstdio>
#include <cstdlib>

using namespace std::chrono_literals;

static void check(bool ok, const char *what) {
    if (ok) return;
    std::fprintf(stderr, "FAILED: %s\n", what);
    std::exit(1);
}

static std::string roundTrip(const std::string &text) {
    const auto utf16 = nuvioUtf8ToUtf16(text);
    return nuvioUtf16ToUtf8(utf16.data(), utf16.size());
}

// NUVIO-BUG-159
static void strings() {
    const std::string flag = "\xF0\x9F\x87\xB1\xF0\x9F\x87\xB9 Lietuvi\xC5\xB3 \xE2\x82\xAC";
    check(roundTrip(flag) == flag, "emoji, two-byte and three-byte text survives");
    check(nuvioUtf8ToUtf16("\xF0\x9F\x98\x80") == std::vector<jchar>({0xD83D, 0xDE00}), "an emoji is one surrogate pair");
    check(nuvioUtf8ToUtf16("").empty(), "empty text stays empty");
    check(nuvioUtf8ToUtf16("caf\xE9!") == std::vector<jchar>({'c', 'a', 'f', 0xFFFD, '!'}), "a Latin-1 byte is replaced, the rest kept");
    check(nuvioUtf8ToUtf16("a\xF0\x9F") == std::vector<jchar>({'a', 0xFFFD}), "a cut-off character is replaced");
    check(nuvioUtf8ToUtf16("\xED\xA0\xBD") == std::vector<jchar>({0xFFFD}), "an encoded surrogate is replaced");
    const jchar lone[] = {'a', 0xD83D, 'b'};
    check(nuvioUtf16ToUtf8(lone, 3) == "a\xEF\xBF\xBD" "b", "a lone surrogate is replaced");
}

// NUVIO-BUG-164: the player's shape in the Windows bridge. The threads hold it alive, it holds them as members.
struct Player : std::enable_shared_from_this<Player> {
    std::thread worker;
    std::atomic_bool release{false};
    std::atomic_bool *coreFreed;
    std::atomic_bool *freedWhileRunning;
    std::atomic_bool running{false};

    void start() {
        running = true;
        worker = std::thread([self = shared_from_this()] {
            while (!self->release) std::this_thread::sleep_for(1ms);
            self->running = false;
        });
    }
    void freeCore() {
        if (running) *freedWhileRunning = true;
        *coreFreed = true;
    }
    bool shutdown() {
        const bool ended = nuvioJoinWithin(worker, 50ms, [self = shared_from_this()] { self->freeCore(); });
        if (ended) freeCore();
        return ended;
    }
};

static void boundedJoin() {
    for (const bool stalls : {false, true}) {
        std::atomic_bool coreFreed{false}, freedWhileRunning{false};
        auto player = std::make_shared<Player>();
        player->coreFreed = &coreFreed;
        player->freedWhileRunning = &freedWhileRunning;
        player->start();
        if (!stalls) player->release = true;
        check(player->shutdown() == !stalls, "shutdown says whether the thread ended in time");
        check(coreFreed == !stalls, "the core is freed only once its thread is gone");
        std::weak_ptr<Player> alive = player;
        Player *raw = player.get();
        // Dispose drops the last outside reference; the stalled thread still holds the player.
        player.reset();
        if (stalls) {
            check(!alive.expired(), "the stalled thread keeps its player");
            raw->release = true;
        }
        for (int i = 0; i < 5000 && !(alive.expired() && coreFreed); i++) std::this_thread::sleep_for(1ms);
        check(alive.expired() && coreFreed && !freedWhileRunning, "a late thread still releases the player and its core");
    }
    std::thread none;
    check(nuvioJoinWithin(none, 1ms), "a thread that never started counts as ended");
}

int main() {
    strings();
    boundedJoin();
    std::puts("ok");
}
