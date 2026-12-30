#include "../experiments/psp/psp_resolution.h"
#include <cassert>
#include <cstring>
#include <cstdio>
int main(){
    using namespace oe_resolution;
    assert(clamp(-4)==1&&clamp(7)==4);
    for(int s=1;s<=4;s++){
        assert(effective(0,s)==1&&effective(1,s)==1&&effective(2,s)==s);
        assert(matches(480u*s,272u*s,s));
        assert(!matches(480u*s,272u*s-2,s));
    }
    assert(!matches(1920,1088,1));
    assert(!strcmp(option(1),"480x272")&&!strcmp(option(2),"960x544"));
    assert(!strcmp(option(3),"1440x816")&&!strcmp(option(4),"1920x1088"));
    puts("PSP 1x-4x geometry, core option and software fallback passed");
}
