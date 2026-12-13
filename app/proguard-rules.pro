# Keep the BOOX format readers intact; they are small and reflection-free,
# but keeping them makes crash reports readable.
-keep class io.github.intelligent_storage.rebooxable.format.** { *; }
