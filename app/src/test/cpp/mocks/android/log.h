#pragma once

#include <iostream>

#define ANDROID_LOG_DEBUG 3
#define ANDROID_LOG_ERROR 6

inline void __android_log_print(int prio, const char *tag, const char *fmt, ...) {
    std::cout << "[" << tag << "] " << fmt << std::endl;
}
