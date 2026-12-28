#pragma once
#include <stdint.h>
#include <stddef.h>
int sfc_open(const uint8_t*,size_t,const uint8_t*,size_t);
void sfc_close(void);
int sfc_frame(int);
const uint32_t* sfc_video(void);
const int16_t* sfc_audio(void);
int sfc_audio_count(void);
uint64_t sfc_period(void);
size_t sfc_save(uint8_t**);
size_t sfc_snapshot(uint8_t**);
int sfc_restore(const uint8_t*,size_t);
#ifdef OPENEMU_TEST
uint16_t sfc_test_keys(void);
void sfc_test_write(uint32_t,uint8_t);
#endif
