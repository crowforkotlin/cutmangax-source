#pragma once

/*
 * OpenCC 把这个头当作它自己 CMake 工程的产物（src/opencc_config.h.in 经
 * configure_file 生成）。本仓库把 OpenCC 的源文件拉进 lib_mangax 的工程，
 * 不会生成该文件，因此在这里提供等价的宏定义。
 *
 * OPENCC_ENABLE_DARTS 供 src/Common.hpp 的条件声明使用；
 * .ocd 词典的加载分支另由 ENABLE_DARTS 控制，见 OpenCC/src/Config.cpp。
 */
#define OPENCC_ENABLE_DARTS 1
