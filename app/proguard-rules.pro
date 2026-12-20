# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers @kotlinx.serialization.Serializable class vn.bankmoneyspeaker.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# Xóa log debug/verbose/info khỏi bản release (không ghi dữ liệu tài chính ra log production).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
