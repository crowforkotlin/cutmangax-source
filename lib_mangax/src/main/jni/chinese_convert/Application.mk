APP_ABI := all
APP_STL := c++_static
# OpenCC 1.4.x 的 ResourceProvider.hpp 使用 std::string_view，需要 C++17
APP_CPPFLAGS := -fexceptions -std=c++17
APP_PLATFORM := android-23
