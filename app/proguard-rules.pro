# Saved playlists and the library cache are stored as JSON.
-keep class com.badboda.iptv.data.** { *; }
-keepattributes *Annotation*, InnerClasses
-dontwarn org.slf4j.**
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Sign in with Google (Credential Manager)
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
