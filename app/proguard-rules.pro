# FreeRDP resolves static callback names and JNI descriptors at runtime.
-keep class com.freerdp.freerdpcore.services.LibFreeRDP {
    public static native <methods>;
    public static *** On*(...);
}
