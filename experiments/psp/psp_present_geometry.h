#pragma once
namespace oe_present {
struct Rect {int x0,y0,x1,y1;};
constexpr Rect source(int w,int h,bool bottom_left){return bottom_left?Rect{0,0,w,h}:Rect{0,h,w,0};}
constexpr Rect target(int w,int h){return {0,0,w,h};}
}
