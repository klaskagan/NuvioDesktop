// Waits a bounded time for a thread to end, for the Windows player's shutdown (NUVIO-BUG-164).
//
// Shutdown must always complete: a thread that never returns must not strand the player's windows.
// The waiter owns the thread it joins. It used to hold a reference to the player's std::thread
// member: once the wait gave up, the player could be destroyed while the stalled thread still ran,
// and destroying a joinable std::thread ends the process (std::terminate).
//
// NativeSharedHelpersTest covers it.
#pragma once

#include <chrono>
#include <condition_variable>
#include <functional>
#include <memory>
#include <mutex>
#include <thread>
#include <utility>

// Returns true when the thread ended in time (or was not running). Otherwise returns false, and
// whenIdle runs once the thread does end: what the thread may still use is released there, never
// under it. whenIdle must own what it touches, and never runs if the thread never ends.
inline bool nuvioJoinWithin(std::thread &thread, std::chrono::milliseconds timeout, std::function<void()> whenIdle = {}) {
    if (!thread.joinable()) return true;
    struct State {
        std::mutex mutex;
        std::condition_variable ended;
        bool finished = false;
        bool abandoned = false;
    };
    auto state = std::make_shared<State>();
    std::thread waiter([owned = std::move(thread), state, whenIdle = std::move(whenIdle)]() mutable {
        owned.join();
        bool late;
        {
            std::lock_guard<std::mutex> lock(state->mutex);
            state->finished = true;
            late = state->abandoned;
        }
        state->ended.notify_one();
        if (late && whenIdle) whenIdle();
    });
    bool finished;
    {
        std::unique_lock<std::mutex> lock(state->mutex);
        finished = state->ended.wait_for(lock, timeout, [&] { return state->finished; });
        state->abandoned = !finished;
    }
    if (finished) waiter.join();
    else waiter.detach();
    return finished;
}
