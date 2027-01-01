#define _POSIX_C_SOURCE 200809L
#include "state_store.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <stdint.h>
#include <sys/stat.h>
#include <zlib.h>

#define MAX_STATE (68u*1024u*1024u)
#define HEADER 16
static const unsigned char magic[8]={'O','E','P','S','2','S','0','1'};
static void put32(unsigned char *p,uint32_t n) {
    for(unsigned i=0;i<4;i++)p[i]=(unsigned char)(n>>(8*i));
}
static uint32_t get32(const unsigned char *p) {
    uint32_t n=0;
    for(unsigned i=0;i<4;i++)n|=(uint32_t)p[i]<<(8*i);
    return n;
}
static int path(char *out,size_t cap,const char *dir,const char *name) {
    if(!dir||dir[0]!='/')return 0;
    int n=snprintf(out,cap,"%s/%s",dir,name);
    return n>0&&(size_t)n<cap;
}
int oe_ps2_state_save(struct oe_ps2_core *core,const char *dir) {
    char target[4096],temp[4096];
    if(!core||!path(target,sizeof(target),dir,"quick.state")||
       !path(temp,sizeof(temp),dir,".quick-XXXXXX"))return 0;
    size_t n=core->retro_serialize_size();
    if(!n||n>MAX_STATE)return 0;
    void *data=calloc(1,n);
    if(!data)return 0;
    int ok=0;
    if(!core->retro_serialize(data,n))goto done;
    unsigned char h[HEADER];
    memcpy(h,magic,8);put32(h+8,(uint32_t)n);
    put32(h+12,(uint32_t)crc32(0,data,(uInt)n));
    int fd=mkstemp(temp);
    if(fd<0)goto done;
    FILE *f=fdopen(fd,"wb");
    if(!f){close(fd);unlink(temp);goto done;}
    ok=fwrite(h,1,sizeof(h),f)==sizeof(h)&&fwrite(data,1,n,f)==n&&
        fflush(f)==0&&fsync(fileno(f))==0;
    if(fclose(f)!=0)ok=0;
    if(ok)ok=rename(temp,target)==0;
    if(!ok)unlink(temp);
done:
    free(data);return ok;
}
int oe_ps2_state_load(struct oe_ps2_core *core,const char *dir) {
    char target[4096];
    if(!core||!path(target,sizeof(target),dir,"quick.state"))return 0;
    FILE *f=fopen(target,"rb");
    if(!f)return 0;
    unsigned char h[HEADER];
    size_t n=core->retro_serialize_size();
    int ok=0;
    struct stat st;
    if(!n||n>MAX_STATE||fstat(fileno(f),&st)||!S_ISREG(st.st_mode)||
       st.st_size!=(off_t)(HEADER+n)||fread(h,1,sizeof(h),f)!=sizeof(h)||
       memcmp(h,magic,8)||get32(h+8)!=n)goto done;
    void *data=malloc(n);
    if(!data)goto done;
    if(fread(data,1,n,f)==n&&get32(h+12)==(uint32_t)crc32(0,data,(uInt)n))
        ok=core->retro_unserialize(data,n);
    free(data);
done:
    fclose(f);return ok;
}
