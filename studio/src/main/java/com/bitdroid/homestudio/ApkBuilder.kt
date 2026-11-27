package com.bitdroid.homestudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.android.apksig.ApkSigner
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipFile

/**
 * Turns the template launcher (assets/template.apk) into a real, installable launcher APK:
 *  1. rewrites the package name + app name inside the binary AndroidManifest.xml
 *  2. swaps in the generated icon and adds assets/design.json
 *  3. rebuilds the zip (4-byte aligned) and signs it (v2 + v3) with this phone's own key
 */
object ApkBuilder {
    // Must match template/build.gradle.kts and template/AndroidManifest.xml exactly.
    const val PKG_PLACEHOLDER = "com.bithome.gen.p0000000000000000000000000000000"
    const val LABEL_PLACEHOLDER = "BITHOMESTUDIOLABELPLACEHOLDER000000000000000000000"

    class Result(val apk: File, val packageName: String)

    fun newPackageName(name: String): String {
        val slug = name.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(14)
        val rand = (1..8).map { ('a'..'z').random() }.joinToString("")
        return "com.bithome.gen.l$slug$rand" // always <= placeholder length
    }

    fun build(ctx: Context, design: Design, pkg: String): Result {
        require(pkg.length <= PKG_PLACEHOLDER.length) { "Package name too long" }
        val dir = File(ctx.cacheDir, "apks").apply { mkdirs() }
        val template = File(dir, "template.apk")
        ctx.assets.open("template.apk").use { inp -> FileOutputStream(template).use { inp.copyTo(it) } }

        val label = design.name.trim().ifBlank { "My Launcher" }.take(40)
        val iconPng = makeIcon(design)
        val unsigned = File(dir, "unsigned.apk")

        ZipFile(template).use { zip ->
            val entries = zip.entries().toList()
            val pngs = entries.filter { it.name.startsWith("res/") && it.name.endsWith(".png") }
            val iconEntries = pngs.filter { it.name.contains("hs_icon") }.ifEmpty { pngs }.map { it.name }.toSet()

            FileOutputStream(unsigned).use { fos ->
                val zw = ZipWriter(fos)
                for (e in entries) {
                    val n = e.name
                    if (e.isDirectory) continue
                    if (n.startsWith("META-INF/") && (n.endsWith(".SF") || n.endsWith(".RSA") ||
                            n.endsWith(".DSA") || n.endsWith(".EC") || n == "META-INF/MANIFEST.MF")) continue
                    if (n == "assets/design.json") continue
                    var data = zip.getInputStream(e).use { it.readBytes() }
                    val stored = e.method == java.util.zip.ZipEntry.STORED
                    when {
                        n == "AndroidManifest.xml" ->
                            data = AxmlPatcher.patch(data, mapOf(PKG_PLACEHOLDER to pkg, LABEL_PLACEHOLDER to label))
                        n in iconEntries -> data = iconPng
                    }
                    zw.add(n, data, stored)
                }
                zw.add("assets/design.json", design.toJson().toString(2).toByteArray(), false)
                zw.finish()
            }
        }

        val out = File(dir, "${label.filter { it.isLetterOrDigit() }.ifBlank { "launcher" }}.apk")
        val key = SigningKey.get(ctx)
        val signer = ApkSigner.SignerConfig.Builder("bithome", key.first, listOf(key.second)).build()
        ApkSigner.Builder(listOf(signer))
            .setInputApk(unsigned)
            .setOutputApk(out)
            .setMinSdkVersion(26)
            .setV1SigningEnabled(false)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
            .sign()
        unsigned.delete()
        template.delete()
        return Result(out, pkg)
    }

    /** 192px launcher icon: accent background, first letter of the name. */
    fun makeIcon(d: Design): ByteArray {
        val s = 192
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = d.accent }
        c.drawCircle(s / 2f, s / 2f, s / 2f, bg)
        val letter = d.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "b"
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (Color.luminance(d.accent) > 0.6f) Color.BLACK else Color.WHITE
            textSize = s * 0.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val y = s / 2f - (tp.descent() + tp.ascent()) / 2f
        c.drawText(letter, s / 2f, y, tp)
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
}

/**
 * Edits strings inside a compiled (binary) AndroidManifest.xml in place.
 * New strings must be no longer than the placeholders, so no offsets change.
 */
object AxmlPatcher {
    fun patch(xml: ByteArray, repl: Map<String, String>): ByteArray {
        val out = xml.copyOf()
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        require((bb.getShort(0).toInt() and 0xffff) == 0x0003) { "Not a binary XML file" }
        val sp = 8
        require((bb.getShort(sp).toInt() and 0xffff) == 0x0001) { "No string pool" }
        val headerSize = bb.getShort(sp + 2).toInt() and 0xffff
        val count = bb.getInt(sp + 8)
        val flags = bb.getInt(sp + 16)
        val stringsStart = bb.getInt(sp + 20)
        val utf8 = (flags and (1 shl 8)) != 0
        var changed = 0

        for (i in 0 until count) {
            val off = sp + stringsStart + bb.getInt(sp + headerSize + i * 4)
            if (utf8) {
                val (charLen, n1) = len8(out, off)
                val (byteLen, n2) = len8(out, off + n1)
                val start = off + n1 + n2
                val s = String(out, start, byteLen, Charsets.UTF_8)
                var ns = replaceAll(s, repl) ?: continue
                while (ns.toByteArray(Charsets.UTF_8).size > byteLen) ns = ns.dropLast(1)
                val nb = ns.toByteArray(Charsets.UTF_8)
                require(n1 == 1 && n2 == 1 && ns.length < 0x80 && nb.size < 0x80 && charLen >= ns.length)
                out[off] = ns.length.toByte()
                out[off + 1] = nb.size.toByte()
                System.arraycopy(nb, 0, out, off + 2, nb.size)
                out[off + 2 + nb.size] = 0
                changed++
            } else {
                val l0 = bb.getShort(off).toInt() and 0xffff
                if (l0 and 0x8000 != 0) continue // long string, never ours
                val s = String(out, off + 2, l0 * 2, Charsets.UTF_16LE)
                val ns = (replaceAll(s, repl) ?: continue).take(l0)
                val nb = ns.toByteArray(Charsets.UTF_16LE)
                bb.putShort(off, ns.length.toShort())
                System.arraycopy(nb, 0, out, off + 2, nb.size)
                bb.putShort(off + 2 + nb.size, 0)
                changed++
            }
        }
        require(changed > 0) { "Template placeholders not found in manifest" }
        return out
    }

    private fun len8(b: ByteArray, off: Int): Pair<Int, Int> {
        val first = b[off].toInt() and 0xff
        return if (first and 0x80 != 0) Pair(((first and 0x7f) shl 8) or (b[off + 1].toInt() and 0xff), 2)
        else Pair(first, 1)
    }

    private fun replaceAll(s: String, repl: Map<String, String>): String? {
        var r = s
        for ((k, v) in repl) r = r.replace(k, v)
        return if (r == s) null else r
    }
}

/** Minimal zip writer with zipalign-style 4-byte alignment for stored entries. */
class ZipWriter(private val out: OutputStream) {
    private var pos = 0L
    private val cd = ByteArrayOutputStream()
    private var count = 0

    private fun le16(o: OutputStream, v: Int) { o.write(v and 0xff); o.write((v shr 8) and 0xff) }
    private fun le32(o: OutputStream, v: Long) { for (i in 0 until 4) o.write(((v shr (8 * i)) and 0xff).toInt()) }

    fun add(name: String, data: ByteArray, store: Boolean) {
        val nameB = name.toByteArray(Charsets.UTF_8)
        val crc = CRC32().apply { update(data) }.value
        val payload = if (store) data else deflate(data)
        val method = if (store) 0 else 8

        var extra = ByteArray(0)
        if (store) {
            val align = if (name.endsWith(".so")) 4096 else 4
            val dataStartNoPad = pos + 30 + nameB.size + 6
            val pad = ((align - (dataStartNoPad % align)) % align).toInt()
            extra = ByteBuffer.allocate(6 + pad).order(ByteOrder.LITTLE_ENDIAN)
                .putShort(0xd935.toShort()).putShort((2 + pad).toShort()).putShort(align.toShort()).array()
        }

        val localOffset = pos
        val h = ByteArrayOutputStream()
        le32(h, 0x04034b50); le16(h, 20); le16(h, 0x0800); le16(h, method)
        le16(h, 0); le16(h, 0x21)
        le32(h, crc); le32(h, payload.size.toLong()); le32(h, data.size.toLong())
        le16(h, nameB.size); le16(h, extra.size)
        h.write(nameB); h.write(extra)
        val hb = h.toByteArray()
        out.write(hb); out.write(payload)
        pos += hb.size + payload.size

        le32(cd, 0x02014b50); le16(cd, 20); le16(cd, 20); le16(cd, 0x0800); le16(cd, method)
        le16(cd, 0); le16(cd, 0x21)
        le32(cd, crc); le32(cd, payload.size.toLong()); le32(cd, data.size.toLong())
        le16(cd, nameB.size); le16(cd, 0); le16(cd, 0); le16(cd, 0); le16(cd, 0); le32(cd, 0)
        le32(cd, localOffset)
        cd.write(nameB)
        count++
    }

    fun finish() {
        val cdBytes = cd.toByteArray()
        val cdOffset = pos
        out.write(cdBytes)
        val e = ByteArrayOutputStream()
        le32(e, 0x06054b50); le16(e, 0); le16(e, 0); le16(e, count); le16(e, count)
        le32(e, cdBytes.size.toLong()); le32(e, cdOffset); le16(e, 0)
        out.write(e.toByteArray())
        out.flush()
    }

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION, true)
        d.setInput(data); d.finish()
        val o = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (!d.finished()) { val n = d.deflate(buf); o.write(buf, 0, n) }
        d.end()
        return o.toByteArray()
    }
}

/** This phone's own signing key for generated launchers (made once, reused so updates install). */
object SigningKey {
    fun get(ctx: Context): Pair<PrivateKey, X509Certificate> {
        val kf = File(ctx.filesDir, "signing.pk8")
        val cf = File(ctx.filesDir, "signing.der")
        if (!kf.exists() || !cf.exists()) create(kf, cf)
        val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(kf.readBytes()))
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(cf.inputStream()) as X509Certificate
        return key to cert
    }

    private fun create(kf: File, cf: File) {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        // Self-signed X.509 v1 certificate, DER-encoded by hand.
        val algId = byteArrayOf(0x30, 0x0D, 0x06, 0x09, 0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(),
            0x0D, 0x01, 0x01, 0x0B, 0x05, 0x00)
        val name = seq(der(0x31, seq(der(0x06, byteArrayOf(0x55, 0x04, 0x03)), der(0x0C, "bitHome Studio".toByteArray()))))
        val validity = seq(der(0x17, "250101000000Z".toByteArray()), der(0x17, "491231235959Z".toByteArray()))
        val serial = der(0x02, BigInteger.valueOf(System.currentTimeMillis()).toByteArray())
        val tbs = seq(serial, algId, name, validity, name, kp.public.encoded)
        val sig = Signature.getInstance("SHA256withRSA").apply { initSign(kp.private); update(tbs) }.sign()
        val cert = seq(tbs, algId, der(0x03, byteArrayOf(0) + sig))
        kf.writeBytes(kp.private.encoded)
        cf.writeBytes(cert)
    }

    private fun der(tag: Int, content: ByteArray): ByteArray {
        val len = content.size
        val l = when {
            len < 0x80 -> byteArrayOf(len.toByte())
            len < 0x100 -> byteArrayOf(0x81.toByte(), len.toByte())
            len < 0x10000 -> byteArrayOf(0x82.toByte(), (len shr 8).toByte(), len.toByte())
            else -> byteArrayOf(0x83.toByte(), (len shr 16).toByte(), (len shr 8).toByte(), len.toByte())
        }
        return byteArrayOf(tag.toByte()) + l + content
    }

    private fun seq(vararg parts: ByteArray): ByteArray = der(0x30, parts.fold(ByteArray(0)) { a, b -> a + b })
}
