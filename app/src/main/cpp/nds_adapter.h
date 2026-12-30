#pragma once
#include <stdint.h>
#include <stddef.h>
int nds_open_file(const char*,const uint8_t*,size_t);
void nds_close(void);
void nds_touch(int x,int y,int down);
int nds_frame(int keys);
const uint32_t* nds_video(void);
int nds_copy_rgba(void *dst,size_t stride);
const int16_t* nds_audio(void);
int nds_audio_count(void);
size_t nds_battery_size(void);
const uint8_t* nds_battery(void);
