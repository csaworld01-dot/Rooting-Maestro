# Bundled `adb` Client Binaries (`libadb.so`)

Place compiled **Android Bionic** `adb` executables (renamed to `libadb.so`) in the ABI directories below so Gradle packages them cleanly and Android 10+ extracts them to `applicationInfo.nativeLibraryDir/libadb.so` with execute permissions (W^X compliant, no root required):

- `app/src/main/jniLibs/arm64-v8a/libadb.so`
- `app/src/main/jniLibs/armeabi-v7a/libadb.so`
- `app/src/main/jniLibs/x86/libadb.so`
- `app/src/main/jniLibs/x86_64/libadb.so`

Notes:
- `app/build.gradle.kts` enables `packaging.jniLibs.useLegacyPackaging = true` and `AndroidManifest.xml` sets `android:extractNativeLibs="true"` so `ProcessBuilder` can execute `libadb.so` directly from `nativeLibraryDir`.
- Host desktop binaries (Linux glibc / macOS / Windows) will **not** run on Android; use binaries built against Android NDK / Bionic.
- If `libadb.so` is not bundled for the current ABI, Rooting Maestro automatically falls back to `/system/bin/adb`, `/system/xbin/adb`, Termux `adb`, or `adb` on `PATH` if present, and displays the exact binary source in the ADB Terminal.
