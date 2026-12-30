#pragma once
namespace oe_resolution {
constexpr unsigned W=480,H=272;
constexpr int clamp(int scale){return scale<1?1:scale>4?4:scale;}
constexpr int effective(int mode,int scale){return mode==2?clamp(scale):1;}
constexpr unsigned width(int scale){return W*clamp(scale);}
constexpr unsigned height(int scale){return H*clamp(scale);}
constexpr bool matches(unsigned w,unsigned h,int scale){return w==width(scale)&&h==height(scale);}
inline const char *option(int scale){
    switch(clamp(scale)){case 2:return "960x544";case 3:return "1440x816";case 4:return "1920x1088";default:return "480x272";}
}
}
