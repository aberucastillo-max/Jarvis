# Seguridad con acceso a Internet — notas y reglas

Estado actual (diciembre 2026): **Explorador** y **Herramientas** no tienen permiso de Internet.
Esa es hoy su principal protección: aunque una de ellas tuviera un fallo, no podría enviar
datos a ningún sitio. Cuando se añadan funciones en línea, estas notas son obligatorias.

## 1. Por qué el riesgo cambia

| App | Acceso local | Con Internet podría… |
|---|---|---|
| Explorador | Todos los archivos (`MANAGE_EXTERNAL_STORAGE`), instalar APK | Subir cualquier archivo, descargar y proponer instalar APK |
| Herramientas | Capturas de pantalla (MediaProjection), textos abiertos | Enviar lo que se ve en pantalla (contraseñas, bancos, chats) |

Cualquier librería o fallo con acceso a la red hereda estos accesos. **Internet + todos los
archivos = máximo riesgo de robo de información.**

## 2. Reglas obligatorias

### Red y cifrado
- Solo **HTTPS** (TLS 1.2+). Prohibido el tráfico en claro: `usesCleartextTraffic="false"` y
  `network_security_config` con `cleartextTrafficPermitted="false"` (ya configurado).
- **Lista cerrada de dominios** permitidos (p. ej. `www.googleapis.com`, `graph.microsoft.com`,
  `api.dropboxapi.com`, `content.dropboxapi.com`). Cualquier otro dominio se bloquea en el cliente.
- No confiar en certificados de usuario (solo los del sistema). Valorar *certificate pinning*
  solo con plan de rotación (si caduca el pin, la app deja de funcionar).
- Nunca abrir puertos de escucha (`ServerSocket`, servidores HTTP locales) sin cifrado,
  autenticación y aviso visible; por defecto, prohibido.

### Cuentas (Drive, OneDrive, Dropbox) y credenciales
- **OAuth 2.0 con PKCE** en el navegador del sistema (Custom Tabs / AppAuth). Nunca pedir la
  contraseña de la cuenta dentro de la app ni usar WebView para iniciar sesión.
- **Ningún secreto en el APK ni en el repositorio** (client secret, claves de API, tokens).
  Si un proveedor exige secreto, se usa un backend propio o el flujo sin secreto (PKCE).
- Tokens guardados cifrados con **Android Keystore** (EncryptedSharedPreferences / Tink), nunca
  en texto plano, ni en logs, ni en copias de seguridad (`allowBackup=false`, ya configurado).
- **Permisos mínimos** (*scopes*): p. ej. Drive `drive.file` en vez de acceso total si basta;
  OneDrive `Files.ReadWrite` solo si hace falta escribir.
- Botón visible para **cerrar sesión y revocar** el acceso; borrar tokens al desinstalar/cerrar sesión.
- Preferir siempre que sea posible la vía actual sin red: el **selector de Android (SAF)** usa
  las apps oficiales de Drive/OneDrive/Dropbox y el Explorador no toca credenciales.

### Datos y privacidad
- Nada sale del dispositivo sin una **acción explícita** del usuario (subir, compartir, sincronizar).
- **Sin analítica, publicidad ni SDK de terceros** que envíen datos. Cada dependencia nueva con
  acceso a red se revisa antes de añadirla.
- Herramientas: **las capturas nunca se suben automáticamente**; solo al pulsar Compartir/Subir.
- No registrar en logs rutas, nombres de archivo, contenido ni tokens.
- Descargas de Internet: verificar tipo/tamaño; los APK descargados **no se instalan sin
  confirmación** y se avisa del origen.

### Código y compilación
- La clave de firma **solo** en secretos de GitHub (`SIGNING_KEYSTORE_B64`, `SIGNING_PASSWORD`),
  nunca en el repositorio (ya aplicado).
- La comprobación de CI falla si aparece `INTERNET` sin la configuración de red segura (ver §3).
- Mantener dependencias actualizadas y revisar avisos de seguridad (Dependabot / OSV).
- Sin `WebView` con JavaScript para contenido remoto; sin carga dinámica de código
  (`DexClassLoader`), sin `Runtime.exec`.
- Repositorio público: no subir datos reales de clientes (revisar `plantilla_oportunidades.xlsx`)
  o hacer el repositorio privado.

## 2b. Bóveda de secretos (cifrado de sobre, modelo AWS KMS) — implementado
`data/SecureVault.kt`:
- **Clave maestra** AES-256 creada dentro del **Android Keystore**: StrongBox si el equipo tiene chip de
  seguridad, si no el entorno seguro **TEE**. No exportable y utilizable solo con el dispositivo
  desbloqueado (`setUnlockedDeviceRequired`). Equivale a la CMK de KMS (que vive en un HSM).
- **Clave de datos** aleatoria AES-256 **por cada secreto** (como un *data key* de KMS), cifrado
  **AES-256-GCM** autenticado con AAD = nombre del secreto (detecta manipulación o intercambio).
- La clave de datos se guarda **envuelta** con la clave maestra y en claro solo existe un instante
  en memoria (se sobrescribe con ceros).
- **Rotación** de la clave maestra («Renovar clave de cifrado» en la sección Nube): recifra todo.
- Hoy guarda la lista de nubes conectadas (migrada desde texto plano y borrado el original).
  **Todo token OAuth futuro debe guardarse aquí**, nunca en SharedPreferences en claro.
- Las contraseñas y tokens de Drive/OneDrive/Dropbox **no pasan por el Explorador**: los custodian
  sus apps oficiales (acceso vía selector de Android).
- Diferencia honesta con AWS: el Keystore/TEE no tiene certificación FIPS 140-2 nivel 3 como los HSM
  de KMS, pero el principio es el mismo: la clave maestra nunca sale del hardware seguro.

## 2c. Secretos de compilación (GitHub)
- La clave de firma se guarda en **GitHub Secrets** (cifrados con *sealed box* de libsodium y solo
  descifrados en el ejecutor). Recomendado: un *Environment* «release» con aprobación obligatoria
  y los secretos dentro de ese entorno, para que ningún cambio pueda firmar sin tu visto bueno.

## 3. Comprobación automática (CI)
En cada compilación se listan los permisos finales del APK y los componentes exportados.
- Si aparece `android.permission.INTERNET` y **no** está activa la configuración de red segura
  (sin tráfico en claro), la compilación **falla**.
- Cuando se añada Internet de forma intencionada, hay que actualizar esta lista y la de dominios.

## 4. Pendientes antes de activar Internet
1. Elegir proveedor y flujo (SAF sin red, o API con OAuth+PKCE).
2. Registrar las apps en Google Cloud / Microsoft Entra / Dropbox con *redirect* propio y scopes mínimos.
3. Implementar almacenamiento cifrado de tokens y cierre de sesión.
4. Añadir la lista cerrada de dominios y revisar la auditoría de CI.
5. Escribir una política de privacidad breve (qué se envía, a quién y cuándo).
