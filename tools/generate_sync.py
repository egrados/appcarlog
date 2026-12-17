#!/usr/bin/env python3
"""
Genera el código repetitivo de sincronización a partir de una definición única de las tablas:

  - app/app/src/main/java/com/egrados/carlog/data/local/dao/SyncDaos.kt   (consultas de Room)
  - app/app/src/main/java/com/egrados/carlog/data/sync/SyncJson.kt        (entidad <-> JSON de Supabase)
  - app/app/src/main/java/com/egrados/carlog/data/sync/SyncTables.kt      (registro de tablas en orden)

Uso (desde la raíz del repositorio):  python tools/generate_sync.py

Si cambia una entidad de Room o una tabla de Supabase, se actualiza TABLES y se vuelve a ejecutar.
Si una columna de TABLES no coincide con la entidad, el proyecto no compila: es intencional.

Tipos de campo: string, int, long, double, bool, date, instant, enum:<Nombre>.
Un campo con columna SQL None es "solo local": no se envía a Supabase y, al descargar, se
conserva el valor que ya tenía la fila local.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
KOTLIN = ROOT / "app" / "app" / "src" / "main" / "java" / "com" / "egrados" / "carlog"

ENTITY_PKG = "com.egrados.carlog.data.local.entity"
MODEL_PKG = "com.egrados.carlog.domain.model"

# (campo Kotlin, columna SQL o None si es solo local, tipo, ¿acepta null?)
S, I, L, D, B, DT, IN = "string", "int", "long", "double", "bool", "date", "instant"


def enum(name):
    return f"enum:{name}"


# El orden es el de envío y descarga: primero los "padres", luego los dependientes.
TABLES = [
    dict(table="user_settings", entity="UserSettingsEntity", fields=[
        ("workspaceName", "workspace_name", S, False),
        ("alertKmType", "alert_km_type", enum("KmAlertType"), False),
        ("alertKmValue", "alert_km_value", I, False),
        ("alertDaysBefore", "alert_days_before", I, False),
        ("pendingRepeatDays", "pending_repeat_days", I, False),
        ("kmReminderEveryDays", "km_reminder_every_days", I, False),
        ("kmReminderHour", "km_reminder_hour", I, False),
        ("notificationsEnabled", "notifications_enabled", B, False),
    ]),
    dict(table="vehicles", entity="VehicleEntity", fields=[
        ("plate", "plate", S, False),
        ("brand", "brand", S, False),
        ("model", "model", S, False),
        ("year", "year", I, True),
        ("fuelType", "fuel_type", enum("FuelType"), False),
        ("status", "status", enum("VehicleStatus"), False),
        ("soldAt", "sold_at", DT, True),
        ("notes", "notes", S, True),
        ("photoLocalPath", None, S, True),
        ("photoStoragePath", "photo_storage_path", S, True),
    ]),
    dict(table="activities", entity="ActivityEntity", fields=[
        ("name", "name", S, False),
        ("description", "description", S, True),
        ("isActive", "is_active", B, False),
        ("defaultIntervalKm", "default_interval_km", I, True),
        ("defaultIntervalTime", "default_interval_time", I, True),
        ("defaultIntervalUnit", "default_interval_unit", enum("IntervalUnit"), True),
        ("defaultRule", "default_rule", enum("IntervalRule"), True),
    ]),
    dict(table="services", entity="ServiceEntity", fields=[
        ("name", "name", S, False),
        ("description", "description", S, True),
        ("type", "type", enum("MaintenanceType"), False),
        ("isActive", "is_active", B, False),
    ]),
    dict(table="parts", entity="PartEntity", fields=[
        ("name", "name", S, False),
        ("code", "code", S, True),
        ("brand", "brand", S, True),
        ("description", "description", S, True),
        ("isActive", "is_active", B, False),
    ]),
    dict(table="document_types", entity="DocumentTypeEntity", fields=[
        ("name", "name", S, False),
        ("hasExpiry", "has_expiry", B, False),
        ("alertDays", "alert_days", S, False),
        ("isActive", "is_active", B, False),
    ]),
    dict(table="service_activities", entity="ServiceActivityEntity", fields=[
        ("serviceId", "service_id", S, False),
        ("activityId", "activity_id", S, False),
        ("sortOrder", "sort_order", I, False),
    ]),
    dict(table="vehicle_plan_items", entity="VehiclePlanItemEntity", fields=[
        ("vehicleId", "vehicle_id", S, False),
        ("activityId", "activity_id", S, False),
        ("intervalKm", "interval_km", I, True),
        ("intervalTime", "interval_time", I, True),
        ("intervalUnit", "interval_unit", enum("IntervalUnit"), True),
        ("rule", "rule", enum("IntervalRule"), True),
        ("alertKmType", "alert_km_type", enum("KmAlertType"), True),
        ("alertKmValue", "alert_km_value", I, True),
        ("alertDaysBefore", "alert_days_before", I, True),
        ("isActive", "is_active", B, False),
        ("baselineKm", "baseline_km", I, True),
        ("baselineDate", "baseline_date", DT, True),
    ]),
    dict(table="maintenances", entity="MaintenanceEntity", fields=[
        ("vehicleId", "vehicle_id", S, False),
        ("type", "type", enum("MaintenanceType"), False),
        ("serviceId", "service_id", S, True),
        ("date", "date", DT, False),
        ("km", "km", I, False),
        ("description", "description", S, True),
        ("reason", "reason", S, True),
        ("workDone", "work_done", S, True),
        ("placeName", "place_name", S, True),
        ("district", "district", S, True),
        ("laborCostCents", "labor_cost_cents", L, False),
        ("partsCostCents", "parts_cost_cents", L, False),
        ("otherCostCents", "other_cost_cents", L, False),
    ]),
    dict(table="vehicle_mileage", entity="MileageReadingEntity", fields=[
        ("vehicleId", "vehicle_id", S, False),
        ("km", "km", I, False),
        ("readingDate", "reading_date", DT, False),
        ("recordedAt", "recorded_at", IN, False),
        ("source", "source", enum("MileageSource"), False),
        ("maintenanceId", "maintenance_id", S, True),
    ]),
    dict(table="maintenance_activities", entity="MaintenanceActivityEntity", fields=[
        ("maintenanceId", "maintenance_id", S, False),
        ("activityId", "activity_id", S, False),
    ]),
    dict(table="maintenance_parts", entity="MaintenancePartEntity", fields=[
        ("maintenanceId", "maintenance_id", S, False),
        ("partId", "part_id", S, False),
        ("quantity", "quantity", D, True),
        ("unitPriceCents", "unit_price_cents", L, True),
        ("brandUsed", "brand_used", S, True),
        ("notes", "notes", S, True),
    ]),
    dict(table="maintenance_files", entity="MaintenanceFileEntity", fields=[
        ("maintenanceId", "maintenance_id", S, False),
        ("kind", "kind", enum("FileKind"), False),
        ("mimeType", "mime_type", S, False),
        ("sizeBytes", "size_bytes", L, False),
        ("localPath", None, S, True),
        ("storagePath", "storage_path", S, True),
    ]),
    dict(table="vehicle_documents", entity="VehicleDocumentEntity", fields=[
        ("vehicleId", "vehicle_id", S, False),
        ("documentTypeId", "document_type_id", S, False),
        ("number", "number", S, True),
        ("issueDate", "issue_date", DT, True),
        ("expiryDate", "expiry_date", DT, True),
        ("notes", "notes", S, True),
        ("replacedById", "replaced_by_id", S, True),
    ]),
    dict(table="vehicle_document_files", entity="VehicleDocumentFileEntity", fields=[
        ("documentId", "document_id", S, False),
        ("kind", "kind", enum("FileKind"), False),
        ("mimeType", "mime_type", S, False),
        ("sizeBytes", "size_bytes", L, False),
        ("localPath", None, S, True),
        ("storagePath", "storage_path", S, True),
        ("qrContent", "qr_content", S, True),
    ]),
]

HEADER = "// GENERADO por tools/generate_sync.py — NO EDITAR A MANO. Ver el script para regenerarlo.\n"


def base(entity):
    return entity[: -len("Entity")]


def lower_first(s):
    return s[0].lower() + s[1:]


def dao_name(t):
    return base(t["entity"]) + "SyncDao"


def dao_accessor(t):
    return lower_first(dao_name(t))


def enums_used():
    names = set()
    for t in TABLES:
        for _, _, ty, _ in t["fields"]:
            if ty.startswith("enum:"):
                names.add(ty.split(":", 1)[1])
    return sorted(names)


# --------------------------------------------------------------------------- DAOs
def gen_daos():
    out = [HEADER, "package com.egrados.carlog.data.local.dao\n"]
    out.append("import androidx.room.Dao")
    out.append("import androidx.room.Query")
    out.append("import androidx.room.Transaction")
    out.append("import androidx.room.Upsert")
    out.append("import com.egrados.carlog.data.local.entity.SyncState")
    for t in TABLES:
        out.append(f"import {ENTITY_PKG}.{t['entity']}")
    out.append("import java.time.Instant")
    out.append("import kotlinx.coroutines.flow.Flow\n")
    for t in TABLES:
        tbl, ent, name = t["table"], t["entity"], dao_name(t)
        out.append(f"""@Dao
abstract class {name} : SyncDao<{ent}> {{

    @Query("SELECT * FROM {tbl} WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<{ent}>

    @Query("UPDATE {tbl} SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE {tbl} SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE {tbl} SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE {tbl} SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE {tbl} SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM {tbl} WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM {tbl} WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<{ent}>

    @Upsert
    abstract override suspend fun upsertAll(items: List<{ent}>)

    @Query("SELECT COUNT(*) FROM {tbl} WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<{ent}> {{
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map {{ it.id }})
        return rows
    }}
}}
""")
    return "\n".join(out)


# --------------------------------------------------------------------------- JSON
def json_put(field, sql, ty, nullable):
    q = "?" if nullable else ""
    if ty in (S, I, L, D, B):
        return f'    put("{sql}", {field})'
    if ty in (DT, IN):
        return f'    put("{sql}", {field}{q}.toString())'
    if ty.startswith("enum:"):
        return f'    put("{sql}", {field}{q}.name)'
    raise ValueError(ty)


def json_get(field, sql, ty, nullable):
    n = "OrNull" if nullable else ""
    if ty == S:
        return f'string{n}("{sql}")'
    if ty == I:
        return f'int{n}("{sql}")'
    if ty == L:
        return f'long{n}("{sql}")'
    if ty == D:
        return f'double{n}("{sql}")'
    if ty == B:
        return f'bool("{sql}")'
    if ty == DT:
        return f'date{n}("{sql}")'
    if ty == IN:
        return f'instant{n}("{sql}")'
    if ty.startswith("enum:"):
        return f'enumValue{n}("{sql}")'
    raise ValueError(ty)


def gen_json():
    out = [HEADER, "package com.egrados.carlog.data.sync\n"]
    out.append("import com.egrados.carlog.data.local.entity.SyncState")
    for t in TABLES:
        out.append(f"import {ENTITY_PKG}.{t['entity']}")
    out.append("import kotlinx.serialization.json.JsonObject")
    out.append("import kotlinx.serialization.json.buildJsonObject")
    out.append("import kotlinx.serialization.json.put\n")
    out.append(
        "// Conversión entre las entidades de Room y las filas JSON de Supabase (nombres de columna en snake_case).\n"
        "// Al enviar no se incluye updated_at (lo fija el servidor). Al recibir, la fila queda SYNCED.\n"
    )
    for t in TABLES:
        ent = t["entity"]
        out.append(f"internal fun {ent}.toJson(): JsonObject = buildJsonObject {{")
        out.append('    put("id", id)')
        out.append('    put("user_id", userId)')
        out.append('    put("created_at", createdAt.toString())')
        out.append('    put("deleted_at", deletedAt?.toString())')
        for field, sql, ty, nullable in t["fields"]:
            if sql is None:
                continue
            out.append(json_put(field, sql, ty, nullable))
        out.append("}\n")
        out.append(f"internal fun JsonObject.to{ent}(existing: {ent}?): {ent} = {ent}(")
        out.append('    id = string("id"),')
        out.append('    userId = string("user_id"),')
        for field, sql, ty, nullable in t["fields"]:
            if sql is None:
                out.append(f"    {field} = existing?.{field},")
            else:
                out.append(f"    {field} = {json_get(field, sql, ty, nullable)},")
        out.append('    createdAt = instant("created_at"),')
        out.append('    updatedAt = instant("updated_at"),')
        out.append('    deletedAt = instantOrNull("deleted_at"),')
        out.append("    syncState = SyncState.SYNCED,")
        out.append(")\n")
    return "\n".join(out)


# --------------------------------------------------------------------------- Tablas
def gen_tables():
    out = [HEADER, "package com.egrados.carlog.data.sync\n"]
    out.append("import com.egrados.carlog.data.local.CarLogDatabase")
    for t in TABLES:
        out.append(f"import {ENTITY_PKG}.{t['entity']}")
    out.append("import kotlinx.serialization.json.JsonObject\n")
    out.append("/** Tablas sincronizables, en el orden de envío y descarga: primero los padres, luego los dependientes. */")
    out.append("internal fun CarLogDatabase.syncTables(): List<SyncTable> = listOf(")
    for t in TABLES:
        ent = t["entity"]
        out.append(
            f'    EntitySyncTable("{t["table"]}", {dao_accessor(t)}(), {ent}::toJson, JsonObject::to{ent}),'
        )
    out.append(")\n")
    return "\n".join(out)


def main():
    files = {
        KOTLIN / "data" / "local" / "dao" / "SyncDaos.kt": gen_daos(),
        KOTLIN / "data" / "sync" / "SyncJson.kt": gen_json(),
        KOTLIN / "data" / "sync" / "SyncTables.kt": gen_tables(),
    }
    for path, content in files.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8", newline="\n")
        print("generado:", path.relative_to(ROOT))
    print("\nAccesores que debe declarar CarLogDatabase:")
    for t in TABLES:
        print(f"    abstract fun {dao_accessor(t)}(): {dao_name(t)}")


if __name__ == "__main__":
    main()
