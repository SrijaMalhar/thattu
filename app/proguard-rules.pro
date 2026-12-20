# Release shrinking for Thattu.
#
# R8 removes unused library code (Compose, CameraX, Room, WorkManager, ZXing), which is where most of
# the APK size is. Thattu's own classes are kept whole: WorkManager creates workers by class name,
# Room and the evidence chain rely on stable names, and a broken seal in a release build would cost
# far more than the few hundred KB that shrinking our own code would save.
-keep class com.srijamalhar.thattu.** { *; }
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# ZXing ships optional references to javax and desktop classes that do not exist on Android.
-dontwarn com.google.zxing.**
-dontwarn javax.annotation.**
