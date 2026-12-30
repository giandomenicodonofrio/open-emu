#include "../experiments/psp/psp_vk_policy.h"
#include <cassert>
#include <cstdio>
int main(){
    using namespace oe_vk_policy;
    assert(mode(3,true)==3&&mode(3,false)==2&&mode(2,false)==2);
    assert(scale(3,4)==1&&scale(2,4)==4&&scale(1,4)==1);
    assert(sync_mask==3&&next_index(0)==1&&next_index(1)==0);
    assert(same_family(2,2)&&same_family(UINT32_MAX,2)&&!same_family(1,2));
    puts("Vulkan opt-in, native resolution, sync indices and queue ownership policy passed");
}
