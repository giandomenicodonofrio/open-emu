#pragma once
#include <stdint.h>
#include <stddef.h>
int nes_open(const uint8_t*,size_t,const uint8_t*,size_t);
void nes_close(void);
int nes_frame(int);
const uint32_t* nes_video(void);
const int16_t* nes_audio(void);
int nes_audio_count(void);
uint64_t nes_period(void);
size_t nes_save(uint8_t**);
size_t nes_snapshot(uint8_t**);
int nes_restore(const uint8_t*,size_t);
