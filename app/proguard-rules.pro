# apksig liest und schreibt ASN.1-Strukturen über annotierte Felder.
-keep class com.android.apksig.internal.** { *; }
-dontwarn com.android.apksig.**
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod
