# Keep Room generated database implementation and entity constructors intact.
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep @androidx.room.Entity class * {
    <fields>;
    <init>(...);
}

# Preserve enum names used in serialized Room payloads and WalletArchive formats.
-keepclassmembers enum app.koshelek.wallet.CardFormat {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ZXing reflection-free core, silence harmless optional annotations if any.
-dontwarn com.google.zxing.**
-dontwarn javax.annotation.**
