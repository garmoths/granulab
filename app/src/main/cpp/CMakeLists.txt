cmake_minimum_required(VERSION 3.22.1)

project("granularsynth")

# Prefab ile gelen Oboe kütüphanesini bul
find_package(oboe REQUIRED CONFIG)

# Ses motoru native kütüphanesi
add_library(
    granular-engine
    SHARED
    native-lib.cpp
    AudioEngine.cpp
)

# Android 15+ devices may use 16 KB memory pages. NDK r27 needs these
# explicit linker options for every shared object built by this project.
target_link_options(
    granular-engine
    PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,-z,common-page-size=16384"
)

# NDK log kütüphanesi
find_library(log-lib log)

# Kütüphaneleri bağla
target_link_libraries(
    granular-engine
    oboe::oboe
    ${log-lib}
)
