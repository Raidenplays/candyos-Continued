# Native code for the standalone (Gradle) build. Android.bp builds the same files.
cmake_minimum_required(VERSION 3.22)
project(gallery C CXX)

# The 4.4 filters rely on C89 inline rules and, for pixel values in "char", on ARM's
# unsigned char. The optimization flags are the original's.
set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -std=gnu11 -fgnu89-inline -funsigned-char -O3 -ffast-math -funroll-loops")
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -funsigned-char -O3 -ffast-math -funroll-loops")
# 16 KB page devices.
add_link_options(-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)

file(GLOB FILTERS filters/*.c filters/*.cc)
add_library(candyos_gallery_filters SHARED ${FILTERS})
target_link_libraries(candyos_gallery_filters log jnigraphics m)
