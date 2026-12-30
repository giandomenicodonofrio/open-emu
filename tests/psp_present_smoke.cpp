#include "../experiments/psp/psp_present_geometry.h"
#include <cassert>
#include <cstdio>
int main(){
    auto a=oe_present::source(480,272,true);
    auto b=oe_present::source(480,272,false);
    auto c=oe_present::target(960,544);
    assert(a.x0==0&&a.x1==480&&a.y0==0&&a.y1==272);
    assert(b.x0==0&&b.x1==480&&b.y0==272&&b.y1==0);
    assert(c.x0==0&&c.y0==0&&c.x1==960&&c.y1==544);
    puts("PSP direct present source orientation and destination geometry passed");
}
