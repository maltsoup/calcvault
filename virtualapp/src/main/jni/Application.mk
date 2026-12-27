APP_ABI := arm64-v8a armeabi-v7a x86_64
APP_PLATFORM := android-26
APP_STL := c++_static
APP_OPTIM := release
VA_ROOT          := $(call my-dir)
NDK_MODULE_PATH  := $(NDK_MODULE_PATH):$(VA_ROOT)
APP_CPPFLAGS += -Wno-error=vla-cxx-extension -Wno-vla-cxx-extension -Wno-error=format-security

APP_LDFLAGS += -Wl,-z,max-page-size=16384
