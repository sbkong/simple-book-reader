// JNI bridge to PDFium for writing annotations into a PDF and reading them back.
// Every annotation is given an appearance stream, so viewers that do not draw annotations from
// their geometry still show it. PDFium is not thread-safe: the Kotlin side serialises every call.
#include <jni.h>
#include <algorithm>
#include <cstdarg>
#include <cstdio>
#include <cstdlib>
#include <string>
#include <vector>
#include "fpdf_annot.h"
#include "fpdf_edit.h"
#include "fpdf_save.h"
#include "fpdfview.h"

namespace {

constexpr int kGrid = 100000;
constexpr float kNoteSize = 18.0f;  // points
constexpr int kInk = 0;
constexpr int kHighlight = 1;
constexpr int kNote = 2;

FPDF_DOCUMENT AsDocument(jlong handle) {
    return reinterpret_cast<FPDF_DOCUMENT>(handle);
}

// Fractions of the displayed page (origin top-left) to PDF page coordinates, and back.
FS_POINTF ToPage(FPDF_PAGE page, float x, float y) {
    double page_x = 0, page_y = 0;
    FPDF_DeviceToPage(page, 0, 0, kGrid, kGrid, 0, static_cast<int>(x * kGrid), static_cast<int>(y * kGrid),
                      &page_x, &page_y);
    return {static_cast<float>(page_x), static_cast<float>(page_y)};
}

void ToFraction(FPDF_PAGE page, float page_x, float page_y, float* x, float* y) {
    int device_x = 0, device_y = 0;
    FPDF_PageToDevice(page, 0, 0, kGrid, kGrid, 0, page_x, page_y, &device_x, &device_y);
    *x = std::clamp(static_cast<float>(device_x) / kGrid, 0.0f, 1.0f);
    *y = std::clamp(static_cast<float>(device_y) / kGrid, 0.0f, 1.0f);
}

void Append(std::string* out, const char* format, ...) {
    char buffer[160];
    va_list arguments;
    va_start(arguments, format);
    vsnprintf(buffer, sizeof(buffer), format, arguments);
    va_end(arguments);
    out->append(buffer);
}

struct Rgba {
    unsigned int r, g, b, a;
};

Rgba FromArgb(jint argb) {
    const auto value = static_cast<unsigned int>(argb);
    return {(value >> 16) & 0xFF, (value >> 8) & 0xFF, value & 0xFF, (value >> 24) & 0xFF};
}

// The rectangle and the look are set together: PDFium copies the rectangle into the appearance's
// bounding box, and the content is written in page coordinates.
bool Finish(FPDF_ANNOTATION annotation, const FS_RECTF& rect, const std::string& content) {
    const std::u16string wide(content.begin(), content.end());
    bool ok = FPDFAnnot_SetRect(annotation, &rect);
    ok = FPDFAnnot_SetAP(annotation, FPDF_ANNOT_APPEARANCEMODE_NORMAL,
                         reinterpret_cast<FPDF_WIDESTRING>(wide.c_str())) && ok;
    ok = FPDFAnnot_SetRect(annotation, &rect) && ok;
    ok = FPDFAnnot_SetFlags(annotation, FPDF_ANNOT_FLAG_PRINT) && ok;
    return ok;
}

// PDFium does not report the colour of an annotation that has an appearance stream, so the colour is
// read from the stream itself: the three numbers before the first stroke (RG) or fill (rg) colour.
bool ColorFromLook(FPDF_ANNOTATION annotation, unsigned int* r, unsigned int* g, unsigned int* b) {
    const unsigned long bytes = FPDFAnnot_GetAP(annotation, FPDF_ANNOT_APPEARANCEMODE_NORMAL, nullptr, 0);
    if (bytes < 2) return false;
    std::u16string wide(bytes / 2, char16_t{});
    FPDFAnnot_GetAP(annotation, FPDF_ANNOT_APPEARANCEMODE_NORMAL, reinterpret_cast<FPDF_WCHAR*>(wide.data()), bytes);
    std::vector<std::string> words;
    std::string word;
    for (char16_t unit : wide) {
        const char letter = unit < 128 ? static_cast<char>(unit) : ' ';
        if (letter == ' ' || letter == 10 || letter == 13 || letter == 0) {
            if (!word.empty()) words.push_back(word);
            word.clear();
        } else {
            word.push_back(letter);
        }
    }
    for (size_t i = 3; i < words.size(); ++i) {
        if (words[i] != "RG" && words[i] != "rg") continue;
        const auto channel = [&](size_t at) {
            return static_cast<unsigned int>(std::clamp(strtof(words[at].c_str(), nullptr), 0.0f, 1.0f) * 255 + 0.5f);
        };
        *r = channel(i - 3);
        *g = channel(i - 2);
        *b = channel(i - 1);
        return true;
    }
    return false;
}

// The colour and opacity of an annotation, whoever made it.
jint ColorOf(FPDF_ANNOTATION annotation) {
    unsigned int r = 0, g = 0, b = 0, a = 255;
    if (!FPDFAnnot_GetColor(annotation, FPDFANNOT_COLORTYPE_Color, &r, &g, &b, &a)) {
        ColorFromLook(annotation, &r, &g, &b);
        float opacity = 1.0f;
        if (FPDFAnnot_GetNumberValue(annotation, "CA", &opacity)) {
            a = static_cast<unsigned int>(std::clamp(opacity, 0.0f, 1.0f) * 255 + 0.5f);
        }
    }
    return static_cast<jint>((a << 24) | (r << 16) | (g << 8) | b);
}

struct FileWriter : FPDF_FILEWRITE {
    FILE* file;
};

int WriteBlock(FPDF_FILEWRITE* self, const void* data, unsigned long size) {
    auto* writer = static_cast<FileWriter*>(self);
    return fwrite(data, 1, size, writer->file) == size ? 1 : 0;
}

}  // namespace

static jboolean SaveCopy(JNIEnv* env, jlong handle, jstring path, FPDF_DWORD flags) {
    const char* path_chars = env->GetStringUTFChars(path, nullptr);
    FileWriter writer{};
    writer.version = 1;
    writer.WriteBlock = WriteBlock;
    writer.file = fopen(path_chars, "wb");
    env->ReleaseStringUTFChars(path, path_chars);
    if (!writer.file) return JNI_FALSE;
    const bool saved = FPDF_SaveAsCopy(AsDocument(handle), &writer, flags);
    const bool closed = fclose(writer.file) == 0;
    return saved && closed ? JNI_TRUE : JNI_FALSE;
}

// A highlighter's line as a shape that multiplies with what is under it: paper takes the colour
// and letters stay as dark as they were. PDFium's FPDFAnnot_SetAP can only make a see-through
// look, which fades the letters, so the look is built from a path object instead.
bool MarkerLook(FPDF_ANNOTATION annotation, const std::vector<FS_POINTF>& path, const Rgba& color, float line) {
    FPDF_PAGEOBJECT stroke = FPDFPageObj_CreateNewPath(path[0].x, path[0].y);
    if (!stroke) return false;
    // A single point still makes a dot: a line to itself with round ends.
    for (size_t i = path.size() > 1 ? 1 : 0; i < path.size(); ++i) FPDFPath_LineTo(stroke, path[i].x, path[i].y);
    bool ok = FPDFPageObj_SetStrokeColor(stroke, color.r, color.g, color.b, color.a);
    // Nothing is filled, but PDFium reads an annotation's colour back from its shape's fill colour.
    ok = FPDFPageObj_SetFillColor(stroke, color.r, color.g, color.b, color.a) && ok;
    ok = FPDFPageObj_SetStrokeWidth(stroke, line) && ok;
    ok = FPDFPageObj_SetLineCap(stroke, FPDF_LINECAP_ROUND) && ok;
    ok = FPDFPageObj_SetLineJoin(stroke, FPDF_LINEJOIN_ROUND) && ok;
    ok = FPDFPath_SetDrawMode(stroke, FPDF_FILLMODE_NONE, true) && ok;
    FPDFPageObj_SetBlendMode(stroke, "Multiply");
    ok = ok && FPDFAnnot_AppendObject(annotation, stroke);
    if (!ok) FPDFPageObj_Destroy(stroke);
    return ok;
}

// Draws the page once, annotations included, into a throwaway picture. PDFium writes the look of
// an annotation that has none while doing so, and its own look for a highlight multiplies.
void LetPdfiumWriteLooks(FPDF_DOCUMENT document, int index) {
    FPDF_PAGE page = FPDF_LoadPage(document, index);
    if (!page) return;
    FPDF_BITMAP scratch = FPDFBitmap_Create(1, 1, 0);
    if (scratch) {
        FPDF_RenderPageBitmap(scratch, page, 0, 0, 1, 1, 0, FPDF_ANNOT);
        FPDFBitmap_Destroy(scratch);
    }
    FPDF_ClosePage(page);
}

extern "C" {

// points: x, y fractions of the page, two numbers per point. width: fraction of the page width.
// widths: the line's width at each point, as fractions of the page width, or null for one width all along.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumAnnotationNative_addInk(JNIEnv* env, jclass, jlong handle, jint index,
                                                                   jfloatArray points, jint argb, jfloat width,
                                                                   jfloatArray widths) {
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return JNI_FALSE;
    const jsize count = env->GetArrayLength(points) / 2;
    std::vector<jfloat> fractions(static_cast<size_t>(count) * 2);
    env->GetFloatArrayRegion(points, 0, count * 2, fractions.data());
    bool ok = false;
    FPDF_ANNOTATION annotation = count > 0 ? FPDFPage_CreateAnnot(page, FPDF_ANNOT_INK) : nullptr;
    if (annotation) {
        const Rgba color = FromArgb(argb);
        const float pageWidth = FPDF_GetPageWidthF(page);
        float line = width * pageWidth;
        std::vector<jfloat> varying;
        if (widths && env->GetArrayLength(widths) == count) {
            varying.resize(static_cast<size_t>(count));
            env->GetFloatArrayRegion(widths, 0, count, varying.data());
        }
        std::vector<FS_POINTF> path;
        for (jsize i = 0; i < count; ++i) path.push_back(ToPage(page, fractions[i * 2], fractions[i * 2 + 1]));
        FS_RECTF rect{path[0].x, path[0].y, path[0].x, path[0].y};
        std::string look = "q ";
        if (color.a < 255) look += "/GS gs ";
        Append(&look, "%.3f %.3f %.3f RG %.2f w 1 J 1 j ", color.r / 255.0, color.g / 255.0, color.b / 255.0, line);
        for (const FS_POINTF& point : path) {
            rect.left = std::min(rect.left, point.x);
            rect.right = std::max(rect.right, point.x);
            rect.top = std::max(rect.top, point.y);
            rect.bottom = std::min(rect.bottom, point.y);
        }
        if (varying.empty() || count < 2) {
            Append(&look, "%.2f %.2f m ", path[0].x, path[0].y);
            for (const FS_POINTF& point : path) Append(&look, "%.2f %.2f l ", point.x, point.y);
            look += "S ";
        } else {
            // A PDF line has one width, so a line that swells and thins is drawn piece by piece,
            // each piece as wide as the pen was between its two ends. Round ends join the pieces.
            for (jsize i = 1; i < count; ++i) {
                const float piece = (varying[i - 1] + varying[i]) / 2 * pageWidth;
                line = std::max(line, piece);
                Append(&look, "%.2f w %.2f %.2f m %.2f %.2f l S ", piece, path[i - 1].x, path[i - 1].y, path[i].x,
                       path[i].y);
            }
        }
        look += "Q";
        rect = {rect.left - line, rect.top + line, rect.right + line, rect.bottom - line};
        ok = FPDFAnnot_AddInkStroke(annotation, path.data(), path.size()) >= 0;
        ok = FPDFAnnot_SetColor(annotation, FPDFANNOT_COLORTYPE_Color, color.r, color.g, color.b, color.a) && ok;
        ok = FPDFAnnot_SetBorder(annotation, 0, 0, line) && ok;
        // A see-through line is the highlighter's. If its marker look cannot be made it falls back
        // to the plain see-through one.
        const bool marker = color.a < 255 && FPDFAnnot_SetRect(annotation, &rect) &&
                            MarkerLook(annotation, path, color, line);
        if (marker) {
            ok = FPDFAnnot_SetRect(annotation, &rect) && ok;
            ok = FPDFAnnot_SetFlags(annotation, FPDF_ANNOT_FLAG_PRINT) && ok;
        } else {
            ok = Finish(annotation, rect, look) && ok;
        }
        FPDFPage_CloseAnnot(annotation);
    }
    FPDF_ClosePage(page);
    return ok ? JNI_TRUE : JNI_FALSE;
}

// boxes: left, top, right, bottom fractions of the page, four numbers per box.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumAnnotationNative_addHighlight(JNIEnv* env, jclass, jlong handle,
                                                                         jint index, jfloatArray boxes, jint argb) {
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return JNI_FALSE;
    const jsize count = env->GetArrayLength(boxes) / 4;
    std::vector<jfloat> fractions(static_cast<size_t>(count) * 4);
    env->GetFloatArrayRegion(boxes, 0, count * 4, fractions.data());
    bool ok = false;
    FPDF_ANNOTATION annotation = count > 0 ? FPDFPage_CreateAnnot(page, FPDF_ANNOT_HIGHLIGHT) : nullptr;
    if (annotation) {
        const Rgba color = FromArgb(argb);
        ok = FPDFAnnot_SetColor(annotation, FPDFANNOT_COLORTYPE_Color, color.r, color.g, color.b, color.a);
        FS_RECTF rect{0, 0, 0, 0};
        for (jsize i = 0; i < count; ++i) {
            const FS_POINTF top_left = ToPage(page, fractions[i * 4], fractions[i * 4 + 1]);
            const FS_POINTF bottom_right = ToPage(page, fractions[i * 4 + 2], fractions[i * 4 + 3]);
            const float left = std::min(top_left.x, bottom_right.x);
            const float right = std::max(top_left.x, bottom_right.x);
            const float top = std::max(top_left.y, bottom_right.y);
            const float bottom = std::min(top_left.y, bottom_right.y);
            const FS_QUADPOINTSF quad{left, top, right, top, left, bottom, right, bottom};
            ok = FPDFAnnot_AppendAttachmentPoints(annotation, &quad) && ok;
            rect = i == 0 ? FS_RECTF{left, top, right, bottom}
                          : FS_RECTF{std::min(rect.left, left), std::max(rect.top, top), std::max(rect.right, right),
                                     std::min(rect.bottom, bottom)};
        }
        // No look is given: the one PDFium writes for a highlight multiplies with the page, so
        // the letters under it stay dark, which FPDFAnnot_SetAP cannot do.
        ok = FPDFAnnot_SetRect(annotation, &rect) && ok;
        ok = FPDFAnnot_SetFlags(annotation, FPDF_ANNOT_FLAG_PRINT) && ok;
        FPDFPage_CloseAnnot(annotation);
    }
    FPDF_ClosePage(page);
    if (ok) LetPdfiumWriteLooks(AsDocument(handle), index);
    return ok ? JNI_TRUE : JNI_FALSE;
}

// x, y: where the note is pinned, as fractions of the page.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumAnnotationNative_addNote(JNIEnv* env, jclass, jlong handle, jint index,
                                                                    jfloat x, jfloat y, jstring text) {
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return JNI_FALSE;
    bool ok = false;
    FPDF_ANNOTATION annotation = FPDFPage_CreateAnnot(page, FPDF_ANNOT_TEXT);
    if (annotation) {
        const FS_POINTF pin = ToPage(page, x, y);
        const FS_RECTF rect{pin.x, pin.y, pin.x + kNoteSize, pin.y - kNoteSize};
        const jsize length = env->GetStringLength(text);
        std::u16string contents(static_cast<size_t>(length), char16_t{});
        env->GetStringRegion(text, 0, length, reinterpret_cast<jchar*>(contents.data()));
        ok = FPDFAnnot_SetStringValue(annotation, "Contents", reinterpret_cast<FPDF_WIDESTRING>(contents.c_str()));
        ok = FPDFAnnot_SetColor(annotation, FPDFANNOT_COLORTYPE_Color, 255, 214, 0, 255) && ok;
        // A small yellow sheet with three lines on it.
        std::string look = "q 1 0.84 0 rg 0.45 0.35 0 RG 1 w ";
        Append(&look, "%.2f %.2f %.2f %.2f re B ", rect.left + 1, rect.bottom + 1, kNoteSize - 2, kNoteSize - 2);
        for (int line = 1; line <= 3; ++line) {
            const float height = rect.bottom + line * kNoteSize / 4;
            Append(&look, "%.2f %.2f m %.2f %.2f l S ", rect.left + 4, height, rect.right - 4, height);
        }
        look += "Q";
        ok = Finish(annotation, rect, look) && ok;
        FPDFPage_CloseAnnot(annotation);
    }
    FPDF_ClosePage(page);
    return ok ? JNI_TRUE : JNI_FALSE;
}

// Reports the pen lines, highlights and notes on a page to
// sink.add(index, kind, argb, numbers, text), where numbers is the line width (a fraction of the
// page width, 0 when it has none) followed by the geometry. An ink annotation with several lines
// is reported once per line with the same index.
JNIEXPORT void JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumAnnotationNative_list(JNIEnv* env, jclass, jlong handle, jint index,
                                                                 jobject sink) {
    jmethodID add = env->GetMethodID(env->GetObjectClass(sink), "add", "(III[FLjava/lang/String;)V");
    FPDF_PAGE page = add ? FPDF_LoadPage(AsDocument(handle), index) : nullptr;
    if (!page) return;
    const float page_width = FPDF_GetPageWidthF(page);
    const int count = FPDFPage_GetAnnotCount(page);
    for (int i = 0; i < count; ++i) {
        FPDF_ANNOTATION annotation = FPDFPage_GetAnnot(page, i);
        if (!annotation) continue;
        const jint argb = ColorOf(annotation);
        const FPDF_ANNOTATION_SUBTYPE subtype = FPDFAnnot_GetSubtype(annotation);
        auto report = [&](int kind, float width, const std::vector<jfloat>& geometry, jstring text) {
            jfloatArray numbers = env->NewFloatArray(static_cast<jsize>(geometry.size() + 1));
            env->SetFloatArrayRegion(numbers, 0, 1, &width);
            env->SetFloatArrayRegion(numbers, 1, static_cast<jsize>(geometry.size()), geometry.data());
            env->CallVoidMethod(sink, add, i, kind, argb, numbers, text);
            env->DeleteLocalRef(numbers);
        };
        if (subtype == FPDF_ANNOT_INK) {
            float horizontal = 0, vertical = 0, border = 1;
            FPDFAnnot_GetBorder(annotation, &horizontal, &vertical, &border);
            const unsigned long paths = FPDFAnnot_GetInkListCount(annotation);
            for (unsigned long path = 0; path < paths; ++path) {
                const unsigned long points = FPDFAnnot_GetInkListPath(annotation, path, nullptr, 0);
                std::vector<FS_POINTF> buffer(points);
                FPDFAnnot_GetInkListPath(annotation, path, buffer.data(), points);
                std::vector<jfloat> geometry;
                for (const FS_POINTF& point : buffer) {
                    float x = 0, y = 0;
                    ToFraction(page, point.x, point.y, &x, &y);
                    geometry.push_back(x);
                    geometry.push_back(y);
                }
                if (!geometry.empty()) report(kInk, border / page_width, geometry, nullptr);
            }
        } else if (subtype == FPDF_ANNOT_HIGHLIGHT) {
            std::vector<jfloat> geometry;
            const size_t quads = FPDFAnnot_CountAttachmentPoints(annotation);
            for (size_t quad = 0; quad < quads; ++quad) {
                FS_QUADPOINTSF corners{};
                if (!FPDFAnnot_GetAttachmentPoints(annotation, quad, &corners)) continue;
                float x1 = 0, y1 = 0, x2 = 0, y2 = 0;
                ToFraction(page, corners.x1, corners.y1, &x1, &y1);
                ToFraction(page, corners.x4, corners.y4, &x2, &y2);
                geometry.insert(geometry.end(), {std::min(x1, x2), std::min(y1, y2), std::max(x1, x2), std::max(y1, y2)});
            }
            if (!geometry.empty()) report(kHighlight, 0, geometry, nullptr);
        } else if (subtype == FPDF_ANNOT_TEXT) {
            FS_RECTF rect{};
            FPDFAnnot_GetRect(annotation, &rect);
            float x = 0, y = 0;
            ToFraction(page, rect.left, rect.top, &x, &y);
            const unsigned long bytes = FPDFAnnot_GetStringValue(annotation, "Contents", nullptr, 0);
            std::u16string contents(bytes / 2, char16_t{});
            if (bytes >= 2) {
                FPDFAnnot_GetStringValue(annotation, "Contents", reinterpret_cast<FPDF_WCHAR*>(contents.data()), bytes);
            }
            const size_t length = contents.empty() ? 0 : contents.size() - 1;
            jstring text = env->NewString(reinterpret_cast<const jchar*>(contents.data()), static_cast<jsize>(length));
            report(kNote, 0, {x, y}, text);
            env->DeleteLocalRef(text);
        }
        FPDFPage_CloseAnnot(annotation);
    }
    FPDF_ClosePage(page);
}

JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumAnnotationNative_remove(JNIEnv*, jclass, jlong handle, jint index,
                                                                   jint annotation) {
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return JNI_FALSE;
    const bool removed = FPDFPage_RemoveAnnot(page, annotation);
    FPDF_ClosePage(page);
    return removed ? JNI_TRUE : JNI_FALSE;
}

// Sets or clears the "hidden" flag of one annotation in the open document. A hidden annotation is
// not drawn with the page. Only the document in memory changes; the file stays as it is.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumAnnotationNative_setHidden(JNIEnv*, jclass, jlong handle, jint index,
                                                                      jint annotation, jboolean hidden) {
    FPDF_PAGE page = FPDF_LoadPage(AsDocument(handle), index);
    if (!page) return JNI_FALSE;
    FPDF_ANNOTATION found = FPDFPage_GetAnnot(page, annotation);
    bool changed = false;
    if (found) {
        const int flags = FPDFAnnot_GetFlags(found);
        const int wanted = hidden ? (flags | FPDF_ANNOT_FLAG_HIDDEN) : (flags & ~FPDF_ANNOT_FLAG_HIDDEN);
        changed = FPDFAnnot_SetFlags(found, wanted);
        FPDFPage_CloseAnnot(found);
    }
    FPDF_ClosePage(page);
    return changed ? JNI_TRUE : JNI_FALSE;
}

// Writes the whole document, with everything added to it, to a new file.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumAnnotationNative_save(JNIEnv* env, jclass, jlong handle, jstring path) {
    return SaveCopy(env, handle, path, 0);
}

// Writes the whole document to a new file that opens without the password this one needed.
JNIEXPORT jboolean JNICALL
Java_com_irochi_simplebookreader_engine_pdf_PdfiumAnnotationNative_saveUnprotected(JNIEnv* env, jclass, jlong handle,
                                                                            jstring path) {
    return SaveCopy(env, handle, path, FPDF_REMOVE_SECURITY);
}

}  // extern "C"
