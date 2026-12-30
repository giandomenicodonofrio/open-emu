#include "../experiments/psp/openemu_realtime.h"
#include <cassert>
#include <cstdio>
using oe_realtime::Pacer;
static int64_t simulate(unsigned slices,uint64_t guest_us,int64_t work_ns){
    Pacer pace;
    int64_t start=1000000000;
    const int64_t initial=start;
    for(unsigned i=0;i<slices;i++){
        auto target=pace.target(start,guest_us);
        start=std::max(start+work_ns,target);
    }
    return start-initial;
}
int main(){
    // Same simulated second regardless of render rate.
    assert(simulate(60,16683,4000000)==1000980000);
    assert(simulate(30,33366,4000000)==1000980000);
    assert(simulate(20,50049,4000000)==1000980000);
    // Variable guest intervals, including a 1.5x regression (25ms slices).
    assert(simulate(60,25000,4000000)==1500000000);
    // Slow device stays slow; never run past 1x to repay time debt.
    assert(simulate(30,16683,40000000)==1200000000);
    Pacer p;
    auto first=p.target(1000000000,16683);
    assert(first==1016683000);
    // Small jitter is absorbed; a long stall resets the timing anchor.
    assert(p.target(first+1000000,16683)==1033366000);
    assert(p.target(2000000000,33366)==2031366000);
    assert(p.target(5000000000,0)==5000000000);
    assert(p.target(5000000000,16683)==5016683000);
    assert(p.target(6000000000,3000000)==6000000000);
    p.reset();assert(p.target(7000000000,16683)==7016683000);
    puts("PSP real-time guest clock: 60/30/20 fps, variable slices, stalls and reset passed");
}
