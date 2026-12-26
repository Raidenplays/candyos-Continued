# Builds the 4.4 voicemail speed-control engine for the standalone APK.
# Android.bp builds the same files for the ROM.
cmake_minimum_required(VERSION 3.10)
project(candyos_variablespeed CXX)

add_library(candyos_variablespeed SHARED
    variablespeed.cc
    ring_buffer.cc
    sola_time_scaler.cc
    jni_entry.cc
    decode_buffer.cc)
target_include_directories(candyos_variablespeed PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_options(candyos_variablespeed PRIVATE -Wall -Wno-unused-parameter)
target_link_libraries(candyos_variablespeed OpenSLES log android)
# 16 KB pages, which newer devices use.
target_link_options(candyos_variablespeed PRIVATE "-Wl,-z,max-page-size=16384")
