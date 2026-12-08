# The native library finds these classes and methods by name, so shrinking must not rename or remove them.
-keep class com.irochi.simplebookreader.engine.pdf.PdfiumNative { *; }
-keep class com.irochi.simplebookreader.engine.pdf.PdfiumTextNative { *; }
-keep class com.irochi.simplebookreader.engine.pdf.PdfiumAnnotationNative { *; }
-keep interface com.irochi.simplebookreader.engine.pdf.OutlineSink { *; }
-keep interface com.irochi.simplebookreader.engine.pdf.AnnotationSink { *; }
-keepclassmembers class * implements com.irochi.simplebookreader.engine.pdf.OutlineSink { public void add(...); }
-keepclassmembers class * implements com.irochi.simplebookreader.engine.pdf.AnnotationSink { public void add(...); }
