package com.imran.digitalcoin.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.imran.digitalcoin.ui.i18n.WalletStrings
import java.io.File
import java.io.FileOutputStream

object QrUtils {

    fun generateQrBitmap(content: String, sizePx: Int = 640): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }

    fun generateBrandedQrCard(profile: UserProfile): Bitmap {
        val width = 800
        val height = 1000
        val card = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(card)

        // Slate background
        canvas.drawColor(Color.parseColor("#0F172A"))

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
        }
        canvas.drawRoundRect(RectF(40f, 40f, 760f, 960f), 44f, 44f, cardPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(RectF(40f, 40f, 760f, 960f), 44f, 44f, borderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FBBF24")
            textSize = 38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Imran Digital Coin Wallet", width / 2f, 120f, titlePaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(profile.name.ifBlank { "Wallet User" }, width / 2f, 180f, namePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        val handle = profile.username.ifBlank { profile.mobile }
        canvas.drawText(handle, width / 2f, 224f, subPaint)

        // White QR frame
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(RectF(120f, 270f, 680f, 830f), 32f, 32f, whitePaint)

        val qrBmp = generateQrBitmap(FormatUtils.buildQrPayload(profile), 500)
        canvas.drawBitmap(qrBmp, 150f, 300f, null)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Scan to send Digital Coins", width / 2f, 895f, footerPaint)
        return card
    }

    fun shareQrImage(context: Context, profile: UserProfile) {
        val bitmap = generateBrandedQrCard(profile)
        val dir = File(context.cacheDir, "qr_images").apply { mkdirs() }
        val file = File(dir, "imran_coin_qr_${profile.uid.take(8)}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "Imran Digital Coin Wallet\nName: ${profile.name}\nID: ${profile.username.ifBlank { profile.uid }}"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share QR Code"))
    }

    fun saveQrToGallery(context: Context, profile: UserProfile): Boolean {
        return runCatching {
            val bitmap = generateBrandedQrCard(profile)
            val filename = "ImranCoinQR_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/ImranCoinWallet"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        }.getOrDefault(false)
    }

    fun shareReceiptText(context: Context, tx: WalletTransaction, strings: WalletStrings) {
        val typeText = when (tx.type) {
            TxType.BUY -> strings.filterBuy
            TxType.SELL -> strings.filterSell
            TxType.SENT -> strings.filterSent
            TxType.RECEIVED -> strings.filterReceived
        }
        val body = buildString {
            appendLine("━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("  ${strings.appTitle}")
            appendLine("  ${strings.receiptTitle}")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("${strings.refIdLabel}: ${tx.referenceId.ifBlank { tx.id }}")
            appendLine("Type: $typeText (${strings.statusSuccess})")
            appendLine("${strings.dateTimeLabel}: ${FormatUtils.formatDateTime(tx.timestamp)}")
            appendLine("${strings.fromLabel}: ${tx.senderName}")
            appendLine("${strings.toLabel}: ${tx.receiverName}")
            appendLine("${strings.coinsLabel}: ${FormatUtils.formatCoins(tx.amount)} COINS")
            appendLine("${strings.ratePerCoinLabel}: ${FormatUtils.formatInr(tx.rateInr)}")
            appendLine("${strings.inrValueLabel}: ${FormatUtils.formatInr(tx.inrAmount)}")
            if (tx.note.isNotBlank()) {
                appendLine("Note: ${tx.note}")
            }
            appendLine("━━━━━━━━━━━━━━━━━━━━━━")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${strings.receiptTitle} - ${tx.referenceId}")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(intent, strings.shareReceiptBtn))
    }
}
