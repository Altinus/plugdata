cmake_minimum_required(VERSION 3.22)

# JUCE's vendored Oboe declares cmake_minimum_required < 3.5; keep CMake 4.x compatible.
if(CMAKE_VERSION VERSION_GREATER_EQUAL "4.0")
    set(CMAKE_POLICY_VERSION_MINIMUM 3.5)
endif()

project(plugdata_android LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_C_STANDARD 11)

get_filename_component(PLUGDATA_ROOT "${CMAKE_CURRENT_LIST_DIR}/../.." ABSOLUTE)
get_filename_component(ANDROID_PATCHES_DIR "${CMAKE_CURRENT_LIST_DIR}/../patches" ABSOLUTE)

find_package(Git REQUIRED)

function(plugdata_apply_android_patch submod_rel patch_name)
    set(_submod_dir "${PLUGDATA_ROOT}/${submod_rel}")
    set(_patch_file "${ANDROID_PATCHES_DIR}/${patch_name}")
    if(NOT EXISTS "${_patch_file}")
        return()
    endif()
    set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${_patch_file}")

    execute_process(
        COMMAND "${GIT_EXECUTABLE}" -C "${_submod_dir}" apply --reverse --check --ignore-whitespace "${_patch_file}"
        RESULT_VARIABLE _already_applied
        OUTPUT_QUIET ERROR_QUIET
    )
    if(_already_applied EQUAL 0)
        return()
    endif()

    execute_process(
        COMMAND "${GIT_EXECUTABLE}" -C "${_submod_dir}" apply --ignore-whitespace "${_patch_file}"
        RESULT_VARIABLE _apply_rc
        ERROR_VARIABLE _apply_err
    )
    if(NOT _apply_rc EQUAL 0)
        message(FATAL_ERROR "Failed to apply ${patch_name} to ${submod_rel}:\n${_apply_err}")
    endif()
    message(STATUS "plugdata Android: applied ${patch_name} to ${submod_rel}")
endfunction()

plugdata_apply_android_patch("Libraries/JUCE"   "juce-android.patch")
plugdata_apply_android_patch("Libraries/nanovg" "nanovg-android.patch")

# Pin Android build options before adding the upstream plugdata tree.
set(JUCE_MODULES_ONLY             ON  CACHE BOOL "" FORCE)
set(QUICK_BUILD                   ON  CACHE BOOL "" FORCE)
set(ENABLE_GEM                    OFF CACHE BOOL "" FORCE)
set(ENABLE_SFIZZ                  OFF CACHE BOOL "" FORCE)
set(ENABLE_FFMPEG                 OFF CACHE BOOL "" FORCE)
set(ENABLE_TESTING                OFF CACHE BOOL "" FORCE)
set(ENABLE_PERFETTO               OFF CACHE BOOL "" FORCE)
set(ENABLE_ASAN                   OFF CACHE BOOL "" FORCE)
set(NANOVG_GLES_IMPLEMENTATION    ON  CACHE BOOL "" FORCE)
set(NANOVG_METAL_IMPLEMENTATION   OFF CACHE BOOL "" FORCE)

add_subdirectory("${PLUGDATA_ROOT}" "${CMAKE_BINARY_DIR}/plugdata_build")

# Keep APK assets/plugdata-resources.bin in sync with the generated BinaryData.h.
if(NOT PD_ASSETS_OUTPUT_DIR)
    set(PD_ASSETS_OUTPUT_DIR "${CMAKE_CURRENT_LIST_DIR}/src/main/assets")
endif()
file(MAKE_DIRECTORY "${PD_ASSETS_OUTPUT_DIR}")
configure_file(
    "${CMAKE_BINARY_DIR}/plugdata_build/BinaryData/plugdata-resources.bin"
    "${PD_ASSETS_OUTPUT_DIR}/plugdata-resources.bin"
    COPYONLY
)

# Named "juce_jni" so upstream com.rmsl.juce.Java loads it without modification.
add_library(juce_jni SHARED
    "${PLUGDATA_ROOT}/Source/Standalone/PlugDataMain.cpp"
)
set_target_properties(juce_jni PROPERTIES CXX_VISIBILITY_PRESET default)

target_link_libraries(juce_jni PRIVATE
    "-Wl,--whole-archive"
    plugdata_core
    "-Wl,--no-whole-archive"
    pd-src
    externals
    juce
    EGL
    GLESv3
    OpenSLES
    android
    log
)
