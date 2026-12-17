package com.egrados.carlog.ui.vehicles

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.egrados.carlog.R
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.MileageSource
import com.egrados.carlog.domain.model.VehicleField

@get:StringRes
val FuelType.labelRes: Int
    get() = when (this) {
        FuelType.GASOLINE -> R.string.fuel_gasoline
        FuelType.DIESEL -> R.string.fuel_diesel
        FuelType.LPG -> R.string.fuel_lpg
        FuelType.CNG -> R.string.fuel_cng
        FuelType.HYBRID -> R.string.fuel_hybrid
        FuelType.ELECTRIC -> R.string.fuel_electric
    }

@get:StringRes
val MileageSource.labelRes: Int
    get() = when (this) {
        MileageSource.MANUAL -> R.string.km_source_manual
        MileageSource.MAINTENANCE -> R.string.km_source_maintenance
        MileageSource.INITIAL -> R.string.km_source_initial
    }

/** Texto de un error de validación del formulario de vehículos. */
@Composable
fun fieldErrorText(field: VehicleField, error: FieldError): String = when {
    field == VehicleField.PLATE && error == FieldError.DUPLICATE -> stringResource(R.string.error_duplicate_plate)
    field == VehicleField.PLATE && error == FieldError.INVALID -> stringResource(R.string.error_plate_format)
    error == FieldError.REQUIRED -> stringResource(R.string.error_required)
    error == FieldError.TOO_LONG -> stringResource(R.string.error_too_long)
    error == FieldError.OUT_OF_RANGE -> stringResource(R.string.error_out_of_range)
    else -> stringResource(R.string.error_invalid)
}
