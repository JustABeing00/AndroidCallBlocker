package com.yash.caller.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yash.caller.R
import com.yash.caller.ui.CallerUiState
import com.yash.caller.ui.components.BlockedCallRow
import com.yash.caller.ui.components.EmptyState
import com.yash.caller.ui.components.TopBar
import com.yash.caller.ui.format.DayLabel
import com.yash.caller.ui.format.formatTime
import com.yash.caller.ui.format.groupBlockedCallsByDay
import com.yash.caller.ui.theme.CallerColors

/** Chronological list of calls Caller actually blocked, grouped by day. */
@Composable
fun BlockedCallsScreen(ui: CallerUiState, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CallerColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        TopBar(
            title = stringResource(R.string.activity_title),
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 24.dp),
        )

        if (ui.blockedCalls.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = stringResource(R.string.empty_title),
                    body = stringResource(R.string.empty_body),
                    centered = true,
                    modifier = Modifier.padding(bottom = 72.dp),
                )
            }
        } else {
            val groups = remember(ui.blockedCalls) { groupBlockedCallsByDay(ui.blockedCalls) }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 2.dp, bottom = 32.dp),
            ) {
                groups.forEach { day ->
                    item(key = "day-${day.date}") {
                        DayHeader(day.label)
                    }
                    itemsIndexed(day.calls, key = { _, call -> call.id }) { index, call ->
                        BlockedCallRow(call = call, timeText = formatTime(call.timestamp))
                        if (index < day.calls.lastIndex) {
                            HorizontalDivider(color = CallerColors.Border)
                        }
                    }
                }
                item(key = "footer") {
                    Text(
                        text = stringResource(R.string.activity_footer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 28.dp),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = CallerColors.TextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun DayHeader(label: DayLabel) {
    val text = when (label) {
        DayLabel.Today -> stringResource(R.string.date_today)
        DayLabel.Yesterday -> stringResource(R.string.date_yesterday)
        is DayLabel.Date -> label.text
    }
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp, bottom = 2.dp),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp,
        color = CallerColors.TextSecondary,
    )
}
