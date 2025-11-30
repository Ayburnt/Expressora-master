##############################################
#               DEBUG SETTINGS
##############################################

# Keep line numbers for debugging
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

##############################################
#               TENSORFLOW LITE
##############################################

# Keep TensorFlow Lite classes
-keep class org.tensorflow.lite.** { *; }
-keep class org.tensorflow.lite.support.** { *; }

# Keep your TFLite recognition classes
-keep class com.example.expressora.recognition.tflite.** { *; }

# Keep model assets
-keepclassmembers class * {
    @org.tensorflow.lite.support.common.FileUtil *;
}

##############################################
#               MEDIAPIPE
##############################################

-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

##############################################
#               ONNX RUNTIME
##############################################

-dontwarn ai.onnxruntime.**
-keep class ai.onnxruntime.** { *; }

##############################################
#               GRPC / PROTOBUF
##############################################

-keep class io.grpc.** { *; }
-dontwarn io.grpc.**

-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**

##############################################
#               FIREBASE
##############################################

-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

##############################################
#               KOTLIN
##############################################

# Coroutines internal keep rules
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Keep Kotlin serialization metadata
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

##############################################
#               ANDROIDX + COMPOSE
##############################################

# Keep ViewModel, LiveData, StateFlow
-keep class androidx.lifecycle.** { *; }

-keep class androidx.compose.** { *; }

# Keep ViewModel constructors
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

##############################################
#            CUSTOM RECOGNITION ENGINE
##############################################

-keep class com.example.expressora.recognition.** { *; }
-keepclassmembers class com.example.expressora.recognition.** { *; }

# Custom views for recognition
-keep class com.example.expressora.recognition.view.** { *; }
-keepclassmembers class com.example.expressora.recognition.view.** {
    public <init>(...);
}

##############################################
#                 JNI / NATIVE
##############################################

-keepclasseswithmembernames class * {
    native <methods>;
}

##############################################
#                PARCELABLE
##############################################

-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

##############################################
#                MISC RULES
##############################################

# Exclude known test frameworks
-dontwarn org.robolectric.**
-keep class org.robolectric.** { *; }

-dontwarn junit.framework.**
-dontwarn org.junit.**
-dontwarn org.hamcrest.**

# Avoid warnings from Android internals
-dontwarn android.app.ActivityThread

##############################################
#              OPTIONAL WEBVIEW BLOCK
##############################################

# Uncomment if you expose JS interface in a WebView
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#    public *;
#}
