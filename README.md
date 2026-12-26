# Pixelify-Google-Photos

> **Fork note (Android 17 / SDK 37 fix).** This fork fixes a native crash that made
> Google Photos close instantly on launch on Android 17. The original module wrote its
> device spoof through `XposedHelpers.setStaticObjectField`, which segfaults on SDK 37.
> The write now goes through `BuildFieldSetter`, which uses plain Java reflection with
> per-field error handling. See [Android 17 fix](#android-17--sdk-37-fix) below.

⚠️⚠️ Upstream project is EOL. ⚠️⚠️

LSPosed / EdXposed module to add Google Pixel features on Google Photos for any device.  
Tested on EdXposed by [Jim Wu](https://github.com/MlgmXyysd)  

[LSPosed module repo](https://github.com/Xposed-Modules-Repo/balti.xposed.pixelifygooglephotos.git)  
[Development repo](https://github.com/BaltiApps/Pixelify-Google-Photos.git)  

[Telegram group link](https://t.me/pixelifyGooglePhotos)  

### Steps to use:
1. Install Magisk, [LSPosed](https://github.com/LSPosed/LSPosed) Or [EdXposed](https://github.com/ElderDrivers/EdXposed).  
2. Install the apk of this app (available from [Releases](https://github.com/BaltiApps/Pixelify-Google-Photos/releases) page.)  
3. Open LSPosed / EdXposed app and enable the module. For LSPosed, Google Photos will be automatically selected.  
4. Reboot. Enjoy. (If needed, you might need to clear data of Google Photos app).  

### How does this module work?
It simply hooks on to `hasSystemFeature()` method under `android.app.ApplicationPackageManager` class. 
Then when Google Photos checks the relevant features which are expected only on Pixel devices, the module passes `true`. 
Thus Google Photos enables Pixel-Exclusive features.  
The features being "spoofed" can be found from:  
[Dot OS sources](https://github.com/DotOS/android_vendor_dot/blob/55f1c26bb6dbb1175d96cf538ae113618caf7d06/prebuilt/common/etc/pixel_2016_exclusive.xml)  
[PixelFeatureDrops magisk module](https://github.com/ayush5harma/PixelFeatureDrops/tree/master/system/etc/sysconfig)  
This module can also spoof some of the `build.prop` information like `BRAND`, `MANUFACTURER`, `MODEL`, `FINGERPRINT` of some Pixel devices.  

### Disclaimer!!
The user takes sole responsibility for any damage that might arise due to use of this module.  
This includes physical damage (to device), injury, data loss, and also legal matters.  
This project was made as a learning initiative and the developer cannot be held liable in any way for the use of it.

### Android 17 / SDK 37 fix

On Android 17 the module crashed the host app at startup with a **native SIGSEGV**:

```
Fatal signal 11 (SIGSEGV), code 1 (SEGV_MAPERR)
  #03  XposedHelpers.setStaticFinalField
  #07  balti.xposed.pixelifygooglephotos.DeviceSpoofer.handleLoadPackage
```

`XposedHelpers.setStaticObjectField` (used to overwrite `android.os.Build.*` fields) goes
through the legacy `setStaticFinalField` bridge, which on SDK 37 resolves a stale field
pointer and faults inside the JIT-cached helper — killing the process ~1 second after
launch. The Photos version is irrelevant, which is why downgrading Photos does not help.

The fix (`BuildFieldSetter.kt`) replaces that call with standard `java.lang.reflect`:

1. `getDeclaredField` + `isAccessible = true`
2. clear the `final` modifier when needed
3. `Field.set(null, value)`
4. wrap every field write in `try/catch`

Each field is applied independently, so a single unspoofable field can no longer take down
the whole process. `FeatureSpoofer` hook registration is likewise wrapped in `try/catch`.

