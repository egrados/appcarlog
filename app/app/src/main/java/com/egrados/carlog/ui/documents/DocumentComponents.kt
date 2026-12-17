package com.egrados.carlog.ui.documents

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.GlobalDocumentRecord
import com.egrados.carlog.domain.model.VehicleDocument
import com.egrados.carlog.ui.plan.StatusColors
import com.egrados.carlog.ui.plan.StatusDot
import com.egrados.carlog.util.Formatters

/** Fila de un documento en el resumen del vehículo (sección 18). */
@Composable
fun DocumentListRow(document: VehicleDocument, modifier: Modifier = Modifier) {
    DocumentListRow(
        title = documentTitle(document.documentTypeName, document.number),
        subtitle = document.expiryDate?.let { Formatters.date(it) },
        status = document.due.status,
        isSynced = document.isSynced,
        modifier = modifier,
    )
}

/** Fila del historial global (sección 21): incluye el vehículo, ya que abarca todos. */
@Composable
fun DocumentListRow(document: GlobalDocumentRecord, modifier: Modifier = Modifier) {
    val subtitle = buildString {
        append(document.vehicleName)
        document.expiryDate?.let { append(" · ").append(Formatters.date(it)) }
    }
    DocumentListRow(
        title = documentTitle(document.documentTypeName, document.number),
        subtitle = subtitle,
        status = document.due.status,
        isSynced = document.isSynced,
        isHistorical = document.isHistorical,
        modifier = modifier,
    )
}

@Composable
private fun DocumentListRow(
    title: String,
    subtitle: String?,
    status: DueStatus,
    isSynced: Boolean,
    isHistorical: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            val caption = if (isHistorical) "${stringResource(R.string.document_historical_badge)} · ${subtitle.orEmpty()}" else subtitle
            if (!caption.isNullOrBlank()) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!isHistorical) {
            StatusDot(color = StatusColors.of(status))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(documentStatusLabel(status), style = MaterialTheme.typography.bodyMedium)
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
