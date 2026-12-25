# Crease ProGuard / R8 release minification rules

# Keep line numbers & source files for crisp local crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlin & Coroutines
-dontwarn kotlinx.coroutines.**
-dontwarn org.jetbrains.annotations.**
-keepclassmembers class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }
-keepclassmembers class kotlinx.coroutines.android.AndroidDispatcherFactory { *; }

# kotlinx.serialization (Navigation destinations + JSON Backup models)
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.crease.reader.ui.navigation.CreaseDestination** { *; }
-keep,includedescriptorclasses class com.crease.reader.data.backup.** { *; }
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keep class <1>$$serializer { *; }

# Room SQLite entities, DAOs, database implementation, and type converters
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.crease.reader.data.local.db.** { *; }
-keep @androidx.room.Dao interface com.crease.reader.data.local.db.** { *; }
-keep class com.crease.reader.data.local.db.CreaseDatabase_Impl { *; }
-keep class com.crease.reader.data.local.db.CreaseTypeConverters { *; }
-dontwarn androidx.room.paging.**

# Hilt / Dagger entry points & generated components
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep @dagger.hilt.EntryPoint interface com.crease.reader.** { *; }
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# Jetpack Glance AppWidget & Receivers
-keep public class com.crease.reader.ui.widget.ContinueReadingWidgetReceiver
-keep class com.crease.reader.ui.widget.ContinueReadingWidget { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class androidx.glance.** { *; }

# Jetpack DataStore Preferences
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# Offline XML parser & Coil 3
-dontwarn org.w3c.dom.**
-dontwarn coil3.**
