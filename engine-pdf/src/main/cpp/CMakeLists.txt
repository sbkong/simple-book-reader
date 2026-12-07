cmake_minimum_required(VERSION 3.22.1)
project(sbrpdf LANGUAGES CXX)

add_library(pdfium SHARED IMPORTED)
set_target_properties(pdfium PROPERTIES
    IMPORTED_LOCATION ${CMAKE_CURRENT_SOURCE_DIR}/pdfium/jniLibs/${ANDROID_ABI}/libpdfium.so
    INTERFACE_INCLUDE_DIRECTORIES ${CMAKE_CURRENT_SOURCE_DIR}/pdfium/include)

add_library(sbrpdf SHARED pdf_document.cpp pdf_annotations.cpp)
target_compile_features(sbrpdf PRIVATE cxx_std_17)
target_compile_options(sbrpdf PRIVATE -Wall -Wextra -Werror)
target_link_libraries(sbrpdf PRIVATE pdfium jnigraphics)
# Google Play requires 16 KB page alignment for native libraries.
target_link_options(sbrpdf PRIVATE "-Wl,-z,max-page-size=16384")
