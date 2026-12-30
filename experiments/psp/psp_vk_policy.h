#pragma once
#include <cstdint>
namespace oe_vk_policy {
constexpr int mode(int requested,bool available){return requested<0?0:requested>3?3:(requested==3&&!available?2:requested);}
constexpr int scale(int backend,int requested){return backend==2?(requested<1?1:requested>4?4:requested):1;}
constexpr unsigned sync_mask=3;
constexpr unsigned next_index(unsigned i){return (i+1)&1u;}
constexpr bool same_family(uint32_t source,uint32_t graphics){return source==graphics||source==UINT32_MAX;}
}
