# Especificación funcional y técnica — Aplicativo móvil de gestión vehicular (AppCarLog)

> **Versión 2 — 21/09/2026.** Reemplaza a la versión 1 (`especificacion_app_gestion_vehicular_v1.md`).

## Decisiones de alcance de esta versión

| Tema | Decisión |
|---|---|
| Lenguaje | Kotlin en todo el proyecto. |
| Interfaz | Jetpack Compose + Material 3. |
| Offline | Requisito desde la Fase 1 (offline-first). Room es la fuente de verdad local. |
| Vencimientos | Se calculan **por actividad**, no por servicio. |
| Servicios | Pasan a ser **plantillas** de actividades para registrar rápido. Ya no tienen intervalo propio. |
| Plan de mantenimiento | **Por vehículo**: cada vehículo define qué actividades controla y cada cuánto. |
| Autenticación | Solo **Google** (Sign in with Google → Supabase Auth). Sin email/contraseña. |
| Vehículos compartidos | Fuera de alcance. Los datos pertenecen a un único usuario. |
| Base de datos por usuario | No. Un solo proyecto de Supabase para todos los usuarios, aislados por `user_id` y RLS. Al primer ingreso se prepara su espacio automáticamente (ver sección 4). |
| Distribución | APK instalado directamente en el celular del usuario. Sin Play Store por ahora, pero con una base técnica compatible. |
| Versión de Android | `minSdk` 26 (Android 8.0). `targetSdk` 36 (Android 16) o superior, que es lo que Google Play exige desde el 31/08/2026 para apps nuevas y actualizaciones. `compileSdk` 37 (Android 17), porque las versiones actuales de las librerías AndroidX lo exigen. |
| Identificador de la app | `com.egrados.carlog` (provisional). Debe cambiarse al identificador definitivo **antes** de publicar en Play Store, porque después no se puede modificar. |
| Ubicación del proyecto | `C:\Erick\Proyectos\AppCarLog`, con las carpetas `app` (proyecto Android) y `documentacion` (archivos Markdown). |
| Documentos | Se agrega la tarjeta de propiedad, el registro del código QR de documentos digitales y la renovación de documentos. |

---

# 1. Objetivo

Desarrollar una aplicación móvil Android para gestionar el mantenimiento y documentación de vehículos.

La aplicación debe permitir:

- Iniciar sesión con la cuenta de Google.
- Registrar vehículos.
- Registrar y consultar mantenimientos preventivos y correctivos.
- Definir un plan de mantenimiento por vehículo, con intervalos por kilometraje y/o tiempo para cada actividad.
- Configurar plantillas de servicio (grupos de actividades) para registrar mantenimientos rápidamente.
- Registrar únicamente las actividades realmente ejecutadas en cada mantenimiento.
- Registrar repuestos utilizados.
- Registrar costos de mano de obra, repuestos y otros gastos.
- Registrar opcionalmente el lugar donde se realizó el mantenimiento.
- Controlar el kilometraje actual de cada vehículo.
- Calcular los próximos vencimientos de cada actividad.
- Generar alertas configurables por proximidad de kilometraje y vencimiento.
- Gestionar documentación del vehículo, como SOAT, revisión técnica, seguros y tarjeta de propiedad, incluyendo documentos digitales con código QR.
- Mostrar un dashboard por vehículo con el estado de sus mantenimientos y documentos.
- Mantener un historial completo de las intervenciones realizadas.
- Funcionar sin conexión a Internet y sincronizar cuando esta vuelva.

El aplicativo debe estar diseñado inicialmente para uso personal (un usuario, uno o varios vehículos propios).

---

# 2. Stack tecnológico

## Aplicación móvil

- Android Studio.
- **Kotlin.**
- **Jetpack Compose** con **Material 3**.
- **Navigation Compose.**
- Arquitectura MVVM.
- Repository Pattern.
- ViewModel con **StateFlow** (Kotlin Coroutines y Flow).
- **Hilt** para inyección de dependencias.
- **Room** como base de datos local y fuente de verdad (con KSP).
- **WorkManager** para sincronización, tareas programadas y recordatorios locales.
- Android Notifications para notificaciones.
- DataStore para preferencias.
- Coil para mostrar imágenes.
- CameraX y ML Kit Barcode Scanning para leer códigos QR.
- Credential Manager y Google Identity (Sign in with Google) para el inicio de sesión.

Las versiones exactas de las librerías se definen al crear el proyecto, usando las últimas estables.

## Backend y datos

- Supabase.
- PostgreSQL como base de datos.
- Supabase Auth para autenticación, con **Google como único proveedor**.
- Cliente Kotlin de Supabase (`supabase-kt`): módulos Auth, Postgrest y Storage.
- Supabase Storage para almacenar fotografías/documentos/imágenes QR.
- No se utiliza Supabase Realtime.
- No desarrollar inicialmente una API propia en .NET.
- No utilizar SQL Server.
- No requerir VPS/IIS para la primera versión.

## Versiones de Android

- `minSdk`: 26 (Android 8.0). Google Play no impone un `minSdk`; se elige 26 para cubrir prácticamente todos los dispositivos actuales.
- `targetSdk`: 36 (Android 16) o superior. Es el requisito de Google Play para apps nuevas y actualizaciones desde el 31/08/2026. Este requisito sube cada año, por lo que antes de publicar se debe verificar el vigente.
- `compileSdk`: 37 (Android 17). Es independiente de `targetSdk` y las versiones actuales de las librerías AndroidX lo exigen.
- Herramientas del proyecto: Android Gradle Plugin 9.2.1 (el máximo que admite el Android Studio instalado, 2026.1.1), Gradle 9.4.1 y Kotlin 2.3.21. Al actualizar Android Studio se podrán subir estas versiones.
- El celular del usuario debe tener Android 8.0 o superior para instalar la aplicación.

## Arquitectura general

```text
UI (Jetpack Compose)
        |
   ViewModel (StateFlow)
        |
   Repository
        |
   +----+-----------------------------+
   |                                  |
 Room  <------ Sincronización ------> Supabase
(fuente de verdad local)        (Auth, PostgreSQL, Storage)
```

Regla: la interfaz **lee y escribe únicamente en Room**. Nunca depende de que Supabase esté disponible. La sincronización es un proceso independiente (ver sección 25).

---

# 3. Principios funcionales importantes

La aplicación debe distinguir claramente entre:

1. Tipo de mantenimiento.
2. Actividad o tarea.
3. Plan de mantenimiento del vehículo.
4. Servicio (plantilla de actividades).
5. Repuesto.
6. Registro/intervención de mantenimiento.

No mezclar estos conceptos.

```text
ACTIVIDAD            → qué se hace (Cambio de aceite)
PLAN DEL VEHÍCULO    → cada cuánto se hace esa actividad en ese vehículo
SERVICIO             → plantilla: agrupa actividades para registrar rápido
MANTENIMIENTO        → lo que realmente se hizo, cuándo y a cuántos km
```

## 3.1 Tipo de mantenimiento

Debe existir como mínimo:

- Preventivo.
- Correctivo.

### Preventivo

Mantenimiento programado que se realiza de acuerdo con kilometraje, tiempo o ambos.

Ejemplos:

- Servicio 5,000 km.
- Servicio 10,000 km.
- Servicio 20,000 km.
- Servicio 40,000 km.

### Correctivo

Intervención originada por una falla, desgaste, avería o necesidad detectada.

Ejemplos:

- Cambio de alternador por falla.
- Cambio de batería.
- Reparación del sistema de refrigeración.
- Cambio de una pieza dañada.
- Reparación de una luminaria.

Un mantenimiento correctivo no debe obligar a seleccionar un servicio programado.

## 3.2 Otros principios

- Los estados calculados (OK, Próximo, Pendiente, Sin datos) y las alertas se **calculan localmente** a partir de los datos en Room. No se almacenan como dato definitivo ni se sincronizan.
- Todo registro tiene un identificador único (UUID) generado en el dispositivo y pertenece a un usuario.
- Los borrados son lógicos (ver 25.15).

---

# 4. Autenticación

El inicio de sesión se realiza **únicamente con Google**, mediante Sign in with Google (Credential Manager), y la sesión se gestiona con Supabase Auth.

No se implementa registro con email y contraseña.

## Comportamiento

- El primer inicio de sesión requiere conexión a Internet.
- Después del primer inicio, la aplicación funciona sin conexión usando la sesión guardada.
- Si la sesión no se puede renovar por falta de conexión, **no se cierra la sesión** ni se bloquea el uso de la aplicación. La renovación se reintenta cuando exista conexión.
- La sesión se guarda de forma segura en el dispositivo.
- Cada dato queda asociado al usuario autenticado (`user_id`).

## Alta automática de la cuenta y datos iniciales

La aplicación **no** crea una base de datos ni una estructura nueva por cada usuario. La estructura (tablas, políticas RLS y almacenamiento) se define una sola vez en el proyecto de Supabase, y los datos de cada usuario se separan mediante su `user_id`.

Al iniciar sesión con Google por primera vez ocurre automáticamente:

1. Supabase Auth crea la cuenta del usuario, sin ningún registro manual.
2. La aplicación invoca la función `ensure_user_seed()` de la base de datos, que crea los datos iniciales del usuario: su configuración (`user_settings`) y el catálogo precargado (actividades, servicios y tipos de documento de la sección 21). La función es idempotente: si el usuario ya tiene sus datos, no hace nada, así que se puede invocar en cada inicio de sesión sin duplicar. Se eligió una función en lugar de un disparador sobre los usuarios de Supabase Auth porque es más fácil de depurar y no puede impedir que una cuenta se cree.
3. La aplicación descarga esos datos (descarga inicial, ver 25.13) y queda lista para usarse.

Mientras ocurre, se muestra una pantalla de carga:

```text
Preparando tu espacio...
Estamos configurando tu cuenta, un momento.
```

El espacio recibe un nombre por defecto a partir del nombre de la cuenta de Google (por ejemplo, "Mantenimientos de Erick"), que se guarda en `user_settings` y se puede cambiar. Al terminar, la aplicación muestra directamente el dashboard. Solo el primer ingreso requiere este paso; los siguientes entran directo.

**Decisión de arquitectura:** no se crea un proyecto de Supabase por usuario. Un único proyecto atiende a todos los usuarios y los datos se aíslan por `user_id` con RLS. La aplicación tampoco ejecuta cambios de estructura (tablas, políticas): eso se hace con scripts SQL versionados, aplicados por el desarrollador.

Los archivos del usuario se guardan en un único almacenamiento privado (bucket), en una carpeta con su `user_id`. Las políticas del almacenamiento solo le permiten acceder a esa carpeta, por lo que no hay que crear nada adicional por usuario.

Para un cambio posterior en el catálogo precargado, se actualiza la función que lo genera; los usuarios ya existentes conservan el suyo.

## Cierre de sesión

- Si existen registros pendientes de sincronización, la aplicación debe advertirlo y ofrecer sincronizar antes de cerrar sesión.
- Al cerrar sesión se eliminan los datos locales de ese usuario, para no mezclar información si luego ingresa otra cuenta.

## Requisitos de configuración

- Proyecto en Google Cloud con las credenciales OAuth necesarias: un cliente **Web** (su ID lo usa la aplicación) y un cliente **Android** con el nombre del paquete `com.egrados.carlog` y la huella SHA-1 de la firma de la aplicación. Se necesita una huella por cada firma usada (depuración y versión final).
- Proveedor Google habilitado en Supabase Auth, con ambos IDs de cliente y el secreto del cliente Web.
- La aplicación envía a Google un *nonce* (valor aleatorio protegido con SHA-256) y a Supabase el valor original, para evitar que el token de Google se reutilice.
- Usar siempre la misma firma (keystore) al generar el APK, tanto para el inicio de sesión con Google como para poder actualizar la aplicación instalada.

---

# 5. Vehículos

Debe existir un maestro de vehículos.

Datos sugeridos:

- ID.
- Placa.
- Marca.
- Modelo.
- Año.
- Tipo de combustible (un valor: gasolina, diésel, GLP, GNV, híbrido, eléctrico).
- Kilometraje actual.
- Estado: activo / vendido o dado de baja.
- Fecha de registro.
- Observaciones.
- Fotografía opcional.

La aplicación debe permitir administrar varios vehículos.

Ejemplo:

```text
Hyundai Refine
Placa: ABC-123
Kilometraje actual: 130,250 km

JAC Refine
Placa: XYZ-456
Kilometraje actual: 98,400 km
```

## Vehículos vendidos o dados de baja

Un vehículo marcado como vendido o dado de baja:

- Conserva todo su historial.
- Deja de generar alertas y recordatorios.
- No se muestra en el dashboard ni en los listados por defecto (se puede consultar con un filtro).
- Puede reactivarse.

## Kilometraje

El kilometraje actual debe poder actualizarse manualmente.

Cada actualización debe registrar:

- Kilometraje.
- Fecha/hora.
- Vehículo.
- Origen: manual, mantenimiento o inicial.

El kilometraje actual del vehículo es la lectura más reciente.

### Validación cronológica

El kilometraje debe ser coherente con la cronología de lecturas del vehículo:

- No puede ser menor que la lectura anterior a esa fecha.
- No puede ser mayor que la lectura posterior a esa fecha.

Esto permite registrar mantenimientos pasados (históricos) sin romper la regla, y sigue impidiendo que el kilometraje actual retroceda por error.

Para corregir una lectura equivocada debe existir una función explícita de corrección.

### Kilometraje y mantenimientos

Cada mantenimiento registrado genera una lectura de kilometraje (origen: mantenimiento). Si ese kilometraje supera al actual, actualiza el kilometraje actual del vehículo.

---

# 6. Maestro de actividades

Las actividades son las acciones concretas que pueden formar parte de un mantenimiento. **Son la unidad sobre la que se calculan los vencimientos.**

Ejemplos:

- Cambio de aceite.
- Cambio de filtro de aceite.
- Cambio de filtro de aire.
- Revisión de frenos.
- Revisión de niveles.
- Revisión de neumáticos.
- Inspección de suspensión.
- Inspección eléctrica.
- Cambio de bujías.
- Revisión de correas.
- Cambio de batería.
- Cambio de pastillas.

Cada actividad debe poder:

- Crearse.
- Editarse.
- Activarse/desactivarse.
- Asociarse a uno o varios servicios (plantillas).
- Tener valores por defecto de periodicidad (opcionales):
  - Intervalo de kilometraje.
  - Intervalo de tiempo (días o meses).
  - Regla: por kilometraje, por tiempo o por lo que ocurra primero.

Si una actividad no tiene intervalo, se considera no periódica y no genera alertas (ver 15.6).

Los valores por defecto sirven como punto de partida al crear el plan de mantenimiento de un vehículo (ver sección 8). Cambiarlos después **no modifica** los planes ya creados.

Las actividades deben ser reutilizables. No duplicar innecesariamente la actividad por cada servicio o vehículo.

---

# 7. Maestro de servicios (plantillas)

El servicio es una **plantilla** que agrupa actividades para poder registrar un mantenimiento rápidamente. **No define intervalos ni calcula vencimientos**: eso se hace por actividad en el plan del vehículo.

Ejemplos:

- Servicio 5,000 km.
- Servicio 10,000 km.
- Servicio 20,000 km.
- Servicio 40,000 km.
- Cambio de pastillas de freno.
- Revisión del sistema de refrigeración.
- Mantenimiento del sistema eléctrico.

Cada servicio debe permitir configurar:

- Nombre.
- Descripción.
- Tipo de mantenimiento: preventivo/correctivo.
- Estado activo/inactivo.
- Actividades asociadas.
- Orden de las actividades.

Al registrar un mantenimiento, solo se ofrecen los servicios del tipo seleccionado (los preventivos para un mantenimiento preventivo, los correctivos para uno correctivo).

## Ejemplo

Servicio:

```text
Servicio 5,000 km
```

Actividades configuradas:

```text
- Cambio de aceite
- Cambio de filtro de aceite
- Revisión de frenos
- Revisión de niveles
```

Otro servicio:

```text
Servicio 10,000 km
```

Actividades:

```text
- Cambio de aceite
- Cambio de filtro de aceite
- Cambio de filtro de aire
- Revisión de frenos
- Revisión de niveles
```

El servicio es global del usuario y se puede usar con cualquier vehículo. Lo que cambia de un vehículo a otro es su plan (sección 8).

---

# 8. Plan de mantenimiento por vehículo

Cada vehículo tiene su propio plan de mantenimiento: la lista de actividades que se controlan en ese vehículo y cada cuánto se realizan.

Esto permite que dos vehículos tengan periodicidades distintas para la misma actividad.

Ejemplo:

```text
Hyundai Refine
- Cambio de aceite:        cada 5,000 km o 6 meses (lo que ocurra primero)
- Cambio de filtro de aire: cada 10,000 km
- Cambio de pastillas:     sin intervalo

JAC Refine
- Cambio de aceite:        cada 7,500 km o 6 meses (lo que ocurra primero)
- Revisión de frenos:      cada 12 meses
```

## Elemento del plan

Cada elemento del plan contiene:

- Vehículo.
- Actividad.
- Intervalo de kilometraje (opcional).
- Intervalo de tiempo en días o meses (opcional).
- Regla: por kilometraje / por tiempo / por lo que ocurra primero. Si solo hay un intervalo, la regla es implícita.
- Configuración de alerta (ver 16.2), opcional. Si no se define, se usan los valores por defecto de Configuración.
- Estado activo/inactivo.
- Punto de partida: última vez realizada (kilometraje y/o fecha), opcional.

## Crear el plan

Al registrar un vehículo (o después, desde su detalle), el usuario puede:

- Crear el plan a partir de los valores por defecto de las actividades, eligiendo cuáles aplican a ese vehículo.
- Agregar, quitar o desactivar actividades del plan en cualquier momento.
- Editar los intervalos y alertas de cada actividad para ese vehículo.

Desactivar un elemento del plan detiene sus alertas y conserva el historial.

## Punto de partida (primer uso)

Un vehículo que ya tiene kilómetros no tiene historial dentro de la aplicación. Para poder calcular vencimientos desde el primer día, al agregar una actividad al plan el usuario puede:

- Indicar **cuándo se realizó por última vez** (kilometraje y/o fecha).
- O usar **"Empezar a contar desde hoy"**, que toma el kilometraje actual y la fecha de hoy como punto de partida.
- O dejarlo sin datos: la actividad queda en estado **Sin datos**, no genera alertas y muestra una indicación para completarla.

También se pueden registrar mantenimientos pasados con el formulario normal de mantenimiento, usando fechas y kilometrajes históricos (ver validación cronológica en la sección 5).

Cuando existe al menos una ejecución registrada de la actividad, esta reemplaza al punto de partida como referencia del cálculo.

---

# 9. Registro de mantenimiento

Debe existir una pantalla principal para registrar una intervención.

## Datos principales

- Vehículo.
- Tipo de mantenimiento.
- Servicio (plantilla), opcional según el tipo.
- Fecha.
- Kilometraje.
- Descripción/observaciones.
- Motivo y trabajo realizado (para mantenimientos correctivos).
- Taller / lugar, opcional.
- Distrito, opcional.
- Fotografías o documentos adjuntos, opcionales (por ejemplo, la boleta o factura).

## Lugar del mantenimiento

Estos campos son opcionales:

```text
Taller / Lugar:
Distrito:
```

No se requiere inicialmente:

- Dirección exacta.
- Coordenadas GPS.
- Teléfono.
- Contacto.

El objetivo es conservar un historial sencillo de dónde se realizó el mantenimiento.

Ejemplo:

```text
Taller: Lubricentro ABC
Distrito: Comas
```

Si el mantenimiento fue realizado en casa o por cuenta propia, estos campos pueden quedar vacíos.

## Actividades adicionales y creación rápida

- Además de las actividades de la plantilla, el usuario puede **agregar cualquier otra actividad** del maestro al mantenimiento (por ejemplo, una rotación de llantas realizada en la misma visita).
- Si la actividad, el repuesto o el taller no existen, se pueden **crear sin salir del formulario**.
- Un mantenimiento tiene un solo tipo y como máximo una plantilla de servicio. Si en una visita se hicieron trabajos preventivos y correctivos, se registran dos mantenimientos, o se agregan las actividades adicionales necesarias.

## Al guardar

Al guardar un mantenimiento:

1. Se registra la lectura de kilometraje.
2. Se actualiza la referencia (última vez realizada) de cada actividad ejecutada que forme parte del plan del vehículo.
3. Se recalculan los próximos vencimientos y estados.
4. Se reprograman las alertas.

## Editar y eliminar

Un mantenimiento se puede editar o eliminar (con confirmación). Como los vencimientos se derivan del historial, al editarlo o eliminarlo se recalculan automáticamente.

---

# 10. Registro de mantenimiento preventivo

Cuando el usuario selecciona:

```text
Tipo: Preventivo
```

debe poder seleccionar un servicio (plantilla).

Ejemplo:

```text
Vehículo:
Hyundai Refine

Tipo:
Preventivo

Servicio:
Servicio 5,000 km

Fecha:
21/09/2026

Kilometraje:
130,250 km
```

Al seleccionar el servicio, el sistema debe cargar automáticamente las actividades configuradas para ese servicio. Se cargan **sin marcar**, y existe un botón **"Marcar todas"** para agilizar el registro.

Ejemplo:

```text
Actividades

[✓] Cambio de aceite
[✓] Cambio de filtro de aceite
[ ] Cambio de filtro de aire
[✓] Revisión de frenos
[✓] Revisión de niveles
```

El usuario puede marcar solamente las actividades realmente ejecutadas.

## Regla importante

No registrar automáticamente todas las actividades del servicio como realizadas.

Una actividad configurada en el servicio representa una actividad esperada, no necesariamente ejecutada.

Al guardar el mantenimiento deben registrarse únicamente las actividades marcadas como realizadas.

Ejemplo:

Servicio configurado:

```text
1. Cambio de aceite
2. Cambio de filtro de aceite
3. Cambio de filtro de aire
4. Revisión de frenos
```

Realizado:

```text
✓ Cambio de aceite
✓ Cambio de filtro de aceite
✓ Revisión de frenos
```

El historial debe conservar únicamente esas tres actividades como ejecutadas.

No eliminar la actividad del maestro ni del servicio.

Solo las actividades marcadas como realizadas reinician su vencimiento en el plan del vehículo. Las que no se realizaron conservan su estado anterior.

---

# 11. Registro de mantenimiento correctivo

Cuando el usuario selecciona:

```text
Tipo: Correctivo
```

no debe ser obligatorio seleccionar un servicio programado.

Ejemplo:

```text
Vehículo:
Hyundai Refine

Tipo:
Correctivo

Fecha:
21/09/2026

Kilometraje:
130,800 km

Motivo:
Falla del alternador

Trabajo realizado:
Cambio de alternador
```

Puede agregarse uno o varios repuestos.

Esto permite registrar reparaciones puntuales sin tener que inventar un servicio programado.

Un mantenimiento correctivo también puede incluir actividades del maestro (por ejemplo, "Cambio de batería"). Si esa actividad forma parte del plan del vehículo, el correctivo reinicia su vencimiento igual que un preventivo.

---

# 12. Repuestos

Los repuestos deben manejarse como una entidad independiente.

Debe existir un maestro de repuestos.

Datos sugeridos:

- ID.
- Nombre.
- Código opcional.
- Marca opcional.
- Descripción.
- Estado activo/inactivo.

Ejemplos:

```text
Filtro de aceite
Filtro de aire
Pastillas delanteras
Pastillas traseras
Batería
Alternador
Bujías
Foco delantero
```

Un mantenimiento puede utilizar cero, uno o varios repuestos.

Ejemplo:

```text
Servicio 10,000 km

Repuestos utilizados:

- Filtro de aceite
- Filtro de aire
```

También debe ser posible registrar un repuesto dentro de un mantenimiento correctivo.

## Detalle opcional por repuesto utilizado

Al agregar un repuesto a un mantenimiento se pueden registrar, de forma opcional:

- Cantidad.
- Precio unitario.
- Marca utilizada.
- Notas.

Ejemplo:

```text
Aceite de motor 5W-30
Cantidad: 4.5 L
Precio unitario: S/ 28.00
```

Si se ingresan cantidad y precio, la aplicación sugiere la suma como costo de repuestos del mantenimiento. El usuario puede modificar ese valor.

---

# 13. Costos

Cada mantenimiento debe permitir registrar costos.

Como mínimo:

- Mano de obra.
- Repuestos.
- Otros.
- Total.

El total debe calcularse automáticamente:

```text
Total = Mano de obra + Repuestos + Otros
```

Ejemplo:

```text
Mano de obra: S/ 100.00
Repuestos:    S/ 180.00
Otros:        S/ 20.00
-----------------------
Total:        S/ 300.00
```

Los campos pueden permitir valores 0.

No obligar al usuario a registrar cada categoría si no corresponde.

La moneda inicial es el sol (S/). Los importes deben almacenarse con precisión exacta (nunca como números de punto flotante).

---

# 14. Historial de mantenimiento

Cada vehículo debe tener un historial cronológico.

Ejemplo:

```text
HYUNDAI REFINE

21/09/2026
Servicio 5,000 km
130,250 km
S/ 300.00
Taller: Lubricentro ABC
Distrito: Comas

15/09/2026
Cambio de batería
129,800 km
S/ 450.00

03/08/2026
Cambio de pastillas
125,100 km
S/ 350.00
```

Al ingresar al detalle debe poder visualizarse:

- Tipo.
- Servicio.
- Fecha.
- Kilometraje.
- Motivo y trabajo realizado (correctivos).
- Actividades realizadas.
- Repuestos.
- Costos.
- Lugar/taller.
- Distrito.
- Observaciones.
- Adjuntos.
- Estado de sincronización.

Desde el detalle se puede editar o eliminar el mantenimiento (ver sección 9).

Además, debe poder consultarse el historial **por actividad** (por ejemplo, cuándo fue la última vez y las anteriores que se cambió el aceite).

---

# 15. Cálculo de vencimientos por actividad

Los vencimientos se calculan por cada elemento activo del plan de mantenimiento de un vehículo (sección 8).

## 15.1 Referencia de cálculo

Para cada actividad del plan, la referencia es su **última ejecución** registrada en el historial del vehículo (la más reciente por fecha y kilometraje). Si no existe ninguna, se usa el punto de partida del plan. Si tampoco existe, el estado es **Sin datos**.

La referencia es siempre el kilometraje y la fecha **reales** de la última ejecución, no los teóricos.

## 15.2 Por kilometraje

```text
Actividad: Cambio de aceite
Intervalo: 5,000 km

Última realización:
125,000 km

Próximo:
130,000 km
```

Si el kilometraje actual es:

```text
127,500 km
```

mostrar:

```text
Faltan 2,500 km
```

Si el kilometraje actual es:

```text
130,500 km
```

mostrar:

```text
Mantenimiento pendiente
```

Si después se registra la actividad a los 130,200 km, el próximo vencimiento pasa a:

```text
135,200 km
```

## 15.3 Por tiempo

```text
Próxima fecha = fecha de la última ejecución + intervalo de tiempo
```

Para intervalos en meses se usan meses de calendario. Si el día no existe en el mes resultante, se usa el último día de ese mes (por ejemplo, 31 de enero + 1 mes = 28 de febrero).

Se muestra el tiempo restante en días:

```text
Faltan 80 días
```

## 15.4 Por lo que ocurra primero

Cuando la actividad tiene ambos intervalos y la regla es "lo que ocurra primero", se calculan ambos criterios y el estado de la actividad es el más urgente de los dos.

Ejemplo:

```text
Vehículo: Hyundai Refine — Kilometraje actual: 127,500 km
Actividad: Cambio de aceite
Plan: cada 5,000 km o cada 6 meses — lo que ocurra primero

Última vez: 125,000 km — 10/06/2026

Por kilometraje: próximo a 130,000 km → faltan 2,500 km
Por tiempo:      próximo el 10/12/2026 → faltan 80 días

Estado: 🟢 OK (el más urgente de ambos criterios)
```

## 15.5 Regla fundamental

Actualizar el kilometraje NO significa que el mantenimiento se haya realizado.

Una actividad solo deja de estar pendiente cuando se registra una nueva ejecución de esa actividad.

Registrar una ejecución **anterior** a la última existente no cambia la referencia de cálculo.

## 15.6 Actividades sin intervalo

No todas las actividades tienen que tener intervalo.

Ejemplos:

```text
Cambio de batería
Cambio de alternador
Cambio de luminaria
Cambio de pastillas
Reparación de suspensión
```

Si una actividad no tiene intervalo en el plan del vehículo (o no forma parte del plan), no genera alertas ni estados. Sus ejecuciones se registran igualmente en el historial.

## 15.7 Cálculo derivado

Los vencimientos no se almacenan como datos definitivos: se calculan a partir del historial, del plan y del kilometraje actual. Por eso, al editar o eliminar un mantenimiento, o al cambiar el plan, los resultados se actualizan solos.

Los estados por tiempo también cambian con el paso de los días aunque no se registre nada. Por eso se recalculan al abrir la aplicación y diariamente en segundo plano.

---

# 16. Estados y alertas de mantenimiento

## 16.1 Estados

Cada elemento del plan tiene uno de estos estados:

### OK

La actividad todavía está dentro del intervalo normal.

### Próximo

Se encuentra dentro del umbral configurable de alerta.

### Pendiente

El kilometraje o la fecha programada ya fue alcanzado o superado y no se ha registrado una ejecución posterior de la actividad.

### Sin datos

No existe referencia de cálculo (ni ejecuciones ni punto de partida). No genera alertas.

No confundir el estado de una actividad programada con el historial de intervenciones ya realizadas.

## 16.2 Umbrales de alerta

Las alertas deben ser configurables.

Cada elemento del plan puede tener su propio umbral. Si no lo tiene, se usan los valores por defecto de Configuración.

Estrategias:

- Por kilometraje restante.
- Por porcentaje del intervalo.
- Por días restantes (para el criterio de tiempo).

Ejemplo por kilometraje:

```text
Actividad: Cambio de aceite
Intervalo: 5,000 km
Alertar cuando falten: 500 km
```

Ejemplo por porcentaje:

```text
Alertar al alcanzar el 90% del intervalo.
```

Ejemplo por tiempo:

```text
Alertar 15 días antes.
```

La configuración debe permitir elegir la estrategia.

## 16.3 Alertas por proximidad

Cuando:

```text
Próximo: 130,000 km
Actual: 129,500 km
```

generar alerta:

```text
El cambio de aceite de tu Hyundai Refine está próximo.
Faltan aproximadamente 500 km.
```

## 16.4 Alertas de mantenimiento pendiente

Si el kilometraje actual alcanza o supera el kilometraje programado (o se alcanzó la fecha) y no existe una ejecución posterior de la actividad:

```text
🔴 Mantenimiento pendiente
```

Ejemplo:

```text
Cambio de aceite
Programado: 130,000 km
Actual: 130,500 km

Estado:
PENDIENTE
```

## 16.5 Frecuencia y postergación

- La alerta de "Próximo" se envía una vez, al entrar en ese estado.
- La alerta de "Pendiente" se envía al entrar en ese estado y se repite con una frecuencia configurable (por defecto cada 7 días; se puede desactivar).
- El usuario puede **posponer** una alerta durante un número de días.
- La aplicación no debe enviar notificaciones duplicadas para el mismo estado.
- Tocar una notificación abre el detalle del vehículo y de la actividad correspondiente.

---

# 17. Recordatorios periódicos para registrar kilometraje

El usuario debe poder configurar recordatorios para actualizar el kilometraje.

Ejemplos:

- Diario.
- Cada 2 días.
- Cada 3 días.
- Semanal.
- Personalizado.

Ejemplo:

```text
Recordatorio:
Cada 3 días

Mensaje:
"Recuerda actualizar el kilometraje de tus vehículos."
```

Reglas:

- Se puede configurar la hora aproximada del recordatorio.
- Si el kilometraje ya se actualizó dentro del periodo configurado, el recordatorio no se muestra.
- Al tocar la notificación se abre directamente la actualización rápida de kilometraje.
- Solo aplica a vehículos activos.

Estas notificaciones deben implementarse inicialmente de forma local utilizando WorkManager/Notifications.

No depender de un servidor para los recordatorios locales.

## 17.1 Permisos y limitaciones de Android

- En Android 13 o superior se debe solicitar el permiso de notificaciones cuando el usuario active alertas o recordatorios. Si lo rechaza, la aplicación sigue funcionando y muestra las alertas dentro de la propia aplicación (dashboard e indicadores).
- Algunos fabricantes restringen las tareas en segundo plano. Por eso la aplicación recalcula los estados y alertas cada vez que se abre, además de la tarea diaria.
- La hora de las notificaciones es aproximada.

---

# 18. Documentación del vehículo

Debe existir un módulo independiente para gestionar documentos.

## 18.1 Tipos de documento

Los tipos de documento forman una lista configurable. Tipos iniciales:

- SOAT (físico o electrónico).
- Revisión técnica.
- Seguro vehicular.
- Tarjeta de propiedad (Tarjeta de Identificación Vehicular, física o electrónica — TIVe).
- Otros documentos configurables.

Cada tipo indica si tiene vencimiento. Por ejemplo, la tarjeta de propiedad no vence.

## 18.2 Datos del documento

Cada documento debe tener:

- Vehículo.
- Tipo de documento.
- Número/documento opcional.
- Fecha de emisión.
- Fecha de vencimiento, opcional para los tipos que no vencen.
- Observaciones.
- Archivo o fotografía opcional (imagen o PDF del documento).
- Imagen del código QR opcional (ver 18.3).

Los documentos sin fecha de vencimiento no generan alertas de vencimiento.

## 18.3 Documentos digitales y código QR

Muchos documentos vehiculares se emiten actualmente en formato digital y suelen incluir un código QR que permite verificarlos. Por ejemplo:

- SOAT electrónico.
- Certificado de revisión técnica.
- Póliza de seguro vehicular.
- Tarjeta de propiedad electrónica (TIVe).

Cada documento debe permitir registrar, de forma opcional, una imagen de su código QR.

### Formas de registrar el QR

- Tomar una fotografía con la cámara.
- Seleccionar una imagen de la galería (por ejemplo, una captura de pantalla del documento digital).
- Escanear el código con la cámara.
- Opcional: detectar el QR dentro del PDF adjunto al documento.

Cuando sea posible, el sistema debe leer (decodificar) el contenido del QR y guardarlo junto con la imagen.

Ejemplo:

```text
Documento: SOAT — Hyundai Refine
Imagen QR: registrada
Contenido QR: https://...
```

La lectura del QR debe realizarse en el propio dispositivo, sin depender de Internet (con ML Kit Barcode Scanning).

Si el QR no puede leerse, la imagen igualmente debe poder guardarse. El contenido decodificado es opcional.

### Mostrar el QR

Desde el detalle del documento debe existir la acción:

```text
[ Mostrar QR ]
```

que muestre el código:

- En pantalla completa.
- Con el brillo de la pantalla al máximo y la pantalla encendida mientras se muestra.
- Sin requerir conexión a Internet.

El objetivo es poder presentar el documento rápidamente cuando se solicite: control policial, planta de revisión técnica, aseguradora o taller.

Los documentos del vehículo y su QR deben ser accesibles en pocos pasos desde el dashboard del vehículo.

Si el contenido del QR es un enlace, se puede ofrecer opcionalmente:

```text
[ Abrir enlace de verificación ]
```

Esta acción sí requiere conexión.

### Almacenamiento del QR

- La imagen del QR se almacena como un archivo más del documento, en Supabase Storage y con una copia local en el dispositivo.
- La copia local es obligatoria para que el QR pueda mostrarse sin conexión.
- Cada documento registrado tiene su propio QR. Si se registra un nuevo documento del mismo tipo (por ejemplo, el SOAT del siguiente periodo), este tendrá su propio QR y el anterior se conserva con el documento anterior.

## 18.4 Renovación de documentos

Cada documento tiene la acción:

```text
[ Renovar ]
```

Al renovar:

- Se crea un nuevo documento del mismo tipo, con los datos precargados para que el usuario los modifique (nuevo número, fechas, archivos y QR).
- El documento anterior queda como **histórico**: se conserva con sus archivos y su QR, pero deja de generar alertas.
- El dashboard y los listados muestran por defecto solo el documento **vigente** de cada tipo. Los históricos se consultan desde el detalle o con un filtro.

---

# 19. Alertas de documentación

Los documentos con fecha de vencimiento deben generar alertas.

El usuario debe poder configurar los días de anticipación, de forma global y por tipo de documento.

Ejemplo:

```text
Alertar:
30 días antes
15 días antes
7 días antes
1 día antes
```

Ejemplo de notificación:

```text
El SOAT del Hyundai Refine vence en 15 días.
```

Si está vencido:

```text
🔴 SOAT vencido
```

Reglas:

- Cada aviso de anticipación se envía una sola vez.
- Los documentos vencidos vuelven a avisar con una frecuencia configurable (por defecto cada 7 días) hasta que se renueven o se archiven.
- Los documentos históricos y los de tipos sin vencimiento no generan alertas.
- Aplican las mismas consideraciones de permisos y ejecución en segundo plano de la sección 17.1.

---

# 20. Dashboard

## 20.1 Dashboard por vehículo

Cada vehículo debe tener un dashboard.

Ejemplo:

```text
HYUNDAI REFINE
130,250 km

MANTENIMIENTOS

🟢 Al día: 5
🟡 Próximos: 2
🔴 Pendientes: 1
⚪ Sin datos: 1

PRÓXIMOS MANTENIMIENTOS

Cambio de aceite
Faltan 750 km

Cambio de pastillas
Faltan 2,300 km

Revisión de frenos
Faltan 45 días

DOCUMENTACIÓN

🟢 Seguro
🟡 SOAT — vence en 18 días
🔴 Revisión técnica — vencida
⚪ Tarjeta de propiedad — sin vencimiento
```

Los próximos mantenimientos se ordenan por urgencia.

También mostrar:

- Último mantenimiento.
- Próximo mantenimiento.
- Último kilometraje registrado.
- Costos recientes.
- Historial reciente.
- Acceso rápido a los documentos y a "Mostrar QR".
- Indicador de sincronización.

## 20.2 Requiere atención (todos los vehículos)

La pantalla de Inicio debe incluir una sección global **"Requiere atención"** que reúna, de todos los vehículos activos:

- Actividades pendientes o próximas.
- Documentos vencidos o por vencer.

Así, las alertas de un vehículo que no está seleccionado no pasan desapercibidas.

---

# 21. Flujo principal de navegación

La aplicación puede tener como navegación principal:

```text
Inicio
Vehículos
Mantenimientos
Documentos
Configuración
```

## Inicio / Dashboard

Mostrar:

- Requiere atención (todos los vehículos).
- Vehículo seleccionado.
- Kilometraje.
- Mantenimientos próximos.
- Mantenimientos pendientes.
- Documentos próximos a vencer.
- Últimos mantenimientos.

## Vehículos

Permitir:

- Listar.
- Crear.
- Editar.
- Consultar detalle.
- Actualizar kilometraje.
- Consultar el historial de kilometraje.
- Administrar el plan de mantenimiento del vehículo.
- Marcar como vendido/dado de baja.

## Mantenimientos

Permitir:

- Registrar.
- Editar y eliminar.
- Consultar historial.
- Filtrar por vehículo.
- Filtrar por tipo.
- Consultar detalle.

## Documentos

Permitir:

- Registrar.
- Editar.
- Renovar.
- Consultar.
- Adjuntar archivo/fotografía.
- Registrar la imagen del código QR (cámara, galería o escaneo).
- Mostrar el QR en pantalla completa, también sin conexión.
- Ver vencimientos.
- Consultar históricos.

## Configuración

Permitir administrar:

- Actividades (con sus valores por defecto de periodicidad).
- Servicios (plantillas).
- Repuestos.
- Tipos de documento.
- Umbrales de alertas por defecto.
- Frecuencia y hora del recordatorio de kilometraje.
- Preferencias de notificaciones.
- Cuenta (Google) y cierre de sesión.
- Estado de sincronización y sincronización manual.

## Datos iniciales

Para no empezar con la aplicación vacía, se precargan datos de ejemplo que el usuario puede editar o desactivar:

- Actividades comunes, con intervalos por defecto sugeridos.
- Servicios (plantillas) típicos: 5,000, 10,000, 20,000 y 40,000 km.
- Tipos de documento: SOAT, revisión técnica, seguro vehicular, tarjeta de propiedad.

---

# 22. Base de datos — modelo conceptual

El modelo debe contemplar como mínimo:

```text
VEHICULO
    |
    +---- PLAN_ITEM (actividad + periodicidad para este vehículo)
    |
    +---- MANTENIMIENTO
    |          |
    |          +---- MANTENIMIENTO_ACTIVIDAD
    |          |
    |          +---- MANTENIMIENTO_REPUESTO
    |          |
    |          +---- MANTENIMIENTO_ARCHIVO
    |
    +---- DOCUMENTO
    |          |
    |          +---- DOCUMENTO_ARCHIVO (foto / PDF / QR)
    |
    +---- KILOMETRAJE
```

Maestros:

```text
ACTIVIDAD  (con periodicidad por defecto)

SERVICIO
    |
    +---- SERVICIO_ACTIVIDAD

REPUESTO

TIPO_DOCUMENTO
```

Estructura conceptual de tablas:

```text
vehicles
activities
services
service_activities
vehicle_plan_items
maintenances
maintenance_activities
parts
maintenance_parts
maintenance_files
vehicle_mileage
document_types
vehicle_documents
vehicle_document_files
user_settings
```

Notas:

- `vehicle_plan_items` guarda, por vehículo y actividad: intervalo de kilometraje, intervalo de tiempo y su unidad, regla, configuración de alerta, estado activo y punto de partida (kilometraje y fecha de la última vez).
- `vehicle_mileage` guarda cada lectura: vehículo, kilometraje, fecha/hora y origen (manual, mantenimiento o inicial).
- `vehicle_documents` referencia al documento que lo reemplaza cuando fue renovado (si tiene reemplazo, es histórico).
- `vehicle_document_files` guarda los archivos de cada documento (foto, PDF o imagen QR), indicando el tipo de archivo y, en el caso del QR, el contenido decodificado opcional.
- `user_settings` guarda umbrales por defecto, frecuencia de recordatorios y preferencias.
- Datos exclusivamente locales (no se sincronizan): estado de las alertas ya notificadas y sus postergaciones, cola de sincronización y cola de archivos por subir.

## Columnas comunes de las tablas sincronizables

- `id`: UUID generado en el dispositivo.
- `user_id`: propietario del registro.
- `created_at` y `updated_at`: fechas de auditoría. `updated_at` lo establece el servidor.
- `deleted_at`: borrado lógico (ver 25.15).
- En Room, además: estado de sincronización (ver 25.2).

## Convenciones de datos

- Importes: números enteros en **céntimos** (`bigint` en PostgreSQL, `Long` en Kotlin), tanto en la base local como en Supabase, para evitar errores de redondeo y conversiones. Nunca `Double` ni `Float` para dinero.
- Fechas de mantenimientos y documentos: tipo fecha (`DATE`), sin hora ni zona horaria, para evitar desfases de un día.
- Marcas de tiempo de auditoría y lecturas de kilometraje: fecha y hora en UTC (`timestamptz`).
- Kilometraje: entero mayor o igual a 0.

---

# 23. Relaciones principales

```text
VEHICULO 1 ---- N MANTENIMIENTOS

VEHICULO 1 ---- N PLAN_ITEMS

ACTIVIDAD 1 ---- N PLAN_ITEMS

SERVICIO 1 ---- N MANTENIMIENTOS (opcional)

SERVICIO N ---- N ACTIVIDADES

MANTENIMIENTO N ---- N ACTIVIDADES

MANTENIMIENTO N ---- N REPUESTOS

MANTENIMIENTO 1 ---- N ARCHIVOS

VEHICULO 1 ---- N DOCUMENTOS

TIPO_DOCUMENTO 1 ---- N DOCUMENTOS

DOCUMENTO 1 ---- N ARCHIVOS (foto / PDF / QR)

VEHICULO 1 ---- N REGISTROS_KILOMETRAJE
```

No confundir estas relaciones:

- **Servicio ↔ actividades**: actividades esperadas de la plantilla.
- **Mantenimiento ↔ actividades**: actividades **efectivamente realizadas**.
- **Plan del vehículo ↔ actividades**: periodicidad de cada actividad en ese vehículo.

---

# 24. Seguridad Supabase

La aplicación debe utilizar autenticación de Supabase con Google como proveedor.

Implementar Row Level Security (RLS) en todas las tablas: cada usuario debe poder acceder únicamente a los registros cuyo `user_id` coincide con su usuario autenticado.

Todos los datos pertenecen a un único usuario. No se contempla compartir vehículos.

No colocar claves secretas de Supabase dentro del código fuente ni del APK. Utilizar únicamente las credenciales públicas apropiadas para el cliente Android (URL y clave pública/anon) y apoyarse en las políticas RLS. Nunca usar la clave `service_role` en la aplicación.

## Archivos

Los documentos contienen datos personales.

- El almacenamiento debe ser **privado**, con políticas que limiten el acceso a la carpeta del propio usuario.
- No se generan enlaces públicos.
- Las copias locales se guardan en el almacenamiento privado de la aplicación.

---

# 25. Funcionamiento offline y sincronización

La aplicación debe permitir registrar y consultar información aunque el dispositivo no tenga conexión a Internet.

El modo offline es un requisito funcional del aplicativo y forma parte de la Fase 1: toda la aplicación se construye sobre Room como fuente de verdad, no se agrega después.

## 25.1 Operación sin conexión

Cuando no exista conexión a Internet, el usuario debe poder como mínimo:

- Consultar los vehículos previamente sincronizados.
- Consultar el historial previamente disponible en el dispositivo.
- Actualizar el kilometraje.
- Registrar mantenimientos preventivos.
- Registrar mantenimientos correctivos.
- Registrar actividades realizadas.
- Registrar repuestos.
- Registrar costos.
- Registrar taller/lugar y distrito.
- Registrar documentos y sus datos.
- Consultar los documentos registrados y mostrar su código QR (copia local).
- Administrar el plan de mantenimiento de cada vehículo.
- Consultar estados, dashboard y alertas (se calculan localmente).
- Programar o modificar información que pueda almacenarse localmente.

Los registros creados offline deben guardarse primero en la base de datos local mediante Room.

No se debe perder información si el usuario cierra la aplicación antes de recuperar la conexión.

El primer inicio de sesión sí requiere conexión (ver sección 4).

## 25.2 Estado de sincronización

Cada registro que pueda sincronizarse con Supabase debe manejar un estado local de sincronización.

Estados sugeridos:

```text
SYNCED
PENDING
SYNCING
ERROR
```

Significado:

- `SYNCED`: el registro ya fue enviado correctamente a Supabase.
- `PENDING`: el registro fue creado/modificado localmente y todavía está pendiente de sincronización.
- `SYNCING`: el sistema está intentando sincronizarlo.
- `ERROR`: ocurrió un error durante la sincronización y debe intentarse nuevamente.

## 25.3 Indicador visual

La aplicación debe mostrar un indicador pequeño y discreto del estado de sincronización.

Ejemplo:

```text
🟢 Sincronizado
```

```text
🟡 Pendiente de sincronización
```

```text
🔄 Sincronizando...
```

```text
🔴 Error de sincronización
```

No debe ocupar demasiado espacio en la interfaz.

Puede aparecer en:

- Dashboard.
- Detalle del mantenimiento.
- Historial.
- Barra superior o sección de estado.

También puede existir un indicador general:

```text
☁ Sincronizado
```

o:

```text
☁ 3 registros pendientes
```

## 25.4 Sincronización automática

Cuando el dispositivo recupere la conexión:

```text
Internet disponible
       ↓
Detectar conexión
       ↓
Buscar registros pendientes
       ↓
Enviar a Supabase
       ↓
Confirmar operación
       ↓
Actualizar estado local a SYNCED
```

La sincronización debe ejecutarse automáticamente en segundo plano utilizando mecanismos apropiados de Android, por ejemplo WorkManager.

La sincronización tiene dos sentidos: **envío** de los cambios locales y **descarga** de los cambios remotos (ver 25.13).

### Sincronización periódica y actividad del proyecto

Además de sincronizar cuando hay cambios pendientes, la aplicación ejecuta una sincronización **periódica** (WorkManager, con conexión disponible, unas dos veces al día). Aunque no haya nada que enviar, siempre realiza la descarga de cambios remotos, que es una consulta real a la base de datos.

Esto tiene dos propósitos:

- Mantener los datos al día.
- Generar actividad regular en el proyecto de Supabase, porque el plan gratuito puede pausar los proyectos con poca actividad en 7 días (ver sección 33). Según la documentación de Supabase, unas pocas consultas al día durante la semana suelen bastar. Esto no lo garantiza: la única garantía es el plan Pro.

La sincronización periódica se ejecuta aunque el usuario no abra la aplicación, salvo que el sistema o el fabricante del celular restrinja las tareas en segundo plano. Si el proyecto llegara a pausarse, se reactiva desde el panel de Supabase (Supabase permite restaurar un proyecto pausado durante 1 año). Mientras tanto, la aplicación sigue funcionando con sus datos locales.

## 25.5 Reintentos

Si una sincronización falla:

```text
PENDING
   ↓
SYNCING
   ↓
ERROR
```

el sistema debe conservar los datos localmente y reintentar posteriormente.

No eliminar ni marcar como sincronizado un registro hasta recibir confirmación de que la operación en Supabase fue exitosa.

Los reintentos deben contemplar errores temporales de red.

## 25.6 Evitar duplicados

La sincronización debe utilizar identificadores únicos generados localmente para cada registro.

Ejemplo:

```text
UUID
```

De esta manera, si un registro se intenta enviar nuevamente después de un fallo de conexión, no debe crearse un duplicado en Supabase.

La operación de sincronización debe ser idempotente: el envío se realiza como *upsert* por `id`.

## 25.7 Conflictos

La primera versión utiliza una estrategia sencilla:

- Los registros nuevos creados offline se consideran propiedad de la operación local hasta sincronizarse.
- Para modificaciones del mismo registro realizadas en distintos dispositivos, prevalece la última modificación según `updated_at` (última escritura gana).
- Como inicialmente se contempla un solo usuario y normalmente un solo dispositivo, no se implementa resolución avanzada de conflictos.
- La estructura debe permitir cambiar esta estrategia en el futuro.

## 25.8 Estado general de conectividad

La aplicación debe detectar si existe conexión a Internet.

Cuando no exista conexión, puede mostrar:

```text
📴 Sin conexión
Los cambios se guardarán y sincronizarán automáticamente cuando vuelva Internet.
```

Cuando vuelva la conexión:

```text
🌐 Conexión restaurada
Sincronizando cambios...
```

Al finalizar:

```text
✓ Todo sincronizado
```

## 25.9 Contador de pendientes

Si existen registros pendientes:

```text
☁ 3 pendientes
```

Al pulsar el indicador, opcionalmente se puede mostrar:

```text
Sincronización

3 registros pendientes

• Mantenimiento — Hyundai Refine
• Actualización de kilometraje — JAC Refine
• Documento SOAT — Hyundai Refine

[ Sincronizar ahora ]
```

Debe existir opcionalmente una acción manual:

```text
Sincronizar ahora
```

aunque la sincronización automática debe ser el comportamiento principal.

## 25.10 Datos locales y Supabase

La arquitectura debe considerar a Room como fuente local de trabajo y a Supabase como fuente remota sincronizada.

Conceptualmente:

```text
                  INTERNET
                     │
                     ▼
                SUPABASE
                     ▲
                     │
              Sincronización
                     │
                     ▼
                 ROOM
                     ▲
                     │
                     ▼
               ANDROID APP
```

El usuario debe poder continuar trabajando sin conexión.

La aplicación no debe bloquear el registro de información únicamente porque Supabase no esté disponible.

## 25.11 Regla fundamental

La experiencia esperada es:

```text
CON INTERNET

Registrar mantenimiento
        ↓
Room
        ↓
Supabase
        ↓
🟢 Sincronizado
```

Y:

```text
SIN INTERNET

Registrar mantenimiento
        ↓
Room
        ↓
🟡 Pendiente
        ↓
Se recupera Internet
        ↓
Sincronización automática
        ↓
Supabase
        ↓
🟢 Sincronizado
```

Este comportamiento se aplica a todos los registros del aplicativo.

## 25.12 Archivos

Las fotografías, PDF e imágenes QR se sincronizan mediante su propia cola:

- Al registrar un archivo, se guarda primero en el almacenamiento local de la aplicación y queda pendiente de subida.
- Se suben a Supabase Storage cuando haya conexión, con reintentos.
- El registro del archivo en la base de datos se marca como sincronizado solo cuando la subida terminó correctamente.
- La copia local se conserva siempre para las imágenes QR y los documentos, y se puede descargar de nuevo si falta (por ejemplo, tras reinstalar).
- Las imágenes se reducen de tamaño y se comprimen antes de subirlas.
- Los archivos se guardan en Storage con una ruta que incluye el usuario, el vehículo y el documento o mantenimiento al que pertenecen.

## 25.13 Descarga de cambios remotos

Además de enviar cambios, la sincronización debe descargar los cambios remotos:

- **Descarga inicial**: al iniciar sesión en un dispositivo nuevo o tras reinstalar, se descargan todos los datos del usuario y los archivos necesarios (al menos las imágenes QR y documentos).
- **Descarga incremental**: en adelante, solo los registros modificados desde la última sincronización (según `updated_at`).

## 25.14 Orden y unidad de sincronización

- Se envían primero los registros "padre" y luego los dependientes (por ejemplo, el vehículo antes que sus mantenimientos).
- Un mantenimiento y sus actividades, repuestos y adjuntos se envían como una unidad. El mantenimiento no se marca como sincronizado hasta que todas sus partes lo estén.

## 25.15 Borrados

Los borrados son lógicos: el registro se marca con `deleted_at` y se sincroniza como una modificación más. Los registros borrados no se muestran ni se consideran en los cálculos.

## 25.16 Cierre de sesión

Ver sección 4: se advierte si hay pendientes antes de cerrar sesión, y al cerrar sesión se limpian los datos locales.

---

# 26. Almacenamiento de documentos e imágenes

Utilizar Supabase Storage para:

- Fotografías de vehículos.
- Fotografías y adjuntos de mantenimientos (boletas, facturas, repuestos).
- SOAT.
- Revisión técnica.
- Pólizas.
- Tarjeta de propiedad.
- Imágenes de códigos QR de documentos digitales.
- Otros documentos.

Los archivos deben relacionarse mediante registros de base de datos.

No almacenar archivos grandes directamente dentro de columnas PostgreSQL.

Los archivos de documentos, incluida la imagen del QR, deben conservar además una copia local en el dispositivo para poder consultarse sin conexión.

El almacenamiento es privado (ver sección 24) y los archivos se sincronizan mediante su propia cola (ver 25.12).

## 26.1 Decisión: todos los archivos en Supabase Storage

Todos los archivos se guardan en Supabase Storage. No se utiliza Google Drive del usuario: agregaría un segundo servicio, otra cola de sincronización y permisos adicionales de Google, sin necesidad para el volumen previsto.

La subida de archivos debe quedar detrás de una capa reemplazable (por ejemplo, una interfaz `FileStorage`), de modo que se pueda cambiar de servicio en el futuro sin modificar el resto de la aplicación.

## 26.2 Reglas de archivos

- Tipos permitidos: imágenes (JPG, PNG, WebP) y PDF.
- Tamaño máximo por archivo: 10 MB (Supabase permite hasta 50 MB en el plan gratuito). Las imágenes se reducen y comprimen antes de subirlas, por lo que normalmente pesan entre 300 y 500 KB.
- Si un archivo supera el límite, la aplicación lo informa y no lo adjunta.

## 26.3 Cupos de Supabase (plan gratuito)

La base de datos y los archivos tienen cupos separados:

- Base de datos: 500 MB.
- Archivos: 1 GB.
- Descargas: 5 GB al mes.

Para el uso personal previsto, estos cupos son más que suficientes (estimación: 10 a 15 MB de archivos por vehículo al año).

En Configuración se muestra el **espacio de archivos utilizado** frente al cupo, con un aviso al superar el 80%.

## 26.4 Respaldo

Como respaldo adicional, se puede ofrecer más adelante una función "Exportar respaldo" que guarde los archivos y datos en el almacenamiento que el usuario elija, por ejemplo Google Drive, mediante el menú de compartir de Android (no requiere permisos adicionales de Google).

---

# 27. Alcance

## 27.1 No incluir inicialmente

No incluir en el MVP:

- Gestión de combustible.
- Gestión de lavado.
- GPS.
- Geolocalización automática.
- Integración con talleres externos.
- Facturación electrónica.
- Pagos.
- Chat.
- Aplicación web.
- API .NET propia.
- SQL Server.
- Panel administrativo web.
- Vehículos compartidos y múltiples usuarios sobre un mismo vehículo.
- Inicio de sesión con email y contraseña.
- Publicación en Play Store (política de privacidad, eliminación de cuenta desde la aplicación y demás requisitos de la tienda).

Estas funcionalidades podrían evaluarse posteriormente.

## 27.2 Ideas para evaluar más adelante

No forman parte del MVP; se registran para no perderlas:

- Licencia de conducir (es un documento de la persona, no del vehículo).
- Vehículos con doble combustible (por ejemplo, gasolina y GNV/GLP) y certificación anual de gas.
- Exportar el historial de mantenimiento a PDF (útil al vender el vehículo).
- Teléfono de emergencia del seguro con botón "Llamar".
- Costo de los documentos (SOAT, seguro) para incluirlo en el gasto total del vehículo.
- Estimar la fecha del próximo mantenimiento según el promedio de kilómetros por día.
- Sugerir la plantilla de servicio que mejor cubre las actividades próximas o pendientes.
- Bloqueo de la sección de documentos con huella o PIN.
- Cambio de odómetro.

---

# 28. Recomendaciones de UX

La interfaz debe ser:

- Limpia.
- Simple.
- Rápida.
- Orientada a uso móvil.
- Con pocos pasos para registrar un mantenimiento.
- Utilizar Material 3.
- Mostrar claramente estados mediante iconos, etiquetas y colores.
- Evitar formularios innecesariamente extensos.
- En español, con los textos en recursos para facilitar otros idiomas en el futuro.

El registro de mantenimiento debe poder realizarse rápidamente.

Flujo ideal:

```text
Seleccionar vehículo
       ↓
Seleccionar tipo
       ↓
Seleccionar servicio (si corresponde)
       ↓
Cargar actividades
       ↓
Marcar actividades realizadas
       ↓
Agregar repuestos (opcional)
       ↓
Ingresar costos
       ↓
Ingresar taller/distrito (opcional)
       ↓
Guardar
```

---

# 29. Ejemplos completos

## Caso 0 — Primer uso de un vehículo con historial previo

Vehículo:

```text
Hyundai Refine
Kilometraje actual: 130,250 km
```

Plan de mantenimiento (creado desde los valores por defecto de las actividades):

```text
Cambio de aceite          cada 5,000 km o 6 meses
                          Última vez: 125,000 km — 10/06/2026
                          → Próximo: 130,000 km / 10/12/2026

Cambio de filtro de aire  cada 10,000 km
                          Última vez: "Empezar a contar desde hoy"
                          → Próximo: 140,250 km

Revisión de frenos        cada 12 meses
                          Sin datos (el usuario aún no sabe cuándo fue)
```

## Caso 1 — Preventivo

Vehículo:

```text
Hyundai Refine
```

Tipo:

```text
Preventivo
```

Servicio:

```text
Servicio 5,000 km
```

Kilometraje:

```text
130,250 km
```

Actividades:

```text
✓ Cambio de aceite
✓ Cambio de filtro de aceite
✗ Cambio de filtro de aire
✓ Revisión de frenos
✓ Revisión de niveles
```

Repuestos:

```text
Filtro de aceite
Aceite de motor
```

Costos:

```text
Mano de obra: S/ 100
Repuestos: S/ 180
Otros: S/ 20
Total: S/ 300
```

Lugar:

```text
Taller: Lubricentro ABC
Distrito: Comas
```

Resultado:

```text
Mantenimiento registrado correctamente.

Próximos vencimientos:
- Cambio de aceite:        135,250 km
- Cambio de filtro de aceite: 135,250 km
- Revisión de frenos:      según su intervalo en el plan

Cambio de filtro de aire: no se realizó, conserva su estado anterior.
Revisión de niveles: no tiene intervalo en el plan, no genera alertas.
```

## Caso 2 — Correctivo

Vehículo:

```text
Hyundai Refine
```

Tipo:

```text
Correctivo
```

Motivo:

```text
Falla del alternador
```

Kilometraje:

```text
130,800 km
```

Trabajo realizado:

```text
Cambio de alternador
```

Repuesto:

```text
Alternador
```

Costos:

```text
Mano de obra: S/ 150
Repuestos: S/ 500
Otros: S/ 0
Total: S/ 650
```

Lugar:

```text
Taller: Taller XYZ
Distrito: Los Olivos
```

Este registro no genera un próximo mantenimiento por kilometraje, salvo que la actividad realizada tenga un intervalo configurado en el plan del vehículo.

## Caso 3 — Documento digital con QR

```text
Vehículo: Hyundai Refine
Documento: SOAT electrónico
Emisión: 05/10/2025 — Vencimiento: 05/10/2026
Archivo: PDF del certificado
QR: captura de pantalla del certificado, contenido leído del QR

Alertas: 30, 15, 7 y 1 día antes del vencimiento.

Al renovar (05/10/2026):
  → se crea el nuevo SOAT con su propio PDF y QR
  → el SOAT anterior queda como histórico, sin alertas
```

---

# 30. Consideraciones de arquitectura para el desarrollo

La implementación debe ser modular.

El identificador de aplicación (`applicationId`) provisional es `com.egrados.carlog`. Si algún día se publica en Play Store, debe reemplazarse **antes** de la primera publicación por el identificador definitivo, porque después ya no se puede cambiar. Conviene evitar dependencias innecesarias del nombre del paquete para que ese cambio sea sencillo (y recordar que también se debe actualizar el cliente Android de Google Cloud).

Paquetes sugeridos (el paquete raíz coincide con el `applicationId`):

```text
com.egrados.carlog

├── data
│   ├── local        (Room: entidades, DAO, base de datos)
│   ├── remote       (supabase-kt: modelos y fuentes de datos remotas)
│   ├── sync         (motor de sincronización, cola, workers)
│   ├── mapper
│   └── repository
│
├── domain
│   ├── model
│   └── usecase      (cálculo de vencimientos, validación de kilometraje, etc.)
│
├── ui
│   ├── theme
│   ├── navigation
│   ├── components
│   ├── auth
│   ├── dashboard
│   ├── vehicles
│   ├── plan
│   ├── maintenance
│   ├── documents
│   ├── services
│   ├── activities
│   ├── parts
│   └── settings
│
├── di               (módulos de Hilt)
└── util
```

La estructura exacta puede ajustarse durante la implementación, pero se debe mantener separación entre:

- UI.
- Lógica de negocio.
- Persistencia.
- Acceso remoto.
- Sincronización.
- Modelos.

La lógica de negocio crítica debe estar en Kotlin puro (sin depender de Android) para poder probarla con pruebas unitarias:

- Cálculo de vencimientos y estados.
- Validación cronológica de kilometraje.
- Reglas de alertas.

---

# 31. Prioridad de desarrollo

Desarrollar por fases.

## Fase 0 — Preparación

- `applicationId` provisional: `com.egrados.carlog`.
- Crear la estructura de carpetas: `C:\Erick\Proyectos\AppCarLog\app` y `...\documentacion`.
- Crear el proyecto en Supabase (a cargo del usuario, con guía).
- Crear el proyecto y las credenciales OAuth en Google Cloud (a cargo del usuario, con guía).
- Crear la firma (keystore) de la aplicación y respaldarla.
- Crear el repositorio Git en `C:\Erick\Proyectos\AppCarLog`, de modo que incluya el código y la documentación.

## Fase 1 — Base

- Proyecto Android en Kotlin.
- Jetpack Compose, Material 3, Navigation Compose, Hilt.
- Room como fuente de verdad.
- Supabase: cliente, estructura de base de datos, políticas RLS, almacenamiento privado y scripts SQL versionados (carpeta `supabase` en el repositorio).
- Inicio de sesión con Google y alta automática del usuario con sus datos iniciales (ver sección 4).
- **Cimientos del modo offline**: convenciones de datos (UUID, `user_id`, `updated_at`, `deleted_at`), estados de sincronización, motor de sincronización (envío y descarga), WorkManager, detección de conectividad e indicador de sincronización.

## Fase 2 — Vehículos

- CRUD de vehículos (validando el motor de sincronización con la primera entidad real).
- Kilometraje.
- Historial de kilometraje con validación cronológica.
- Vehículos vendidos/dados de baja.

## Fase 3 — Maestros

- Actividades (con periodicidad por defecto).
- Servicios (plantillas) y asociación servicio-actividad.
- Repuestos.
- Tipos de documento.
- Datos iniciales precargados.

## Fase 4 — Plan de mantenimiento por vehículo

- Plan por vehículo.
- Creación desde valores por defecto.
- Punto de partida (última vez / empezar a contar desde hoy).

## Fase 5 — Mantenimientos

- Preventivos.
- Correctivos.
- Actividades realizadas y actividades adicionales.
- Repuestos.
- Costos.
- Taller/distrito.
- Adjuntos.
- Historial, edición y eliminación.

## Fase 6 — Vencimientos y dashboard

- Cálculo de vencimientos por actividad.
- Estados de mantenimiento.
- Dashboard por vehículo.
- Sección "Requiere atención" en Inicio.
- Próximos, pendientes e historial reciente.

## Fase 7 — Alertas

- Alertas por kilometraje, tiempo y porcentaje.
- Alertas de mantenimiento pendiente.
- Postergación y frecuencia de repetición.
- Recordatorios para registrar kilometraje.
- Permisos de notificaciones.

## Fase 8 — Documentos

- SOAT, revisión técnica, seguros, tarjeta de propiedad y otros.
- Archivos/imágenes y su sincronización.
- Registro y lectura de código QR.
- Mostrar QR en pantalla completa (sin conexión).
- Renovación de documentos.
- Alertas de documentos.

## Fase 9 — Mejoras

- Reportes.
- Estadísticas de costos.
- Mejoras visuales.
- Generación del APK firmado para instalación directa.
- Elementos de la sección 27.2 que se decida incorporar.

---

# 32. Resultado esperado

El resultado final debe ser una aplicación Android funcional que permita al usuario conocer, para cada vehículo:

```text
¿Cuántos kilómetros tiene?

¿Qué mantenimiento se hizo?

¿Cuándo se hizo?

¿Qué actividades se realizaron?

¿Cuándo fue la última vez que se realizó cada actividad?

¿Qué repuestos se utilizaron?

¿Cuánto costó?

¿Dónde se realizó?

¿Qué mantenimiento corresponde próximamente?

¿Qué mantenimiento está pendiente?

¿Qué documentos están por vencer?

¿Puedo mostrar el QR de un documento cuando me lo pidan?

¿Cuánto se ha gastado en mantenimiento?
```

La aplicación debe priorizar simplicidad de uso, claridad de información y facilidad de configuración.

La lógica de actividades, planes, intervalos, alertas y documentos debe ser configurable y no estar codificada de forma rígida.

---

# 33. Prerrequisitos y entorno

Elementos que el usuario debe preparar o decidir antes de iniciar la Fase 1:

- Cuenta de Google y proyecto de Google Cloud para las credenciales de inicio de sesión.
- Proyecto de Supabase (plan gratuito: 2 proyectos, 500 MB de base de datos, 1 GB de almacenamiento, 5 GB de descargas al mes y 50,000 usuarios activos al mes). En el plan gratuito, Supabase puede pausar los proyectos con poca actividad en 7 días. La aplicación mitiga esto con una sincronización periódica (ver 25.4), que no lo garantiza: solo el plan Pro (25 dólares al mes) garantiza que nunca se pause. Si el proyecto se pausa, se reactiva desde el panel de Supabase durante 1 año; mientras tanto la aplicación sigue funcionando sin conexión, pero no sincroniza. Con 1 GB de almacenamiento, conviene comprimir las imágenes antes de subirlas (ver 26.2).
- `applicationId` provisional `com.egrados.carlog`; reemplazarlo por el definitivo antes de publicar en Play Store.
- Firma (keystore) de la aplicación, con su contraseña respaldada en un lugar seguro. Perderla impide actualizar la aplicación instalada y romper el inicio de sesión con Google.
- Ubicación del proyecto: `C:\Erick\Proyectos\AppCarLog` (fuera de OneDrive, porque su sincronización y las rutas largas suelen causar problemas al compilar Android).
- Estructura de carpetas: `app` (proyecto Android) y `documentacion` (archivos Markdown). En la Fase 1 se agregará `supabase` (scripts SQL).
- Repositorio Git en `C:\Erick\Proyectos\AppCarLog`. Al estar fuera de OneDrive no hay respaldo automático en la nube: conviene subir el repositorio a un servicio remoto privado (por ejemplo, GitHub).
- Android Studio y Android SDK: ya detectados en el equipo; se verificarán sus versiones al crear el proyecto.
- El celular donde se instalará debe tener Android 8.0 o superior y permitir la instalación de aplicaciones desde fuera de Play Store (depuración USB o APK).
