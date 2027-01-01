#pragma once
#include "core_loader.h"

/* One private quick-state file. Called only by the core owner thread.
 * Positive result means the file operation and core operation succeeded. */
int oe_ps2_state_save(struct oe_ps2_core *core,const char *directory);
int oe_ps2_state_load(struct oe_ps2_core *core,const char *directory);
