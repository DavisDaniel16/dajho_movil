# Fase 45.2.4 — Autenticación por correo, contraseña y OTP

## Auditoría inicial

Se leyó AGENTS.md. Rama develop/v2.0, referencia e5b5d96803fff0e803fb998780f9ea6b8905ec46 (fase 45.2.3), sincronizada con origin al comenzar. Solo estaban sin seguimiento el PDF y hs_err_pid23764.log; se excluyen de esta entrega.

Se revisaron LoginActivity, RegisterActivity, ForgotPasswordActivity, ResetPasswordActivity, AuthRequests, AuthRedirect, SupabaseClient, SessionAccess, BusinessSession, Manifest, layouts y pruebas Auth. La fase 45.2.3 conservaba 335 pruebas JVM; su 404 histórico del navegador seguía sin atribución definitiva. El propietario reportó las tres Redirect URLs y el uso de ConfirmationURL en las dos plantillas; esto no equivale a una lectura nueva del Dashboard.

gradle/libs.versions.toml y los artefactos/fuentes instalados confirman supabase-kt 2.6.0, grupo io.github.jan-tennert.supabase, Ktor 2.3.12. No se actualizaron dependencias. Se consultó el changelog oficial: el cambio de grupo de v4 no afecta a esta versión sin actualizarla.

Hallazgos:
- El registro enviaba una confirmación y regresaba al login; faltaba una pantalla para OTP.
- La recuperación dependía del enlace del navegador.
- ResetPasswordActivity habilitaba guardar sin comprobar una recuperación verificada y actualizaba el usuario del cliente compartido.
- La fuente instalada del SDK registra fragmentos privados en nivel DEBUG. Se deshabilitan sus logs internos y se mantiene diagnóstico sanitizado propio.
- El SDK verifyEmailOtp retorna Unit e importa una sesión. Usarlo en el cliente comercial para recovery habría permitido confundir sesión de recuperación con acceso normal.
- Confirm signup y Reset Password usan ConfirmationURL. El cambio de transporte SMTP no convierte esa variable en OTP ni selecciona una plantilla Brevo mediante template_id.
- En la revisión de callbacks se reprodujo además aceptación de type duplicado ambiguo.

## Implementación de producción

EmailOtpFlow coordina los contratos oficiales:
- Registro: AuthRequests.register → signUpWith(Email). Una cuenta pendiente conserva la etapa CODE. Una respuesta que inicia sesión automáticamente se rechaza y se limpia solamente en el cliente temporal.
- Verificación: verifyEmailOtp con SIGNUP o RECOVERY, correo capturado y código. Se comprueban la identidad devuelta y emailConfirmedAt.
- Reenvío signup: resendEmail(SIGNUP). Recovery: resetPasswordForEmail, conforme a la API v2.
- Signup confirmado: se descarta la sesión temporal y se pide login con correo y contraseña. La creación/selección de negocio sigue en el login existente.
- Recovery confirmado: autoriza únicamente el formulario de nueva contraseña asociado al mismo contexto de memoria. updateUser usa ese cliente; no utiliza la sesión comercial.
- Tras actualizar la contraseña se solicita signOut(GLOBAL) para la cuenta recuperada. Si falla la revocación, se informa que la contraseña cambió pero el cierre de sesiones no quedó confirmado; no se repite la actualización. Supabase puede mantener JWT emitidos válidos hasta su expiración.
- El regreso al login exige escribir contraseña; no toma la sesión temporal para entrar a Home.

EmailOtpSessions crea un cliente Auth independiente con MemorySessionManager, MemoryCodeVerifierCache, autoLoad/autoSave/autoRefresh desactivados. El ID aleatorio que enlaza las dos Activities no es una sesión ni contiene credenciales. La cuenta comercial y su epoch se capturan y revalidan; perder internet no obliga a verificar de nuevo una sesión comercial existente.

Los contextos abandonados se descartan en 30 minutos y la autorización local de cambio de contraseña se limita a 10 minutos desde la verificación, además de las condiciones del servidor. Este límite local no afirma cuál es otp_expiry remoto. Tras muerte del proceso no se recupera una autorización desde Bundle/SQLite/preferencias: se requiere validar nuevamente.

EmailOtpViewModel conserva solicitudes en curso y temporizadores al recrear la pantalla. Hay exclusión de solicitudes en ViewModel y Mutex de flujo. Los códigos y contraseñas se mantienen únicamente durante la interacción y no se guardan en estado de vistas, SQLite, preferencias ni archivos. OTP y nueva contraseña protegen la captura de pantalla/Recientes mediante FLAG_SECURE. La pantalla usa un solo editor numérico accesible, pegado completo, separación visual de dígitos, correo enmascarado, controles Material amarillos, teclado y scroll/insets.

La comparación remota CLI en modo lectura confirmó: confirmación obligatoria activada, otp_length=8, otp_expiry=3600, max_frequency=5s, SMTP Brevo habilitado en smtp-relay.brevo.com:587 y email_sent=100/hora. No se mostraron credenciales. El editor y el contrato admiten 6–10 dígitos, incluidos los ocho actuales y una posible transición autorizada a seis. Supabase valida longitud exacta, caducidad, propósito y reutilización. La espera UI es 60 segundos de ayuda visual; el servidor continúa con 5 segundos hasta aprobar un cambio. Recrear o reiniciar la app no elude los límites de Supabase.

SessionAccess también rechaza sesiones históricas marcadas como recovery, tanto autenticadas como guardadas para uso offline, y vuelve a comprobar el tipo si cambia durante la lectura de almacenamiento. No las borra ni cierra sesiones normales. Rechaza una identidad con email explícito sin emailConfirmedAt; confirmedAt genérico o confirmación de teléfono no sustituyen la de correo. Se conserva la compatibilidad de snapshots anteriores sin campo email y la resolución offline por fallo de transporte. El nuevo login remoto exige identidad/email confirmado coincidente. No se borra ni cierra la sesión normal para aplicar esta guarda.

## Enlaces históricos y transición

Se conserva dajho://auth/callback y se añade recepción de dajho://confirm. Se rechazan autoridad/puerto/userinfo ajenos, tipos duplicados, propósitos ajenos y mezclas ambiguas de hash/sesión.

Un token_hash histórico se verifica con Supabase para su propósito concreto en el cliente aislado. Un fragmento de sesión antiguo se valida consultando el usuario remoto. La etiqueta recovery del fragmento es controlable por quien forma la URL: por sí sola no autoriza cambiar la contraseña; se solicita un OTP recovery nuevo. Los enlaces signup terminan en login con contraseña, sin importación al cliente comercial.

Las Redirect URLs del servidor no se eliminan. Los bloques y pasos exactos para las dos plantillas están en [FASE_45_2_4_PLANTILLAS.md](FASE_45_2_4_PLANTILLAS.md). Incluyen código Token principal y enlace secundario transitorio para versiones anteriores. Se aplica únicamente después de revisar y autorizar la transición; el HTML pegado mezcla ambos documentos y no debe sustituir completos los originales.

## Errores y datos sensibles

- Los mensajes distinguen código no válido, autorización expirada, rechazo 403, límite 429 y fallos de conectividad.
- El mensaje visible no distingue si un código fue erróneo, expiró o fue reutilizado cuando Supabase devuelve la misma causa.
- Solicitud/reenvío de recuperación usa un aviso neutral y oculta respuestas de usuario/correo no encontrado.
- No se utiliza signInWith(OTP), tablas OTP propias, service_role ni metadatos para autorizar acceso.
- Los registros de aplicación contienen solo etapa, clases, HTTP y SQLSTATE sanitizados. Los logs internos del SDK se desactivan para evitar volcar excepciones privadas.
- No se incorporan SMS, WhatsApp, MFA, TOTP, biometría ni passkeys. El permiso/módulo biométrico preexistente de bloqueo de la app no se amplía ni elimina.

## Verificación

La regresión RecoveryEntryGuardTest falló antes de corregir el formulario (botón habilitado). La prueba de type duplicado de OtpIdentityCompatibilityTest también falló antes de corregir el parser.

Las pruebas nuevas usan la lógica de producción y el SDK real con Ktor MockEngine en el límite HTTP:
- EmailOtpFlowTest: registro pendiente/autoconfirmación rechazada, propósitos signup/recovery, identidad coincidente, respuestas de códigos no válidos, espera/reenvío/429, desconexión, cambio de cuenta, cancelación/cambio de correo, doble pulsación, autorización y caducidad local de recovery, actualización/revocación, rechazo de desafío ya consumido, hash/fragmento histórico, aislamiento y logs.
- RecoveryEntryGuardTest: Activity real sin autorización de recuperación, incluso con campos válidos.
- EmailOtpScreenTest: XML/editor real, pegado, correo enmascarado, recreación sin código persistido y conservación de espera.
- OtpIdentityCompatibilityTest: identidad live/offline, exclusión de recovery histórico incluso ante cambios durante lectura, email frente a confirmación genérica, snapshots existentes y callbacks/ambigüedad.

Los errores de caducidad/reutilización del servidor se inyectan como respuestas HTTP para verificar el comportamiento Android. No se afirma haber probado el consumo o vencimiento de un OTP real en el backend. Ninguna prueba envía ni recibe correo real.

Resultado validado: 369 pruebas JVM, 0 fallos y 0 omitidas (335 anteriores + 34 nuevas). :app:testDebugUnitTest y :app:lintDebug terminan con BUILD SUCCESSFUL; lint conserva 907 advertencias del proyecto y no se declara libre de advertencias. Una mutación temporal del formato enmascarado (mayor ocultación, sin modificar permisos ni sesiones) produjo el fallo esperado de su prueba y fue restaurada antes de la ejecución final. Se conservan todas las pruebas anteriores; no se omiten ni sustituyen por simulaciones de envío.

## Límites y validación física pendiente

La autenticación OTP **no se declara completada de extremo a extremo**:
1. Revisar y autorizar la propuesta respecto a los valores reales ya leídos: 8→6 dígitos, 3600→600 segundos y 5→60 segundos entre correos. Conservar SMTP/confirmación y revisar límites de verificación. La CLI config diff se ejecutó con un archivo temporal de comparación sin secretos, posteriormente vaciado; no se descargó configuración privada ni se aplicó ningún cambio.
2. Revisar y autorizar los cambios de las dos plantillas, aplicarlos y validar entrega con Brevo.
3. Con autorización independiente, crear una cuenta de prueba y comprobar código válido/erróneo/expirado/usado, reenvío, login y negocio en Samsung.
4. Comprobar recuperación real, cambio de contraseña, revocación de sesiones, cierre/reapertura del proceso, navegación, teclado, accesibilidad y red interrumpida.
5. Validar versiones anteriores y destino del enlace secundario antes de cambiar plantillas compartidas. No se atribuye ni declara resuelto el 404 histórico.

No se generaron APK/AAB ni se ejecutaron pruebas instrumentadas/ADB. No se modificó el teléfono. No hubo DDL/DML/migraciones, creación de cuentas, correo real, cambios SMTP/Brevo ni modificación remota. No se tocaron SQLite comercial, cola pendiente, reconciliación financiera ni la bandera de tallas remotas.

## Fuentes consultadas

- [Supabase Kotlin v2 verifyEmailOtp](https://supabase.com/docs/reference/kotlin/v2/auth-verifyotp)
- [Supabase Kotlin v2 resendEmail](https://supabase.com/docs/reference/kotlin/v2/auth-resend)
- [Supabase Kotlin v2 signup](https://supabase.com/docs/reference/kotlin/v2/auth-signup)
- [Plantillas y configuración propuestas](FASE_45_2_4_PLANTILLAS.md)
- [Supabase signout y vigencia de access tokens](https://supabase.com/docs/guides/auth/signout)
- Fuentes 2.6.0 instaladas: Auth.kt, AuthImpl.kt, OtpType.kt, UserInfo.kt, UserSession.kt, Android.kt, SupabaseClientBuilder.kt y SupabaseLogger.kt.

## Archivos de esta entrega

29 archivos, con rutas relativas al repositorio:

- Kotlin (13), bajo app/src/main/java/com/example/dajho/: AppErrors.kt, AuthRedirect.kt, EmailOtpActivity.kt, EmailOtpFlow.kt, EmailOtpSessions.kt, EmailOtpViewModel.kt, ForgotPasswordActivity.kt, LoginActivity.kt, OtpCodeEditText.kt, RegisterActivity.kt, ResetPasswordActivity.kt, SessionAccess.kt y SupabaseClient.kt.
- Registro de Activity y callback: app/src/main/AndroidManifest.xml.
- Recursos (3), bajo app/src/main/res/: layout/activity_email_otp.xml, layout/activity_reset_password.xml y values/otp_strings.xml.
- Pruebas (4), bajo app/src/test/java/com/example/dajho/: EmailOtpFlowTest.kt, EmailOtpScreenTest.kt, OtpIdentityCompatibilityTest.kt y RecoveryEntryGuardTest.kt.
- Documentación (8): CHANGELOG.md, docs/ROADMAP.md, docs/TESTING.md, este informe, docs/FASE_45_2_4_PLANTILLAS.md y los tres fragmentos HTML en docs/auth/.

El archivo temporal de comparación no forma parte del repositorio y se vació después de las lecturas. PDF y hs_err_pid23764.log quedan fuera del commit.
