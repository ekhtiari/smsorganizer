package com.ekhtiari.smsorganizer.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ekhtiari.smsorganizer.R
import java.util.Calendar

@Composable
fun ScheduleDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val context = LocalContext.current

    fun todayOrTomorrowAt(hour: Int, minute: Int, forceTomorrow: Boolean): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (forceTomorrow) add(Calendar.DAY_OF_MONTH, 1)
        }
        if (!forceTomorrow && cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ScheduleOption(stringResource(R.string.in_one_hour)) {
                    onConfirm(System.currentTimeMillis() + 60 * 60 * 1000L)
                }
                ScheduleOption(stringResource(R.string.this_evening)) {
                    onConfirm(todayOrTomorrowAt(20, 0, forceTomorrow = false))
                }
                ScheduleOption(stringResource(R.string.tomorrow_morning)) {
                    onConfirm(todayOrTomorrowAt(9, 0, forceTomorrow = true))
                }
                ScheduleOption(stringResource(R.string.pick_date_time)) {
                    val now = Calendar.getInstance()
                    val dateDialog = DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            val picked = Calendar.getInstance().apply {
                                set(Calendar.YEAR, year)
                                set(Calendar.MONTH, month)
                                set(Calendar.DAY_OF_MONTH, day)
                            }
                            TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    picked.set(Calendar.HOUR_OF_DAY, hour)
                                    picked.set(Calendar.MINUTE, minute)
                                    picked.set(Calendar.SECOND, 0)
                                    picked.set(Calendar.MILLISECOND, 0)
                                    val time = picked.timeInMillis
                                    if (time > System.currentTimeMillis()) {
                                        onConfirm(time)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            R.string.pick_future_time,
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                now.get(Calendar.HOUR_OF_DAY),
                                now.get(Calendar.MINUTE),
                                true,
                            ).show()
                        },
                        now.get(Calendar.YEAR),
                        now.get(Calendar.MONTH),
                        now.get(Calendar.DAY_OF_MONTH),
                    )
                    dateDialog.datePicker.minDate = System.currentTimeMillis() - 1_000L
                    dateDialog.show()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ScheduleOption(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = text, modifier = Modifier.fillMaxWidth())
    }
}
