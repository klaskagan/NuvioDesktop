// Live-player registry shared by the Linux and Windows bridges (NUVIO-BUG-128).
//
// A player handle is an id in this registry, never the player's address. Kotlin reads with a
// handle it captured earlier (snapshot() makes a dozen calls with one) while a buffered quality
// promotion disposes that handle on the teardown thread (nuvio-player-dispose). Turning the handle
// straight back into the player used a freed player: Linux cast it to its Player and
// mpv_terminate_destroy freed the core under a reader (the JVM aborted in mpv's misc/dispatch.c),
// Windows dereferenced a heap shared_ptr holder that dispose had deleted.
//
// Every entry point resolves its handle through a Call: a disposed handle resolves to null and the
// call returns its empty value. remove() takes the handle out, so no new call can reach the
// player, and waits for the calls already inside it before the bridge destroys mpv.
// QualityMpv keeps such a call open for as long as quality_bridge.h uses the raw mpv handle.
// The macOS bridge has the same design for Objective-C players (NUVIO-BUG-125).
// NativeBridgeDisposeRaceLiveTest covers it.
//
// PlayerRef is what a call holds: Player * on Linux, std::shared_ptr<WindowsMpvWebPlayer> on
// Windows. Include after the player type is complete and <jni.h> is included.
#pragma once

#include <condition_variable>
#include <memory>
#include <mutex>
#include <unordered_map>
#include <utility>

template <typename PlayerRef>
class NuvioPlayerRegistry {
    struct Slot {
        PlayerRef player{};
        int callsInFlight = 0;
    };
    // Never destroyed: a bridge call during JVM shutdown must not lock a destroyed mutex.
    static inline std::mutex &lock_ = *new std::mutex;
    static inline std::condition_variable &callsFinished_ = *new std::condition_variable;
    static inline auto &slots_ = *new std::unordered_map<jlong, std::shared_ptr<Slot>>;
    static inline jlong nextHandle_ = 1;

public:
    // Ids are never reused, so a stale handle (a captured Long, a window property) stays dead.
    static jlong add(PlayerRef player) {
        auto slot = std::make_shared<Slot>();
        slot->player = std::move(player);
        std::lock_guard<std::mutex> guard(lock_);
        jlong handle = nextHandle_++;
        slots_[handle] = slot;
        return handle;
    }

    // Holds a live player for the length of one JNI call (or one window callback).
    class Call {
    public:
        explicit Call(jlong handle) {
            if (!handle) return;
            std::lock_guard<std::mutex> guard(lock_);
            auto found = slots_.find(handle);
            if (found == slots_.end()) return;
            slot_ = found->second;
            slot_->callsInFlight++;
            player = slot_->player;
        }
        ~Call() {
            // Dropped before the count, so a finished call never holds the player past dispose.
            player = PlayerRef{};
            if (!slot_) return;
            std::lock_guard<std::mutex> guard(lock_);
            if (--slot_->callsInFlight == 0) callsFinished_.notify_all();
        }
        Call(const Call &) = delete;
        Call &operator=(const Call &) = delete;
        PlayerRef player{};

    private:
        std::shared_ptr<Slot> slot_;
    };

    // Removes the handle so no new call can reach the player, then waits for the calls already in
    // it. Run it on Kotlin's teardown thread, never on a thread a call in flight may wait for.
    // Returns an empty PlayerRef for an unknown or already disposed handle.
    static PlayerRef remove(jlong handle) {
        std::unique_lock<std::mutex> guard(lock_);
        auto found = slots_.find(handle);
        if (found == slots_.end()) return PlayerRef{};
        auto slot = found->second;
        slots_.erase(found);
        callsFinished_.wait(guard, [&] { return slot->callsInFlight == 0; });
        PlayerRef player = std::move(slot->player);
        slot->player = PlayerRef{};
        return player;
    }

    // The player's mpv handle, valid for this object's lifetime: it holds the player's call open,
    // so dispose cannot destroy that handle under quality_bridge.h. Returned by value from
    // qualityActiveMpv (C++17 guaranteed copy elision; it can be neither copied nor moved).
    template <typename MpvHandle>
    class QualityMpv {
    public:
        explicit QualityMpv(jlong handle) : call_(handle), mpv_(call_.player ? call_.player->qualityHandle() : nullptr) {}
        operator MpvHandle *() const { return mpv_; }

    private:
        Call call_;
        MpvHandle *mpv_;
    };
};
