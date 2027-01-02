# The release build shrinks the libraries only. Zelu's own classes are kept as written, so code that finds
# things by name (receivers in the manifest, saved settings, backups) keeps working and crash reports stay readable.
-keep class com.koolicream.zelu.** { *; }
-keepattributes SourceFile,LineNumberTable

# TEST BRANCH ONLY: readable stack samples for the start-up measurements.
-dontobfuscate
