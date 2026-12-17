package com.egrados.carlog.ui.maintenance

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.egrados.carlog.R
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.MaintenanceField
import com.egrados.carlog.domain.model.MaintenanceType

@get:StringRes
val MaintenanceType.labelRes: Int
    get() = when (this) {
        MaintenanceType.PREVENTIVE -> R.string.maintenance_type_preventive
        MaintenanceType.CORRECTIVE -> R.string.maintenance_type_corrective
    }

/** Texto de un error de validación del formulario de mantenimiento. */
@Composable
fun maintenanceErrorText(field: MaintenanceField, error: FieldError): String = when {
    field == MaintenanceField.DATE && error == FieldError.OUT_OF_RANGE -> stringResource(R.string.maintenance_error_date_future)
    error == FieldError.REQUIRED -> stringResource(R.string.error_required)
    error == FieldError.OUT_OF_RANGE -> stringResource(R.string.error_out_of_range)
    else -> stringResource(R.string.error_invalid)
}

/** Título de un mantenimiento: el servicio si hubo, si no el motivo, si no el tipo. */
@Composable
fun maintenanceTitle(type: MaintenanceType, serviceName: String?, reason: String?): String =
    serviceName ?: reason ?: stringResource(type.labelRes)
