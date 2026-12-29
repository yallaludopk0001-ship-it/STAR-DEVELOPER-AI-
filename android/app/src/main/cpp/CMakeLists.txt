cmake_minimum_required(VERSION 3.22.1)
project(star_runtime LANGUAGES CXX)

add_library(star_runtime SHARED native_runtime.cpp)

target_compile_features(star_runtime PRIVATE cxx_std_17)
target_compile_options(star_runtime PRIVATE -Wall -Wextra -Werror)
