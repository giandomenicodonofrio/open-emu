#pragma once
#include <stdint.h>
#include <stddef.h>
int cgb_open(const uint8_t *rom,size_t size,const uint8_t *save,size_t save_size);
void cgb_close(void);
int cgb_frame(int keys);
const uint32_t *cgb_video(void);
const int16_t *cgb_audio(void);
int cgb_audio_count(void);
size_t cgb_battery_size(void);
int cgb_battery(uint8_t *buffer,size_t size);
size_t cgb_state_size(void);
int cgb_state(uint8_t *buffer,size_t size);
int cgb_restore(const uint8_t *buffer,size_t size);
