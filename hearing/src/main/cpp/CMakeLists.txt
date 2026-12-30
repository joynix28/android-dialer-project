cmake_minimum_required(VERSION 3.22)
project(hearing LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(W ${CMAKE_CURRENT_SOURCE_DIR}/whisper)
set(G ${W}/ggml/src)

set(GGML_VERSION 1.2.0)
set(GGML_BUILD_COMMIT bundled)
set(GGML_VERSION_MAJOR 1)
set(GGML_VERSION_MINOR 2)
set(GGML_VERSION_PATCH 0)
configure_file(${G}/ggml-version.h.in ${CMAKE_CURRENT_BINARY_DIR}/ggml-version.h @ONLY)

set(ENGINE
    ${W}/src/whisper.cpp ${W}/src/aneforge/whisper-aneforge.cpp
    ${G}/ggml.c ${G}/ggml.cpp ${G}/ggml-alloc.c ${G}/ggml-backend.cpp ${G}/ggml-backend-meta.cpp ${G}/ggml-backend-reg.cpp ${G}/ggml-backend-dl.cpp
    ${G}/ggml-opt.cpp ${G}/ggml-threading.cpp ${G}/ggml-quants.c ${G}/gguf.cpp
    ${G}/ggml-cpu/ggml-cpu.c ${G}/ggml-cpu/ggml-cpu.cpp ${G}/ggml-cpu/repack.cpp ${G}/ggml-cpu/hbm.cpp ${G}/ggml-cpu/quants.c ${G}/ggml-cpu/traits.cpp
    ${G}/ggml-cpu/amx/amx.cpp ${G}/ggml-cpu/amx/mmq.cpp ${G}/ggml-cpu/tiled/tiled.cpp ${G}/ggml-cpu/tiled/tiled-kernel.cpp
    ${G}/ggml-cpu/binary-ops.cpp ${G}/ggml-cpu/unary-ops.cpp ${G}/ggml-cpu/vec.cpp ${G}/ggml-cpu/ops.cpp ${G}/ggml-cpu/llamafile/sgemm.cpp)

if(CMAKE_SYSTEM_PROCESSOR MATCHES "aarch64|arm64")
    list(APPEND ENGINE ${G}/ggml-cpu/arch/arm/quants.c ${G}/ggml-cpu/arch/arm/repack.cpp)
else()
    list(APPEND ENGINE ${G}/ggml-cpu/arch/x86/quants.c ${G}/ggml-cpu/arch/x86/repack.cpp)
endif()

# One library for each kind of processor: the app loads the one its phone can run.
function(hearing name)
    add_library(${name} SHARED hearing_jni.cpp ${ENGINE})
    target_include_directories(${name} PRIVATE ${W}/include ${W}/src ${W}/ggml/include ${G} ${G}/ggml-cpu ${CMAKE_CURRENT_BINARY_DIR})
    target_compile_definitions(${name} PRIVATE GGML_USE_CPU GGML_USE_LLAMAFILE GGML_USE_CPU_REPACK GGML_SCHED_MAX_COPIES=4 _GNU_SOURCE WHISPER_VERSION="1.9.6" NDEBUG)
    target_compile_options(${name} PRIVATE -O3 -fvisibility=hidden -ffunction-sections -fdata-sections -Wno-deprecated-declarations ${ARGN})
    target_link_options(${name} PRIVATE -Wl,--gc-sections -Wl,--strip-all)
    if(ANDROID)
        target_link_libraries(${name} PRIVATE log)
    else()
        target_link_libraries(${name} PRIVATE pthread dl)
    endif()
endfunction()

if(CMAKE_SYSTEM_PROCESSOR MATCHES "aarch64|arm64")
    hearing(hearing)
    # Phones since about 2018: twice as fast and more.
    hearing(hearing_dot -march=armv8.2-a+dotprod+fp16)
else()
    hearing(hearing -msse4.2 -mpopcnt)
endif()
