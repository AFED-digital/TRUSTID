# Timber
-keep class timber.log.Timber { *; }
-keep class timber.log.Timber$* { *; }
-dontwarn timber.log.Timber

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.coroutines.internal.MainDispatcherFactory {
    java.lang.String createDispatcher(java.util.List);
}

# Kotlin
-keep class kotlin.Metadata { *; }
