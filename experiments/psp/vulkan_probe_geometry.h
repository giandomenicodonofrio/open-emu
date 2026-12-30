#pragma once
#include <cstdint>
namespace oe_vk_probe {
constexpr uint32_t clamp(uint32_t n,uint32_t lo,uint32_t hi){return n<lo?lo:n>hi?hi:n;}
constexpr uint32_t image_count(uint32_t min,uint32_t max){
    return max&&min>=max?max:min==UINT32_MAX?min:min+1;
}
constexpr uint32_t lowest_bit(uint32_t bits){return bits&(~bits+1u);}
}
