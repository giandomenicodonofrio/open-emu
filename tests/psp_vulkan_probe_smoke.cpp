#include "../experiments/psp/vulkan_probe_geometry.h"
#include <cassert>
#include <cstdio>
int main(){
    using namespace oe_vk_probe;
    assert(clamp(480,64,256)==256&&clamp(272,300,1024)==300&&clamp(480,64,1024)==480);
    assert(image_count(2,0)==3&&image_count(2,2)==2&&image_count(2,4)==3);
    assert(lowest_bit(0)==0&&lowest_bit(8)==8&&lowest_bit(12)==4);
    puts("Vulkan probe swapchain geometry and capability selection passed");
}
