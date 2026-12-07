cmake_minimum_required(VERSION 3.22.1)
project("blendforge_native" LANGUAGES CXX)

add_library(blendforge_native SHARED
    blendforge_core.cpp
    blendforge_advanced.cpp
    jni_bridge.cpp
)

target_compile_features(blendforge_native PRIVATE cxx_std_17)

find_library(log-lib log)
find_library(jnigraphics-lib jnigraphics)

target_link_libraries(blendforge_native
    ${log-lib}
    ${jnigraphics-lib}
)
