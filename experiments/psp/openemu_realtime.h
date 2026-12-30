#pragma once
#include <cstdint>
#include <algorithm>
namespace oe_realtime {
// Private callback between the patched core and its own frontend. Not a
// libretro standard command. Payload: elapsed guest microseconds (uint64_t).
constexpr unsigned GUEST_TIME=0x4f450001u;
class Pacer {
    int64_t deadline_=0;
public:
    static constexpr int64_t JITTER_NS=2000000;
    void reset(){deadline_=0;}
    // Called with wall time at entry into the emulated CPU slice and guest
    // duration of that slice. Rendering/queue waits count toward wall time.
    int64_t target(int64_t start_ns,uint64_t guest_us){
        if(!guest_us||guest_us>2000000){reset();return start_ns;}
        // Absorb small scheduler jitter, but discard old debt after a pause
        // or a slow frame. Never fast-forward to recover a long stall.
        int64_t base=deadline_?std::max(deadline_,start_ns-JITTER_NS):start_ns;
        deadline_=base+static_cast<int64_t>(guest_us)*1000;
        return deadline_;
    }
};
}
