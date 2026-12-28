#pragma once
#include <stdint.h>
#include <stddef.h>
int gba_open(const uint8_t*,size_t,const uint8_t*,size_t);
void gba_close(void);
int gba_frame(int keys);
const uint32_t* gba_video(void);
const int16_t* gba_audio(void);
int gba_audio_count(void);
size_t gba_save(uint8_t** output);
size_t gba_snapshot(uint8_t** output);
int gba_restore(const uint8_t*,size_t);
#ifdef OPENEMU_TEST
uint32_t gba_test_read(uint32_t address);
void gba_test_write(uint32_t address,uint8_t value);
#endif
