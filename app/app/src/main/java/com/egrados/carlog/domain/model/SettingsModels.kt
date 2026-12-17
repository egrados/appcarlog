package com.egrados.carlog.domain.model

/** Configuración del usuario (secciones 16, 17 y 19), ya resuelta para mostrarla y editarla. */
data class UserSettings(
    val workspaceName: String,
    val alertKmType: KmAlertType,
    val alertKmValue: Int,
    val alertDaysBefore: Int,
    val pendingRepeatDays: Int,
    val kmReminderEveryDays: Int,
    val kmReminderHour: Int,
    val notificationsEnabled: Boolean,
)
