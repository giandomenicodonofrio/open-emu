#include "psp_bridge.h"
#include <cstdio>
#include <cstring>
#include <cstdlib>
#include <thread>
#include <chrono>
#include <ctime>
int main(int argc,char **argv){
    if(argc!=4&&argc!=5){fprintf(stderr,"usage: %s CORE SYSTEM_DIR SAVE_DIR [HOME_BREW_ELF]\n",argv[0]);return 2;}
    const char *test=getenv("OPENEMU_PSP_TEST_MODE");
    if(test){oe_psp_configure(atoi(test),1);oe_psp_configure_scale(4);}
    const char *stress=getenv("OPENEMU_STRESS_FRAMES");
    if(stress){
        char *end=nullptr;long n=strtol(stress,&end,10);
        if(!end||*end||n<2||n>10000||n%2||argc!=5)return 2;
        auto begin=std::clock();
        for(int cycle=0;cycle<3;cycle++){
            if(oe_psp_attach(argv[1],argv[2],argv[3])||oe_psp_open(argv[4]))return 1;
            int wrong=0;std::thread other([&]{wrong=oe_psp_frame(0,1000,-1000);});other.join();
            if(wrong>=0)return 1;
            for(long i=0;i<n;i++){
                if(oe_psp_frame(i%2?1:0,1000,-1000)||oe_psp_audio_samples()!=6)return 1;
                if(oe_psp_pixels()[0]!=0xff123456u)return 1;
            }
            if(oe_psp_video_frames()!=static_cast<uint64_t>(n/2)||oe_psp_guest_time_us()!=static_cast<uint64_t>(n/2)*(16683+33366))return 1;
            oe_psp_close();if(oe_psp_frame(0,0,0)>=0)return 1;
        }
        printf("OPENEMU_STRESS frames=%ld cpu_seconds=%.6f\n",n*3,static_cast<double>(std::clock()-begin)/CLOCKS_PER_SEC);
        puts("PSP synthetic bridge: three sessions, input thread ownership, video/audio and guest time passed");return 0;
    }
    int rc=oe_psp_attach(argv[1],argv[2],argv[3]);
    if(rc){fprintf(stderr,"Attach failed: %d\n",rc);return 1;}
    if(argc==5){
        rc=oe_psp_open(argv[4]);
        size_t audio=0;
        for(int i=0;!rc&&i<120;i++){rc=oe_psp_frame(i%2?1:0,1000,-1000);audio+=oe_psp_audio_samples();}
        printf("Video frames: %llu; stereo samples: %zu\n",(unsigned long long)oe_psp_video_frames(),audio);
        if(!oe_psp_video_frames()||oe_psp_guest_time_us()!=60ull*(16683+33366))rc=1;
        if(test&&(oe_psp_video_frames()!=60||audio!=720||oe_psp_actual_mode()!=(atoi(test)>=2?1:atoi(test))||oe_psp_actual_scale()!=1||oe_psp_period()!=33333333))rc=1;
    }
    oe_psp_close();
    if(rc)return 1;
    puts("PPSSPP bridge probe passed");return 0;
}
