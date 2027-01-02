const fs = require('fs');
const path = require('path');
const { withDangerousMod, withMainApplication } = require('@expo/config-plugins');

const MODULE_KT = (pkg) => `package ${pkg}

import android.os.Build
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod

class MaterialDynamicColorModule(
  reactContext: ReactApplicationContext
) : ReactContextBaseJavaModule(reactContext) {

  override fun getName(): String = "MaterialDynamicColor"

  private fun hexColor(resId: Int): String {
    val ctx = reactApplicationContext.currentActivity ?: reactApplicationContext
    val colorInt = ContextCompat.getColor(ctx, resId)
    return String.format("#%06X", 0xFFFFFF and colorInt)
  }

  @ReactMethod
  fun isSupported(promise: Promise) {
    promise.resolve(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
  }

  @ReactMethod
  fun getDynamicColors(promise: Promise) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
      promise.resolve(null)
      return
    }
    try {
      val map = Arguments.createMap().apply {
        putString("primaryLight", hexColor(android.R.color.system_accent1_600))
        putString("secondaryLight", hexColor(android.R.color.system_accent1_700))
        putString("containerLight", hexColor(android.R.color.system_accent1_100))
        putString("primaryDark", hexColor(android.R.color.system_accent1_200))
        putString("secondaryDark", hexColor(android.R.color.system_accent1_400))
        putString("containerDark", hexColor(android.R.color.system_accent1_800))
        putString("bgLight", hexColor(android.R.color.system_neutral1_50))
        putString("cardLight", hexColor(android.R.color.system_neutral1_0))
        putString("surfaceMutedLight", hexColor(android.R.color.system_neutral2_100))
        putString("bgDark", hexColor(android.R.color.system_neutral1_1000))
        putString("cardDark", hexColor(android.R.color.system_neutral1_900))
        putString("surfaceMutedDark", hexColor(android.R.color.system_neutral2_800))
      }
      promise.resolve(map)
    } catch (_: Throwable) {
      promise.resolve(null)
    }
  }
}
`;

const PACKAGE_KT = (pkg) => `package ${pkg}

import com.facebook.react.ReactPackage
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.uimanager.ViewManager

class MaterialDynamicColorPackage : ReactPackage {
  override fun createNativeModules(reactContext: ReactApplicationContext): MutableList<NativeModule> =
    mutableListOf(MaterialDynamicColorModule(reactContext))

  override fun createViewManagers(reactContext: ReactApplicationContext): MutableList<ViewManager<*, *>> =
    mutableListOf()
}
`;

function withMaterialDynamicColorFiles(config) {
  return withDangerousMod(config, [
    'android',
    async (modConfig) => {
      const pkg = modConfig.android?.package || 'com.subdebt.app';
      const pkgDir = path.join(
        modConfig.modRequest.platformProjectRoot,
        'app',
        'src',
        'main',
        'java',
        ...pkg.split('.')
      );
      fs.mkdirSync(pkgDir, { recursive: true });
      fs.writeFileSync(path.join(pkgDir, 'MaterialDynamicColorModule.kt'), MODULE_KT(pkg), 'utf8');
      fs.writeFileSync(path.join(pkgDir, 'MaterialDynamicColorPackage.kt'), PACKAGE_KT(pkg), 'utf8');
      return modConfig;
    },
  ]);
}

function withMaterialDynamicColorMainApp(config) {
  return withMainApplication(config, (modConfig) => {
    let src = modConfig.modResults.contents;
    if (!src.includes('MaterialDynamicColorPackage()')) {
      const applyRegex = /PackageList\(this\)\.packages\.apply\s*\{/;
      if (applyRegex.test(src)) {
        src = src.replace(
          applyRegex,
          'PackageList(this).packages.apply {\n        add(MaterialDynamicColorPackage())'
        );
      } else if (/PackageList\(this\)\.packages/.test(src)) {
        src = src.replace(
          /PackageList\(this\)\.packages/,
          'PackageList(this).packages.apply { add(MaterialDynamicColorPackage()) }'
        );
      }
    }
    modConfig.modResults.contents = src;
    return modConfig;
  });
}

module.exports = function withMaterialDynamicColor(config) {
  return withMaterialDynamicColorMainApp(withMaterialDynamicColorFiles(config));
};
