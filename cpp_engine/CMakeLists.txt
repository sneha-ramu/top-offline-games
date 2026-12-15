cmake_minimum_required(VERSION 3.22.1)
project(topgames_native LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

set(TOPGAMES_SOURCES
    src/physics_world.cpp
    src/audio_mixer.cpp
)

if(ANDROID)
    list(APPEND TOPGAMES_SOURCES src/jni_bridge.cpp)
endif()

add_library(topgames_native SHARED ${TOPGAMES_SOURCES})

target_include_directories(topgames_native PUBLIC
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

# Size-optimized (< 100 KB stripped .so) with hidden internal symbols
target_compile_options(topgames_native PRIVATE
    -Os
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    -Wall
    -Wextra
)

if(NOT APPLE)
    target_link_options(topgames_native PRIVATE
        -Wl,--gc-sections
        -Wl,-z,max-page-size=16384
        -Wl,-z,common-page-size=16384
    )
endif()

if(ANDROID)
    target_link_libraries(topgames_native PRIVATE log)
else()
    # Native host C++ unit tests for CI & desktop verification
    add_executable(test_engine tests/test_engine.cpp)
    target_link_libraries(test_engine PRIVATE topgames_native)
endif()
