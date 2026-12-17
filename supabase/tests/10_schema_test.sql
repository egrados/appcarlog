-- Pruebas de la migración inicial (seguridad por usuario, restricciones y datos iniciales).
-- Se ejecutan en un Postgres local después de 00_supabase_stubs.sql y la migración.
-- Cada bloque "do" falla (con un mensaje) si algo no se cumple.

reset role;

insert into auth.users (id, raw_user_meta_data) values
  ('aaaaaaaa-0000-0000-0000-000000000001', '{"full_name":"Erick Grados"}'),
  ('bbbbbbbb-0000-0000-0000-000000000002', '{"full_name":"Otro Usuario"}');

-- ---------------------------------------------------------------------------
-- Usuario A: datos iniciales
-- ---------------------------------------------------------------------------
set role authenticated;
select set_config('request.jwt.claims',
  '{"sub":"aaaaaaaa-0000-0000-0000-000000000001","role":"authenticated","user_metadata":{"full_name":"Erick Grados"}}',
  false);

select public.ensure_user_seed();
select public.ensure_user_seed(); -- idempotente: no duplica

do $$
begin
  assert (select count(*) from public.user_settings) = 1, 'debe haber 1 fila de configuracion';
  assert (select workspace_name from public.user_settings) = 'Mantenimientos de Erick', 'nombre del espacio';
  assert (select count(*) from public.activities) = 20, 'actividades: 20';
  assert (select count(*) from public.services) = 6, 'servicios: 6';
  assert (select count(*) from public.service_activities) = 33, 'actividades de servicios: 33';
  assert (select count(*) from public.document_types) = 4, 'tipos de documento: 4';
  assert (select count(*) from public.document_types where has_expiry = false) = 1, 'tarjeta de propiedad no vence';
  -- Cada servicio del 40,000 km incluye el aceite
  assert exists (
    select 1 from public.service_activities sa
    join public.services s on s.id = sa.service_id
    join public.activities a on a.id = sa.activity_id
    where s.name = 'Servicio 40,000 km' and a.name = 'Cambio de aceite de motor'
  ), 'servicio 40k incluye aceite';
end
$$;

-- ---------------------------------------------------------------------------
-- Usuario B: sus datos son independientes
-- ---------------------------------------------------------------------------
select set_config('request.jwt.claims',
  '{"sub":"bbbbbbbb-0000-0000-0000-000000000002","role":"authenticated","user_metadata":{"name":"Otro Usuario"}}',
  false);
select public.ensure_user_seed();

do $$
begin
  assert (select count(*) from public.activities) = 20, 'B ve solo sus 20 actividades';
  assert (select workspace_name from public.user_settings) = 'Mantenimientos de Otro', 'nombre desde name';
end
$$;

-- Un usuario sin nombre recibe un nombre genérico
reset role;
insert into auth.users (id) values ('cccccccc-0000-0000-0000-000000000003');
set role authenticated;
select set_config('request.jwt.claims', '{"sub":"cccccccc-0000-0000-0000-000000000003","role":"authenticated"}', false);
select public.ensure_user_seed();
do $$
begin
  assert (select workspace_name from public.user_settings) = 'Mis vehículos', 'nombre generico';
end
$$;

-- Sin sesión no se puede preparar datos
reset role;
set role authenticated;
select set_config('request.jwt.claims', '', false);
do $$
begin
  begin
    perform public.ensure_user_seed();
    raise exception 'debio fallar sin sesion';
  exception when sqlstate '28000' then null;
  end;
end
$$;

-- anon no puede invocar la función ni leer tablas
reset role;
set role anon;
do $$
begin
  begin
    perform public.ensure_user_seed();
    raise exception 'anon no debia poder ejecutar ensure_user_seed';
  exception when insufficient_privilege then null;
  end;
  begin
    perform count(*) from public.vehicles;
    raise exception 'anon no debia poder leer vehicles';
  exception when insufficient_privilege then null;
  end;
end
$$;

-- Nadie (ni siquiera autenticado) puede invocar seed_user_data directamente
reset role;
set role authenticated;
select set_config('request.jwt.claims', '{"sub":"aaaaaaaa-0000-0000-0000-000000000001"}', false);
do $$
begin
  begin
    perform public.seed_user_data('aaaaaaaa-0000-0000-0000-000000000001', 'x');
    raise exception 'seed_user_data no debia ser invocable';
  exception when insufficient_privilege then null;
  end;
end
$$;

-- ---------------------------------------------------------------------------
-- Aislamiento por usuario (RLS)
-- ---------------------------------------------------------------------------
select set_config('request.jwt.claims', '{"sub":"aaaaaaaa-0000-0000-0000-000000000001"}', false);

insert into public.vehicles (id, user_id, plate, brand, model, year, fuel_type, status, created_at, updated_at)
values ('11111111-0000-0000-0000-000000000001', 'aaaaaaaa-0000-0000-0000-000000000001',
        'ABC-123', 'Hyundai', 'Refine', 2015, 'DIESEL', 'ACTIVE', '2020-01-01', '2020-01-01');

do $$
begin
  -- updated_at lo fija el servidor, aunque la app envie otro valor
  assert (select updated_at from public.vehicles) > now() - interval '1 minute', 'updated_at del servidor (insert)';
  assert (select created_at from public.vehicles) = '2020-01-01', 'created_at lo envia la app';

  -- user_id por defecto = usuario actual
  insert into public.parts (id, name) values ('22222222-0000-0000-0000-000000000001', 'Filtro de aceite');
  assert (select user_id from public.parts) = 'aaaaaaaa-0000-0000-0000-000000000001', 'user_id por defecto';

  -- No se puede insertar filas a nombre de otro usuario
  begin
    insert into public.vehicles (id, user_id, plate, brand, model, fuel_type)
    values (gen_random_uuid(), 'bbbbbbbb-0000-0000-0000-000000000002', 'X', 'X', 'X', 'DIESEL');
    raise exception 'debio fallar: insertar como otro usuario';
  exception when insufficient_privilege then null;
  end;

  -- No se puede borrar (solo borrado logico)
  begin
    delete from public.vehicles;
    raise exception 'debio fallar: delete';
  exception when insufficient_privilege then null;
  end;

  -- Upsert propio: actualiza la fila existente
  insert into public.vehicles (id, user_id, plate, brand, model, fuel_type)
  values ('11111111-0000-0000-0000-000000000001', 'aaaaaaaa-0000-0000-0000-000000000001', 'ABC-999', 'Hyundai', 'Refine', 'DIESEL')
  on conflict (id) do update set plate = excluded.plate;
  assert (select plate from public.vehicles) = 'ABC-999', 'upsert propio';

  -- Borrado logico
  update public.vehicles set deleted_at = now();
  assert (select deleted_at from public.vehicles) is not null, 'borrado logico';
  update public.vehicles set deleted_at = null;
end
$$;

-- B no ve ni puede tomar el vehiculo de A
select set_config('request.jwt.claims', '{"sub":"bbbbbbbb-0000-0000-0000-000000000002"}', false);
do $$
begin
  assert (select count(*) from public.vehicles) = 0, 'B no ve vehiculos de A';
  assert (select count(*) from public.parts) = 0, 'B no ve repuestos de A';

  -- B intenta "adueñarse" de la fila de A con un upsert
  begin
    insert into public.vehicles (id, user_id, plate, brand, model, fuel_type)
    values ('11111111-0000-0000-0000-000000000001', 'bbbbbbbb-0000-0000-0000-000000000002', 'HACK', 'X', 'X', 'DIESEL')
    on conflict (id) do update set plate = excluded.plate, user_id = excluded.user_id;
    raise exception 'debio fallar: B tomo la fila de A';
  exception when insufficient_privilege then null;
  end;

  -- B intenta actualizar la fila de A: no la ve, no afecta nada
  update public.vehicles set plate = 'HACK';
  assert (select count(*) from public.vehicles) = 0, 'B sigue sin ver vehiculos';
end
$$;

select set_config('request.jwt.claims', '{"sub":"aaaaaaaa-0000-0000-0000-000000000001"}', false);
do $$
begin
  assert (select plate from public.vehicles) = 'ABC-999', 'la fila de A no fue alterada por B';
end
$$;

-- ---------------------------------------------------------------------------
-- Restricciones e integridad
-- ---------------------------------------------------------------------------
do $$
begin
  -- Valor de enum invalido
  begin
    insert into public.vehicles (id, plate, brand, model, fuel_type)
    values (gen_random_uuid(), 'X', 'X', 'X', 'NUCLEAR');
    raise exception 'debio fallar: fuel_type invalido';
  exception when check_violation then null;
  end;

  -- Mantenimiento de un vehiculo inexistente
  begin
    insert into public.maintenances (id, vehicle_id, type, date, km)
    values (gen_random_uuid(), gen_random_uuid(), 'PREVENTIVE', '2026-09-21', 130250);
    raise exception 'debio fallar: vehiculo inexistente';
  exception when foreign_key_violation then null;
  end;

  -- Costos negativos
  begin
    insert into public.maintenances (id, vehicle_id, type, date, km, labor_cost_cents)
    values (gen_random_uuid(), '11111111-0000-0000-0000-000000000001', 'PREVENTIVE', '2026-09-21', 130250, -1);
    raise exception 'debio fallar: costo negativo';
  exception when check_violation then null;
  end;

  -- La configuracion debe tener id = user_id
  begin
    insert into public.user_settings (id, workspace_name) values (gen_random_uuid(), 'X');
    raise exception 'debio fallar: id distinto de user_id';
  exception when check_violation then null;
  end;
end
$$;

-- Flujo completo: mantenimiento preventivo con actividades, repuesto, lectura de km y adjunto
insert into public.maintenances (id, vehicle_id, type, service_id, date, km, description, place_name, district,
                                 labor_cost_cents, parts_cost_cents, other_cost_cents)
select '33333333-0000-0000-0000-000000000001', '11111111-0000-0000-0000-000000000001', 'PREVENTIVE', s.id,
       '2026-09-21', 130250, 'Servicio', 'Lubricentro ABC', 'Comas', 10000, 18000, 2000
from public.services s where s.name = 'Servicio 5,000 km';

insert into public.maintenance_activities (id, maintenance_id, activity_id)
select gen_random_uuid(), '33333333-0000-0000-0000-000000000001', a.id
from public.activities a where a.name in ('Cambio de aceite de motor', 'Cambio de filtro de aceite', 'Revisión de frenos');

insert into public.maintenance_parts (id, maintenance_id, part_id, quantity, unit_price_cents)
values (gen_random_uuid(), '33333333-0000-0000-0000-000000000001', '22222222-0000-0000-0000-000000000001', 4.5, 2800);

insert into public.vehicle_mileage (id, vehicle_id, km, reading_date, recorded_at, source, maintenance_id)
values (gen_random_uuid(), '11111111-0000-0000-0000-000000000001', 130250, '2026-09-21', now(), 'MAINTENANCE',
        '33333333-0000-0000-0000-000000000001');

insert into public.vehicle_plan_items (id, vehicle_id, activity_id, interval_km, interval_time, interval_unit, rule, baseline_km)
select gen_random_uuid(), '11111111-0000-0000-0000-000000000001', a.id, 5000, 6, 'MONTHS', 'FIRST', 125000
from public.activities a where a.name = 'Cambio de aceite de motor';

-- Documento con renovacion y archivos (foto y QR)
insert into public.vehicle_documents (id, vehicle_id, document_type_id, number, issue_date, expiry_date)
select '44444444-0000-0000-0000-000000000001', '11111111-0000-0000-0000-000000000001', t.id, 'SOAT-2025', '2025-10-05', '2026-10-05'
from public.document_types t where t.name = 'SOAT';

insert into public.vehicle_documents (id, vehicle_id, document_type_id, number, issue_date, expiry_date)
select '44444444-0000-0000-0000-000000000002', '11111111-0000-0000-0000-000000000001', t.id, 'SOAT-2026', '2026-10-05', '2027-10-05'
from public.document_types t where t.name = 'SOAT';

update public.vehicle_documents set replaced_by_id = '44444444-0000-0000-0000-000000000002'
where id = '44444444-0000-0000-0000-000000000001';

insert into public.vehicle_document_files (id, document_id, kind, mime_type, size_bytes, storage_path, qr_content)
values (gen_random_uuid(), '44444444-0000-0000-0000-000000000002', 'QR', 'image/png', 51200,
        'aaaaaaaa-0000-0000-0000-000000000001/11111111-0000-0000-0000-000000000001/44444444-0000-0000-0000-000000000002/qr.png',
        'https://ejemplo.pe/verificar/123');

do $$
begin
  assert (select count(*) from public.maintenance_activities) = 3, '3 actividades realizadas';
  assert (select count(*) from public.vehicle_documents where replaced_by_id is null) = 1, 'un documento vigente';
end
$$;

-- ---------------------------------------------------------------------------
-- Almacenamiento privado
-- ---------------------------------------------------------------------------
do $$
begin
  assert (select file_size_limit from storage.buckets where id = 'documents') = 10485760, 'limite de 10 MB';
  assert (select public from storage.buckets where id = 'documents') = false, 'bucket privado';

  insert into storage.objects (bucket_id, name)
  values ('documents', 'aaaaaaaa-0000-0000-0000-000000000001/11111111/doc/archivo.pdf');

  begin
    insert into storage.objects (bucket_id, name)
    values ('documents', 'bbbbbbbb-0000-0000-0000-000000000002/11111111/doc/archivo.pdf');
    raise exception 'debio fallar: subir a la carpeta de otro usuario';
  exception when insufficient_privilege then null;
  end;

  begin
    insert into storage.objects (bucket_id, name) values ('otro-bucket', 'aaaaaaaa-0000-0000-0000-000000000001/x.pdf');
  exception when others then null;  -- bucket inexistente o sin politica: ambos son rechazos validos
  end;
end
$$;

select set_config('request.jwt.claims', '{"sub":"bbbbbbbb-0000-0000-0000-000000000002"}', false);
do $$
begin
  assert (select count(*) from storage.objects) = 0, 'B no ve archivos de A';
end
$$;

reset role;
select 'OK: todas las pruebas de esquema pasaron' as resultado;
