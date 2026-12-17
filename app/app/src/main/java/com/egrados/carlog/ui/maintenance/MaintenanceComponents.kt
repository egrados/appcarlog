package com.egrados.carlog.ui.maintenance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.egrados.carlog.R
import com.egrados.carlog.domain.model.GlobalMaintenanceRecord
import com.egrados.carlog.domain.model.MaintenanceRecord
import com.egrados.carlog.util.Formatters

/** Fila de un mantenimiento en una lista (vista previa en el vehículo o historial completo, sección 14). */
@Composable
fun MaintenanceListRow(record: MaintenanceRecord, modifier: Modifier = Modifier) {
    MaintenanceListRow(
        title = maintenanceTitle(record.type, record.serviceName, record.reason),
        subtitle = "${Formatters.date(record.date)} · ${Formatters.km(record.km)}",
        totalCents = record.cost.totalCents,
        isSynced = record.isSynced,
        modifier = modifier,
    )
}

/** Fila del historial global (sección 21): incluye el vehículo, ya que abarca todos. */
@Composable
fun MaintenanceListRow(record: GlobalMaintenanceRecord, modifier: Modifier = Modifier) {
    MaintenanceListRow(
        title = maintenanceTitle(record.type, record.serviceName, record.reason),
        subtitle = "${record.vehicleName} · ${Formatters.date(record.date)} · ${Formatters.km(record.km)}",
        totalCents = record.cost.totalCents,
        isSynced = record.isSynced,
        modifier = modifier,
    )
}

@Composable
private fun MaintenanceListRow(
    title: String,
    subtitle: String,
    totalCents: Long,
    isSynced: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(Formatters.money(totalCents), style = MaterialTheme.typography.bodyMedium)
        if (!isSynced) {
            Icon(
                Icons.Outlined.CloudQueue,
                contentDescription = stringResource(R.string.sync_item_pending),
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(16.dp).padding(start = 6.dp),
            )
        }
    }
}
