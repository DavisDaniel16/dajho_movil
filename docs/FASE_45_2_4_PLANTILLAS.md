# Fase 45.2.4 — Cambios de correo para revisión

No aplicado en Supabase ni Brevo. Estos cambios se realizan en las plantillas de Supabase Auth, que envía mediante Brevo SMTP. El metadato template_id no selecciona una plantilla de Brevo.

## Material recibido

El propietario proporcionó HTML de Confirm signup y Reset Password. Comparten logo público de DAJHO, tabla de 600px, contenido blanco, Arial, bloque de acción verde #006D3B y pie gris #eff2f7. Se conservan esos elementos, los títulos, saludo y pie, incluida la variable {{ .Email }}.

El texto pegado contiene el documento Reset Password dentro de una etiqueta strong de Confirm signup, además de texto accidental en fr-original-style. No debe pegarse como documento completo. Los reemplazos siguientes se aplican sobre cada original independiente del Dashboard. Así se evita reconstruir o sustituir el diseño recibido.

## Confirm signup

En Authentication → Email Templates → Confirm signup:

1. Conserva el asunto, head, CSS, logo, título «¡Bienvenido a DAJHO!», saludo, tablas y pie existentes.
2. Cambia solamente el párrafo de instrucciones:

Texto actual:
> Gracias por registrarte en DAJHO. Para activar tu cuenta y empezar a usar nuestros servicios, por favor confirma tu correo electrónico presionando el botón de abajo:

Texto propuesto:
> Gracias por registrarte en DAJHO. Para confirmar tu correo electrónico, introduce el siguiente código en la pantalla Verifica tu correo de la aplicación. No compartas este código.

3. Localiza el elemento a con href="{{ .ConfirmationURL }}" que contiene «Verificar mi correo». Sustituye ese elemento a completo por [confirm-signup-otp-block.html](auth/confirm-signup-otp-block.html). Conserva el td y la tabla que lo rodean.
4. Durante la transición, inserta [legacy-email-link.html](auth/legacy-email-link.html) después de la tabla del código, dentro del mismo td de contenido. El código es la acción principal; el enlace secundario conserva la opción para versiones anteriores.
5. Conserva {{ .Email }} en el pie. No reemplaces {{ .Token }} por un número manual, TokenHash, un campo de Brevo ni un código generado por Android.

## Reset Password

En Authentication → Email Templates → Reset Password:

1. Conserva asunto, head, CSS, logo, título «Restablecer contraseña», saludo, tablas y pie.
2. Cambia solamente este párrafo:

Texto actual:
> Hemos recibido una solicitud para restablecer la contraseña de tu cuenta en DAJHO. Si fuiste tú, haz clic en el siguiente botón para elegir una nueva contraseña.

Texto propuesto:
> Hemos recibido una solicitud para restablecer la contraseña de tu cuenta en DAJHO. Si fuiste tú, introduce el siguiente código en la pantalla Verifica la recuperación de la aplicación. Después podrás elegir una nueva contraseña. No compartas este código.

3. Conserva el párrafo «Si no solicitaste este cambio, puedes ignorar este correo de forma segura. Tu contraseña actual seguirá siendo válida.»
4. Sustituye únicamente el a con href="{{ .ConfirmationURL }}" y «Restablecer mi contraseña» por [reset-password-otp-block.html](auth/reset-password-otp-block.html), conservando el td y tabla verdes.
5. Añade el mismo enlace secundario de transición después de la tabla del código.
6. Conserva el pie {{ .Email }}.

## Despliegue coordinado, sin modificaciones automáticas

1. Revisar estos bloques sobre cada HTML original y comprobar previsualización en escritorio/móvil. No enviar un correo real sin autorización.
2. Distribuir una versión Android que admita OTP y los callbacks históricos. Mientras los correos sigan mostrando solo enlaces, el nuevo cliente conserva lectura de enlaces y puede validar hashes con Supabase.
3. Con autorización específica del propietario, aplicar código principal y enlace secundario en las dos plantillas. Se comparten entre todas las versiones; no sustituirlas por una plantilla genérica.
4. Validar con autorización el envío, recepción y verificación de signup/recovery en un Samsung, y el comportamiento de una versión anterior. El 404 histórico no está resuelto por este cambio local: comprobar también el destino del enlace secundario.
5. Mantener las tres Redirect URLs existentes. No deshabilitar confirmación, no cambiar SMTP ni credenciales.
6. Retirar el enlace secundario solo con decisión posterior del propietario y evidencia de compatibilidad de las versiones desplegadas.

La caducidad del código la impone Supabase. La lectura real confirmó otp_expiry=3600 (una hora). No se añade «10 minutos» al HTML hasta aprobar y aplicar otp_expiry=600.

## Configuración propuesta y estado comprobado

| Ajuste | Propuesta | Evidencia actual |
|---|---|---|
| Confirm email | Mantener activado, obligatorio | CLI remota: enable_confirmations=true |
| Email OTP length | 6 dígitos, sujeto a autorización | CLI remota: otp_length=8. Android admite 6–10 y fue probado con ocho |
| Email OTP expiry | 600 segundos (10 minutos), sujeto a autorización | CLI remota: otp_expiry=3600 segundos |
| Espera mínima entre correos | 60 segundos, sujeto a autorización remota | CLI remota: max_frequency=5s. La UI ya espera 60s; no reemplaza la protección del servidor |
| Rate limits | Conservar y revisar límites de verificación antes de reducir longitud | CLI remota: email_sent=100 por hora; otros límites requieren revisión específica |
| SMTP | Conservar Brevo existente | CLI: enabled=true, smtp-relay.brevo.com:587. No se inspeccionaron ni mostraron usuario/contraseña |
| Plantillas | {{ .Token }} principal + enlace secundario transitorio | Propuesta local, no aplicada |
| Redirect URLs | Conservar dajho://confirm, callback Supabase y dajho://auth/callback | Lista comunicada por propietario, no modificada |

Para encontrar Email OTP: abrir Authentication → Sign In / Providers → Email (según la versión del Dashboard, Providers → Email). Revisar Email OTP Length y Email OTP Expiration, además de Confirm email. Authentication → Rate Limits contiene los límites de solicitudes; Email Templates contiene las dos plantillas. No es necesario compartir claves, OTP ni correos recibidos.

La primera lectura config diff falló por falta de supabase/config.toml/config.json en el repositorio. Se resolvió usando un archivo temporal de comparación sin secretos, fuera del repositorio, y config diff --project-ref itiosytelrpxkmfeormx --output-format json. Se seleccionaron únicamente propiedades públicas de confirmación, OTP, frecuencia, SMTP habilitado/host/puerto y cuota de correo. El campo remote confirmó los valores anteriores; se distinguió del campo local de propuesta. La confirmación obligatoria se verificó con una comparación adicional, siempre de lectura. El archivo temporal se vació al terminar.

No se ejecutó init, pull, config push ni cambio remoto. No se generó backup ni archivo con configuración privada; no se mostraron credenciales ni se consultaron tokens almacenados manualmente.

Cambiar de ocho a seis dígitos reduce el espacio de códigos en un factor de 100. La propuesta incluye acortar caducidad y aumentar espera; mantener límites de verificación efectivos y validar el flujo antes de desplegar. También puede conservarse la longitud actual de ocho mientras se revisa la propuesta. Ninguna de estas opciones se aplicó.

## Fuentes oficiales

- [Variables y edición de plantillas Supabase](https://supabase.com/docs/guides/auth/auth-email-templates)
- [Configuración Email OTP: longitud, caducidad y frecuencia](https://supabase.com/docs/guides/local-development/cli/config#auth.email.otp_length)
- [Límites de Supabase Auth](https://supabase.com/docs/guides/auth/rate-limits)
- [SMTP personalizado de Supabase](https://supabase.com/docs/guides/auth/auth-smtp)

La configuración local documentada por Supabase demuestra los parámetros y rangos compatibles, no el valor desplegado en DAJHO.
