package com.gitdive.app.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.gitdive.app.data.model.ApkPermissionFinding
import com.gitdive.app.data.model.ApkSecurityReport
import com.gitdive.app.data.model.PermissionRiskLevel
import java.io.File

/**
 * Local zero-network APK security analyzer.
 * Reads declared permissions from a downloaded APK using `PackageManager.getPackageArchiveInfo`
 * and highlights dangerous permissions with plain Arabic & English explanations before install.
 */
object ApkSecurityScanner {

    private data class PermMeta(
        val labelEn: String,
        val labelAr: String,
        val risk: PermissionRiskLevel
    )

    private val DANGEROUS_MAP: Map<String, PermMeta> = mapOf(
        "android.permission.CAMERA" to PermMeta("Camera access", "الوصول إلى الكاميرا", PermissionRiskLevel.MEDIUM),
        "android.permission.RECORD_AUDIO" to PermMeta("Microphone recording", "تسجيل الصوت والميكروفون", PermissionRiskLevel.HIGH),
        "android.permission.ACCESS_FINE_LOCATION" to PermMeta("Precise location (GPS)", "الموقع الجغرافي الدقيق", PermissionRiskLevel.HIGH),
        "android.permission.ACCESS_COARSE_LOCATION" to PermMeta("Approximate location", "الموقع التقريبي", PermissionRiskLevel.MEDIUM),
        "android.permission.ACCESS_BACKGROUND_LOCATION" to PermMeta("Background location", "تتبع الموقع في الخلفية", PermissionRiskLevel.HIGH),
        "android.permission.READ_CONTACTS" to PermMeta("Read contacts", "قراءة جهات الاتصال", PermissionRiskLevel.HIGH),
        "android.permission.WRITE_CONTACTS" to PermMeta("Modify contacts", "تعديل جهات الاتصال", PermissionRiskLevel.HIGH),
        "android.permission.READ_SMS" to PermMeta("Read SMS messages", "قراءة الرسائل النصية", PermissionRiskLevel.HIGH),
        "android.permission.SEND_SMS" to PermMeta("Send SMS messages", "إرسال الرسائل النصية", PermissionRiskLevel.HIGH),
        "android.permission.RECEIVE_SMS" to PermMeta("Receive SMS messages", "استقبال الرسائل النصية", PermissionRiskLevel.HIGH),
        "android.permission.READ_CALL_LOG" to PermMeta("Read call log", "قراءة سجل المكالمات", PermissionRiskLevel.HIGH),
        "android.permission.CALL_PHONE" to PermMeta("Place phone calls", "إجراء مكالمات هاتفية", PermissionRiskLevel.HIGH),
        "android.permission.READ_PHONE_STATE" to PermMeta("Read phone state/ID", "قراءة حالة الهاتف", PermissionRiskLevel.MEDIUM),
        "android.permission.READ_EXTERNAL_STORAGE" to PermMeta("Read shared storage", "قراءة التخزين", PermissionRiskLevel.MEDIUM),
        "android.permission.WRITE_EXTERNAL_STORAGE" to PermMeta("Write shared storage", "الكتابة على التخزين", PermissionRiskLevel.MEDIUM),
        "android.permission.MANAGE_EXTERNAL_STORAGE" to PermMeta("All files access", "الوصول لجميع الملفات", PermissionRiskLevel.HIGH),
        "android.permission.READ_MEDIA_IMAGES" to PermMeta("Read photos", "قراءة الصور", PermissionRiskLevel.MEDIUM),
        "android.permission.READ_MEDIA_VIDEO" to PermMeta("Read videos", "قراءة الفيديو", PermissionRiskLevel.MEDIUM),
        "android.permission.READ_MEDIA_AUDIO" to PermMeta("Read audio files", "قراءة الصوتيات", PermissionRiskLevel.LOW),
        "android.permission.REQUEST_INSTALL_PACKAGES" to PermMeta("Install other apps", "تثبيت تطبيقات أخرى", PermissionRiskLevel.HIGH),
        "android.permission.SYSTEM_ALERT_WINDOW" to PermMeta("Display over other apps", "الظهور فوق التطبيقات الأخرى", PermissionRiskLevel.HIGH),
        "android.permission.BIND_ACCESSIBILITY_SERVICE" to PermMeta("Accessibility control", "خدمة إمكانية الوصول", PermissionRiskLevel.HIGH),
        "android.permission.QUERY_ALL_PACKAGES" to PermMeta("See all installed apps", "رؤية جميع التطبيقات المثبتة", PermissionRiskLevel.MEDIUM),
        "android.permission.BODY_SENSORS" to PermMeta("Body sensors", "مستشعرات الجسم", PermissionRiskLevel.MEDIUM),
        "android.permission.READ_CALENDAR" to PermMeta("Read calendar", "قراءة التقويم", PermissionRiskLevel.MEDIUM),
        "android.permission.WRITE_CALENDAR" to PermMeta("Modify calendar", "تعديل التقويم", PermissionRiskLevel.MEDIUM),
        "android.permission.POST_NOTIFICATIONS" to PermMeta("Post notifications", "إرسال الإشعارات", PermissionRiskLevel.LOW),
        "android.permission.BLUETOOTH_CONNECT" to PermMeta("Bluetooth devices", "الاتصال بأجهزة Bluetooth", PermissionRiskLevel.LOW),
        "android.permission.BLUETOOTH_SCAN" to PermMeta("Scan Bluetooth", "البحث عبر Bluetooth", PermissionRiskLevel.MEDIUM)
    )

    /** Pure permission classifier — directly unit-testable without a real APK archive. */
    fun analyzePermissionList(
        packageName: String,
        versionName: String,
        permissions: List<String>
    ): ApkSecurityReport {
        val findings = permissions.distinct().mapNotNull { perm ->
            val meta = DANGEROUS_MAP[perm] ?: return@mapNotNull null
            ApkPermissionFinding(
                permission = perm,
                labelEn = meta.labelEn,
                labelAr = meta.labelAr,
                risk = meta.risk
            )
        }.sortedByDescending { it.risk.ordinal }

        val overall = when {
            findings.any { it.risk == PermissionRiskLevel.HIGH } -> PermissionRiskLevel.HIGH
            findings.any { it.risk == PermissionRiskLevel.MEDIUM } -> PermissionRiskLevel.MEDIUM
            else -> PermissionRiskLevel.LOW
        }
        return ApkSecurityReport(
            packageName = packageName,
            versionName = versionName,
            dangerousPermissions = findings,
            totalPermissions = permissions.distinct().size,
            riskLevel = overall
        )
    }

    @Suppress("DEPRECATION")
    fun scanApkFile(context: Context, apkFile: File): ApkSecurityReport? {
        if (!apkFile.exists() || apkFile.length() == 0L) return null
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return null

        val perms = info.requestedPermissions?.toList().orEmpty()
        return analyzePermissionList(
            packageName = info.packageName.orEmpty(),
            versionName = info.versionName.orEmpty(),
            permissions = perms
        )
    }
}
