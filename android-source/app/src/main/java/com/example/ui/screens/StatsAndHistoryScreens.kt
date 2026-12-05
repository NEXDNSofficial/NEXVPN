package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.storage.AggregateTrafficStats
import com.example.core.storage.ConnectionRecordEntity
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.NexNeonPurple
import com.example.ui.theme.NexSecondaryText
import com.example.ui.theme.NexSuccess
import com.example.ui.theme.NexViolet
import com.example.ui.theme.NexWhite
import com.example.ui.theme.nexString

@Composable
fun StatisticsScreen(
  aggregateStats: AggregateTrafficStats,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
      Text(
        text = nexString(R.string.stats_title),
        style = MaterialTheme.typography.headlineMedium,
        color = NexWhite,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = nexString(R.string.stats_real_only_note),
        style = MaterialTheme.typography.bodyMedium,
        color = NexSecondaryText,
      )
      Spacer(modifier = Modifier.height(16.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        LiquidGlassCard(
          glowAccent = NexSuccess,
          modifier = Modifier.weight(1f).testTag("stats_download_card"),
        ) {
          Icon(imageVector = Icons.Rounded.ArrowDownward, contentDescription = null, tint = NexSuccess)
          Spacer(modifier = Modifier.height(8.dp))
          Text(text = nexString(R.string.stats_total_download), style = MaterialTheme.typography.bodyMedium, color = NexSecondaryText)
          Text(
            text = formatBytes(aggregateStats.totalDownloadedBytes),
            style = MaterialTheme.typography.titleLarge,
            color = NexWhite,
            fontWeight = FontWeight.Bold,
          )
        }
        LiquidGlassCard(
          glowAccent = NexViolet,
          modifier = Modifier.weight(1f).testTag("stats_upload_card"),
        ) {
          Icon(imageVector = Icons.Rounded.ArrowUpward, contentDescription = null, tint = NexViolet)
          Spacer(modifier = Modifier.height(8.dp))
          Text(text = nexString(R.string.stats_total_upload), style = MaterialTheme.typography.bodyMedium, color = NexSecondaryText)
          Text(
            text = formatBytes(aggregateStats.totalUploadedBytes),
            style = MaterialTheme.typography.titleLarge,
            color = NexWhite,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        LiquidGlassCard(
          glowAccent = NexNeonPurple,
          modifier = Modifier.weight(1f).testTag("stats_duration_card"),
        ) {
          Icon(imageVector = Icons.Rounded.Timer, contentDescription = null, tint = NexNeonPurple)
          Spacer(modifier = Modifier.height(8.dp))
          Text(text = nexString(R.string.stats_total_duration), style = MaterialTheme.typography.bodyMedium, color = NexSecondaryText)
          Text(
            text = formatDurationSeconds(aggregateStats.totalDurationSeconds),
            style = MaterialTheme.typography.titleLarge,
            color = NexWhite,
            fontWeight = FontWeight.Bold,
          )
        }
        LiquidGlassCard(
          glowAccent = NexViolet,
          modifier = Modifier.weight(1f).testTag("stats_sessions_card"),
        ) {
          Icon(imageVector = Icons.Rounded.QueryStats, contentDescription = null, tint = NexViolet)
          Spacer(modifier = Modifier.height(8.dp))
          Text(text = nexString(R.string.stats_session_count), style = MaterialTheme.typography.bodyMedium, color = NexSecondaryText)
          Text(
            text = aggregateStats.sessionCount.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = NexWhite,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      if (aggregateStats.sessionCount == 0) {
        Spacer(modifier = Modifier.height(16.dp))
        LiquidGlassCard(modifier = Modifier.fillMaxWidth().testTag("stats_empty_card")) {
          Text(
            text = nexString(R.string.stats_empty_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = NexSecondaryText,
          )
        }
      }

      Spacer(modifier = Modifier.height(104.dp))
    }
  }
}

@Composable
fun ConnectionHistoryScreen(
  history: List<ConnectionRecordEntity>,
  onClearHistory: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .padding(horizontal = 20.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxSize()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = nexString(R.string.history_title),
          style = MaterialTheme.typography.headlineMedium,
          color = NexWhite,
          fontWeight = FontWeight.Bold,
        )
        if (history.isNotEmpty()) {
          IconButton(
            onClick = onClearHistory,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("history_clear_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = nexString(R.string.history_clear),
              tint = NexViolet,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (history.isEmpty()) {
        LiquidGlassCard(
          modifier = Modifier.fillMaxWidth().testTag("history_empty_card"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
              imageVector = Icons.Rounded.History,
              contentDescription = null,
              tint = NexViolet,
              modifier = Modifier.size(44.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = nexString(R.string.history_empty),
              style = MaterialTheme.typography.bodyLarge,
              color = NexSecondaryText,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("history_list"),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(history, key = { it.id }) { record ->
            LiquidGlassCard(modifier = Modifier.fillMaxWidth().testTag("history_item_${record.id}")) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = record.serverLabel,
                  style = MaterialTheme.typography.titleMedium,
                  color = NexWhite,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = record.planTierName,
                  style = MaterialTheme.typography.labelSmall,
                  color = NexViolet,
                )
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = formatTimestamp(record.startedAtEpochMs),
                style = MaterialTheme.typography.bodyMedium,
                color = NexSecondaryText,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text =
                  "${nexString(R.string.history_duration_label)}: ${formatDurationSeconds(record.durationSeconds)} • " +
                    "${nexString(R.string.history_traffic_label)}: ↓ ${formatBytes(record.downloadedBytes)} / ↑ ${formatBytes(record.uploadedBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = NexWhite,
              )
            }
          }
          item { Spacer(modifier = Modifier.height(100.dp)) }
        }
      }
    }
  }
}
