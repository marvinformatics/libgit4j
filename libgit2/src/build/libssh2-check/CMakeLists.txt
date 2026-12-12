cmake_minimum_required(VERSION 3.16)
project(libssh2_check C)

find_package(libssh2 REQUIRED CONFIG)
add_executable(libssh2-check check.c)
set_target_properties(libssh2-check PROPERTIES C_STANDARD 11 C_STANDARD_REQUIRED ON)
target_link_libraries(libssh2-check PRIVATE libssh2::libssh2)
