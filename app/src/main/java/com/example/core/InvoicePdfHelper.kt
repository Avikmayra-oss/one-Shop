package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class InvoiceLine(
    val name: String,
    val quantity: Int,
    val unitPrice: Double,
    val taxAmount: Double,
    val total: Double
)

data class InvoiceDocumentData(
    val invoiceNumber: String,
    val businessName: String,
    val branchName: String,
    val branchAddress: String,
    val dateMillis: Long,
    val customerName: String,
    val customerMobile: String,
    val lines: List<InvoiceLine>,
    val subtotal: Double,
    val discount: Double,
    val tax: Double,
    val deliveryFee: Double,
    val grandTotal: Double,
    val paymentMethod: String,
    val paymentStatus: String
)

object InvoicePdfHelper {

    fun generateInvoicePdf(context: Context, data: InvoiceDocumentData): File {
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val file = File(dir, "Invoice_${data.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")}.pdf")

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(11, 110, 79)
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint().apply {
            color = Color.BLACK
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 11f
        }
        val linePaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1f
        }

        var y = 50f
        canvas.drawText(data.businessName.ifBlank { "ONE SHOP" }, 40f, y, titlePaint)
        y += 18f
        canvas.drawText("${data.branchName} • ${data.branchAddress}", 40f, y, textPaint)
        y += 26f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 22f

        val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(data.dateMillis))
        canvas.drawText("Invoice #: ${data.invoiceNumber}", 40f, y, boldPaint)
        canvas.drawText("Date: $dateStr", 330f, y, textPaint)
        y += 18f
        canvas.drawText("Customer: ${data.customerName.ifBlank { "Walk-in Customer" }}", 40f, y, textPaint)
        if (data.customerMobile.isNotBlank()) {
            canvas.drawText("Mobile: ${data.customerMobile}", 330f, y, textPaint)
        }
        y += 22f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 20f

        canvas.drawText("Item", 40f, y, boldPaint)
        canvas.drawText("Qty", 300f, y, boldPaint)
        canvas.drawText("Rate", 365f, y, boldPaint)
        canvas.drawText("Amount", 475f, y, boldPaint)
        y += 10f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 18f

        data.lines.forEach { line ->
            if (y < 720f) {
                canvas.drawText(line.name.take(36), 40f, y, textPaint)
                canvas.drawText("${line.quantity}", 300f, y, textPaint)
                canvas.drawText(String.format(Locale.US, "%.2f", line.unitPrice), 365f, y, textPaint)
                canvas.drawText(String.format(Locale.US, "%.2f", line.total), 475f, y, textPaint)
                y += 18f
            }
        }

        y += 10f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 20f
        canvas.drawText(String.format(Locale.US, "Subtotal: ₹%.2f", data.subtotal), 360f, y, textPaint)
        y += 16f
        if (data.discount > 0.0) {
            canvas.drawText(String.format(Locale.US, "Discount: -₹%.2f", data.discount), 360f, y, textPaint)
            y += 16f
        }
        canvas.drawText(String.format(Locale.US, "Tax: ₹%.2f", data.tax), 360f, y, textPaint)
        y += 16f
        if (data.deliveryFee > 0.0) {
            canvas.drawText(String.format(Locale.US, "Delivery: ₹%.2f", data.deliveryFee), 360f, y, textPaint)
            y += 16f
        }
        canvas.drawText(String.format(Locale.US, "Total Payable: ₹%.2f", data.grandTotal), 360f, y, titlePaint.apply { textSize = 14f })
        y += 24f
        canvas.drawText("Payment: ${data.paymentMethod} (${data.paymentStatus})", 40f, y, boldPaint)

        doc.finishPage(page)
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun printPdfFile(context: Context, file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: android.os.Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    fun exportCsvReport(context: Context, filename: String, headers: List<String>, rows: List<List<String>>): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, filename)
        file.bufferedWriter().use { writer ->
            writer.appendLine(headers.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" })
            rows.forEach { row ->
                writer.appendLine(row.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" })
            }
        }
        return file
    }
}
