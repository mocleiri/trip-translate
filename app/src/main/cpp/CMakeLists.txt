cmake_minimum_required(VERSION 3.22.1)
project("llama-android")

# KleidiAI contains deeply nested kernel source paths. Use CMake's maximum
# supported Windows object-path length; this is greater than the current
# generated object directory length while remaining within Windows limits.
set(CMAKE_OBJECT_PATH_MAX 250)

# Accelerate C/C++ builds with ccache if available
find_program(CCACHE_PROGRAM ccache)
if(NOT CCACHE_PROGRAM)
    file(GLOB WINGET_CCACHE "$ENV{LOCALAPPDATA}/Microsoft/WinGet/Packages/Ccache.Ccache_*/ccache-*/ccache.exe")
    list(GET WINGET_CCACHE 0 CCACHE_PROGRAM)
endif()
if(CCACHE_PROGRAM)
    set(CMAKE_C_COMPILER_LAUNCHER "${CCACHE_PROGRAM}")
    set(CMAKE_CXX_COMPILER_LAUNCHER "${CCACHE_PROGRAM}")
    message(STATUS "Using ccache: ${CCACHE_PROGRAM}")
endif()

set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_SYSTEM_ARCH ARM CACHE STRING "" FORCE)
set(GGML_CPU_KLEIDIAI ON CACHE BOOL "" FORCE)
set(GGML_CPU_ALL_VARIANTS ON CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL ON CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP ON CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)

add_subdirectory(llama.cpp)

add_library(llama-android SHARED llama_jni.cpp)
target_include_directories(llama-android PRIVATE
        llama.cpp/include
        llama.cpp/ggml/src
        llama.cpp/ggml/include)
target_link_libraries(llama-android PRIVATE llama log android)
target_compile_options(llama-android PRIVATE -O3 -Wno-deprecated-declarations -fno-exceptions)

