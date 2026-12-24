package me.zhanghai.android.files.mix69

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.view.View
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import org.xmlpull.v1.XmlPullParser

/** What an APK (or an installed app) says about itself. */
object MixApk {
    fun info(c: Context, file: String, flags: Int = 0): PackageInfo? = runCatching {
        @Suppress("DEPRECATION") c.packageManager.getPackageArchiveInfo(file, flags)?.apply {
            applicationInfo?.sourceDir = file
            applicationInfo?.publicSourceDir = file
        }
    }.getOrNull()

    fun packageOf(c: Context, file: String): String? = info(c, file)?.packageName

    fun installedInfo(c: Context, pkg: String): PackageInfo? = runCatching { @Suppress("DEPRECATION") c.packageManager.getPackageInfo(pkg, 0) }.getOrNull()

    fun installed(c: Context, file: String): Boolean = packageOf(c, file)?.let { installedInfo(c, it) } != null

    private fun code(p: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()

    fun android(sdk: Int): String {
        val v = when (sdk) {
            in 0..20 -> "4"; 21 -> "5.0"; 22 -> "5.1"; 23 -> "6.0"; 24 -> "7.0"; 25 -> "7.1"; 26 -> "8.0"; 27 -> "8.1"; 28 -> "9.0"; 29 -> "10.0"; 30 -> "11.0"
            31 -> "12.0"; 32 -> "12.1"; 33 -> "13.0"; 34 -> "14.0"; 35 -> "15.0"; 36 -> "16.0"; 37 -> "17.0"
            else -> "?"
        }
        return "$v (SDK $sdk)"
    }

    /** Text with parts that can be tapped. */
    class Lines(private val c: Context) {
        private val b = SpannableStringBuilder()
        fun text(t: String): Lines = apply { b.append(t) }
        fun link(t: String, f: () -> Unit): Lines = apply {
            val a = b.length
            b.append(t)
            b.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) = f()
                override fun updateDrawState(ds: TextPaint) {
                    ds.color = mc(C.ACCENT)
                    ds.isUnderlineText = true
                }
            }, a, b.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        fun view() = c.mixText(b, 13f, mc(C.DIM), false, 0).apply {
            ellipsize = null
            movementMethod = LinkMovementMethod.getInstance()
            setLineSpacing(0f, 1.15f)
        }
    }

    /** The lines above the app list when an APK is opened. */
    fun header(d: MixDialog, file: String) {
        val c = d.context
        val p = info(c, file)
        if (p == null) {
            d.text("This file is not a complete app package.", mc(C.DIM), 12f)
            return
        }
        body(d, p, installedInfo(c, p.packageName), file)
        if (installedInfo(c, p.packageName) != null) d.button("Uninstall") { MixOps.uninstall(c, p.packageName) }
    }

    fun body(d: MixDialog, p: PackageInfo, there: PackageInfo?, file: String) {
        val c = d.context
        val pkg = p.packageName
        val l = Lines(c).link(pkg) { MixWindows.copyText(c, pkg, "Name copied") }.text("\nVersion:   ${p.versionName}  ${code(p)}")
        if (there != null) {
            l.text("\nInstalled: ${there.versionName}  ${code(there)}\n")
            if (c.packageManager.getLaunchIntentForPackage(pkg) != null) l.link("Launch") { c.packageManager.getLaunchIntentForPackage(pkg)?.let { MixWindows.launch(c, it) } }.text("   ")
            l.link("App info") { MixOps.appInfo(c, pkg) }
        }
        p.applicationInfo?.let {
            l.text("\nTarget:    ${android(it.targetSdkVersion)}")
            if (Build.VERSION.SDK_INT >= 24) l.text("\nMinimum: ${android(it.minSdkVersion)}")
        }
        l.text("\n").link("Play Store") { MixWindows.launch(c, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))) }
            .text("     ").link("Manifest") { manifest(c, file) }.text("     ").link("Certificate") { certificate(c, file) }
        d.add(l.view(), top = 0f)
    }

    private fun long(c: Context, title: String, load: () -> String?) {
        MixDialog(c, title, wide = true).apply {
            val t = text("…", mc(C.POPUP_TEXT), 11.5f).apply {
                typeface = Typeface.MONOSPACE
                setTextIsSelectable(true)
            }
            button("Copy", keep = true) { MixWindows.copyText(c, t.text.toString()) }
            button("OK")
            show()
            MixStat.load(load) { t.text = it ?: "It could not be read" }
        }
    }

    fun manifest(c: Context, file: String) = long(c, "Manifest") {
        val res = c.packageManager.getResourcesForApplication(info(c, file)!!.applicationInfo!!)
        val x = res.assets.openXmlResourceParser("AndroidManifest.xml")
        val out = StringBuilder()
        var depth = 0
        while (true) {
            when (x.next()) {
                XmlPullParser.END_DOCUMENT -> break
                XmlPullParser.START_TAG -> {
                    out.append("  ".repeat(depth)).append('<').append(x.name)
                    for (i in 0 until x.attributeCount) {
                        val r = x.getAttributeResourceValue(i, 0)
                        val v = if (r != 0) runCatching { "@" + res.getResourceName(r).substringAfter(':') }.getOrDefault("@" + Integer.toHexString(r)) else x.getAttributeValue(i)
                        out.append("\n").append("  ".repeat(depth + 2)).append(x.getAttributeName(i)).append("=\"").append(v).append('"')
                    }
                    out.append(">\n")
                    depth++
                }
                XmlPullParser.END_TAG -> {
                    depth--
                    out.append("  ".repeat(depth)).append("</").append(x.name).append(">\n")
                }
                else -> {}
            }
        }
        out.toString()
    }

    fun certificate(c: Context, file: String) = long(c, "Certificate") {
        @Suppress("DEPRECATION")
        val p = info(c, file, if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES else PackageManager.GET_SIGNATURES)!!
        val list = if (Build.VERSION.SDK_INT >= 28 && p.signingInfo != null) p.signingInfo!!.apkContentsSigners else @Suppress("DEPRECATION") p.signatures
        list.orEmpty().joinToString("\n\n") { s ->
            val cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(s.toByteArray())) as X509Certificate
            fun sum(a: String) = MessageDigest.getInstance(a).digest(s.toByteArray()).joinToString(":") { "%02X".format(it) }
            "Subject: ${cert.subjectX500Principal.name}\n\nIssuer: ${cert.issuerX500Principal.name}\n\nFrom: ${MixFormat.dateLong(cert.notBefore.time)}\nTo: ${MixFormat.dateLong(cert.notAfter.time)}\n" +
                "Algorithm: ${cert.sigAlgName}\nSerial: ${cert.serialNumber.toString(16)}\n\nMD5:\n${sum("MD5")}\n\nSHA1:\n${sum("SHA-1")}\n\nSHA256:\n${sum("SHA-256")}"
        }.ifEmpty { "This package has no signature" }
    }
}
