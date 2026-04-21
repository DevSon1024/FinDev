cmake_minimum_required(VERSION 3.22.1)
project("filehub")

add_library(filehub SHARED file_indexer.cpp)
target_compile_features(filehub PRIVATE cxx_std_17)
target_link_libraries(filehub log)
