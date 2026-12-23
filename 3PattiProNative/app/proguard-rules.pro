# Release builds are shrunk and optimized for faster startup, but keep readable names:
# the source is public, so obfuscation would only make crash reports harder to read.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
