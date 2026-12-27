# Native code for the standalone (Gradle) build. Android.bp builds the same files.
cmake_minimum_required(VERSION 3.22)
project(camera C CXX)

# 16 KB page devices.
add_link_options(-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)

# Panorama: 4.4's mosaic stitcher and its GL renderer (flags as in 4.4's Android.mk).
file(GLOB_RECURSE MOSAIC feature_mos/src/*.cpp feature_stab/*.cpp feature_stab/*.c)
add_library(candyos_camera_mosaic SHARED feature_mos_jni.cpp mosaic_renderer_jni.cpp ${MOSAIC})
target_include_directories(candyos_camera_mosaic PRIVATE
    feature_stab/db_vlvm feature_stab/src feature_stab/src/dbreg
    feature_mos/src feature_mos/src/mosaic)
target_compile_options(candyos_camera_mosaic PRIVATE -O3 -DNDEBUG -fstrict-aliasing
    -Wno-error -Wno-everything)
target_link_libraries(candyos_camera_mosaic log GLESv2 m)

# Tiny Planet
add_library(candyos_camera_tinyplanet SHARED tinyplanet.cc)
target_compile_options(candyos_camera_tinyplanet PRIVATE -ffast-math -O3 -funroll-loops)
target_link_libraries(candyos_camera_tinyplanet log jnigraphics m)
