-- ============================================================================
-- AppCarLog — esquema inicial de Supabase
--
-- Cómo ejecutarlo (una sola vez):
--   1. En el panel de Supabase abre "SQL Editor" y crea una consulta nueva ("New query").
--   2. Pega TODO este archivo y pulsa "Run".
--   3. Debe terminar con "Success. No rows returned".
--
-- Se puede volver a ejecutar sin problema: usa "if not exists" / "create or replace".
-- Contenido:
--   1. Función de auditoría (updated_at lo fija el servidor)
--   2. Tablas (mismo modelo que la base local de la aplicación)
--   3. Índices
--   4. Seguridad por usuario (RLS), permisos y disparadores
--   5. Almacenamiento privado de archivos (bucket "documents")
--   6. Datos iniciales de cada usuario nuevo (función ensure_user_seed)
--
-- Convenciones (ver la especificación, sección 22):
--   - Los identificadores (uuid) los genera la aplicación.
--   - Los importes se guardan en céntimos (bigint).
--   - Las fechas sin hora son "date"; las marcas de tiempo, "timestamptz".
--   - Los borrados son lógicos (deleted_at). Por eso no se concede permiso de DELETE.
-- ============================================================================


-- ----------------------------------------------------------------------------
-- 1. Auditoría: el servidor fija updated_at en cada insert/update
-- ----------------------------------------------------------------------------
create or replace function public.set_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.updated_at := now();
  return new;
end;
$$;


-- ----------------------------------------------------------------------------
-- 2. Tablas
--    Columnas comunes: id, user_id, created_at, updated_at, deleted_at
-- ----------------------------------------------------------------------------

-- Configuración del usuario (una fila por usuario; id = user_id)
create table if not exists public.user_settings (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  workspace_name text not null default 'Mis vehículos',
  alert_km_type text not null default 'REMAINING' check (alert_km_type in ('REMAINING', 'PERCENT')),
  alert_km_value integer not null default 500 check (alert_km_value > 0),
  alert_days_before integer not null default 15 check (alert_days_before >= 0),
  pending_repeat_days integer not null default 7 check (pending_repeat_days >= 0),
  km_reminder_every_days integer not null default 3 check (km_reminder_every_days >= 0),
  km_reminder_hour integer not null default 9 check (km_reminder_hour between 0 and 23),
  notifications_enabled boolean not null default true,
  constraint user_settings_id_is_user check (id = user_id)
);

-- Vehículos
create table if not exists public.vehicles (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  plate text not null,
  brand text not null,
  model text not null,
  year integer check (year is null or year between 1900 and 2100),
  fuel_type text not null check (fuel_type in ('GASOLINE', 'DIESEL', 'LPG', 'CNG', 'HYBRID', 'ELECTRIC')),
  status text not null default 'ACTIVE' check (status in ('ACTIVE', 'SOLD')),
  sold_at date,
  notes text,
  photo_storage_path text
);

-- Maestro de actividades (con periodicidad por defecto opcional)
create table if not exists public.activities (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  name text not null,
  description text,
  is_active boolean not null default true,
  default_interval_km integer check (default_interval_km is null or default_interval_km > 0),
  default_interval_time integer check (default_interval_time is null or default_interval_time > 0),
  default_interval_unit text check (default_interval_unit is null or default_interval_unit in ('DAYS', 'MONTHS')),
  default_rule text check (default_rule is null or default_rule in ('KM', 'TIME', 'FIRST'))
);

-- Servicios: plantillas de actividades
create table if not exists public.services (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  name text not null,
  description text,
  type text not null check (type in ('PREVENTIVE', 'CORRECTIVE')),
  is_active boolean not null default true
);

-- Maestro de repuestos
create table if not exists public.parts (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  name text not null,
  code text,
  brand text,
  description text,
  is_active boolean not null default true
);

-- Tipos de documento configurables
create table if not exists public.document_types (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  name text not null,
  has_expiry boolean not null default true,
  -- Días de anticipación de las alertas, separados por coma (por ejemplo, '30,15,7,1')
  alert_days text not null default '',
  is_active boolean not null default true
);

-- Actividades esperadas de cada servicio (plantilla), con su orden
create table if not exists public.service_activities (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  service_id uuid not null references public.services (id) on delete cascade,
  activity_id uuid not null references public.activities (id),
  sort_order integer not null default 0
);

-- Plan de mantenimiento de cada vehículo: periodicidad de cada actividad
create table if not exists public.vehicle_plan_items (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  vehicle_id uuid not null references public.vehicles (id) on delete cascade,
  activity_id uuid not null references public.activities (id),
  interval_km integer check (interval_km is null or interval_km > 0),
  interval_time integer check (interval_time is null or interval_time > 0),
  interval_unit text check (interval_unit is null or interval_unit in ('DAYS', 'MONTHS')),
  rule text check (rule is null or rule in ('KM', 'TIME', 'FIRST')),
  alert_km_type text check (alert_km_type is null or alert_km_type in ('REMAINING', 'PERCENT')),
  alert_km_value integer check (alert_km_value is null or alert_km_value > 0),
  alert_days_before integer check (alert_days_before is null or alert_days_before >= 0),
  is_active boolean not null default true,
  -- Punto de partida: última vez que se realizó, para vehículos con historial previo
  baseline_km integer check (baseline_km is null or baseline_km >= 0),
  baseline_date date
);

-- Mantenimientos (preventivos y correctivos)
create table if not exists public.maintenances (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  vehicle_id uuid not null references public.vehicles (id) on delete cascade,
  type text not null check (type in ('PREVENTIVE', 'CORRECTIVE')),
  service_id uuid references public.services (id),
  date date not null,
  km integer not null check (km >= 0),
  description text,
  reason text,
  work_done text,
  place_name text,
  district text,
  labor_cost_cents bigint not null default 0 check (labor_cost_cents >= 0),
  parts_cost_cents bigint not null default 0 check (parts_cost_cents >= 0),
  other_cost_cents bigint not null default 0 check (other_cost_cents >= 0)
);

-- Lecturas de kilometraje
create table if not exists public.vehicle_mileage (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  vehicle_id uuid not null references public.vehicles (id) on delete cascade,
  km integer not null check (km >= 0),
  reading_date date not null,
  recorded_at timestamptz not null,
  source text not null check (source in ('MANUAL', 'MAINTENANCE', 'INITIAL')),
  maintenance_id uuid references public.maintenances (id) on delete cascade
);

-- Actividades efectivamente realizadas en un mantenimiento
create table if not exists public.maintenance_activities (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  maintenance_id uuid not null references public.maintenances (id) on delete cascade,
  activity_id uuid not null references public.activities (id)
);

-- Repuestos utilizados en un mantenimiento
create table if not exists public.maintenance_parts (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  maintenance_id uuid not null references public.maintenances (id) on delete cascade,
  part_id uuid not null references public.parts (id),
  quantity double precision check (quantity is null or quantity >= 0),
  unit_price_cents bigint check (unit_price_cents is null or unit_price_cents >= 0),
  brand_used text,
  notes text
);

-- Adjuntos de un mantenimiento (fotos, PDF, boletas)
create table if not exists public.maintenance_files (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  maintenance_id uuid not null references public.maintenances (id) on delete cascade,
  kind text not null check (kind in ('PHOTO', 'PDF', 'QR', 'RECEIPT')),
  mime_type text not null,
  size_bytes bigint not null check (size_bytes >= 0),
  storage_path text
);

-- Documentos del vehículo (SOAT, revisión técnica, seguro, tarjeta de propiedad...)
create table if not exists public.vehicle_documents (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  vehicle_id uuid not null references public.vehicles (id) on delete cascade,
  document_type_id uuid not null references public.document_types (id),
  number text,
  issue_date date,
  expiry_date date,
  notes text,
  -- Documento que lo reemplazó al renovarse; si no es null, este documento es histórico
  replaced_by_id uuid references public.vehicle_documents (id)
);

-- Archivos de un documento (foto, PDF, imagen del QR)
create table if not exists public.vehicle_document_files (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  document_id uuid not null references public.vehicle_documents (id) on delete cascade,
  kind text not null check (kind in ('PHOTO', 'PDF', 'QR', 'RECEIPT')),
  mime_type text not null,
  size_bytes bigint not null check (size_bytes >= 0),
  storage_path text,
  -- Contenido decodificado del QR, si se pudo leer
  qr_content text
);


-- ----------------------------------------------------------------------------
-- 3. Índices
--    (user_id, updated_at) acelera la descarga incremental de cambios.
-- ----------------------------------------------------------------------------
create index if not exists user_settings_user_updated_idx on public.user_settings (user_id, updated_at);
create index if not exists vehicles_user_updated_idx on public.vehicles (user_id, updated_at);
create index if not exists activities_user_updated_idx on public.activities (user_id, updated_at);
create index if not exists services_user_updated_idx on public.services (user_id, updated_at);
create index if not exists parts_user_updated_idx on public.parts (user_id, updated_at);
create index if not exists document_types_user_updated_idx on public.document_types (user_id, updated_at);
create index if not exists service_activities_user_updated_idx on public.service_activities (user_id, updated_at);
create index if not exists vehicle_plan_items_user_updated_idx on public.vehicle_plan_items (user_id, updated_at);
create index if not exists maintenances_user_updated_idx on public.maintenances (user_id, updated_at);
create index if not exists vehicle_mileage_user_updated_idx on public.vehicle_mileage (user_id, updated_at);
create index if not exists maintenance_activities_user_updated_idx on public.maintenance_activities (user_id, updated_at);
create index if not exists maintenance_parts_user_updated_idx on public.maintenance_parts (user_id, updated_at);
create index if not exists maintenance_files_user_updated_idx on public.maintenance_files (user_id, updated_at);
create index if not exists vehicle_documents_user_updated_idx on public.vehicle_documents (user_id, updated_at);
create index if not exists vehicle_document_files_user_updated_idx on public.vehicle_document_files (user_id, updated_at);

-- Índices de las claves foráneas
create index if not exists service_activities_service_idx on public.service_activities (service_id);
create index if not exists service_activities_activity_idx on public.service_activities (activity_id);
create index if not exists vehicle_plan_items_vehicle_idx on public.vehicle_plan_items (vehicle_id);
create index if not exists vehicle_plan_items_activity_idx on public.vehicle_plan_items (activity_id);
create index if not exists maintenances_vehicle_idx on public.maintenances (vehicle_id);
create index if not exists maintenances_service_idx on public.maintenances (service_id);
create index if not exists vehicle_mileage_vehicle_idx on public.vehicle_mileage (vehicle_id);
create index if not exists vehicle_mileage_maintenance_idx on public.vehicle_mileage (maintenance_id);
create index if not exists maintenance_activities_maintenance_idx on public.maintenance_activities (maintenance_id);
create index if not exists maintenance_activities_activity_idx on public.maintenance_activities (activity_id);
create index if not exists maintenance_parts_maintenance_idx on public.maintenance_parts (maintenance_id);
create index if not exists maintenance_parts_part_idx on public.maintenance_parts (part_id);
create index if not exists maintenance_files_maintenance_idx on public.maintenance_files (maintenance_id);
create index if not exists vehicle_documents_vehicle_idx on public.vehicle_documents (vehicle_id);
create index if not exists vehicle_documents_type_idx on public.vehicle_documents (document_type_id);
create index if not exists vehicle_documents_replaced_idx on public.vehicle_documents (replaced_by_id);
create index if not exists vehicle_document_files_document_idx on public.vehicle_document_files (document_id);


-- ----------------------------------------------------------------------------
-- 4. Seguridad por usuario (RLS), permisos y disparadores
--    Cada usuario solo puede ver y modificar las filas cuyo user_id es el suyo.
--    Solo se concede SELECT, INSERT y UPDATE: no hay borrado real desde la aplicación.
-- ----------------------------------------------------------------------------
do $$
declare
  t text;
begin
  foreach t in array array[
    'user_settings', 'vehicles', 'activities', 'services', 'parts', 'document_types',
    'service_activities', 'vehicle_plan_items', 'maintenances', 'vehicle_mileage',
    'maintenance_activities', 'maintenance_parts', 'maintenance_files',
    'vehicle_documents', 'vehicle_document_files'
  ]
  loop
    execute format('alter table public.%I enable row level security', t);

    -- Permisos: nada para anon; solo lectura/alta/edición para usuarios autenticados
    execute format('revoke all on table public.%I from anon', t);
    execute format('revoke all on table public.%I from authenticated', t);
    execute format('grant select, insert, update on table public.%I to authenticated', t);

    -- Políticas
    execute format('drop policy if exists "own_select" on public.%I', t);
    execute format(
      'create policy "own_select" on public.%I for select to authenticated using (user_id = (select auth.uid()))', t);

    execute format('drop policy if exists "own_insert" on public.%I', t);
    execute format(
      'create policy "own_insert" on public.%I for insert to authenticated with check (user_id = (select auth.uid()))', t);

    execute format('drop policy if exists "own_update" on public.%I', t);
    execute format(
      'create policy "own_update" on public.%I for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()))', t);

    -- Disparador: updated_at lo fija el servidor
    execute format('drop trigger if exists set_updated_at on public.%I', t);
    execute format(
      'create trigger set_updated_at before insert or update on public.%I for each row execute function public.set_updated_at()', t);
  end loop;
end
$$;


-- ----------------------------------------------------------------------------
-- 5. Almacenamiento privado de archivos
--    Un solo bucket privado "documents". Ruta de cada archivo:
--      <user_id>/<vehicle_id>/<id del documento o mantenimiento>/<id del archivo>.<extensión>
--    Cada usuario solo accede a la carpeta cuyo nombre es su user_id.
--    Límite de 10 MB por archivo; solo imágenes (JPG, PNG, WebP) y PDF.
-- ----------------------------------------------------------------------------
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'documents', 'documents', false, 10485760,
  array['image/jpeg', 'image/png', 'image/webp', 'application/pdf']
)
on conflict (id) do update
  set public = excluded.public,
      file_size_limit = excluded.file_size_limit,
      allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists "documents_select_own" on storage.objects;
create policy "documents_select_own" on storage.objects
  for select to authenticated
  using (bucket_id = 'documents' and (storage.foldername(name))[1] = (select auth.uid())::text);

drop policy if exists "documents_insert_own" on storage.objects;
create policy "documents_insert_own" on storage.objects
  for insert to authenticated
  with check (bucket_id = 'documents' and (storage.foldername(name))[1] = (select auth.uid())::text);

drop policy if exists "documents_update_own" on storage.objects;
create policy "documents_update_own" on storage.objects
  for update to authenticated
  using (bucket_id = 'documents' and (storage.foldername(name))[1] = (select auth.uid())::text)
  with check (bucket_id = 'documents' and (storage.foldername(name))[1] = (select auth.uid())::text);

drop policy if exists "documents_delete_own" on storage.objects;
create policy "documents_delete_own" on storage.objects
  for delete to authenticated
  using (bucket_id = 'documents' and (storage.foldername(name))[1] = (select auth.uid())::text);


-- ----------------------------------------------------------------------------
-- 6. Datos iniciales de cada usuario nuevo
--    La aplicación llama a public.ensure_user_seed() tras el primer inicio de sesión
--    (pantalla "Preparando tu espacio..."). Es idempotente: si el usuario ya tiene su
--    configuración, no hace nada. Crea:
--      - su configuración (user_settings)
--      - actividades comunes con intervalos por defecto sugeridos
--      - servicios (plantillas) típicos y sus actividades
--      - tipos de documento
--    Todo es editable por el usuario.
-- ----------------------------------------------------------------------------
create or replace function public.seed_user_data(p_user_id uuid, p_display_name text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_first_name text := split_part(btrim(coalesce(p_display_name, '')), ' ', 1);
  v_workspace text;

  -- Actividades
  a_aceite uuid := gen_random_uuid();
  a_filtro_aceite uuid := gen_random_uuid();
  a_filtro_aire uuid := gen_random_uuid();
  a_filtro_comb uuid := gen_random_uuid();
  a_filtro_cabina uuid := gen_random_uuid();
  a_bujias uuid := gen_random_uuid();
  a_frenos uuid := gen_random_uuid();
  a_pastillas uuid := gen_random_uuid();
  a_liquido_frenos uuid := gen_random_uuid();
  a_refrigerante uuid := gen_random_uuid();
  a_niveles uuid := gen_random_uuid();
  a_neumaticos uuid := gen_random_uuid();
  a_rotacion uuid := gen_random_uuid();
  a_alineamiento uuid := gen_random_uuid();
  a_suspension uuid := gen_random_uuid();
  a_electrica uuid := gen_random_uuid();
  a_correas uuid := gen_random_uuid();
  a_bateria uuid := gen_random_uuid();
  a_alternador uuid := gen_random_uuid();
  a_luminaria uuid := gen_random_uuid();

  -- Servicios
  s_5k uuid := gen_random_uuid();
  s_10k uuid := gen_random_uuid();
  s_20k uuid := gen_random_uuid();
  s_40k uuid := gen_random_uuid();
  s_pastillas uuid := gen_random_uuid();
  s_bateria uuid := gen_random_uuid();
begin
  -- Evita que dos llamadas simultáneas dupliquen los datos
  perform pg_advisory_xact_lock(hashtext('seed_user_data:' || p_user_id::text));

  if exists (select 1 from public.user_settings where user_id = p_user_id) then
    return;
  end if;

  v_workspace := case
    when v_first_name = '' then 'Mis vehículos'
    else 'Mantenimientos de ' || v_first_name
  end;

  insert into public.user_settings (id, user_id, workspace_name)
  values (p_user_id, p_user_id, v_workspace);

  -- Actividades: nombre, intervalo (km), intervalo de tiempo, unidad, regla.
  -- Los intervalos son solo una sugerencia inicial; el usuario los ajusta por vehículo.
  insert into public.activities
    (id, user_id, name, default_interval_km, default_interval_time, default_interval_unit, default_rule)
  values
    (a_aceite,         p_user_id, 'Cambio de aceite de motor',      5000,  6,    'MONTHS', 'FIRST'),
    (a_filtro_aceite,  p_user_id, 'Cambio de filtro de aceite',     5000,  6,    'MONTHS', 'FIRST'),
    (a_filtro_aire,    p_user_id, 'Cambio de filtro de aire',       10000, 12,   'MONTHS', 'FIRST'),
    (a_filtro_comb,    p_user_id, 'Cambio de filtro de combustible', 20000, null, null,     'KM'),
    (a_filtro_cabina,  p_user_id, 'Cambio de filtro de cabina',     10000, 12,   'MONTHS', 'FIRST'),
    (a_bujias,         p_user_id, 'Cambio de bujías',               40000, null, null,     'KM'),
    (a_frenos,         p_user_id, 'Revisión de frenos',             10000, 12,   'MONTHS', 'FIRST'),
    (a_pastillas,      p_user_id, 'Cambio de pastillas de freno',   null,  null, null,     null),
    (a_liquido_frenos, p_user_id, 'Cambio de líquido de frenos',    null,  24,   'MONTHS', 'TIME'),
    (a_refrigerante,   p_user_id, 'Cambio de refrigerante',         40000, 24,   'MONTHS', 'FIRST'),
    (a_niveles,        p_user_id, 'Revisión de niveles',            null,  null, null,     null),
    (a_neumaticos,     p_user_id, 'Revisión de neumáticos',         10000, null, null,     'KM'),
    (a_rotacion,       p_user_id, 'Rotación de neumáticos',         10000, null, null,     'KM'),
    (a_alineamiento,   p_user_id, 'Alineamiento y balanceo',        10000, null, null,     'KM'),
    (a_suspension,     p_user_id, 'Inspección de suspensión',       20000, 12,   'MONTHS', 'FIRST'),
    (a_electrica,      p_user_id, 'Inspección eléctrica',           null,  null, null,     null),
    (a_correas,        p_user_id, 'Revisión de correas',            20000, null, null,     'KM'),
    (a_bateria,        p_user_id, 'Cambio de batería',              null,  null, null,     null),
    (a_alternador,     p_user_id, 'Cambio de alternador',           null,  null, null,     null),
    (a_luminaria,      p_user_id, 'Cambio de luminaria',            null,  null, null,     null);

  -- Servicios (plantillas)
  insert into public.services (id, user_id, name, description, type)
  values
    (s_5k,        p_user_id, 'Servicio 5,000 km',  'Mantenimiento básico', 'PREVENTIVE'),
    (s_10k,       p_user_id, 'Servicio 10,000 km', 'Mantenimiento básico con filtro de aire', 'PREVENTIVE'),
    (s_20k,       p_user_id, 'Servicio 20,000 km', 'Incluye filtro de cabina y revisiones adicionales', 'PREVENTIVE'),
    (s_40k,       p_user_id, 'Servicio 40,000 km', 'Servicio mayor', 'PREVENTIVE'),
    (s_pastillas, p_user_id, 'Cambio de pastillas de freno', null, 'CORRECTIVE'),
    (s_bateria,   p_user_id, 'Cambio de batería', null, 'CORRECTIVE');

  -- Actividades de cada servicio, en orden
  insert into public.service_activities (id, user_id, service_id, activity_id, sort_order)
  select gen_random_uuid(), p_user_id, x.service_id, x.activity_id, x.sort_order
  from (values
    -- Servicio 5,000 km
    (s_5k, a_aceite, 1), (s_5k, a_filtro_aceite, 2), (s_5k, a_frenos, 3), (s_5k, a_niveles, 4),
    -- Servicio 10,000 km
    (s_10k, a_aceite, 1), (s_10k, a_filtro_aceite, 2), (s_10k, a_filtro_aire, 3),
    (s_10k, a_frenos, 4), (s_10k, a_niveles, 5),
    -- Servicio 20,000 km
    (s_20k, a_aceite, 1), (s_20k, a_filtro_aceite, 2), (s_20k, a_filtro_aire, 3),
    (s_20k, a_filtro_cabina, 4), (s_20k, a_frenos, 5), (s_20k, a_niveles, 6),
    (s_20k, a_neumaticos, 7), (s_20k, a_suspension, 8), (s_20k, a_correas, 9),
    -- Servicio 40,000 km
    (s_40k, a_aceite, 1), (s_40k, a_filtro_aceite, 2), (s_40k, a_filtro_aire, 3),
    (s_40k, a_filtro_comb, 4), (s_40k, a_filtro_cabina, 5), (s_40k, a_bujias, 6),
    (s_40k, a_frenos, 7), (s_40k, a_liquido_frenos, 8), (s_40k, a_refrigerante, 9),
    (s_40k, a_niveles, 10), (s_40k, a_neumaticos, 11), (s_40k, a_suspension, 12),
    (s_40k, a_correas, 13),
    -- Correctivos
    (s_pastillas, a_pastillas, 1),
    (s_bateria, a_bateria, 1)
  ) as x (service_id, activity_id, sort_order);

  -- Tipos de documento
  insert into public.document_types (id, user_id, name, has_expiry, alert_days)
  values
    (gen_random_uuid(), p_user_id, 'SOAT', true, '30,15,7,1'),
    (gen_random_uuid(), p_user_id, 'Revisión técnica', true, '30,15,7,1'),
    (gen_random_uuid(), p_user_id, 'Seguro vehicular', true, '30,15,7,1'),
    (gen_random_uuid(), p_user_id, 'Tarjeta de propiedad', false, '');
end;
$$;

-- Solo la puede invocar la función pública de abajo (no la aplicación directamente)
revoke all on function public.seed_user_data(uuid, text) from public, anon, authenticated;

-- Función que llama la aplicación tras iniciar sesión: prepara los datos del usuario actual
create or replace function public.ensure_user_seed()
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := auth.uid();
  v_name text;
begin
  if v_uid is null then
    raise exception 'Usuario no autenticado' using errcode = '28000';
  end if;

  v_name := coalesce(
    auth.jwt() -> 'user_metadata' ->> 'full_name',
    auth.jwt() -> 'user_metadata' ->> 'name',
    ''
  );

  perform public.seed_user_data(v_uid, v_name);
end;
$$;

revoke all on function public.ensure_user_seed() from public, anon;
grant execute on function public.ensure_user_seed() to authenticated;
