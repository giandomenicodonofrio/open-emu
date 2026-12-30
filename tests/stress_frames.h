#pragma once
#include <stdlib.h>
#include <stdio.h>
#include <time.h>
// Opt-in extended fixture run. Normal smoke tests remain unchanged.
static inline int oe_stress_frames(void){
    const char *s=getenv("OPENEMU_STRESS_FRAMES");
    if(!s||!*s)return 0;
    char *end=NULL;long n=strtol(s,&end,10);
    if(!end||*end||n<1||n>10000){fprintf(stderr,"Invalid OPENEMU_STRESS_FRAMES\n");exit(2);}
    return (int)n;
}
static inline void oe_stress_result(int frames,clock_t begin){
    if(frames)printf("OPENEMU_STRESS frames=%d cpu_seconds=%.6f\n",frames,(double)(clock()-begin)/CLOCKS_PER_SEC);
}
