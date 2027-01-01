#define _POSIX_C_SOURCE 200809L
#include "../experiments/ps2/state_store.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
static unsigned char expected[32];
static int restored, reject;
static size_t state_size(void){return sizeof(expected);}
static bool save(void *data,size_t n){if(reject)return false;memcpy(data,expected,n);return true;}
static bool load(const void *data,size_t n){restored++;return n==sizeof(expected)&&!memcmp(data,expected,n);}
int main(int argc,char **argv){
    assert(argc==2);
    struct oe_ps2_core core={0};
    core.retro_serialize_size=state_size;core.retro_serialize=save;core.retro_unserialize=load;
    memset(expected,0x42,sizeof(expected));
    assert(!oe_ps2_state_load(&core,argv[1]));
    assert(oe_ps2_state_save(&core,argv[1]));
    reject=1;assert(!oe_ps2_state_save(&core,argv[1]));
    assert(oe_ps2_state_load(&core,argv[1])&&restored==1);
    char path[4096];snprintf(path,sizeof(path),"%s/quick.state",argv[1]);
    FILE *f=fopen(path,"r+b");assert(f);assert(!fseek(f,16,SEEK_SET));assert(fputc(0,f)!=EOF);assert(!fclose(f));
    assert(!oe_ps2_state_load(&core,argv[1])&&restored==1);
    assert(!unlink(path));
    puts("PS2 state atomicity and corruption fixture passed");
}
