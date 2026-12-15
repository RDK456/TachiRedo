package app.tachiredo.compat

import android.content.Context
import android.os.Build

fun Context.canInstallPackages() =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()
