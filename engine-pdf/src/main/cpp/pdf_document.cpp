// JNI bridge to PDFium for opening and drawing PDF documents.
// PDFium is not thread-safe: the Kotlin side serialises every call into this file.
#include <jni.h>
#include <android/bitmap.h>
#include <algorithm>
#include <string>
#include <vector>
#include "fpdf_doc.h"
#include "fpdf_edit.h"
#include "fpdf_signature.h"
#include "fpdf_text.h"
#include "fpdfview.h"

namespace {

unsigned long g_last_open_error = FPDF_ERR_SUCCESS;

FPDF_DOCUMENT AsDocument(jlong handle) {
    return reinterpret_cast<FPDF_DOCUMENT>(handle);
}

// Outlines come from files, so they can be huge or loop back on themselves: stop at these limits.
constexpr int kMaxOutlineDepth = 16;
constexpr int kMaxOutlineEntries = 5000;

struct OutlineSink {
    JNIEnv* env;
    jobject sink;
    jmethodID add;
    int remaining;
};

int DestinationPage(FPDF_DOCUMENT document, FPDF_BOOKMARK item) {
    FPDF_DEST destination = FPDFBookmark_GetDest(document, item);
    if (!destination) {
        FPDF_ACTION action = FPDFBookmark_GetAction(item);
        if (action) destination = FPDFAction_GetDest(document, action);
    }
    return destination ? FPDFDest_GetDestPageIndex(document, destination) : -1;
}

jstring Title(JNIEnv* env, FPDF_BOOKMARK item) {
    // PDFium reports the size in bytes of the UTF-16LE title including its two-byte terminator.
    const unsigned long bytes = FPDFBookmark_GetTitle(item, nullptr, 0);
    std::u16string title(bytes / 2, char16_t{});
    if (bytes >= 2) FPDFBookmark_GetTitle(item, title.data(), bytes);
    const size_t length = title.empty() ? 0 : title.size() - 1;
    return env->NewString(reinterpret_cast<const jchar*>(title.data()), static_cast<jsize>(length));
}

void WalkOutline(FPDF_DOCUMENT document, FPDF_BOOKMARK parent, int depth, OutlineSink* out) {
    for (FPDF_BOOKMARK item = FPDFBookmark_GetFirstChild(document, parent); item && out->remaining > 0;
         item = FPDFBookmark_GetNextSibling(document, item)) {
        --out->remaining;
        jstring title = Title(out->env, item);
        out->env->CallVoidMethod(out->sink, out->add, title, depth, DestinationPage(document, item));
        out->env->DeleteLocalRef(title);
        if (depth + 1 < kMaxOutlineDepth) WalkOutline(document, item, depth + 1, out);
    }
}

}  // namespace

extern "C" {

JNIEXPORT jint JNI_OnLoad(JavaVM*, void*) {
    FPDF_InitLibrary();
    return JNI_VERSION_1_6;
}

JNIEXPORT jlong JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumNative_open(JNIEnv* env, jclass, jstring path, jstring password) {
    const char* path_chars = env->GetStringUTFChars(path, nullptr);
    const char* password_chars = password ? env->GetStringUTFChars(password, nullptr) : nullptr;
    FPDF_DOCUMENT document = FPDF_LoadDocument(path_chars, password_chars);
    g_last_open_error = document ? FPDF_ERR_SUCCESS : FPDF_GetLastError();
    if (password_chars) env->ReleaseStringUTFChars(password, password_chars);
    env->ReleaseStringUTFChars(path, path_chars);
    return reinterpret_cast<jlong>(document);
}

JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumNative_lastOpenNeededPassword(JNIEnv*, jclass) {
    return g_last_open_error == FPDF_ERR_PASSWORD ? JNI_TRUE : JNI_FALSE;
}

// How many digital signatures the document carries; none when it cannot be told.
JNIEXPORT jint JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumNative_signatureCount(JNIEnv*, jclass, jlong handle) {
    return std::max(FPDF_GetSignatureCount(AsDocument(handle)), 0);
}

JNIEXPORT jint JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumNative_pageCount(JNIEnv*, jclass, jlong handle) {
    return FPDF_GetPageCount(AsDocument(handle));
}

JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumNative_pageSize(JNIEnv* env, jclass, jlong handle, jint index,
                                                           jfloatArray out) {
    FS_SIZEF size{};
    if (!FPDF_GetPageSizeByIndexF(AsDocument(handle), index, &size)) return JNI_FALSE;
    const jfloat values[] = {size.width, size.height};
    env->SetFloatArrayRegion(out, 0, 2, values);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumNative_render(JNIEnv* env, jclass, jlong handle, jint index,
                                                         jobject bitmap, jintArray layout) {
    jint placed[4] = {0, 0, 0, 0};
    env->GetIntArrayRegion(layout, 0, 4, placed);
    AndroidBitmapInfo info{};
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        return JNI_FALSE;
    }
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return JNI_FALSE;
    void* pixels = nullptr;
    bool drawn = false;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) == ANDROID_BITMAP_RESULT_SUCCESS) {
        const int width = static_cast<int>(info.width);
        const int height = static_cast<int>(info.height);
        FPDF_BITMAP target = FPDFBitmap_CreateEx(width, height, FPDFBitmap_BGRA, pixels, static_cast<int>(info.stride));
        if (target) {
            FPDFBitmap_FillRect(target, 0, 0, width, height, 0xFFFFFFFF);
            // The page is laid out placed[2] by placed[3] with its corner at (placed[0], placed[1]);
            // the bitmap shows a window of it.
            FPDF_RenderPageBitmap(target, page, placed[0], placed[1], placed[2], placed[3], 0,
                                  FPDF_ANNOT | FPDF_REVERSE_BYTE_ORDER);
            FPDFBitmap_Destroy(target);
            drawn = true;
        }
        AndroidBitmap_unlockPixels(env, bitmap);
    }
    FPDF_ClosePage(page);
    return drawn ? JNI_TRUE : JNI_FALSE;
}

// Finds the box around everything that is not white paper, as fractions of the page.
// The page is drawn small: the result is accurate to about half a percent of the page.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumNative_contentBounds(JNIEnv* env, jclass, jlong handle, jint index,
                                                                jfloatArray out) {
    constexpr float kLongestSide = 200.0f;
    constexpr int kPaperLevel = 235;
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return JNI_FALSE;
    const float page_width = FPDF_GetPageWidthF(page);
    const float page_height = FPDF_GetPageHeightF(page);
    const float scale = kLongestSide / std::max(page_width, page_height);
    const int width = std::max(1, static_cast<int>(page_width * scale));
    const int height = std::max(1, static_cast<int>(page_height * scale));
    int left = width, top = height, right = -1, bottom = -1;
    FPDF_BITMAP bitmap = FPDFBitmap_Create(width, height, 0);
    if (bitmap) {
        FPDFBitmap_FillRect(bitmap, 0, 0, width, height, 0xFFFFFFFF);
        FPDF_RenderPageBitmap(bitmap, page, 0, 0, width, height, 0, FPDF_ANNOT);
        const auto* pixels = static_cast<const unsigned char*>(FPDFBitmap_GetBuffer(bitmap));
        const int stride = FPDFBitmap_GetStride(bitmap);
        for (int y = 0; y < height; ++y) {
            const unsigned char* row = pixels + y * stride;
            for (int x = 0; x < width; ++x) {
                const unsigned char* pixel = row + x * 4;
                if (std::min({pixel[0], pixel[1], pixel[2]}) < kPaperLevel) {
                    left = std::min(left, x);
                    right = std::max(right, x);
                    top = std::min(top, y);
                    bottom = std::max(bottom, y);
                }
            }
        }
        FPDFBitmap_Destroy(bitmap);
    }
    FPDF_ClosePage(page);
    if (right < 0) return JNI_FALSE;
    const jfloat values[] = {
        static_cast<float>(left) / width,
        static_cast<float>(top) / height,
        static_cast<float>(right + 1) / width,
        static_cast<float>(bottom + 1) / height,
    };
    env->SetFloatArrayRegion(out, 0, 4, values);
    return JNI_TRUE;
}

// The page's text, one UTF-16 unit per PDFium character, so positions in it can be passed to textBoxes.
JNIEXPORT jstring JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumTextNative_pageText(JNIEnv* env, jclass, jlong handle, jint index) {
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return nullptr;
    jstring text = nullptr;
    FPDF_TEXTPAGE text_page = FPDFText_LoadPage(page);
    if (text_page) {
        const int count = FPDFText_CountChars(text_page);
        std::u16string buffer(static_cast<size_t>(std::max(count, 0)) + 1, char16_t{});
        // PDFium writes the characters and a terminator and returns how many units it wrote, terminator included.
        const int written = count > 0 ? FPDFText_GetText(text_page, 0, count, reinterpret_cast<unsigned short*>(buffer.data())) : 0;
        text = env->NewString(reinterpret_cast<const jchar*>(buffer.data()), std::max(written - 1, 0));
        FPDFText_ClosePage(text_page);
    }
    FPDF_ClosePage(page);
    return text;
}

// The position in the page's text of the character at a point given as fractions of the displayed
// page, or -1 when there is no character near it.
JNIEXPORT jint JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumTextNative_charIndexAt(JNIEnv*, jclass, jlong handle, jint index, jfloat x,
                                                              jfloat y) {
    constexpr int kGrid = 100000;
    constexpr double kTolerance = 8.0;  // points
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return -1;
    jint found = -1;
    FPDF_TEXTPAGE text_page = FPDFText_LoadPage(page);
    if (text_page) {
        double page_x = 0, page_y = 0;
        FPDF_DeviceToPage(page, 0, 0, kGrid, kGrid, 0, static_cast<int>(x * kGrid), static_cast<int>(y * kGrid),
                          &page_x, &page_y);
        found = FPDFText_GetCharIndexAtPos(text_page, page_x, page_y, kTolerance, kTolerance);
        FPDFText_ClosePage(text_page);
    }
    FPDF_ClosePage(page);
    return found < 0 ? -1 : found;
}

// The boxes around `count` characters starting at `start`, as left, top, right, bottom fractions of
// the page as displayed (rotation and crop box applied), four numbers per box.
JNIEXPORT jfloatArray JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumTextNative_textBoxes(JNIEnv* env, jclass, jlong handle, jint index,
                                                            jint start, jint count) {
    constexpr int kGrid = 100000;
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return env->NewFloatArray(0);
    std::vector<jfloat> edges;
    FPDF_TEXTPAGE text_page = FPDFText_LoadPage(page);
    if (text_page) {
        const int boxes = FPDFText_CountRects(text_page, start, count);
        for (int box = 0; box < boxes; ++box) {
            double left = 0, top = 0, right = 0, bottom = 0;
            if (!FPDFText_GetRect(text_page, box, &left, &top, &right, &bottom)) continue;
            int x0 = 0, y0 = 0, x1 = 0, y1 = 0;
            FPDF_PageToDevice(page, 0, 0, kGrid, kGrid, 0, left, top, &x0, &y0);
            FPDF_PageToDevice(page, 0, 0, kGrid, kGrid, 0, right, bottom, &x1, &y1);
            edges.push_back(static_cast<jfloat>(std::min(x0, x1)) / kGrid);
            edges.push_back(static_cast<jfloat>(std::min(y0, y1)) / kGrid);
            edges.push_back(static_cast<jfloat>(std::max(x0, x1)) / kGrid);
            edges.push_back(static_cast<jfloat>(std::max(y0, y1)) / kGrid);
        }
        FPDFText_ClosePage(text_page);
    }
    FPDF_ClosePage(page);
    jfloatArray result = env->NewFloatArray(static_cast<jsize>(edges.size()));
    if (!edges.empty()) env->SetFloatArrayRegion(result, 0, static_cast<jsize>(edges.size()), edges.data());
    return result;
}

// Reports every outline entry, depth first, to sink.add(title, depth, pageIndex); pageIndex is -1 when it leads nowhere.
JNIEXPORT void JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumNative_outline(JNIEnv* env, jclass, jlong handle, jobject sink) {
    jmethodID add = env->GetMethodID(env->GetObjectClass(sink), "add", "(Ljava/lang/String;II)V");
    if (!add) return;
    OutlineSink out{env, sink, add, kMaxOutlineEntries};
    WalkOutline(AsDocument(handle), nullptr, 0, &out);
}

// Puts a blank page the size of the page at `like` in at `at`; the pages from there on move back by one.
// Nothing reaches a file until the document is saved.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumPageNative_insertBlankPage(JNIEnv*, jclass, jlong handle,
                                                                       jint at, jint like) {
    FS_SIZEF size{};
    if (!FPDF_GetPageSizeByIndexF(AsDocument(handle), like, &size)) return JNI_FALSE;
    FPDF_PAGE page = FPDFPage_New(AsDocument(handle), at, size.width, size.height);
    if (!page) return JNI_FALSE;
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

// Takes the page out of the open document. The pages after it move up by one.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumPageNative_deletePage(JNIEnv*, jclass, jlong handle, jint index) {
    const int before = FPDF_GetPageCount(AsDocument(handle));
    if (index < 0 || index >= before) return JNI_FALSE;
    FPDFPage_Delete(AsDocument(handle), index);
    return FPDF_GetPageCount(AsDocument(handle)) == before - 1 ? JNI_TRUE : JNI_FALSE;
}

// Turns the page by so many quarter turns the way a clock's hands go; a negative number turns it the other way.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumPageNative_rotatePage(JNIEnv*, jclass, jlong handle, jint index,
                                                                  jint quarters) {
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return JNI_FALSE;
    const int turned = ((FPDFPage_GetRotation(page) + quarters) % 4 + 4) % 4;
    FPDFPage_SetRotation(page, turned);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumNative_close(JNIEnv*, jclass, jlong handle) {
    FPDF_CloseDocument(AsDocument(handle));
}

}  // extern "C"
