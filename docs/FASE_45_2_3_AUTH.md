# Fase 45.2.3 — Registro, correo y HTTP 404

## Evidencia y alcance

El propietario precisó que el HTTP 404 aparece **en el navegador al abrir el correo**, no al enviar el formulario Android. Esto sitúa el fallo observado en la apertura/verificación del enlace o su redirección. El mensaje recibido acredita que hubo entrega para ese correo; no permite atribuir el fallo a Brevo SMTP, ni certifica todo el servicio de correo.

Se inspeccionaron LoginActivity, RegisterActivity, ForgotPasswordActivity, ResetPasswordActivity, SupabaseClient, AuthRedirect, AndroidManifest y el contrato del SDK instalado supabase-kt 2.6.0. Las URLs locales se leyeron filtrando exclusivamente los valores públicos, sin mostrar claves:

- Origen: https://itiosytelrpxkmfeormx.supabase.co
- Retorno configurado: dajho://auth/callback
- Manifest: esquema/host/path derivados de ese mismo retorno. No contiene App Links HTTPS declarados; es un deep link con esquema propio.

No se encontraron localhost ni rutas HTTP de desarrollo en esas dos URLs locales. No se utilizaron backups SQL para diagnosticar Auth.

## Defectos confirmados y correcciones

1. RegisterActivity omitía redirectUrl. El código fuente del SDK 2.6.0 confirma que el valor Android por defecto se forma únicamente como scheme://host, sin path. Con scheme=dajho y host=auth se enviaba dajho://auth, incompatible con el path /callback del Manifest.
2. El registro utiliza ahora AuthRequests.register y pasa explícitamente el retorno completo. La recuperación usa el mismo contrato validado. Esta corrección evita esa incoherencia local, pero no acredita el origen del HTTP 404 reportado.
3. La confirmación token_hash estaba separada entre un bloque exclusivo de onCreate y handleDeeplinks. Se unificó en handleAuthLink, utilizado por onCreate y onNewIntent. La ruta token_hash se verifica una sola vez por entrega del Intent y no se pasa también al manejador de sesión.
4. Se rechazan URLs de configuración con credenciales, tokens/query/fragment, rutas de API añadidas al origen o destinos de desarrollo. Los callbacks no aceptan userinfo ni puertos ajenos al configurado.
5. Los errores de registro, login, recuperación, verificación token_hash y cambio de contraseña registran causas sanitizadas con una etiqueta de etapa. No se registran correos, hashes, URLs con tokens, contraseñas o respuestas privadas.
6. Un HTTP 404 recibido por Android se muestra como ruta del servicio no encontrada, sin presentarlo como contraseña incorrecta o error SMTP.

El metadato preexistente template_id=2 se conserva por compatibilidad. Es dato de usuario enviado a Supabase; **no demuestra ni configura por sí mismo la selección de una plantilla Brevo**. No se eliminaron funcionalidades ni se alteraron plantillas remotas.

## Lo que sigue sin estar demostrado

**No se declara resuelto el HTTP 404 del navegador.** El propietario identificó el destino final como `https://dajho.com/`. Se conserva únicamente ese origen y ruta, sin parámetros ni fragmentos. La presencia de una sesión de signup en el fragmento compartido es compatible con verificación seguida de redirección al sitio web; no acredita la configuración exacta que eligió ese destino ni el recurso que produjo el error. El 03/12/2026 una petición HEAD al destino limpio devolvió HTTP 200; el 404 histórico no se reprodujo. No se abrió ni reutilizó el enlace con credenciales.

Faltan la cadena de redirecciones y la configuración remota verificada de Site URL, allowlist y cuerpo de la plantilla. El defecto de callback local es real; considerarlo la causa definitiva del 404 sin esa evidencia sería una inferencia.

La CLI instalada ofrece config diff/pull/push. No se utilizó pull de configuración remota porque genera un archivo potencialmente sensible, ni se leyeron tokens almacenados para improvisar una conexión a Management API. No se crearon cuentas, no se enviaron correos ni se modificaron SMTP, plantillas o URLs remotas.

## Comprobaciones exactas del propietario en Dashboard

En el proyecto itiosytelrpxkmfeormx:

1. **Authentication → URL Configuration**: revisar si Site URL es https://dajho.com/ y examinar Redirect URLs. Comprobar si dajho://auth/callback está permitido exactamente. Site URL debe corresponder al destino web real que el proyecto pretenda utilizar; una ruta inexistente puede producir 404 tras una redirección. No cambiarla sin identificar el destino requerido.
2. **Authentication → Email Templates → Confirm signup**: revisar el href del botón/enlace. Identificar si utiliza ConfirmationURL o un flujo propio con TokenHash. Para el flujo estándar el enlace generado conduce a Auth y luego al retorno permitido. Si es una URL web personalizada, comprobar que su host/ruta realmente existe y ejecuta la verificación requerida.
3. **Authentication → Email Templates → Reset Password**: comprobar el enlace de recuperación por separado; no asumir que la plantilla de confirmación cubre recovery.
4. **Authentication → SMTP Settings**: confirmar proveedor/host/puerto y remitente configurados, sin copiar credenciales al chat. Dado que el correo llegó, buscar primero la ruta fallida antes de cambiar SMTP.
5. **Logs → Auth / API Gateway**: correlacionar la hora del clic con /auth/v1/verify y su estado. Si verify devuelve redirect y después el navegador muestra404 en otro host/ruta, el fallo está en el destino. Si el propio endpoint de verificación responde404, investigar esa solicitud y proyecto.
6. **Brevo → Transactional → Logs**: revisar entrega de ese mensaje y, si está habilitado, seguimiento de clics/re-escritura de enlaces. No equivale a modificar las plantillas utilizadas por Supabase.

Para compartir evidencia basta con indicar en qué pantalla ocurre y el **host y path sin query ni fragmento**. Nunca compartir token, token_hash, code, access_token, refresh_token ni el enlace completo.

Cualquier propuesta de cambio remoto debe concretarse después de esas comprobaciones. No se solicita aplicar una modificación remota basada en una causa aún no probada.

## Pruebas automatizadas añadidas

- Auth404RegressionTest: respuesta404 conserva código y no expone detalles ni culpa credenciales/SMTP.
- AuthRequestsTest: usa el SDK real con Ktor MockEngine. Comprueba endpoint POST /auth/v1/signup, redirect_to con /callback, metadatos, fallo404, endpoint de recovery y que una URL inválida no envía credenciales. Sólo se sustituye transporte; no hay red externa.
- AuthRedirectContractTest: path confiable y rechazo de otro esquema/ruta, userinfo y puerto inesperado.

Las pruebas y análisis finales los coordina la validación general de fase. No equivalen a abrir un correo real en Samsung ni verificar configuración remota. La prueba física de confirmación/recuperación requiere autorización para su ejecución y no fue realizada por el agente.

## Fuentes oficiales consultadas

- [Supabase Kotlin v2: Create a new user](https://supabase.com/docs/reference/kotlin/v2/auth-signup): redirectUrl explícito y comportamiento por defecto.
- [Supabase Redirect URLs](https://supabase.com/docs/guides/auth/redirect-urls): lista permitida y Site URL de respaldo.
- [Supabase Email Templates](https://supabase.com/docs/guides/auth/auth-email-templates): variables y enlaces de verificación.
- [Supabase Native mobile deep linking](https://supabase.com/docs/guides/auth/native-mobile-deep-linking): retorno a la aplicación.
- [Supabase Custom SMTP](https://supabase.com/docs/guides/auth/auth-smtp): transporte SMTP y configuración.
- [Brevo SMTP relay integration](https://developers.brevo.com/docs/smtp-integration): integración de transporte y parámetros de plantillas.
- Fuente instalada del SDK: Auth.defaultRedirectUrl → defaultPlatformRedirectUrl → AuthConfig.deepLinkOrNull, cuyo resultado es scheme://host.
