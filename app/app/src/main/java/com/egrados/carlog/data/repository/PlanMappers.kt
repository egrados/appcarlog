package com.egrados.carlog.data.repository

import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.VehiclePlanItemEntity
import com.egrados.carlog.domain.model.Activity
import com.egrados.carlog.domain.model.KmAlert
import com.egrados.carlog.domain.model.KmAlertType
import com.egrados.carlog.domain.model.PlanItemConfig
import com.egrados.carlog.domain.model.TimeInterval

internal fun ActivityEntity.toDomain() = Activity(
    id = id,
    name = name,
    description = description,
    isActive = isActive,
    defaultIntervalKm = defaultIntervalKm,
    defaultInterval = if (defaultIntervalTime != null && defaultIntervalUnit != null) {
        TimeInterval(defaultIntervalTime, defaultIntervalUnit)
    } else {
        null
    },
    defaultRule = defaultRule,
)

internal fun VehiclePlanItemEntity.toConfig() = PlanItemConfig(
    intervalKm = intervalKm,
    interval = if (intervalTime != null && intervalUnit != null) TimeInterval(intervalTime, intervalUnit) else null,
    rule = rule,
    alertKm = if (alertKmType != null && alertKmValue != null) {
        when (alertKmType) {
            KmAlertType.REMAINING -> KmAlert.Remaining(alertKmValue)
            KmAlertType.PERCENT -> KmAlert.Percent(alertKmValue)
        }
    } else {
        null
    },
    alertDaysBefore = alertDaysBefore,
    baselineKm = baselineKm,
    baselineDate = baselineDate,
    isActive = isActive,
)

/** Copia la configuración editable sobre la entidad (sin tocar identificadores ni sincronización). */
internal fun VehiclePlanItemEntity.withConfig(config: PlanItemConfig) = copy(
    intervalKm = config.intervalKm,
    intervalTime = config.interval?.value,
    intervalUnit = config.interval?.unit,
    rule = config.rule,
    alertKmType = when (config.alertKm) {
        is KmAlert.Remaining -> KmAlertType.REMAINING
        is KmAlert.Percent -> KmAlertType.PERCENT
        null -> null
    },
    alertKmValue = when (val alert = config.alertKm) {
        is KmAlert.Remaining -> alert.km
        is KmAlert.Percent -> alert.percent
        null -> null
    },
    alertDaysBefore = config.alertDaysBefore,
    baselineKm = config.baselineKm,
    baselineDate = config.baselineDate,
    isActive = config.isActive,
)
