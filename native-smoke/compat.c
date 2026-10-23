// SPDX-License-Identifier: GPL-3.0-only
#include <pthread.h>
#include <time.h>
int api19_c_probe(void) {
    struct timespec now;
    pthread_mutex_t mutex = PTHREAD_MUTEX_INITIALIZER;
    if (pthread_mutex_lock(&mutex) != 0) return -1;
    int ok = clock_gettime(CLOCK_MONOTONIC, &now);
    pthread_mutex_unlock(&mutex);
    pthread_mutex_destroy(&mutex);
    return ok == 0 ? __ANDROID_API__ : -2;
}
