package com.example.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.location.ShiftCalculator
import com.example.data.model.AttendanceRecord
import com.example.data.model.MonthlyEmployeeSummary
import java.io.File
import java.io.FileOutputStream

object ReportExporter {

    private fun reportsDir(context: Context): File {
        val dir = File(context.cacheDir, "reports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun csvCell(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun exportDailyCsvAndShare(context: Context, dateLabel: String, records: List<AttendanceRecord>): File {
        val file = File(reportsDir(context), "PSS_Daily_Manpower_$dateLabel.csv")
        val sb = StringBuilder()
        // UTF-8 BOM for Microsoft Excel compatibility
        sb.append('\uFEFF')
        sb.appendLine("Date,Contractor,Employee Name,Employee ID,Designation,Check-In,Check-Out,Working Hours,Status,GPS Verification,Distance (m),Supervisor Remarks")
        records.forEach { r ->
            sb.appendLine(
                listOf(
                    r.dateKey,
                    r.contractorName,
                    r.employeeName,
                    r.employeeCode,
                    r.designation,
                    ShiftCalculator.formatTime(r.checkInTime?.toDate()),
                    ShiftCalculator.formatTime(r.checkOutTime?.toDate()),
                    ShiftCalculator.formatDuration(r.workingMinutes),
                    r.status,
                    r.locationVerification,
                    r.checkInDistanceM.toInt().toString(),
                    r.remarks
                ).joinToString(",") { csvCell(it) }
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, file, "text/csv", "Share Daily Manpower CSV (Excel)")
        return file
    }

    fun exportMonthlyCsvAndShare(context: Context, monthKey: String, summaries: List<MonthlyEmployeeSummary>): File {
        val file = File(reportsDir(context), "PSS_Monthly_Report_$monthKey.csv")
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine("Employee ID,Employee Name,Contractor,Designation,Calendar Days,Working Days,Present,Absent,Half Days,Weekly Off,Paid Leave,Unpaid Leave,Total Hours,Attendance %")
        summaries.forEach { s ->
            sb.appendLine(
                listOf(
                    s.employeeCode,
                    s.employeeName,
                    s.contractorName,
                    s.designation,
                    s.calendarDays.toString(),
                    s.workingDays.toString(),
                    s.presentDays.toString(),
                    s.absentDays.toString(),
                    s.halfDays.toString(),
                    s.weeklyOffDays.toString(),
                    s.paidLeaveDays.toString(),
                    s.unpaidLeaveDays.toString(),
                    ShiftCalculator.formatDuration(s.totalWorkingMinutes),
                    "%.1f%%".format(s.attendancePercent)
                ).joinToString(",") { csvCell(it) }
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, file, "text/csv", "Share Monthly Report CSV (Excel)")
        return file
    }

    fun exportDailyPdfAndShare(context: Context, dateLabel: String, records: List<AttendanceRecord>): File {
        val file = File(reportsDir(context), "PSS_Daily_Manpower_$dateLabel.pdf")
        val doc = PdfDocument()
        val pageWidth = 842 // A4 landscape
        val pageHeight = 595
        val margin = 28f

        val headerBg = Paint().apply { color = Color.rgb(11, 31, 58) }
        val accentPaint = Paint().apply { color = Color.rgb(14, 159, 110) }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 18f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(210, 225, 240)
            textSize = 10.5f
            isAntiAlias = true
        }
        val thPaint = Paint().apply {
            color = Color.rgb(11, 31, 58)
            textSize = 9.5f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val tdPaint = Paint().apply {
            color = Color.rgb(30, 41, 59)
            textSize = 8.8f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.rgb(220, 228, 238)
            strokeWidth = 0.8f
        }

        val rowsPerPage = 22
        val chunks = if (records.isEmpty()) listOf(emptyList()) else records.chunked(rowsPerPage)

        chunks.forEachIndexed { pageIndex, pageRecords ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            // Corporate navy header
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 72f, headerBg)
            canvas.drawRect(0f, 70f, pageWidth.toFloat(), 74f, accentPaint)
            canvas.drawText("VALSANG PULL-IN SUBSTATION (110/33 kV) — DAILY MANPOWER REPORT", margin, 32f, titlePaint)
            canvas.drawText("ReNew Energy  |  Report Date: $dateLabel  |  Records: ${records.size}  |  Page ${pageIndex + 1}/${chunks.size}", margin, 52f, subtitlePaint)

            var y = 100f
            val cols = floatArrayOf(margin, 98f, 200f, 280f, 360f, 440f, 512f, 582f, 650f, 725f)
            val headers = arrayOf("Date", "Contractor", "Employee", "ID", "In", "Out", "Hours", "Status", "GPS", "Remarks")
            headers.forEachIndexed { i, h -> canvas.drawText(h, cols[i], y, thPaint) }
            y += 8f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 16f

            if (pageRecords.isEmpty()) {
                canvas.drawText("No attendance records found for the selected criteria.", margin, y, tdPaint)
            } else {
                pageRecords.forEach { r ->
                    canvas.drawText(r.dateKey, cols[0], y, tdPaint)
                    canvas.drawText(r.contractorName.take(15), cols[1], y, tdPaint)
                    canvas.drawText(r.employeeName.take(13), cols[2], y, tdPaint)
                    canvas.drawText(r.employeeCode.take(11), cols[3], y, tdPaint)
                    canvas.drawText(ShiftCalculator.formatTime(r.checkInTime?.toDate()), cols[4], y, tdPaint)
                    canvas.drawText(ShiftCalculator.formatTime(r.checkOutTime?.toDate()), cols[5], y, tdPaint)
                    canvas.drawText(ShiftCalculator.formatDuration(r.workingMinutes), cols[6], y, tdPaint)
                    canvas.drawText(r.status.take(11), cols[7], y, tdPaint)
                    canvas.drawText(r.locationVerification.take(10), cols[8], y, tdPaint)
                    canvas.drawText(r.remarks.take(15), cols[9], y, tdPaint)
                    y += 19f
                    canvas.drawLine(margin, y - 12f, pageWidth - margin, y - 12f, linePaint)
                }
            }

            doc.finishPage(page)
        }

        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        shareFile(context, file, "application/pdf", "Share Daily Manpower PDF")
        return file
    }

    fun exportMonthlyPdfAndShare(context: Context, monthKey: String, summaries: List<MonthlyEmployeeSummary>): File {
        val file = File(reportsDir(context), "PSS_Monthly_Report_$monthKey.pdf")
        val doc = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595
        val margin = 28f

        val headerBg = Paint().apply { color = Color.rgb(11, 31, 58) }
        val accentPaint = Paint().apply { color = Color.rgb(14, 159, 110) }
        val titlePaint = Paint().apply { color = Color.WHITE; textSize = 18f; isFakeBoldText = true; isAntiAlias = true }
        val subtitlePaint = Paint().apply { color = Color.rgb(210, 225, 240); textSize = 10.5f; isAntiAlias = true }
        val thPaint = Paint().apply { color = Color.rgb(11, 31, 58); textSize = 9.5f; isFakeBoldText = true; isAntiAlias = true }
        val tdPaint = Paint().apply { color = Color.rgb(30, 41, 59); textSize = 9f; isAntiAlias = true }
        val linePaint = Paint().apply { color = Color.rgb(220, 228, 238); strokeWidth = 0.8f }

        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 72f, headerBg)
        canvas.drawRect(0f, 70f, pageWidth.toFloat(), 74f, accentPaint)
        canvas.drawText("VALSANG PULL-IN SUBSTATION (110/33 kV) — MONTHLY ATTENDANCE SUMMARY", margin, 32f, titlePaint)
        canvas.drawText("ReNew Energy  |  Month: $monthKey  |  Employees: ${summaries.size}", margin, 52f, subtitlePaint)

        var y = 100f
        val cols = floatArrayOf(margin, 98f, 220f, 340f, 405f, 455f, 505f, 555f, 610f, 675f, 750f)
        val headers = arrayOf("Emp ID", "Name", "Contractor", "Work", "Pres", "Abs", "Half", "Leave", "Hours", "Att %", "Cal Days")
        headers.forEachIndexed { i, h -> canvas.drawText(h, cols[i], y, thPaint) }
        y += 8f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 16f

        if (summaries.isEmpty()) {
            canvas.drawText("No monthly attendance records available for $monthKey.", margin, y, tdPaint)
        } else {
            summaries.take(22).forEach { s ->
                canvas.drawText(s.employeeCode.take(10), cols[0], y, tdPaint)
                canvas.drawText(s.employeeName.take(17), cols[1], y, tdPaint)
                canvas.drawText(s.contractorName.take(16), cols[2], y, tdPaint)
                canvas.drawText(s.workingDays.toString(), cols[3], y, tdPaint)
                canvas.drawText(s.presentDays.toString(), cols[4], y, tdPaint)
                canvas.drawText(s.absentDays.toString(), cols[5], y, tdPaint)
                canvas.drawText(s.halfDays.toString(), cols[6], y, tdPaint)
                canvas.drawText((s.paidLeaveDays + s.unpaidLeaveDays).toString(), cols[7], y, tdPaint)
                canvas.drawText(ShiftCalculator.formatDuration(s.totalWorkingMinutes), cols[8], y, tdPaint)
                canvas.drawText("%.1f%%".format(s.attendancePercent), cols[9], y, tdPaint)
                canvas.drawText(s.calendarDays.toString(), cols[10], y, tdPaint)
                y += 19f
                canvas.drawLine(margin, y - 12f, pageWidth - margin, y - 12f, linePaint)
            }
        }

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        shareFile(context, file, "application/pdf", "Share Monthly Attendance PDF")
        return file
    }

    fun exportBackupJsonAndShare(context: Context, jsonContent: String): File {
        val file = File(reportsDir(context), "PSS_Workforce_Backup_${ShiftCalculator.todayKey()}.json")
        file.writeText(jsonContent, Charsets.UTF_8)
        shareFile(context, file, "application/json", "Save / Share PSS Backup")
        return file
    }
}
