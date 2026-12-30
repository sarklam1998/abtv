package com.sarklam.abtv

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.sarklam.abtv.network.*
import kotlinx.coroutines.*
import java.io.File
import java.util.zip.ZipFile

// A mirror's checksum cannot authenticate a publisher. Also match the installed signers and
// hand off only a newer package to Android, which verifies the APK again during installation.
@Suppress("DEPRECATION")
private fun Context.validateUpdate(file: File, release: AppRelease) {
    val flags = PackageManager.GET_SIGNING_CERTIFICATES
    val installed = packageManager.getPackageInfo(packageName, flags)
    val candidate = requireNotNull(packageManager.getPackageArchiveInfo(file.path, flags))
    require(candidate.packageName == packageName && candidate.versionName == release.apk.version)
    require(candidate.longVersionCode == release.code && release.code > installed.longVersionCode)
    val trusted = requireNotNull(installed.signingInfo).apkContentsSigners.toSet()
    require(trusted.isNotEmpty() && requireNotNull(candidate.signingInfo).apkContentsSigners.toSet() == trusted)
    ZipFile(file).use { archive ->
        val abis = archive.entries().asSequence().map { it.name }
            .filter { it.startsWith("lib/") && it.endsWith(".so") }.map { it.split('/')[1] }.toSet()
        require(abis == setOf(release.apk.abi))
    }
}

private enum class Phase { Checking, Current, Available, Downloading, Ready, Failed }

@Composable fun UpdateDialog(selected: UpdateRoute, choose: (String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val client = remember { UpdateClient() }
    var phase by remember { mutableStateOf(Phase.Checking) }
    var release by remember { mutableStateOf<AppRelease?>(null) }
    var route by remember(selected) { mutableStateOf(selected) }
    var status by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<File?>(null) }
    var received by remember { mutableLongStateOf(0L) }
    var total by remember { mutableLongStateOf(-1L) }
    val focus = remember { FocusRequester() }
    val busy = phase == Phase.Checking || phase == Phase.Downloading

    fun install() {
        val apk = file
        if (apk == null || !apk.isFile) {
            status = "安装包已失效"
            phase = Phase.Failed
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", apk)
            context.startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { status = "系统安装器不可用" }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) install()
        else status = "未授权安装应用"
    }

    LaunchedEffect(selected, phase) {
        if (!busy) return@LaunchedEffect
        val checking = phase == Phase.Checking
        val routes = listOf(selected, UpdateRoute.Direct).distinct()
        for (candidate in routes) {
            ensureActive()
            route = candidate
            received = 0; total = -1
            status = if (checking) "正在检查更新…" else "正在下载…"
            val result = attempt {
                if (checking) {
                    val latest = client.check(candidate, Build.SUPPORTED_ABIS.toList())
                    release = latest
                    if (latest.newerThan(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())) {
                        phase = Phase.Available
                        status = "发现新版本"
                    } else {
                        phase = Phase.Current
                        status = "暂无更高版本"
                    }
                } else {
                    val update = requireNotNull(release)
                    file = withContext(Dispatchers.IO) {
                        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                        dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86400000L }
                            ?.forEach { it.delete() }
                        val tmp = File.createTempFile("abtv-", ".apk", dir)
                        try {
                            client.download(candidate, update.apk, tmp) { count, length ->
                                received = count
                                total = length
                            }
                            ensureActive()
                            status = "正在验证安装包…"
                            context.validateUpdate(tmp, update)
                            tmp
                        } catch (failure: Exception) {
                            tmp.delete()
                            throw failure
                        }
                    }
                    phase = Phase.Ready
                    status = "校验通过，可安装"
                }
            }
            if (result.isSuccess) return@LaunchedEffect
            status = when {
                result.exceptionOrNull() is ReleaseUnavailable -> "未找到公开版本或发布附件"
                checking -> "无法获取兼容版本"
                else -> "下载或安装包校验失败"
            }
        }
        phase = Phase.Failed
    }

    Dialog(onDismissRequest = close) {
        Column(Modifier.background(palette.background, Corners).verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label("应用更新", 20, bold = true)
            Label(if (route == selected) route.title else "已回退 · ${route.title}", 14, palette.secondary)
            Label(status, 16, palette.accent, true, 2)
            release?.let { Label("v${it.apk.version} (${it.code})  ·  ${it.apk.abi}", 15) }
            if (phase == Phase.Downloading) {
                Label(if (total > 0) "${received * 100 / total}%" else "${received / 1024} KB", 14)
            }
            val primary = Modifier.focusRequester(focus)
            when (phase) {
                Phase.Available -> Pill("下载安装包", primary) { phase = Phase.Downloading }
                Phase.Ready -> Pill("安装更新", primary) {
                    if (context.packageManager.canRequestPackageInstalls()) install()
                    else runCatching {
                        permission.launch(Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")))
                    }.onFailure { status = "设备不支持安装授权" }
                }
                Phase.Failed -> {
                    Pill("重新检查", primary) { release = null; phase = Phase.Checking }
                    val next = UpdateRoute.entries.next(selected)
                    Pill("切换至 ${next.title}") { release = null; choose(next.host); phase = Phase.Checking }
                }
                else -> Unit
            }
            Pill(if (busy) "取消" else "关闭", if (busy || phase == Phase.Current) primary else Modifier, click = close)
        }
        LaunchedEffect(phase) { focus.requestFocus() }
    }
}
