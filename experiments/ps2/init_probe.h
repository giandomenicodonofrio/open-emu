#pragma once
#include <stddef.h>

/* Diagnostic only. Runs attach, callback registration, init, deinit and close
 * synchronously on one thread. Never loads or runs guest content.
 * Returns zero on success and a human-readable report in result. */
int oe_ps2_init_probe(const char *library, const char *system, const char *save,
                      char *result, size_t result_size);
