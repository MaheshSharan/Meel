# Room creates its generated classes by name.
-keep class * extends androidx.room3.RoomDatabase { <init>(); }

# Native code calls back into these.
-keep class net.zetetic.database.** { *; }
-keep class com.lambdapioneer.argon2kt.** { *; }
