cmake_minimum_required(VERSION 3.22.1)
project("riboard_engine")

add_library(
        riboard_engine
        SHARED
        native-lib.cpp
)

find_library(
        log-lib
        log
)

target_link_libraries(
        riboard_engine
        ${log-lib}
)
