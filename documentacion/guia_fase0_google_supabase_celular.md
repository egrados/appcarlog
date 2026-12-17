# Guía de la Fase 0 — Configuración de Google Cloud, Supabase y celular

> Esta guía la haces tú (yo no puedo crear cuentas ni introducir contraseñas). Los nombres exactos de los menús pueden variar un poco porque Google y Supabase los cambian con frecuencia. Si algo no coincide, dime qué ves y lo ajustamos.

## Qué NO debes compartir nunca (ni conmigo)

| Dato | Dónde aparece |
|---|---|
| Contraseña de la base de datos | Al crear el proyecto de Supabase |
| Clave `service_role` / `secret` | Supabase → API Keys |
| Client Secret del cliente Web | Google Cloud |
| Contraseñas del keystore de firma | Al crear la firma de la app |

El Client Secret solo se pega **directamente en el panel de Supabase**. La aplicación nunca lo lleva.

## Qué SÍ necesito que me envíes

| Dato | Es público | Para qué |
|---|---|---|
| Project URL de Supabase (`https://xxxx.supabase.co`) | Sí | Conectar la app |
| Clave pública (Publishable key / anon key) de Supabase | Sí (está pensada para ir en la app) | Conectar la app |
| Client ID del cliente **Web** de Google | Sí | Inicio de sesión con Google |
| Versión de Android de tu celular | Sí | Confirmar `minSdk` |

---

## Parte A — Google Cloud (inicio de sesión con Google)

Usa tu cuenta personal de Google.

1. Entra a <https://console.cloud.google.com> e inicia sesión. Acepta los términos si te los pide. No necesitas activar facturación.
2. Arriba, en el selector de proyectos, elige **Proyecto nuevo**. Nombre: `AppCarLog`. Crea el proyecto y selecciónalo.
3. Configura la pantalla de consentimiento (menú **APIs y servicios → Pantalla de consentimiento de OAuth**, o **Google Auth Platform**):
   - Nombre de la aplicación: `AppCarLog`.
   - Correo de asistencia y de contacto: tu correo.
   - Público / tipo de usuario: **Externo**.
   - Deja solo los permisos básicos (email, perfil y openid). No agregues más.
   - Mientras la app esté en modo "Prueba", agrega tu correo (y el de cualquier otra persona que la use) en **Usuarios de prueba**.
4. Crea el cliente **Web** (menú **Credenciales → Crear credenciales → ID de cliente de OAuth**):
   - Tipo de aplicación: **Aplicación web**. Nombre: `AppCarLog Web`.
   - En "URI de redireccionamiento autorizados" pega la URL de callback de tu proyecto de Supabase:

     ```text
     https://<tu-proyecto>.supabase.co/auth/v1/callback
     ```
   - Al crearlo verás el **Client ID** y el **Client Secret**. Guarda el secreto en tu gestor de contraseñas. Envíame solo el Client ID.
5. Crea el cliente **Android** (otra vez **Crear credenciales → ID de cliente de OAuth**):
   - Tipo de aplicación: **Android**. Nombre: `AppCarLog Android (debug)`.
   - Nombre del paquete: `com.egrados.carlog`
   - Huella digital del certificado SHA-1 (la de depuración de tu equipo, ya calculada):

     ```text
     2C:A8:FA:E7:E4:65:32:61:77:DE:6A:FF:57:76:DB:AE:DE:FA:17:6C
     ```

   - Más adelante, para el APK definitivo, se creará otro cliente Android con la huella SHA-1 de la firma de versión final. Si algún día se publica en Play Store, también habrá que agregar la huella de la firma de Google Play y el nuevo nombre de paquete.

> Nota: mientras la pantalla de consentimiento esté en modo "Prueba", solo pueden iniciar sesión los usuarios de prueba. Como solo usas tú la app, alcanza. Más adelante veremos si conviene pasarla a producción (para permisos básicos no debería requerir verificación de Google; lo confirmamos entonces).

## Parte B — Supabase

1. Entra a <https://supabase.com> y crea tu cuenta (con GitHub o con email; el inicio de sesión con Google de la app no tiene relación con esto). Crea una organización con el plan **Free**.
2. Crea un proyecto nuevo:
   - Nombre: `AppCarLog`.
   - Contraseña de la base de datos: genérala y guárdala en tu gestor de contraseñas. No me la compartas.
   - Región: la más cercana a Perú, **South America (São Paulo)**.
   - Plan: Free.
3. Espera a que termine de crearse (unos minutos). Tu **Project URL** es `https://<ref>.supabase.co`.
4. Copia el Project URL y la clave pública (**Publishable key** o **anon key**, en la configuración del proyecto, sección de API Keys). No copies la clave `secret`/`service_role`.
5. Configura el proveedor Google (menú **Authentication → Sign In / Providers → Google**):
   - Actívalo.
   - En **Client IDs** pega el **Client ID del cliente Web** (el que termina en `.apps.googleusercontent.com`). Según la documentación de Supabase para Android, el ID que usa la app es el del cliente Web. Si quieres, agrega también el del cliente Android separado por coma; no hace daño.
   - En **Client Secret** pega el secreto del cliente Web de Google.
   - Deja **Skip nonce check** desactivado: la aplicación envía un *nonce* y la documentación solo pide activarlo para iOS.
   - Como la aplicación solo usa Google, después desactiva el registro con email (**Authentication → Sign In / Providers → Email**). Por defecto está activado, y como la clave pública va dentro de la app, cualquiera podría crear cuentas por esa vía.
6. La estructura de la base de datos (tablas, políticas RLS, almacenamiento privado y la función que prepara los datos iniciales de cada usuario) **no la creas tú a mano**: la genero yo como script SQL, ya probado en un Postgres local. Para aplicarlo:
   1. En el panel de Supabase abre **SQL Editor** (icono `>_` en el menú lateral).
   2. Pulsa **New query**.
   3. Abre el archivo `C:\Erick\Proyectos\AppCarLog\supabase\migrations\20260921000000_initial_schema.sql` con el Bloc de notas (o VS Code), copia **todo** su contenido y pégalo en el editor.
   4. Pulsa **Run**. Debe mostrar "Success. No rows returned". Se puede ejecutar más de una vez sin problema.
   5. Para comprobar: menú **Table Editor**. Deben aparecer 15 tablas (`vehicles`, `activities`, `maintenances`...). Y en **Storage**, un bucket privado llamado `documents`.
   - A mediano plazo se puede usar Supabase CLI para versionar los cambios; en ese caso, el inicio de sesión y la contraseña de la base de datos los introduces tú en tu terminal.

## Parte C — Tu celular

1. Averigua la versión de Android: **Ajustes → Acerca del teléfono → Versión de Android**. Debe ser **8.0 o superior**.
2. Activa las opciones de desarrollador: en **Acerca del teléfono**, toca varias veces el **Número de compilación**.
3. En **Opciones de desarrollador**, activa **Depuración por USB** para instalar la app desde Android Studio.

## Parte D — Equipo

Ya tienes Android Studio (2026.1.1) y el SDK de Android instalados. Para compilar el proyecto instalé en tu SDK la plataforma **Android 17 (API 37)**, que exigen las librerías actuales; no requiere ninguna acción tuya.

---

## Checklist de la Fase 0

Hecho:

- [x] Proyecto `AppCarLog` en Google Cloud.
- [x] Cliente OAuth **Web** creado (Client ID recibido y validado con Google).
- [x] Proyecto `AppCarLog` en Supabase (región São Paulo, plan Free).
- [x] Script SQL `20260921000000_initial_schema.sql` ejecutado (verificado: las 15 tablas existen y están protegidas).
- [x] Project URL, clave pública y Client ID Web entregados.

Pendiente:

- [ ] Confirmar que el cliente OAuth **Android** existe (paquete `com.egrados.carlog` y la huella SHA-1 de esta guía). Sin él, Google rechaza el inicio de sesión en la app.
- [ ] Pantalla de consentimiento configurada y tu correo como usuario de prueba.
- [ ] Proveedor Google activado en Supabase (**Authentication → Sign In / Providers → Google**) con el Client ID Web y su secreto.
- [ ] Registro con email desactivado en Supabase (Authentication → Sign In / Providers → Email).
- [ ] Versión de Android del celular verificada (8.0 o superior) y depuración USB activada.
- [ ] Contraseña de la base de datos guardada en tu gestor de contraseñas.
