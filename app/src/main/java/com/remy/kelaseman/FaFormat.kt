package com.remy.kelaseman

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** عددهای لاتین را فارسی می‌کند: 12 -> ۱۲ */
fun String.toFaDigitsShared(): String =
    map { ch -> if (ch in '0'..'9') ('۰' + (ch - '0')) else ch }.joinToString("")

/** تاریخ + ساعت به شکل «۱۴۰۳/۰۹/۱۸ • ۱۸:۰۰» — همان سبک فرمت تاریخ خانه. */
fun formatFaDateTime(millis: Long): String =
    SimpleDateFormat("yyyy/MM/dd • HH:mm", Locale.US).format(Date(millis)).toFaDigitsShared()

/** فقط تاریخ: «۱۴۰۳/۰۹/۱۸». */
fun formatFaDate(millis: Long): String =
    SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(millis)).toFaDigitsShared()

/** فقط ساعت: «۱۸:۰۰». */
fun formatFaTime(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date(millis)).toFaDigitsShared()

/** ترکیب یک روز (میلی‌ثانیه) با ساعت و دقیقه — برای DatePicker + TimePicker. */
fun combineDateTime(dateMillis: Long, hour: Int, minute: Int): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = dateMillis
    cal.set(Calendar.HOUR_OF_DAY, hour)
    cal.set(Calendar.MINUTE, minute)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

/** فردا ساعت ۱۸:۰۰ — مقدار پیش‌فرض زمان‌بندی کلاس. */
fun defaultScheduleTime(): Long {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, 1)
    cal.set(Calendar.HOUR_OF_DAY, 18)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}
