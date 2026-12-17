# AppCarLog

App Android para llevar el mantenimiento de mis vehículos: qué se le hizo, cuánto costó y qué toca hacer después (por kilometraje o por fecha). También avisa cuando se vencen documentos como el SOAT o la revisión técnica.

La hice porque llevaba todo en un Excel y siempre se me pasaban las fechas.

<img src="docs/inicio.png" alt="Pantalla de inicio" width="280">

## Qué hace

- Inicio de sesión con Google.
- Registro de vehículos y su kilometraje.
- **Plan de mantenimiento por vehículo**: cada actividad (cambio de aceite, filtros, frenos...) con su intervalo en km y/o meses.
- Registro de mantenimientos con actividades, repuestos, costos y fotos.
- Historial y detalle de cada mantenimiento.
- Documentos del vehículo con fecha de vencimiento.
- Notificaciones cuando algo está por vencer.
- **Funciona sin internet**: guarda todo en el celular y sincroniza cuando vuelve la conexión.

## Tecnologías

- Kotlin, Jetpack Compose, Material 3
- Room (base de datos local) y WorkManager (sincronización y avisos en segundo plano)
- Hilt para inyección de dependencias
- Supabase (PostgreSQL + Auth) como backend, con Row Level Security para que cada usuario solo vea sus datos
- Pruebas unitarias con JUnit y pruebas SQL del esquema

## Cómo está organizado

```
app/app/src/main/java/com/egrados/carlog/
  data/local       -> Room: entidades y DAOs
  data/remote      -> acceso a Supabase
  data/repository  -> repositorios (la UI solo habla con estos)
  data/sync        -> motor de sincronización offline-first
  data/alerts      -> workers de notificaciones
  ui/              -> pantallas en Compose + ViewModels por módulo
supabase/
  migrations/      -> esquema de la base, políticas RLS
  tests/           -> pruebas del esquema
documentacion/     -> especificación funcional y guía de configuración
```

La fuente de verdad es Room: la app lee y escribe siempre local, y el `SyncEngine` sube y baja los cambios con Supabase cuando hay conexión.

## Cómo correrlo

1. Abrir la carpeta `app` en Android Studio.
2. Crear un proyecto en Supabase y aplicar `supabase/migrations`.
3. En `app/local.properties` agregar:
   ```
   supabase.url=https://<tu-proyecto>.supabase.co
   supabase.publishableKey=<clave publishable>
   google.webClientId=<client id web de Google>
   ```
4. Ejecutar en un emulador o celular con Android 8 o superior.

El paso a paso está en [documentacion/guia_fase0_google_supabase_celular.md](documentacion/guia_fase0_google_supabase_celular.md).
