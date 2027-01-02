# El entorno TEST (Contabo)

Un despliegue de la rama `test` para probar con datos reales, en el VPS
`161.97.85.216`, sobre el mismo Coolify donde vive el TEST de Atlas.

```
https://aportaya.161.97.85.216.sslip.io             el sitio público
https://backoffice.aportaya.161.97.85.216.sslip.io  el portal de operación
https://app.aportaya.161.97.85.216.sslip.io         la app móvil, en el navegador
https://api.aportaya.161.97.85.216.sslip.io         el gateway
```

HTTPS con certificado de Let's Encrypt, y `http://` redirige. Tiene que ser HTTPS: los
navegadores prueban `https://` primero y, con el certificado por defecto de Traefik,
bloqueaban la página antes de llegar a la app. Y la cámara —las fotos del carnet— solo
funciona en un contexto seguro.

## Qué corre dónde, y por qué

**En Coolify** (aplicación `aportaya-api`, rama `test`): el gateway, los catorce
servicios, el trabajo de esquema y los tres fronts. El compose es
`docker-compose.coolify.yml`, que **no se edita a mano**: lo genera
`python3 scripts/generar_compose.py --coolify` del mismo barrido de `servicios/` que el
compose local, para que no diverjan.

**Fuera de Coolify**, en `/opt/aportaya/` del VPS: PostgreSQL, PgBouncer, MinIO, Redis y Kafka.
Coolify recrea la aplicación entera en cada despliegue, y la base, el pool de conexiones,
el almacén de archivos y el broker no pueden reiniciarse cada vez que alguien empuja.

**Coolify no construye.** El compose arranca imágenes `aportaya/*:test` ya construidas en
el host, de a una. Construyendo desde Coolify se lanzaban los quince servicios a la vez
—reescribe los Dockerfile para inyectar sus `ARG`, así que la caché no sirve— y con
`org.gradle.jvmargs=-Xmx3g` eso son 45 GB de heap pedidos en una máquina de 23 GB que
además sostiene otro proyecto. Medido: 16 JVM, carga 49, rumbo al OOM.

## Dos cosas de Coolify que cuestan caro

**No pongas `fqdn` en esta aplicación.** Es de tipo compose, y sus cuatro dominios viven
en `docker_compose_domains`, uno por servicio. Si además se le llena el campo `fqdn` —por
ejemplo para que la columna *Domain* de la lista deje de mostrar `-`—, Coolify genera las
etiquetas de Traefik **solo para un servicio** y los otros tres quedan sin ruta: los
contenedores sanos y el navegador recibiendo `503 no available server`. Medido: con
`fqdn` puesto, 16 etiquetas de Traefik en el compose generado; con `fqdn` en nulo, 64 y
un router por servicio.

Que la lista muestre `-` es el precio de tener los cuatro dominios en un solo recurso.

**Sacar un servicio del compose le borra su dominio.** Al desplegar un compose donde un
servicio ya no está, Coolify poda su entrada de `docker_compose_domains`. Volver a
agregarlo al compose **no** devuelve el dominio: hay que reponerlo a mano. Pasó separando
los fronts en aplicaciones propias antes de crearlas — el orden correcto es crear primero
los destinos y mover después.

## Un push a `test`

El temporizador `aportaya-autodespliegue.timer` mira cada dos minutos si la rama avanzó.
Si avanzó, `/opt/aportaya/bin/reconstruir-si-cambio.sh` reconstruye **solo lo que ese
commit toca** —de a una imagen— y recién entonces dispara el despliegue en Coolify por su
webhook. El registro está en `/opt/aportaya/logs/autodespliegue.log`.

El autodespliegue propio de Coolify está **apagado a propósito**, y esa es la única
manera de que el orden sea correcto: encendido, el webhook de GitHub encolaba el
despliegue al instante —con las imágenes VIEJAS, porque Coolify no construye— y cuando
la reconstrucción terminaba, el disparo llegaba tarde y Coolify lo descartaba con
«Deployment already queued for this commit». Se midió con el commit `858bdaf`. El
disparador es uno solo: primero se construye, después se despliega.

Un cambio en `plataforma/`, en el Dockerfile o en Gradle rehace los quince servicios;
uno en `servicios/x/` rehace solo esa imagen; uno en `sql/` rehace la imagen del esquema.

## La base

Limpia a propósito: tiene el esquema completo y los catálogos mínimos —los mismos que van
a producción— y **nada de las semillas de desarrollo**. La marca `app.entorno = 'dev'` no
está puesta, así que `sql/61_dev/sembrar_dev.sql` se niega a entrar; es la misma guarda
que protege producción, y acá se comprueba que funciona.

Los catorce roles `svc_*` nacen `NOLOGIN` (lo correcto) y reciben credencial por
`/opt/aportaya/postgres/roles-test.sql`, que lee la clave de un archivo fuera del
repositorio — el «gestor de secretos» que el propio esquema describe.

## Entrar

Hay un operador de plataforma humano; sus credenciales están en
`/opt/aportaya/credenciales-admin-test.txt` del VPS, nunca en el repositorio.

**Desde F1.S3.M2 (PR #412) no hay código fijo de segundo factor en ningún perfil** (el del correo del alta, ver abajo, es otra cosa): el `000000` del perfil `local`
ya no existe. El operador entra con su contraseña y un **TOTP real** de una app autenticadora.
TEST sigue con `PERFIL_SPRING=local` (lo exige `nucleo-financiero`, ver «Secretos…»), pero ese
perfil ya no trae segundo factor de desarrollo.

**Primer factor del operador (una vez).** Enrolar el TOTP desde la app exige una sesión, y la
sesión del operador ya exige TOTP. El ciclo se rompe con `despliegue/ensayos/arrancar_totp_test.sh`,
que siembra un TOTP confirmado y muestra la semilla UNA vez en tu terminal:

```bash
ssh root@161.97.85.216 'bash -s -- <CODIGO_PUBLICO_DEL_OPERADOR>' < despliegue/ensayos/arrancar_totp_test.sh
```

El código público del operador está en el mismo archivo de credenciales del VPS. El guion:

- aborta si identidad no corre con el perfil `local` (solo TEST);
- lee `MFA_LLAVES` y `MFA_LLAVE_VIGENTE` del contenedor de identidad con `docker exec … printenv`, sin
  imprimirlas ni guardarlas, y cifra la semilla igual que `CifradorSimetrico` (AES-256-GCM, `enc:v1:`);
- no reemplaza un TOTP que ya exista: la segunda corrida dice `sembrados: 0`;
- muestra la semilla y el URI `otpauth://` solo en tu terminal. Cargalos en la app y cerrá la terminal:
  no van a ningún log ni archivo, y no se pegan en chats ni tickets.

`--estado` solo cuenta quién tiene TOTP. Si el operador pierde su app, el camino de recuperación
todavía no está decidido (DECISION_REQUIRED D1 del REPORTE de F1).

## Código de correo fijo en TEST (decisión P2 de Pablo, 2026-12-04)

Para probar el alta con **cualquier** correo (sin tener que abrir la casilla), identidad puede usar un
código de verificación de correo fijo. **Solo en TEST:**

- Lo leen únicamente los perfiles `local` y `test` (`ConfiguracionDeCodigoDeCorreo.java`). TEST corre con
  `PERFIL_SPRING=local`. Con `production` (o `staging`) la variable **no tiene efecto**: el código sigue
  saliendo de `SecureRandom` (`CodigoDeCorreoPorPerfilTest`).
- El valor no está en el repositorio: se carga en Coolify como variable del entorno
  **`CODIGO_CORREO_FIJO`** (seis dígitos; ya está declarada en `docker-compose.coolify.yml` con
  `${CODIGO_CORREO_FIJO:-}`). Vacía o ausente = código aleatorio, como siempre.
- Un valor que no sea de seis dígitos impide arrancar identidad, sin mostrar el valor en el error.
- El valor no se loguea ni se devuelve en ninguna respuesta. Con el código fijo **no se manda ningún correo**
  en el alta: quien prueba ya lo conoce. Un alta que anda así no prueba que el correo de TEST salga.
- Sirve **solo** para confirmar el correo del alta de una persona. No sirve para el ingreso del personal, ni como código de correo de
  un `SUPER_ADMIN`, ni para el segundo factor de una operación: esos códigos salen siempre al azar o del autenticador.
- Las reglas del código no cambian: vence, tiene tope de intentos y de reenvíos por hora/día, y solo
  confirma el correo para el que se pidió.

Cómo activarlo: en Coolify, recurso del stack de TEST → variables → `CODIGO_CORREO_FIJO=<seis dígitos>`
→ redesplegar **solo** identidad. Cómo apagarlo: borrar la variable (o dejarla vacía) y redesplegar.
El valor elegido se comparte por el canal del equipo, nunca en el repositorio ni en un PR.

## Antes de aplicar un esquema que trae `R-SEG-21` (ADR-095)

Paso **obligatorio** del pase, en TEST y en producción. La consulta solo lee:

```bash
psql -X -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/personas_con_permisos_incompatibles.sql
```

1. **S1** lista a quien reúne funciones incompatibles. Se corrige desde el backoffice, revocando uno de los dos roles con su motivo. El
   esquema se aplica igual: el control mira los cambios nuevos.
2. **S2** tiene que salir vacía. Si no, un rol reúne las dos funciones y hay que corregirlo antes.
3. **S3** cuenta quién administra accesos. Con menos de dos, primero se suma a otra persona.
4. **S4** tiene que decir `t`, corrida con el mismo usuario que aplica el esquema. Con `f` **no se aplica**: la base se negaría a
   asignar cualquier rol, también el que recibe una persona al terminar su verificación de identidad. `aplicar-esquema.sh` lo
   frena antes de tocar nada, e identidad lo vuelve a comprobar al arrancar y no levanta.

## Listas de sancionados SIMULADAS en TEST (2026-12-25)

El control en listas del alta de un negocio (CU-143) todavía no tiene una fuente real: la elige Cumplimiento. Hasta entonces
TEST puede usar listas **inventadas**, que se prenden solo cargando en Coolify:

| Variable | Valor en TEST | Qué hace |
|---|---|---|
| `CRIBADO_CRITERIOS_*` (cinco) | (privado) | Configuración reservada del cotejo; la define Cumplimiento. Sin las cinco, el control responde 503. Ver abajo |
| `CRIBADO_LISTAS_SIMULADAS` | `true` | Prende las listas simuladas. Sin ella, el control responde 503 y ningún alta termina |
| `CRIBADO_DOBLE_REGISTROS` | (tiene valor) | Los nombres «sancionados», inventados: `nombre\|nit` separados por `;` |
| `CRIBADO_DOBLE_SIN_RESPUESTA` | (tiene valor) | El nombre inventado que simula la fuente caída |
| `CRIBADO_DOBLE_DISPONIBLE` | (tiene valor) | En `false`, toda la fuente aparece caída |

Las tres últimas ya traen un valor: no hace falta cargarlas. Para probar cada caso, abrí un negocio con esta razón social:

| Caso | Razón social | NIT | Resultado |
|---|---|---|---|
| Sin coincidencia | cualquiera inventada | cualquiera salvo `9990001` | «Sin coincidencias» |
| Con coincidencia | `Empresa Sintetica Restringida SRL` | `9990001` | «Coincidencia en revisión»: no se puede aprobar |
| Fuente caída | `Empresa Sintetica Sin Fuente SRL` | cualquiera | «No respondió»: no se guarda ningún resultado |

- El backoffice muestra «Listas simuladas: no sirve como control real» junto al resultado y en la decisión, también después de
  aprobar. Cada resultado guarda que fue simulado, y la base no deja cambiarlo.
- Con `PERFIL_SPRING=production` o `staging`, cumplimiento **no arranca** si la variable está en `true`; y publicidad no deja
  aprobar un negocio cuyo control fue simulado.
- **Producción queda bloqueada para altas** hasta que Cumplimiento elija la fuente real y se conecte.

### Configuración reservada del cotejo

La define Cumplimiento y **no va en el repositorio**: se carga en Coolify. Las cinco juntas o ninguna; mal escrita,
`cumplimiento` no arranca. Con `CRIBADO_PERSONAS_HABILITADO=true` y sin ellas, tampoco.

| Variable | Formato |
|---|---|
| `CRIBADO_CRITERIOS_UMBRAL_SIMILITUD` | número mayor que 0 y hasta 1 |
| `CRIBADO_CRITERIOS_REGLAS_FUERTE` | reglas separadas por `;`; cada una, señales unidas con `+` |
| `CRIBADO_CRITERIOS_REGLAS_REVISAR` | igual que la anterior |
| `CRIBADO_CRITERIOS_PALABRAS_SIN_PESO` | palabras o frases separadas por `;` |
| `CRIBADO_CRITERIOS_VIGENCIA_DESCARTE_DIAS` | entero mayor que 0 |

Señales posibles: `DOCUMENTO`, `NUMERO`, `NOMBRE`, `FECHA`.

## Operador de TEST con código por correo (D39, 2026-12-11)

Pablo entra al backoffice de TEST con **correo y clave** y recibe el segundo factor **por correo**, porque en TEST no hay SMS
(decisión D39, supuesto a confirmar con Pablo). Producción sigue con TOTP (R-SEG-10).

**Antes de promover a TEST (PR «dec11 lote22»):**

1. En Coolify, cargar `IDENTIDAD_FACTOR_CORREO_OPERADOR=true` (variable de identidad; opcional, `:-false` por omisión).
2. Aplicar el esquema: cambió la función `fn_seg_sesion_operador_exige_mfa` (`docs/Restricciones.md`, `sql/40_reglas/restricciones.sql`;
   `CREATE OR REPLACE`, reversible volviendo a la versión anterior). Sin ese cambio la base rechaza la sesión del operador sin TOTP.
3. Dar de alta a la persona con la siembra de identidad (`IDENTIDAD_SIEMBRA_OPERADORES`, `docs/operacion/ingreso-al-backoffice.md`).
   `sembrar_operador_test.sh` **ya no crea cuentas** (2026-12-26): daba `ADMIN_PLATAFORMA` sin ficha de personal. Conserva
   `--estado` y `--retirar` para la cuenta `OPER-TEST-01` que haya quedado; después de retirarla, borrar
   `/opt/aportaya/operador-pablo.txt` del servidor.

El interruptor solo se enciende con perfil `local`/`test`: con cualquier perfil productivo se ignora aunque la variable esté en `true`.
El código llega por el mismo correo de verificación que usa el participante (AP-CU04-10), y el step-up de operador (altas y actos de
gobierno) también lo admite.

## Cuentas sintéticas de prueba en TEST (2026-10-11)

El alta normal no sirve para probar en TEST: exige el código de seis dígitos que llega por
correo, y no hay buzón alcanzable (`evidencia/carril-H2`). Para poder recorrer «A organiza e
invita, B acepta o rechaza» con login real hay **tres cuentas sembradas desde el seeder** (A, B y el operador sintético OP), sin
correos personales y sin tocar la base a mano:

| Código | Qué es | Teléfono (en la app, 8 dígitos) | Roles |
| --- | --- | --- | --- |
| `SINT-E2E-A` | organizador e invitante | `+59170009101` (`70009101`) | `ORGANIZADOR` (trae `GRUPO_CREAR` y `GRUPO_ADMINISTRAR`) y `PARTICIPANTE` |
| `SINT-E2E-B` | invitado | `+59170009102` (`70009102`) | `PARTICIPANTE` |

| `SINT-E2E-OP` | **operador de plataforma sintético** (pruebas automatizadas, p. ej. Newman autenticado) | `+59170009103` (`70009103`) | `ADMIN_PLATAFORMA` (ámbito GLOBAL), otorgado por `SINT-E2E-0` |

`SINT-E2E-OP` es distinta de la cuenta del operador humano y no la toca. **R-SEG-10 se respeta tal cual:**
al tener un rol GLOBAL no puede llevar factor SMS (el trigger `tg_factor_operador_valido` lo rechaza) ni abre sesión sin TOTP
confirmado (`tg_sesion_operador_mfa`), así que el seeder **no le siembra SMS**: le siembra un TOTP **marcador** (`enc:v1:sintetico-…-pendiente`) que no descifra ni autentica
(lo exige el gate `verificar_seguridad.py`: todo operador de dev lleva TOTP, igual que `USR000091`). OP no puede entrar hasta que
`arrancar_totp_test.sh` (su lista por omisión ya incluye `SINT-E2E-OP`) desactive el marcador y siembre el TOTP real; `sembrar_test.sh`
no reactiva el marcador si ya hay un TOTP real. No hay doble aprobación sobre `asignacion_rol` en el esquema:
solo `ck_asignacion_no_autoasignada` (R-SEG-07), que cumple el otorgante `SINT-E2E-0`. La credencial de OP es **opcional**: solo se
pone si el guion recibe `CUENTA_OP_CLAVE` (16 caracteres o más, generada fuera del repositorio, junto a las de A y B); sin ella OP
queda sin credencial y el guion se comporta como antes para A y B.

Más un otorgante `SINT-E2E-0` (suspendido, sin credencial) que solo firma las asignaciones de rol.
Son **sintéticas y declaradas** (`infra/seeders/dev/17-usuarios-e2e-sinteticos.json`:
`apto_produccion=false`, procedencia «inventado para este repositorio», correos `@example.invalid`).
Lo que simulan sin que haya pasado: el nivel de verificación `BASICO` de A y B (no hay documento ni
decisión de una persona detrás) y la habilitación de A como organizador `APRENDIZ` (no hubo
postulación ni capacitación) y su **contrato de organizador** (una fila firmada y vigente, apoyada en un token
de firma sintético ya consumido: sin emisión ni firma reales; emitirlo por la API exige `ADMIN_PLATAFORMA`). `grupos`
consulta la habilitación antes de crear un grupo y, además, el trigger `R-ORG-02` exige ese contrato: sin él, `POST /grupos`
responde `500 AP-INT-01` (medido en TEST, `evidencia/carril-L2/12-…` y `13-…`). Re-correr `sembrar_test.sh` lo agrega
(idempotente) y `--retirar` lo rescinde.
No se sembró billetera: ni crear, ni invitar, ni aceptar la piden.

**Cómo sembrarlas.** La contraseña de cada cuenta se genera fuera del repositorio, en
`%TEMP%\aportaya-s\cuentas-test.txt` (asignaciones de shell: teléfono, clave y segundo factor). Se
antepone al guion, así viaja por la entrada estándar del `ssh` y no queda en el servidor ni en
`ps`:

```bash
cat "$TEMP/aportaya-s/cuentas-test.txt" despliegue/ensayos/sembrar_test.sh | ssh root@161.97.85.216 'bash -s'
```

`sembrar_test.sh` aplica **solo** esa semilla contra la base `pasanaku` de `aportaya-postgres`, calcula el
Argon2id de `contraseña + pimienta` con la pimienta que lee del contenedor de identidad
(`docker exec … printenv`, nunca impresa), y termina con una sonda que no abre sesión: sin segundo
factor debe responder `422 AP-CU04-03` (credencial correcta). Es idempotente (ids estables,
`ON CONFLICT DO NOTHING`, la credencial solo si falta): la segunda corrida dice `cambios: 0`. Aborta si
identidad no corre con el perfil `local` (el de TEST). El SQL que
lleva el guion lo escribe `scripts/generar_semillas.py` entre las marcas `SQL-GENERADO`; no se edita.

**Segundo factor de A, B y OP (desde F1.S3.M2).** El factor SMS que siembra el seeder para A y B es un marcador: antes
entraba con `000000`, que ya no existe (y OP no lo lleva: R-SEG-10). Después de sembrarlas, se les da un TOTP real (idempotente; muestra
cada semilla UNA vez en tu terminal, para cargarla en la app autenticadora o en `cuentas-test.txt`, que
vive fuera del repositorio):

```bash
ssh root@161.97.85.216 'bash -s' < despliegue/ensayos/arrancar_totp_test.sh
```

El TOTP queda como factor principal; el SMS marcador sigue activo pero deja de ser principal.

**Cómo comprobarlas y retirarlas.**

```bash
ssh root@161.97.85.216 'bash -s -- --estado'  < despliegue/ensayos/sembrar_test.sh   # solo cuenta
ssh root@161.97.85.216 'bash -s -- --retirar' < despliegue/ensayos/sembrar_test.sh   # baja lógica
```

`--retirar` revoca sesiones y roles, desactiva el factor, quita la credencial, deshabilita al organizador
y marca a los usuarios eliminados, todo en una transacción. Los grupos e invitaciones que se hayan creado
durante la prueba quedan como historial (no se borran). Volver a correr el guion las reactiva.

**Ojo con el bloqueo por intentos.** `CU04Autenticar` cuenta como «fallido» todo intento sin éxito de los
últimos 15 minutos, **incluido el primer paso de un ingreso correcto** (el que termina en `AP-CU04-03`
porque falta el segundo factor). Con cinco ingresos seguidos, un solo error de contraseña bloquea la
cuenta 30 minutos (`AP-CU04-05` y después `AP-CU04-02`). El guion deja un intento así por cuenta y por
corrida (la sonda): si una cuenta queda bloqueada, se espera la media hora; no se destraba tocando la base.
Medido contra la imagen real de identidad (`evidencia/carril-S/21-login-clave-equivocada.log`). Es
comportamiento del servicio, no de las cuentas, y queda anotado, no corregido.

**No existen en producción.** Viven en `infra/seeders/dev/` (nunca en `minimos/`): `sembrar_dev.sql` aborta
sin `app.entorno = 'dev'`, y `sembrar_test.sh` y `arrancar_totp_test.sh` abortan si identidad no corre con
el perfil `local` (el de TEST). Producción no corre ninguno de ellos.

## E2E del portal del socio contra TEST (2026-12-07)

Para correr `apps/portal-socios` (H2.S4.M5 y H2.S6.M6 de la Ola 2) contra el backend real hace falta una cuenta de socio
con login real. Es **una sola cuenta sintética**, `SINT-E2E-SOC` (`codigo_publico` es `VARCHAR(12)`: `SINT-E2E-SOCIO` no entra),
vinculada como `ADMIN` al socio demo «Aliado de demostración 1» (`c47a…a1`, del 21). Seed:
`infra/seeders/dev/22-socio-e2e-sintetico.json` (sintético, `apto_produccion=false`, correo `@example.invalid`, teléfono
`+59170009104`, ids estables, idempotente). Lleva un TOTP **marcador** (no autentica; el guion lo desactiva): la base exige TOTP a un rol operativo
(R-SEG-10, medido) y `verificar_seguridad.py` lo pide en el seed. El real lo pone `arrancar_totp_test.sh`. El portal inicia sesión con **correo + clave + TOTP** (no con teléfono).

```bash
# 0. prerrequisitos ya aplicados en TEST: sembrar_test.sh (otorgante SINT-E2E-0) y catalogo_aliados_test.sh (el socio demo)
# 1. la cuenta y su credencial (la clave se genera fuera del repositorio, 16+ caracteres)
{ echo "CUENTA_SOCIO_CLAVE='<clave>'"; cat despliegue/ensayos/sembrar_socio_test.sh; } | ssh root@161.97.85.216 'bash -s'
# 2. su TOTP: muestra la semilla UNA vez en tu terminal (no la pegues en un chat)
ssh root@161.97.85.216 'bash -s -- SINT-E2E-SOC' < despliegue/ensayos/arrancar_totp_test.sh
# 3. el E2E (desde apps/portal-socios del repositorio, con el API de TEST)
PORTAL_API_TEST=https://api.aportaya.161.97.85.216.sslip.io PORTAL_TEST_CORREO=sint-e2e-soc@example.invalid \
PORTAL_TEST_CLAVE='<clave>' PORTAL_TEST_TOTP_SEMILLA='<semilla base32>' \
  yarn workspace @aportaya/portal-socios test:e2e:test-env
# estado / baja
ssh root@161.97.85.216 'bash -s -- --estado'  < despliegue/ensayos/sembrar_socio_test.sh
ssh root@161.97.85.216 'bash -s -- --retirar' < despliegue/ensayos/sembrar_socio_test.sh
```

- Un solo `ng serve` (puerto 4401) con `proxy.test-env.js`: el destino sale de `PORTAL_API_TEST` (origen `https` sin ruta; TLS verificado).
  No hay simulado ni `page.route`. `trace`, `screenshot` y `video` están **apagados** a propósito (mostrarían el código TOTP);
  la clave y la semilla no se imprimen en ninguna salida.
- Las pruebas **no cambian datos del socio demo** (provocan rechazos del servidor y descartan) y **no mueven dinero**: el retiro se
  ejercita con saldo cero e importes que ningún saldo cubre (regla 91). No hay billetera ni asientos sembrados por SQL.
- Cuidado con el bloqueo por intentos (ver «Cuentas sintéticas de prueba»): cada ingreso con TOTP cuenta un intento fallido (el primer
  paso, `AP-CU04-03`). El E2E hace dos ingresos (uno por archivo) y la sonda del guion uno: no lo repitas más de cuatro veces en
  15 minutos y no pongas una clave equivocada. El reloj del runner y el del servidor deben coincidir (±30 s).

## Sandbox de licencia para GRUPO_PASANAKU en TEST (sintético)

**Por qué.** Con las cuentas de arriba A pasa todas las precondiciones de «crear grupo», pero TEST
responde `422 AP-CU20-04` («El servicio no está habilitado en este momento»): `GET
/licencia/alcance?servicio=GRUPO_PASANAKU` dice `habilitado:false, via:NINGUNA` porque la licencia se siembra
`EN_TRAMITE` a propósito (R-LIC-01, CU-46; `infra/seeders/minimos/08-gobierno-y-licencia.json`). No es un defecto:
es la regla funcionando, y sin licencia el recorrido «A crea grupo e invita, B acepta» no se puede hacer.

**Qué se hace (y qué NO).** Se abre la **segunda puerta** del propio modelo: un `entorno_prueba_regulado`
(sandbox) `ACTIVO` solo para `GRUPO_PASANAKU`, colgado de la licencia sembrada. `fn_lic_servicio_habilitado()`
y `cumplimiento` habilitan un servicio si hay licencia OTORGADA que lo cubre **o** un sandbox activo dentro
de su ventana (CU-46, flujo principal 2). Por eso **no se toca la licencia**: sigue `ASFI /
CERTIFICADO_ADECUACION / EN_TRAMITE`, sin número de resolución, y no se inventa ningún número ni autoridad.
La respuesta pasa a `habilitado:true, via:SANDBOX`, con los límites de la fila. BILLETERA, RECARGA, RETIRO y
TRANSFERENCIA_P2P siguen denegados.

**Es sintético y declarado** (`infra/seeders/dev/18-licencia-sandbox-test.json`: `apto_produccion=false`,
procedencia «sandbox de TEST: no es una licencia ASFI», el campo `alcance` de la fila lleva la misma
leyenda). Lo que simula sin que haya pasado: que cumplimiento haya autorizado un entorno de prueba regulado
(no hay solicitud, resolución, garantía ni informes). Los límites (50 usuarios, 50000.00) están para cumplir
`ck_sandbox_limites` (R-LIC-02); no son un límite regulatorio. La persona dueña de TEST lo autorizó
expresamente («sí, sandbox de licencia»). **Nunca en producción.**

**Cómo aplicarlo, comprobarlo y retirarlo** (el SQL del guion lo escribe `scripts/generar_semillas.py` entre
las marcas `SQL-GENERADO`; no se edita):

```bash
ssh root@161.97.85.216 'bash -s'              < despliegue/ensayos/sandbox_licencia_test.sh   # aplica (idempotente)
ssh root@161.97.85.216 'bash -s -- --estado'  < despliegue/ensayos/sandbox_licencia_test.sh   # solo lee
ssh root@161.97.85.216 'bash -s -- --retirar' < despliegue/ensayos/sandbox_licencia_test.sh   # lo da de baja
```

Idempotente (id estable, `ON CONFLICT (id) DO NOTHING`): la segunda corrida dice `cambios: 0`. Si el sandbox
se retiró o su ventana (90 días) venció, correrlo de nuevo lo reactiva. `--retirar` pasa la fila a
`FINALIZADO`: el alcance vuelve a `habilitado:false, via:NINGUNA` y la licencia no cambió. Se comprueba con
una sesión real: `GET /licencia/alcance?servicio=GRUPO_PASANAKU`.

**Guardas** (abortan sin escribir): (1) identidad, cumplimiento y grupos deben correr con el perfil `local`
y ninguno con un perfil de producción; (2) si la base trae `app.entorno`, no puede ser de producción; (3) si
ya existe una licencia `OTORGADA` no se mezcla un sandbox sintético con una real; (4) debe existir la
licencia sembrada de la que cuelga. Además vive en `infra/seeders/dev/`: `sembrar_dev.sql` (que lo incluye) aborta
sin `app.entorno = 'dev'` y `minimos/` no lo contiene, así que producción no lo recibe.

## Invitar por ENLACE y abrir el grupo a inscripciones en TEST (carril P, 2026-10-11)

Cuatro defectos de código impedían que un invitado aceptara una invitación (hallados por el carril L3 contra TEST).
Los tres de código viajan en el despliegue; falta una acción en el VPS **que no ejecuta ningún agente**:

1. **Política de token versionada.** `canal=ENLACE` (el de la app) daba `500 AP-INT-01` porque la fila de
   `identidad.politica_token` de TEST no lo permitía y la siembra es `DO NOTHING`. La corrección es una **versión
   nueva** de la política (`infra/seeders/minimos/13-politicas-de-token.json`, `vigente_desde` 2026-10-11), no un `UPDATE`.
   Las bases nuevas la reciben solas; **TEST ya poblada la recibe con**
   `ssh root@161.97.85.216 'bash -s' < despliegue/ensayos/politica_invitacion_test.sh` (idempotente; `--estado` solo lee;
   falla si la política vigente no permite ENLACE).
2. **Tópico nuevo en Kafka.** `tarifas` responde en `aportaya.tarifas.tarifa_congelada`; el broker de TEST no crea
   tópicos solo: correr `despliegue/host/crear-topicos.sh` (la lista sale del código) **antes o junto con** el despliegue.
3. **Apertura del grupo.** `tarifas` congela el precio al consumir `grupos.grupo_creado` y `grupos` pasa el grupo de
   `BORRADOR` a `ABIERTO_A_INSCRIPCION` al consumir la respuesta. Los consumidores nacen con `auto-offset-reset: earliest`
   (grupo de consumidores nuevo): al arrancar leen los `grupo_creado` que ya estaban y abren también los grupos creados
   antes (los de prueba de L3 incluidos). Interruptores, **encendidos** por omisión: `CONGELAMIENTO_CONSUMO_HABILITADO`
   (tarifas) y `APERTURA_CONSUMO_HABILITADO` (grupos).

**Decisiones adoptadas por delegación del dueño del proyecto (2026-10-11, «lo más recomendado»):**
- El grupo se abre **automáticamente** al confirmarse el congelamiento del precio, sin interruptor apagado: es lo que la app
  ya promete («en un momento se abre para inscripciones»). No espera la cuenta del grupo (`nucleo-financiero` todavía no la abre):
  **supuesto A1, a confirmar con producto y con el dueño de `nucleo-financiero`**.
- **Admisión humana:** producción debe fijar `ADMISION_HUMANA_OBLIGATORIA=true` (es además el valor por omisión de la aplicación;
  el compose de TEST la deja en `false` para conservar «aceptar por enlace»).
- **Sustitución automática del administrador:** `SUSTITUCION_AUTOMATICA_ADMIN=false` (manual) por omisión.

## Tipo de cambio sintético para que «Simular pago» acredite (CORR-A, 2026-12-04)

**Por qué.** El registro de operaciones de Cumplimiento convierte cada operación a dólares. Sin tipo de cambio BOB→USD la
operación se completa igual, queda pendiente de medir y suena la alarma `ALR-07`. La base de TEST no trae ninguno: el único
del repo vive en `infra/seeders/dev/01`.

**Qué se hace.** `despliegue/ensayos/tipo_cambio_test.sh` aplica `infra/seeders/dev/20-tipo-cambio-test.json`: **una** fila
BOB→USD con fecha 2026-01-01, el mismo valor sintético de las semillas de dev (`MANUAL`, **no es del BCB**). Cubre toda
operación posterior (se toma la última fila con fecha ≤ la de la operación). Guardas: `nucleo-financiero` en
perfil `local` y la base sin marca de producción. **Nunca en producción**, que necesita la carga real con procedencia.

```bash
ssh root@161.97.85.216 'bash -s -- --estado'  < despliegue/ensayos/tipo_cambio_test.sh   # solo lee
ssh root@161.97.85.216 'bash -s'              < despliegue/ensayos/tipo_cambio_test.sh   # aplica (idempotente)
ssh root@161.97.85.216 'bash -s -- --retirar' < despliegue/ensayos/tipo_cambio_test.sh   # borra solo esa fila
```

## «Simular» en la app web (E2, 2026-12-25)

**Por qué.** El APK de prueba ya se compila con `PAGOS_DE_PRUEBA=true` (`.github/workflows/apk-de-prueba.yml`); la app web
no lo pasaba, así que en el navegador no había forma de cargar saldo de prueba. El Dockerfile ahora acepta el argumento, y
**va apagado por omisión**: sin él, ni el texto «Simular carga» ni la ruta quedan en el paquete.

**Qué hay que cambiar en el host.** El guion que construye la imagen, `/opt/aportaya/bin/construir-movil-web.sh`, **no está en
este repositorio**: el cambio no llega solo con el despliegue. A su `docker build` hay que agregarle el argumento:

```bash
docker build -f apps/movil/docker/Dockerfile.movil-web \
  --build-arg PAGOS_DE_PRUEBA=true \
  -t aportaya/movil-web:test .
```

Solo acepta `true` o `false`; otro valor corta la construcción. Con `true` contra el host de producción la app no arranca
(`validarGateway`, `apps/movil/lib/dominio/configuracion.dart`).

**Cómo comprobarlo**, sin entrar a la app (la respuesta esperada con el argumento es 1 o más; sin él, 0):

```bash
js=$(curl -s https://<app web>/flutter_bootstrap.js | grep -o 'main\.dart\.[0-9a-f]*\.js' | head -1)
curl -s "https://<app web>/$js" | grep -c 'Simular carga'
```

**Lo que además tiene que simular el servidor.** La app muestra el botón; el que decide es `nucleo-financiero`, que fuera de un
ambiente de prueba responde 404: el QR de carga de prueba (`aportaya.recarga.qr.modo=prueba`), el desembolso del retiro y el
negocio de prueba (`RETIRO_DESEMBOLSO_MODO=prueba` y `QR_NEGOCIO_DE_PRUEBA_SOCIO`, del contrato 2.2.0). Si falta uno, la app lo
dice («Este servidor no simula…») y no cambia nada.

## El corpus de identidad

TEST se usa además para juntar un corpus de verificación de identidad: por cada persona
que se da de alta, las tres fotos —anverso, reverso y prueba de vida— y la decisión que
tomó una persona sobre ellas.

**Una carpeta por usuario.** Las fotos van a MinIO, al bucket de archivos, bajo:

```
identidad/<usuarioId>/anverso-<uuid>.jpg
identidad/<usuarioId>/reverso-<uuid>.jpg
identidad/<usuarioId>/selfie-<uuid>.jpg
```

La carpeta es el `usuarioId` —un UUID opaco, nunca un nombre ni un número de documento:
la ruta no lleva datos personales adentro (ADR-034)— y el nombre empieza por la cara, así
que el expediente de alguien se ve listando una carpeta. El UUID del final está porque los
objetos **no se sobrescriben**: sacarse la foto de nuevo agrega una al lado de la anterior,
y la última es la que apunta la fila. La carpeta de cada expediente se muestra en el
backoffice, arriba de las fotos.

**Todo lo decide una persona.** No hay proveedor biométrico, ni puntaje, ni regla que
apruebe sola: el alta abre la verificación en `EN_REVISION` y lo único que la resuelve es
`POST /identidad/verificaciones/{id}/decision`, que exige el permiso
`VERIFICACION_RESOLVER` junto con `DOCUMENTO_IDENTIDAD_VER` (decide solo quien puede ver el documento) y guarda en `revisada_por` quién decidió. Rechazar sin motivo no
se admite. Eso es exactamente lo que hace útil al corpus: cada expediente queda con una
etiqueta puesta por alguien con nombre.

Se trabaja en **Cumplimiento → Verificación de identidad** del backoffice. La pantalla abre
en la cola **Por decidir** —los dos estados sin resolver, `PENDIENTE` y `EN_REVISION`— y al
abrir un expediente muestra las tres fotos juntas, porque cotejar la cara contra el
documento es mirarlas a la vez. Los enlaces son temporales (diez minutos) y cada uno se
pide al abrir, no al listar: cada lectura de una cédula queda registrada.

Un expediente al que le falta una foto **no se puede aprobar**, y la pantalla dice cuál
falta. Pasa cuando la cámara del teléfono falla y el alta sigue por la salida manual.

## La imagen del esquema tiene que existir SIEMPRE (2026-09-17)

El compose pide `aportaya/esquema:test` con `pull_policy: never`, y **los quince
servicios dependen de ella** con `condition: service_completed_successfully`. Si el tag
no está en el host, Coolify para los contenedores viejos, no puede crear los nuevos
—`No such image: aportaya/esquema:test`— y **el backend queda en cero**. Los tres
fronts siguen arriba, así que desde afuera parece que solo «no carga nada».

`reconstruir-si-cambio.sh` solo la rehacía cuando el commit tocaba `sql/`,
`despliegue/aplicar-esquema.sh` o `despliegue/Dockerfile.esquema`. Con el tag perdido
—una poda, un build que lo deja colgando— ningún commit la reconstruía, así que el
despliegue fallaba para siempre y el motivo no estaba a la vista: hay que ir a leer el
log del despliegue fallido en la base de Coolify.

Medido el 2026-09-17: pasó de verdad y dejó TEST sin backend media hora.

**El arreglo**, en `/opt/aportaya/bin/reconstruir-si-cambio.sh` (el guión vive en el
VPS, no en el repositorio) — reemplazar:

```bash
echo "$CAMBIOS" | grep -qE '^(sql/|despliegue/aplicar-esquema.sh|despliegue/Dockerfile.esquema)' && \
  construir docker build -f despliegue/Dockerfile.esquema -t aportaya/esquema:test .
```

por:

```bash
if echo "$CAMBIOS" | grep -qE '^(sql/|despliegue/aplicar-esquema.sh|despliegue/Dockerfile.esquema)' \
   || ! docker image inspect aportaya/esquema:test >/dev/null 2>&1; then
  construir docker build -f despliegue/Dockerfile.esquema -t aportaya/esquema:test .
fi
```

Y para levantarlo a mano cuando ya pasó:

```bash
cd /opt/aportaya/repo && docker build -f despliegue/Dockerfile.esquema -t aportaya/esquema:test .
/opt/aportaya/bin/disparar-despliegue.sh
```

**Cómo se ve el síntoma.** `docker ps` muestra solo `backoffice-*`, `web-*` y `movil-*`,
y ningún contenedor con el uuid de la aplicación del backend. El motivo está en el log
del despliegue, no en los logs de Docker:

```bash
docker exec coolify php artisan tinker --execute='$d=\App\Models\ApplicationDeploymentQueue::where("application_id",13)->orderByDesc("id")->first(); echo $d->status;'
```

Desde 2026-12-30 `reconstruir-si-cambio.sh` no escribe «listo en <sha>» al encolar: espera a que todo lo encolado termine
en `finished` (tope 30 minutos, `APORTAYA_TOPE_DESPLIEGUE` en segundos). `failed`, cancelado, vencido, nada encolado o
cola ilegible dejan `FALLA el despliegue de <sha>` con el motivo. Despues de `finished` mira que los contenedores de cada
aplicacion queden sanos dentro del mismo tope; cada llamada a docker de la espera tiene 60 s y vencida es FALLA. El guion del host se instala a mano:
`install -m 700 despliegue/host/reconstruir-si-cambio.sh /opt/aportaya/bin/`.

> `disparar-despliegue.sh` (versionado en `despliegue/host/`) escribe una linea `encolado <nombre> <uuid> en <sha>` por
> aplicacion y falla si alguna no se encola. La copia vieja del host pasaba su salida por `tail -2`: hasta instalar la
> versionada, que `aportaya-api` no aparezca en el log no significa que no se encolo.

## La limpieza de Coolify borra las imágenes que construye el host (2026-10-29)

El servidor tiene la limpieza forzada de Docker todos los días a las 00:00 UTC (20:00 en
Bolivia): `server_settings.docker_cleanup_frequency = '0 0 * * *'`,
`force_docker_cleanup = true`. Según `app/Actions/Server/CleanupDocker.php`
(`buildImagePruneCommand`), hace `docker rmi` de **toda imagen con tag que no use ningún
contenedor**, salvo las de aplicaciones que construye Coolify y las que llevan la etiqueta
`coolify.managed=true`. Las nuestras no son de ninguno de los dos casos: las construye el
host y el compose las pide con `pull_policy: never`.

Así que una imagen construida antes de las 20:00 y desplegada después **se pierde**. El
29-10 el temporizador construyó `aportaya/backoffice:test` a las 19:55, se puso a
construir la app móvil (12 min), la limpieza la borró a las 20:00 y el despliegue de las
20:18 falló con `No such image: aportaya/backoffice:test`. El backoffice quedó caído.
`aportaya/web:test` había corrido la misma suerte.

**El arreglo:** los cinco Dockerfile que se construyen en el host llevan
`LABEL coolify.managed=true` en la etapa final. Las imágenes que se reemplazan quedan
sin tag, y esas sí se borran (`docker image prune -f`), así que el disco no crece.

Para levantarlo a mano cuando ya pasó:

```bash
cd /opt/aportaya/repo
docker build -f apps/backoffice/docker/Dockerfile.backoffice \
  --build-arg CONF_NGINX=apps/backoffice/docker/nginx.desplegado.conf -t aportaya/backoffice:test .
docker build -f apps/web/docker/Dockerfile.web -t aportaya/web:test .
/opt/aportaya/bin/disparar-despliegue.sh
```

Para ver si pasó: `docker exec coolify-db psql -U coolify -d coolify -Atc "select created_at,
message from docker_cleanup_executions order by id desc limit 3"` y comparar la hora con la
del build en `logs/autodespliegue.log`.

## La API en 504 con todo sano: el enrutado quedó viejo (2026-09-18)

Síntoma engañoso: los quince contenedores `healthy`, el backoffice y el sitio en 200, y
**toda** ruta de `https://api.aportaya…` devolviendo `504` a los 31 segundos. Parece el
backend caído y no lo está: desde adentro contesta en milésimas.

```bash
G=$(docker ps --format '{{.Names}}' | grep '^gateway-')
docker exec "$G" curl -s -o /dev/null -w '%{http_code} %{time_total}s\n' \
  http://localhost:8080/api/v1/sesiones        # 401 en 0,2 s
```

Si el gateway contesta por dentro y el borde no, **lo que quedó viejo es el enrutado**:
Traefik sigue apuntando a un extremo que ya no existe. Pasó después de un despliegue
fallido —el de la imagen del esquema, acá arriba— que destruyó los contenedores y los
recreó a mano: quedó un estado intermedio en el que el proxy no alcanzaba la IP del
contenedor nuevo en la red del compose.

**Después de reiniciar un servicio**, el gateway lo vuelve a usar en menos de 5 s desde que está sano: si a los 15 s sigue en
503 o 504, el problema es el servicio y no la espera. Mientras está caído, cada pedido a ese servicio da
504 (AP-BOR-03) a los 3 s, y los demás servicios siguen. Se comprueba con `bash despliegue/kong/probar_caida.sh`.

**El arreglo es un despliegue limpio**, que es lo que lo resolvió de verdad:

```bash
/opt/aportaya/bin/disparar-despliegue.sh
```

Como diagnóstico sirve comparar, desde el proxy, las **dos IP del mismo contenedor** —la
de la red del compose y la de la red `coolify`—:

```bash
docker inspect $(docker ps --format '{{.Names}}' | grep '^gateway-') \
  --format '{{range $k,$v := .NetworkSettings.Networks}}{{$k}}={{$v.IPAddress}}{{println}}{{end}}'
docker exec coolify-proxy wget -qO- --timeout=8 http://<ip-del-compose>:8080/api/v1/sesiones
docker exec coolify-proxy wget -qO- --timeout=8 http://<ip-coolify>:8080/api/v1/sesiones
```

Que una agote el tiempo y la otra conteste 401 confirma que el backend está bien y que el
problema es por dónde lo busca el proxy. Cuando el enrutado está sano, **las dos
contestan**.

> **No es** que a `coolify-proxy` le falte la red del backend. Está en ella —y en las de
> los otros ~38 recursos— y Coolify la conecta sola en cada despliegue. Comprobarlo con
> `grep` pide cuidado: el nombre de la red es el uuid del recurso seguido de dígitos, así
> que un patrón como `^n3wymuuo ` (con espacio) no calza nunca y hace leer «no está»
> donde dice que sí:
>
> ```bash
> docker inspect coolify-proxy \
>   --format '{{range $k,$v := .NetworkSettings.Networks}}{{$k}}={{$v.IPAddress}}{{println}}{{end}}' \
>   | grep -i n3wymuuo
> ```

## El esquema sólo se crea; la nulabilidad ahora converge (2026-09-18)

`sql/aplicar.sql` levanta las tablas con `CREATE TABLE IF NOT EXISTS`. Sobre una base
**ya creada** —como la de TEST— eso significa que un cambio en el `.puml` no llega
nunca: el esquema se aplica entero, no pasa nada, y el modelo y la base quedan diciendo
cosas distintas hasta que un `INSERT` falla.

Desde ahora, `sql/15_infra/nulabilidad.sql` —generado— corre en cada aplicación y
**afloja** el `NOT NULL` de toda columna que el modelo declara opcional. Sobre una base
recién creada no hace nada.

**No es un sistema de migraciones.** Hace una sola cosa y en una sola dirección. No
agrega columnas, no cambia tipos, no aprieta nada y no borra nada, así que no puede
perder datos ni fallar por datos existentes. Todo lo demás —una columna nueva, un tipo
distinto, un `NOT NULL` que se quiere imponer— sigue necesitando decidirse a mano, y con
datos de por medio eso es un trabajo aparte.

Probado sobre PostgreSQL 16: base limpia → esquema → prueba de humo **166 OK, 0 FALLA**;
después se le devolvió el `NOT NULL` a mano para imitar a TEST, se reaplicó el esquema y
las columnas volvieron a admitir nulos.

> **En producción va en ventana.** `aplicar.sql` corre todo en una transacción y cada
> `ALTER` toma un `ACCESS EXCLUSIVE` sobre su tabla. Son cambios de catálogo —no
> reescriben la tabla, son instantáneos— pero mientras dure la transacción nadie más
> toca esas tablas.

## Secretos que hay que cargar en Coolify antes de subir (2026-10-10)

Solo NOMBRES; los valores no viven en el repositorio. Cada uno se genera una vez, en una
terminal propia, y se pega en las variables de la aplicacion `aportaya-api`:

```bash
openssl rand -hex 32     # 64 caracteres hex; el servicio exige al menos 32
```

| Variable | La lee | Sin ella | Como se ve el fallo |
| --- | --- | --- | --- |
| `QR_INTERNO_CLAVE` | `nucleo-financiero` | **no arranca** (`ContenidoDeQr`: «necesita al menos 32 bytes», bean `qrInterno`) | contenedor en `restarting`; la ola 3 del compose no queda sana y **las olas siguientes (publicidad, tarifas, transparencia) nunca arrancan**; las rutas `/api/v1/billetera`, `/contabilidad`, `/custodia` dan 503 |
| `MFA_LLAVES` (formato `1:<llave>`, la llave de 32+ caracteres) y `MFA_LLAVE_VIGENTE` (`1`) — desde F1.S3.M2 | `identidad` | **no arranca** (`LlavesDeFactor`: «aportaya.mfa.llaves es obligatoria») | contenedor de identidad en `restarting`; como va en la primera ola, **ningún otro servicio valida tokens**. Cifran el secreto TOTP en `factor_mfa`: **rotar la llave exige agregar una versión nueva** (`1:<vieja>,2:<nueva>` y vigente `2`), nunca reemplazarla, o los TOTP enrolados dejan de verificar |
| `IDENTIDAD_STEP_UP_V1_HASTA` (ISO-8601 con zona, p. ej. `2026-12-15T00:00:00Z`) — desde REV-13 B7 (2026-12-02); la fecha la decide Pablo (P-18), runbook `docs/operacion/step-up-gobierno-identidad.md` | `identidad` | **no arranca** (ausente: «Could not resolve placeholder 'IDENTIDAD_STEP_UP_V1_HASTA'»; vacía o sin zona: «aportaya.step-up.gobierno.v1-hasta es obligatoria» / «no es una fecha ISO-8601 con zona») | contenedor de identidad en `restarting`; como va en la primera ola, **ningún otro servicio valida tokens**. Antes de este cambio el compose no la declaraba y TEST corría con el valor por omisión del repositorio: **cargarla en Coolify antes de promover** |
| `ENTREGAS_LLAVE_CIFRADO_CUENTAS` — desde F1.L2.M07 (2026-11-21) | `entregas` | **no arranca** (`CU18RegistrarCuentaDestino`: «llave-cifrado-cuentas falta o es igual a la pimienta»; si falta la variable, Spring no resuelve el placeholder) | contenedor de entregas en `restarting`; `/api/v1/entregas`, `/desembolsos` y `/cuentas-bancarias` dan 503. Tiene que ser **distinta** de `SEGURIDAD_PIMIENTA`. Las cuentas registradas antes quedaron cifradas con la pimienta (datos sintéticos, P-14): hoy no las descifra nadie |
| `INVITACIONES_CLAVE` | `identidad` | arranca (UP) pero **toda invitacion falla en runtime** con 500: `SecretoDeInvitacion.firmar` lanza `IllegalStateException` si la clave tiene menos de 32 caracteres | readiness verde: el problema solo aparece al emitir/validar/consumir una invitacion |
| `DOCUMENTO_HUELLA_CLAVE` (32 caracteres o más, la **misma** en los dos) | `identidad` y `kyc` | arrancan, pero no se puede contestar si alguien es dueño de un negocio (condición 190) y **nadie puede firmar por un negocio con dueños declarados**. Además, cada documento que se cargue mientras falte queda sin huella para siempre, porque el número no se guarda: conviene ponerla antes de desplegar. Si tiene menos de 32 caracteres, **no arrancan** | `kyc` contesta 503 `AP-CU143-17` y `publicidad`, 503 `AP-CU143-08` |
| `CRIBADO_HUELLA_CLAVE` (32 caracteres o más) | `cumplimiento` | arranca; sin ella cambia cómo se revisan las coincidencias (los parámetros los define Cumplimiento) |

**Cuenta de servicio de `grupos` (F1.L4.M19, dec11 lote8).** Desde M19 `grupos` busca a una persona por teléfono
preguntándole a `identidad` con su propia cuenta de servicio (rol `SERVICIO_GRUPOS`); sin esa credencial **la búsqueda por
teléfono falla cerrada** y la invitación a alguien que ya tiene cuenta no sale. Las tres variables se declaran en
`docker-compose.coolify.yml` (servicio `grupos`) y las genera `scripts/generar_compose.py`, **sin valor por omisión**
(`${VAR:-}` vacío para que Coolify pueda cargarlas; ninguna vive en el repositorio):

| Variable | Qué es | De dónde sale el valor |
| --- | --- | --- |
| `GRUPOS_SERVICIO_TELEFONO` | el teléfono de la cuenta de servicio en `identidad` | se crea con `nuevo_servicio.py` (la cuenta con rol `SERVICIO_GRUPOS`) |
| `GRUPOS_SERVICIO_CLAVE` | su credencial (mínimo 16 caracteres) | el mismo comando; **no se pega en un chat ni en un ticket** |
| `GRUPOS_SERVICIO_TOTP_SEMILLA` | la semilla TOTP de esa cuenta | el mismo comando, una sola vez |

Cómo se cargan: en Coolify → aplicación `aportaya-api` → *Environment Variables*, copiando cada valor desde la
terminal propia (`ssh root@161.97.85.216 'cat /opt/aportaya/secretos/grupos-cuenta-servicio-test.env'`), nunca por el
chat. Se redespliega y se comprueba que `grupos` está `UP` en `/actuator/health/readiness` y que invitar por teléfono a
alguien con cuenta responde 201. A medias (teléfono sin clave o sin semilla), `grupos` no arranca; el procedimiento
paso a paso está en `docs/trabajo/2026-11-21-plan-correcciones/SERVIDOR-TEST.md` (paso 4).

**Si una cuenta de servicio deja de entrar** (`sin credencial de servicio` en su registro), la base puede tener otra clave que Coolify.
Que el guion diga `clave=si` no lo descarta. `aprovisionar_cuentas_servicio_test.sh --comprobar` pide un token por cada cuenta;
`--resincronizar <servicio>` dice qué cambiaría, y con `--confirmar --por <código público> --motivo "…"` deja en la base la clave y la semilla del archivo, sin borrar nada y con su evento de auditoría, y levanta el bloqueo de 30 minutos por
intentos fallidos. Después, las tres variables de ese archivo tienen que ser las de Coolify.

Ninguna de las dos tiene valor por omision a proposito (regla 90.3.4). **`INVITACIONES_CLAVE`
no puede rotarse a la ligera**: las invitaciones ya emitidas se firman con esa clave y dejarian
de validar.

**Push real por FCM en `notificaciones` (2026-12-06).** El compose le pasa al contenedor de `notificaciones` cinco
variables que lee `ConfiguracionDePush` (`servicios/notificaciones/.../infraestructura/push/ConfiguracionDePush.java`).
Solo NOMBRES; los valores se cargan en las variables de Coolify, nunca en el repositorio:

| Variable | Qué es | Valor si no se carga |
| --- | --- | --- |
| `APORTAYA_NOTIFICACIONES_PUSH_HABILITADO` | interruptor del push real | `false`: sale el proveedor simulado y nada va a la red |
| `APORTAYA_NOTIFICACIONES_PUSH_PROVEEDOR` | `simulado`, `fcm` o `apns` | `simulado` |
| `APORTAYA_NOTIFICACIONES_PUSH_FCM_PROYECTO` | `project_id` de la cuenta de servicio (proyecto Firebase `pasanaku-4ca43`) | vacío |
| `APORTAYA_NOTIFICACIONES_PUSH_FCM_CUENTA` | `client_email` de la cuenta de servicio | vacío |
| `APORTAYA_NOTIFICACIONES_PUSH_FCM_CLAVEPRIVADA` | `private_key` de la cuenta de servicio (secreto) | vacío |

Las tres credenciales no tienen valor por omisión (`${VAR:-}` vacío, para que Coolify no las pida siempre). Solo se
exigen con `HABILITADO=true` y `PROVEEDOR=fcm`: con el interruptor apagado `ConfiguracionDePush` devuelve el simulado
sin leerlas y el servicio arranca igual. Para encender: cargar las tres credenciales y luego
`APORTAYA_NOTIFICACIONES_PUSH_HABILITADO=true` y `APORTAYA_NOTIFICACIONES_PUSH_PROVEEDOR=fcm`; si falta una, el servicio
no arranca (regla 90.3.4).

La cuenta de servicio está en el VPS de TEST, fuera del repositorio: `/opt/aportaya/firebase-cuenta-servicio.json`
(modo 600). Para copiar cada campo sin imprimirlo en pantalla, llevarlo al portapapeles o a un archivo temporal de
modo 600 que se borra al terminar, por ejemplo:

```bash
sudo jq -r .client_email /opt/aportaya/firebase-cuenta-servicio.json | wl-copy      # o xclip / pbcopy en el equipo
sudo jq -r .private_key  /opt/aportaya/firebase-cuenta-servicio.json | wl-copy      # PEM completo, con los saltos de línea
sudo jq -r .project_id   /opt/aportaya/firebase-cuenta-servicio.json | wl-copy
```

No pegar la `private_key` en un chat, un ticket ni un log. `ClaveFirmante` acepta el PEM con saltos de línea reales o con
`\n` literales (`ClaveFirmante.java:57`), así que sirve el valor tal como lo entrega `jq -r`.

Con proveedor `fcm`, **iOS también sale por FCM**: Firebase entrega a APNs con la clave APNs (`.p8`) subida en la consola
de Firebase, así que no hace falta cargar las variables `APORTAYA_NOTIFICACIONES_PUSH_APNS_*` ni usar el proveedor `apns`.

Siguen siendo las de antes y ya deben estar cargadas: `BD_CLAVE`, `BD_USUARIO_ADMIN`,
`BD_CLAVE_ADMIN`, `ARCHIVOS_USUARIO`, `ARCHIVOS_CLAVE`, `SEGURIDAD_PIMIENTA`,
`WEBHOOK_SECRETO`, `CERTIFICADOS_CLAVE_FIRMA`, `CUENTA_PUENTE_CUSTODIA`, `BASE_URL_PUBLICA`,
`SIN_NIT_EMISOR`, `JWT_CLAVE_FIRMA`, `PERFIL_SPRING`, `WEB_HOSTS_PERMITIDOS`, `URL_APP`, y
las `GMAIL_*` / `NOTIFICATION_EMAIL_PROVIDER`.

`inversiones` no suma ningun secreto: su aliado queda `deshabilitado` (`INVERSIONES_ALIADO_*`
y `INVERSIONES_LIBRO_CREDENCIAL_SERVICIO` van fijos y vacios en el compose; el servicio los
declara con valor por omision). El unico modo que acepta un perfil productivo es
`deshabilitado` (`GuardiaDeProduccion`).

**`APORTAYA_CORS_ORIGENES`** (nueva en el compose, gateway y servicios): solo la leen los perfiles
`staging`/`production`; con `local` no tiene efecto. Hoy no hay que cargarla. Pero **TEST no puede pasar a
`production` todavia**: no hay un banco real que pague los retiros. Los dos `ProveedorDeRetiros` que
existen son de prueba: con `DesembolsosProveedorLocal` el servicio no arranca ahi (`GuardiaDeSimulaciones`), y
`RetirosProveedorSimulado` queda deshabilitado, asi que ningun retiro sale. Se queda en `PERFIL_SPRING=local`.

> **Corrección (2026-12-05, H3.S4.M6): desde que el gateway es Kong (ADR-060), en TEST
> `APORTAYA_CORS_ORIGENES` es OBLIGATORIA y no puede estar vacía.** Lo de arriba sigue valiendo
> para los servicios Spring, pero Kong la exige **en todo entorno, también con `local`**
> (`despliegue/kong/inyectar.lua`, bloque CORS): Kong trata una lista vacía como `*`, así que sin
> orígenes —o con `*`— el contenedor sale con «sin origenes de CORS en el entorno 'local': falta
> APORTAYA_CORS_ORIGENES» y queda reiniciándose en bucle. Así se cayó la API de TEST el
> 2026-12-05: la variable existía en Coolify, pero **vacía**.
>
> Valor en TEST (no es un secreto; lista separada por comas, orígenes exactos, sin `*`):
>
> ```
> https://backoffice.aportaya.161.97.85.216.sslip.io,https://app.aportaya.161.97.85.216.sslip.io
> ```
>
> Si el sitio público (`https://aportaya.161.97.85.216.sslip.io`) llegara a llamar a la API desde
> el navegador, su origen se agrega a la lista. `reconstruir-si-cambio.sh` la lee de Coolify
> antes de construir y **no despliega** si está vacía, ausente o con `*` (deja `SIN DESPLEGAR …
> APORTAYA_CORS_ORIGENES …` en `logs/autodespliegue.log` y no toca el gateway en marcha); al
> cargarla, la corrida siguiente del temporizador despliega sola. Chequeo suelto:
> `reconstruir-si-cambio.sh --verificar-cors '<valor>'` (exit 0 válida, 2 inválida). Un despliegue
> disparado a mano desde Coolify **no** pasa por este chequeo.

**Credencial de `svc_inversiones`.** El rol nace `NOLOGIN` y el servicio no puede conectarse
hasta que tenga clave. El compose ahora le pasa al trabajo de esquema `ROLES_CLAVE: ${BD_CLAVE}`
y `despliegue/aplicar-esquema.sh` da esa clave **solo** a los `svc_*` que no tienen login o no
tienen clave (no rota los que ya la tienen). No hay variable nueva que cargar.

## El esquema ahora expande antes de aplicar (2026-10-10)

El 503 del intento anterior tuvo una causa mas profunda que las claves: **el trabajo de esquema
fallaba sobre la base de TEST** y, por `service_completed_successfully`, no arrancaba ningun
servicio (`docs/evidencia/carril-D3/FASE1.md`):

```
psql:/sql/10_tablas/02_grupos_turnos/invitacion.sql:34: ERROR:  column "consumidor_id" of relation "grupos.invitacion" does not exist
esquema exited with code 3
```

`CREATE TABLE IF NOT EXISTS` no agrega a una tabla existente las columnas que el modelo sumo, y
el primer `COMMENT ON COLUMN` que las nombra aborta toda la transaccion. Ademas los `CHECK` en
linea no se refrescan (la semilla de la cuenta `CUSTODIA_INVERSION` violaba el `CHECK` viejo).

`aplicar-esquema.sh` ahora **expande** antes de aplicar: aplica `aplicar.sql` en una base de
referencia descartable, y por cada columna que le falta a una tabla real emite
`ADD COLUMN`, y por cada `CHECK` cuya definicion cambio lo reemplaza. Es derivado y aditivo (ver
el comentario del script); sobre una base vacia no hace nada; sin permiso para `CREATE DATABASE`
**frena** antes de tocar nada, porque no tendria con que comparar. Una columna `NOT NULL` sin `DEFAULT` entra opcional.

**Entra todo o nada.** La expansion, `aplicar.sql`, los `CHECK` nuevos y la comparacion de tipos van en una sola transaccion: si
algo no entra, la base queda como estaba y el registro nombra todo lo que falta, sin mostrar filas. Una columna de texto o
numero que quedo mas chica que en el modelo se ensancha; cualquier otra diferencia de tipo frena. La columna obligatoria que
entro opcional se cierra despues de las semillas, si no tiene filas vacias; si las tiene, avisa.

Medido contra una base con los datos de `59370bbd` (402 tablas, 11 usuarios, 25 movimientos):
esquema `exit 0`, 436 tablas, **0 tablas pierden filas**, y una segunda corrida no agrega nada.

La causa de fondo esta en el generador (`scripts/generar_ddl.py`, regla 97.1): lo correcto es que
emita el `ADD COLUMN IF NOT EXISTS` desde el modelo. Mientras no lo haga, esta expansion es la red.

## Procedimiento de subida segura a TEST, por etapas

Orden y verificacion de cada etapa. Si una etapa falla, **no se sigue**.

**Etapa 0 · antes de tocar nada (local).**
`bash despliegue/ensayos/arranque_completo.sh` con `D3_ESCENARIO=actualizacion` (aplica `sql/`
de lo que corre hoy en TEST y despues el actual, levanta los servicios y corre el humo). Debe
terminar con `RESUMEN humo: 0 falla(s)`. Un `COMMIT` anterior distinto del de TEST se fija con
`D3_COMMIT_ANTERIOR=<sha>`.

**Etapa 1 · secretos.** Cargar `QR_INTERNO_CLAVE` e `INVITACIONES_CLAVE` en Coolify
(arriba). Verificar que **ambas** existen y tienen 64 caracteres, sin mostrarlas.

**Etapa 2 · respaldo.** `pg_dump -Fc pasanaku > /opt/aportaya/respaldos/pre-<sha>.dump` en el
VPS y `pg_restore --list` sobre el archivo (un respaldo que no se lee no es respaldo, regla
97.3.6). Anotar el sha desplegado hoy: es el destino del revert.

**Etapa 3 · imagen del esquema y del gateway.** Construir `aportaya/esquema:test` y
`aportaya/kong:test` (el timer lo hace; o `docker build -f despliegue/Dockerfile.esquema` y
`docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:test despliegue/kong`).
Verificar `docker image inspect aportaya/esquema:test`. Correr el trabajo de esquema **solo**, a mano,
contra la base real y leer su salida: debe terminar `esquema: listo`, con la lista de columnas
agregadas y `roles svc_* con credencial: 15 de 15`.

```bash
docker run --rm --network aportaya-interna -e PGHOST=postgres -e PGUSER="$BD_USUARIO_ADMIN"   -e PGPASSWORD="$BD_CLAVE_ADMIN" -e PGDATABASE=pasanaku -e ROLES_CLAVE="$BD_CLAVE" aportaya/esquema:test
```

Como es aditivo, **las imagenes viejas siguen funcionando contra el esquema nuevo** (columnas nuevas
opcionales o con default, tablas nuevas ignoradas). Esta es la etapa «expandir» de la regla 97.3.5.

**Etapa 4 · servicios.** Antes de activar los servicios con GU-15, ejecutar
`bash despliegue/host/crear-topicos.sh` desde el checkout del SHA candidato, con el Kafka de TEST
levantado. La revisión `f957167b` todavía no incluye el tópico de revocaciones en ese script.
Desde el host, comprobar `aportaya.identidad.revocacion` en el broker con `kafka-topics --describe`
y `kafka-configs --describe`. Debe haber una partición con líder y la configuración del candidato
(`compact,delete`, retención de una hora y segmentos de diez minutos). Confirmar publicación y
lectura habilitadas. Sin tópico o sin carga inicial, un servicio con el lector habilitado rechaza
los tokens con `sesion_id` y la sonda `revocacion` queda DOWN.

Reconstruir las quince imagenes (de a una; el timer) y desplegar. Orden que impone el compose:
`esquema` -> `identidad` -> olas de a cuatro. Verificar:

```bash
docker ps --format '{{.Names}} {{.Status}}' | grep -v healthy   # nada debe quedar unhealthy/restarting
for s in identidad nucleo-financiero inversiones; do
  docker exec "$(docker ps --format '{{.Names}}' | grep "^$s-")"     wget -qO- http://127.0.0.1:8080/actuator/health/readiness; echo; done
```

**Etapa 5 · humo por el borde.** `GET https://api.aportaya…/api/v1/sesiones` sin token debe dar 401
(no 503/504); `GET /api/v1/inversiones/productos` sin token, 401; un login con el operador de plataforma.
Es lo que hace `despliegue/ensayos/arranque/humo.sh` apuntando al gateway local.

Para verificar GU-15, consultar `/actuator/health/revocacion` en cada réplica con el lector
habilitado. Los checks de estado del proceso y de una solicitud sin token no prueban revocación.
Abrir dos sesiones sintéticas y comprobar que ambas funcionan. Revocar una y verificar que se
rechaza dentro de cinco segundos en todos los servicios que validan sesiones, mientras el control
sigue funcionando. Repetir tras un reinicio controlado mientras el token revocado todavía esté
dentro de su vigencia original. Registrar SHA desplegado, resultado de `estado`, salud por réplica
y tiempo de propagación, sin copiar tokens ni datos de usuarios al reporte.

**Marcha atras, sin perdida de datos.** El esquema solo se expandio: no hay nada que deshacer en
la base. Se revierte el codigo con un **revert-commit** sobre `test` (el mismo mecanismo que ya se
uso: `git revert <sha-de-la-subida>`, push, y el timer reconstruye y despliega el estado anterior).
Si ademas fallo el trabajo de esquema, no se tocó la base (la transaccion es una sola). El
respaldo de la etapa 2 solo se restaura si hubo corrupcion, no para volver atras.

Dos cosas que un revert **no** deshace, a saber: (1) las columnas y tablas agregadas siguen ahi
—inofensivas para el codigo viejo—, y (2) las restricciones `CHECK` ya ensanchadas.

**Antes de volver a un código que no conoce los avisos apartados** (anterior a `7aa0e5b16`, #1154). Ese esquema no admite el estado
`APARTADO`: si queda uno, el trabajo de esquema **frena sin cambiar nada** y nombra la cola
(`NO ENTRA: hay filas que no cumplen <esquema>.evento_dominio.ck_<esquema>_evtdom_estado`). Con `volver-a.sh`, que no toca el esquema,
no frena, pero el código anterior no los ve y no salen nunca. En los dos casos, primero:

1. Con el código nuevo todavía andando, listar los apartados. No debe decir nada; si lista alguno, cada fila es servicio y aviso:

<!-- avisos-apartados -->
```sql
SELECT format('SELECT %L, id FROM %I.evento_dominio WHERE estado = ''APARTADO'' ORDER BY ocurrido_en, id', n.nspname, n.nspname)
  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE c.relname = 'evento_dominio' AND c.relkind = 'r' ORDER BY 1 \gexec
```

2. Devolver cada uno con `VOLVER`, con motivo, como dice `docs/operacion/alarmas/ALR-54-caso-retenido.md`. **Solo existe en la imagen
   nueva**: hacerlo antes de cambiarla. El aviso vuelve a la espera con su fecha y se reintenta; si su causa sigue, vuelve a
   fallar. No cambiar el estado a mano en la base: se pierde quién lo devolvió.
3. Repetir la consulta hasta que no liste nada, y recién ahí volver atrás.

La tabla `evento_apartado` y los índices nuevos quedan y no molestan. Al volver a avanzar no hay que hacer nada. El paso entero se
ensaya con `despliegue/host/pruebas/probar_vuelta_atras_con_apartados.sh`.

## Lo que este entorno NO es

No es producción ni se le parece: una réplica por servicio, sin respaldo
automático de la base y con el segundo factor de desarrollo encendido.

## Antes de desplegar CU-19 al saldo: reembolsos ejecutados sin devolver (obligatorio)

Antes del despliegue, en la base del entorno (TEST o producción), con el rol dueño:

```bash
psql -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/reembolsos_ejecutados_sin_devolver.sql
```

**Si devuelve alguna fila, no se despliega** hasta que dos personas la hayan resuelto una por una (qué se le debe a quién y por qué
vía). No hay reemisión automática, y no se corrige a mano en la base. Se anota el resultado, sin importes ni identificadores en el
repositorio.

## Próximo pase (el que siga al del 2027-01-02): tópicos y semillas antes de desplegar

1. Correr `despliegue/host/crear-topicos.sh` desde el checkout del SHA candidato **antes** de desplegar: el broker no
   crea tópicos solo y hay dos nuevos, `aportaya.identidad.persona_correo_cambiado` y
   `aportaya.identidad.aviso_de_correo_cambiado` (con su `.DLT` el que se consume).
2. `notificaciones` necesita en la base el evento `CORREO_DE_LA_CUENTA_CAMBIADO` y sus dos plantillas
   (`sql/60_semillas/15-eventos-y-plantillas.sql`, filas nuevas). Sin ellas el aviso de cambio de correo va a la cola
   muerta. Aplicarlas con el mismo mecanismo de semillas del pase.

Lo fijado para el pase del 2027-01-02 no cambia.

## Antes de promover a `test`: variables obligatorias

`nucleo-financiero` no arranca sin `SALDO_MAXIMO_BILLETERA_BOB` y `SALDO_MAXIMO_BILLETERA_USD` (falla cerrado, a propósito). El 2026-12-10
se promovió sin cargarlas y `nucleo-financiero` no arrancó en TEST de 19:16 a 19:32 (hora de Bolivia): sin saldo, recargas ni retiros. Valores cargados en TEST: BOB `50000.00`
(D33, tope del nivel REFORZADA; los topes por nivel siguen aparte) y USD `0.01`, que en la práctica rechaza toda recarga en dólares (D36: la
billetera es solo en moneda nacional).

Antes de cada pase, listar las obligatorias (las que no tienen `:-`) que el pase agrega y comprobar en Coolify que tengan valor:

```bash
diff <(git show origin/test:docker-compose.coolify.yml | grep -oE '\$\{[A-Z_0-9]+\}' | sort -u) \
     <(git show origin/<rama-del-pase>:docker-compose.coolify.yml | grep -oE '\$\{[A-Z_0-9]+\}' | sort -u)
```

## Comprobantes fiscales repetidos: contarlos antes de subir (CU-114, 2026-12-25)

El esquema crea un índice único: un comprobante fiscal respalda una sola factura de publicidad (`R-PUB-41`). Si la base ya
tiene un comprobante en dos facturas, el índice no se puede crear y **el esquema se corta**. Antes de promover, en la base:

```sql
SELECT factura_electronica_id, count(*) AS facturas, array_agg(id ORDER BY generada_en) AS factura_publicidad_ids
  FROM publicidad.factura_publicidad
 WHERE factura_electronica_id IS NOT NULL
 GROUP BY factura_electronica_id
HAVING count(*) > 1;
```

Lo esperado es ninguna fila. Si aparece alguna, **no se promueve**: pasale los identificadores a Contabilidad para que decida
cuál factura respalda ese comprobante. No edites ni borres facturas a mano.

## Anunciantes que ya pasaron su límite de gasto (2026-12-25)

Al aplicar el esquema, lo gastado en publicidad se recalcula una sola vez desde los cargos. El registro dice cuántas campañas
habían pasado su presupuesto y cuántas cuentas su límite del mes (`NOTICE: R-PUB-02/03`): quedan en el tope y no gastan más.
Lo ya cobrado de más **sigue en la factura de ese mes**.

**Antes de aplicar**, con el mismo usuario que aplica el esquema, corré la consulta de
[facturacion-de-publicidad.md](../docs/operacion/facturacion-de-publicidad.md) (punto 3) y guardá el resultado: dice quiénes se
pasaron y por cuánto. También comprueba que ese usuario ve todos los cargos: si da error, el esquema se va a cortar.

Si aparece `query would be affected by row-level security`, el esquema se aplicó con un usuario que no ve todos los cargos: no
cambió nada; hay que aplicarlo con el administrador de la base.

## Primer ingreso al backoffice y siembra de operadores (ADR-092, 2026-12-25)

Variables, orden y pasos para entrar: `docs/operacion/ingreso-al-backoffice.md`. Variables nuevas de identidad, opcionales y
vacías por omisión: `IDENTIDAD_SIEMBRA_OPERADORES` y `IDENTIDAD_SIEMBRA_ARCHIVO`. Antes de redesplegar hay que correr
`politica_invitacion_test.sh`: agrega la política `ENROLAMIENTO_FACTOR`. Con `IDENTIDAD_FACTOR_CORREO_OPERADOR=true` (D39) no
se pide activar el autenticador.

## Correo real, URL del backoffice y métricas: variables del carril L4 (2026-12-12)

Solo NOMBRES y valores no secretos. Los secretos se cargan en Coolify → aplicación `aportaya-api` →
*Environment Variables*, nunca en el repositorio ni en un chat. Las genera `scripts/generar_compose.py --coolify`.
Plan y evidencia: `docs/trabajo/2026-12-12-l4-config-despliegue/`.

| Variable | La lee | ¿Secreta? | Valor en TEST | Sin ella / mal cargada |
| --- | --- | --- | --- | --- |
| `URL_BACKOFFICE` | `identidad` (`EmisorDeInvitaciones`) | no | la URL pública del backoffice de TEST, `https://…` (la misma que publica Traefik para el front `backoffice`) | **identidad no arranca** (sin `:-`, Coolify la pide): vacía, que no sea http(s) o en `localhost` → «aportaya.acceso.url-backoffice (URL_BACKOFFICE) …». Como identidad va en la primera ola, ningún otro servicio valida tokens. Antes, el enlace de invitación del operador salía con `http://localhost:4200` |
| `PUBLICIDAD_ENTREGA_PEPPER` | `publicidad` (CU-167) | **sí** | 32 caracteres o más, al azar: `openssl rand -hex 32` | con `PERFIL_SPRING=production` **publicidad no arranca** y el error nombra la variable; en TEST (`local`) arranca, pero pedir o confirmar un código de entrega responde 503 `AP-CU167-05`: nadie puede entregar y las compras vuelven al cliente a los 7 días. Cambiarla solo anula los códigos vigentes (10 minutos) |
| `PORTAL_SOCIOS_URL` | `identidad` | no | la URL pública del portal del socio, `https://…` | el enlace de invitación al portal sale vacío |
| `NOTIFICACIONES_CORREO_PROVEEDOR` | `notificaciones` (`ConfiguracionDeCorreo`) | no | `gmail_api` para que salga correo de verdad; por omisión `simulado` | `simulado`: no sale ningún correo y la fila `CORREO_GMAIL_API` no enruta (los avisos por CORREO no se crean). Un valor distinto de `simulado`/`gmail_api` → **notificaciones no arranca** |
| `GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET`, `GMAIL_REFRESH_TOKEN` | `identidad` y, desde L4, también `notificaciones` | **sí** (las tres) | las mismas que ya usa identidad (cliente OAuth de Google con alcance `https://www.googleapis.com/auth/gmail.send`) | con `gmail_api` y alguna vacía → **notificaciones no arranca** y el error nombra la variable (nunca el valor). Refresh token revocado → los envíos quedan con `CREDENCIAL_RECHAZADA` y, tras 5 intentos, en cola muerta |
| `GMAIL_FROM_EMAIL` | `identidad` y `notificaciones` | no | la cuenta de Gmail dueña del refresh token | con `gmail_api`, vacía o que no sea una dirección → **notificaciones no arranca** |
| `NOTIFICACIONES_DESPACHO_HABILITADO` | `notificaciones` (`DespachoDeLaCola`, CU-83) | no | `true` (es el valor por omisión del compose) | `false`: nadie despacha `cola_envio` y **no sale ningún mensaje** por ningún canal (era el estado de TEST antes de L4) |
| `KYC_NIVEL_COMPLETO_HABILITADO` | `kyc` (CU-02, pedir el nivel completo) | no | `false` | `true`: una persona verificada puede pedir el nivel más alto; lo decide Cumplimiento. **Sube topes de dinero**: encender solo cuando Cumplimiento diga qué se exige |
| `ERP_FACTURAS_PUBLICIDAD_HABILITADO` | `erp` (`ConsumidorDeFacturasDePublicidadKafka`, CU-114) | no | `false` | `true`: cada factura de publicidad abre su cuenta por cobrar. Exige el plazo de abajo. Los eventos `factura_publicidad_generada` anteriores a esta versión no traen moneda y se rechazan (cola muerta); no debería haber ninguno: con el rol real la liquidación leía consumo cero y no emitía factura. Antes de encender, comprobá que `publicidad.factura_publicidad` esté vacía |
| `ERP_FACTURAS_PUBLICIDAD_DIAS_VENCIMIENTO` | `erp` | sí, si lo anterior es `true` | — | Días hasta el vencimiento. **Lo decide Contabilidad**; sin él, encendido, `erp` no arranca |
| `ERP_LLAVE_CIFRADO_CUENTAS` | `erp` (`CU102CuentaDeProveedor`) | no | — | Secreto de 32 caracteres o más, uno por entorno. Cifra las cuentas bancarias de los proveedores. Vacía: no se cargan ni se confirman cuentas (503) y el resto anda; más corta, `erp` no arranca. **No se cambia ni se pierde**: lo ya cifrado se lee solo con ella |
| `ERP_ESPERA_CUENTA_PROVEEDOR` | `erp` | no | — | Cuánto se espera antes de pagarle a un proveedor en su cuenta nueva, como duración (`PT24H`). **Lo decide Contabilidad**; vacía, no se confirman cuentas |
| `NOTIFICACIONES_CAMPANAS_HABILITADO` | `notificaciones` (`EnvioDeCampanas`, CU-181) | no | `false` | `true`: salen los avisos comerciales aprobados, solo a quien tiene permiso vigente (ADR-086) |
| `PUBLICIDAD_PUBLICOS_POR_COMPRAS` | `publicidad` (`CU183GestionarAnuncio`) | no | `false` | `true`: se puede elegir el público de un anuncio por historial de compras. **Lo confirma Legal** (ADR-087) |
| `NOTIFICACIONES_CONSULTAS_HABILITADO` | `notificaciones` (`ConfiguracionDeConsultas`) | no | `false`; `true` junto con las campañas | `false`: antes de mandar no se puede confirmar el permiso con `identidad` y **no sale ninguna campaña** (esperan, no se pierden) |
| `NOTIFICACIONES_SERVICIO_TELEFONO`, `NOTIFICACIONES_SERVICIO_CLAVE`, `NOTIFICACIONES_SERVICIO_TOTP_SEMILLA` | `notificaciones` | **sí** | un usuario propio con el rol `SERVICIO_NOTIFICACIONES` **y ningún otro permiso** (ese rol abre solo `GET /identidad/permiso-de-avisos/vigentes`), con clave y TOTP confirmado. Se aprovisiona fuera del repositorio, como las demás cuentas `SERVICIO_*`, y después se registra en Backoffice › Sistemas › Cuentas de servicio con nombre y vencimiento | con las consultas encendidas y alguna vacía → **`notificaciones` no arranca** |
| `ERP_FACTURAS_PUBLICIDAD_HABILITADO` | `erp` (`ConsumidorDeFacturasDePublicidadKafka`, CU-114) | no | `false` | `true`: cada factura de publicidad abre su cuenta por cobrar. Exige el plazo de abajo. Los eventos `factura_publicidad_generada` anteriores a esta versión no traen moneda y se rechazan (cola muerta); no debería haber ninguno: con el rol real la liquidación leía consumo cero y no emitía factura. Antes de encender, comprobá que `publicidad.factura_publicidad` esté vacía y corré las consultas de `docs/operacion/facturacion-de-publicidad.md` |
| `ERP_FACTURAS_PUBLICIDAD_DIAS_VENCIMIENTO` | `erp` | sí, si lo anterior es `true` | — | Días hasta el vencimiento. **Lo decide Contabilidad**; sin él, encendido, `erp` no arranca |
| `CUENTA_LOGICA_BANCO_PROPIO_BOB` | `nucleo-financiero` | no | vacía. El plan trae **1.1.04 «Bancos — recursos propios»** como provisoria; **la define Contabilidad**, junto con el banco real. Ponerla es confirmar las dos cosas. Nunca una cuenta de la gente (1.1.01 a 1.1.03 o 2.1): la base la rechaza | vacía: los pagos a proveedores y los cobros de la empresa se registran, pero esperan sin asiento, y a los 30 minutos suena `ALR-59`. Al cargarla y reiniciar se asientan solos, una vez cada uno |
| `PROMETHEUS_URL` | `auditoria` (`ConsultaPrometheus`) | no | `http://prometheus:9090` (por omisión: el Prometheus de este mismo compose) | vacía: los indicadores de operación salen «fuente no disponible» |
| `<SERVICIO>_SERVICIO_TELEFONO`, `_CLAVE`, `_TOTP_SEMILLA` | `aportes`, `cumplimiento`, `entregas`, `erp`, `garantia`, `grupos`, `inversiones`, `kyc`, `nucleo-financiero`, `publicidad` y `transparencia` | **sí** (`_CLAVE` y `_TOTP_SEMILLA`) | las crea `despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh` | **ese servicio no arranca** y el error nombra la variable que falta. Como arrancan en olas, frena también a los que vienen después: comprobarlas antes de desplegar |
| `EXIGIR_CUENTA_DE_SERVICIO` | los mismos once | no | no cargarla: por omisión es `true` | `false`: arrancan sin cuenta, como antes, y fallan recién al consultar a otro servicio. Solo para una emergencia en TEST: cada servicio sin cuenta lo advierte al arrancar. Con cualquier perfil que no sea `local` o `test` no tiene efecto |
| `<SERVICIO>_ARCHIVOS_USUARIO` y `_CLAVE` | `kyc`, `identidad`, `conversaciones`, `publicidad` y `erp` | **sí** (`_CLAVE`) | las crea `despliegue/host/cuentas-del-almacen.sh crear <archivo>` | **no se despliega**, y fuera de `local` y `test` el servicio no arranca, tampoco si la cuenta alcanza la carpeta de otro |
| `METRICAS_OTLP_HABILITADAS` | los 17 servicios (`DefaultsDeObservabilidad`) | no | `true` (por omisión desde L4) | `false`: Prometheus queda vacío y los indicadores de outbox dan cero/sin fuente |

**Todo interruptor de sí o no que declara un `application.yml` vale exactamente `true` o `false`** (hoy, todos los del compose). Con un espacio de más, mayúsculas, `1`, `si` o vacío, el servicio **no
arranca** y nombra la variable (`InterruptoresEstrictos`). Antes, según quién lo leyera, la misma variable quedaba encendida o
apagada en silencio. Al arrancar, cada servicio deja en su log el valor efectivo: `interruptor <propiedad>=<valor>`.

**Cuentas del almacén de archivos, antes de desplegar** (ADR-034, regla 8). `ARCHIVOS_USUARIO` y `ARCHIVOS_CLAVE` siguen siendo la cuenta
principal del almacén: la usa su contenedor y ya ningún servicio. Las diez variables nuevas son
`KYC_ARCHIVOS_USUARIO`, `KYC_ARCHIVOS_CLAVE`, `IDENTIDAD_ARCHIVOS_USUARIO`, `IDENTIDAD_ARCHIVOS_CLAVE`,
`CONVERSACIONES_ARCHIVOS_USUARIO`, `CONVERSACIONES_ARCHIVOS_CLAVE`, `PUBLICIDAD_ARCHIVOS_USUARIO`, `PUBLICIDAD_ARCHIVOS_CLAVE`, `ERP_ARCHIVOS_USUARIO` y `ERP_ARCHIVOS_CLAVE`.
Primero se instala en el servidor el `reconstruir-si-cambio.sh` de este código, que es el que frena si falta alguna. Después, con el
almacén andando y **antes** de que el código nuevo llegue a la rama que se despliega:

```bash
A=$(mktemp -d)/cuentas.env
bash despliegue/host/cuentas-del-almacen.sh crear "$A"        # cinco líneas «bien»; no corta nada
bash despliegue/host/cuentas-del-almacen.sh comprobar "$A"    # tiene que decir SEGUIR
```

Si el servidor ya tenía las cuatro primeras, el archivo tiene que llegar con sus ocho valores de Coolify: `crear` suma la de `erp` y no toca
las otras.

Cargar en Coolify las diez variables que quedaron en ese archivo y después borrarlo con `shred -u "$A"`. Si `crear` se corta a la mitad, se
corre otra vez **con el mismo archivo** y termina. Los archivos ya guardados no se
mueven. Para volver atrás alcanza con el código anterior, que usa la cuenta principal. Lo que ya corre sigue con la
cuenta principal hasta que se lo reemplaza, así que durante el cambio las dos versiones leen y guardan. Con perfil `local` o `test`
el servicio no se comprueba solo al arrancar: ahí el control es `comprobar`. El paso entero se ensaya con
`despliegue/host/pruebas/probar_cuentas_del_almacen.sh`.

**`crear` nunca cambia la clave de una cuenta que existe.** Con un archivo nuevo, o con uno que no trae la clave de cada una, dice
`PARAR: no se cambio nada`: cambiarla dejaría a los servicios sin almacén hasta el despliegue siguiente.

**Cambiar las claves (rotar)**, porque se perdió el archivo o porque una pudo quedar expuesta. Es una orden aparte: crea cuentas nuevas,
con otro nombre, y las que están en uso siguen andando.

```bash
N=$(mktemp -d)/cuentas-nuevas.env
bash despliegue/host/cuentas-del-almacen.sh rotar "$N"        # si se corta, repetir con el mismo archivo
bash despliegue/host/cuentas-del-almacen.sh comprobar "$N"    # SEGUIR
```

1. Anotar en el gestor de claves los diez valores que Coolify tiene hoy: son la vuelta atrás. Cargar los nuevos y desplegar.
2. Con todo desplegado y andando, `cuentas-del-almacen.sh retirar "$N"` apaga las de antes. Si un contenedor en marcha todavía usa una,
   para y no apaga ninguna. Si la clave pudo quedar expuesta, no dejar este paso para después. Recién entonces, `shred -u "$N"`.
3. **Vuelta atrás.** Antes de `retirar`: volver a cargar los valores de antes y desplegar. Después: primero
   `cuentas-del-almacen.sh reactivar`, que las vuelve a prender, y luego lo mismo.
   Si se rotó porque una clave quedó expuesta, no reactivar: eso la vuelve a hacer servir. Rotar otra vez con otro archivo.
   `reactivar` prende también las cuentas retiradas en rotaciones anteriores, no solo las de la última. Mirar antes la lista
   (`mc admin user list`): si alguna se retiró porque su clave quedó expuesta, no usarlo.
4. `retirar` mira los contenedores en marcha de este servidor. Uno **detenido**, o en otra máquina, que todavía tenga una cuenta de antes
   no se ve, y después no puede entrar al almacén. Antes de correrlo, revisar con `docker ps -a` que no quede ninguno por volver a prender.

Antes de construir y de tocar la base, `reconstruir-si-cambio.sh` compara en Coolify las variables de las once cuentas y las diez del almacén con las
que pide el compose. Si falta una **no despliega**, deja los nombres en `logs/autodespliegue.log` y lo que corre no se toca; al
cargarla, la corrida siguiente despliega sola. Un despliegue a mano desde Coolify **no** pasa por este control.

**Qué agrega el compose (L4).** Dos servicios en la red `aportaya-interna`, sin puertos publicados:
`otel-collector` (contrib 0.115.1, config `despliegue/observabilidad/otel-collector.coolify.yml`: solo métricas, con
la misma redacción de atributos que el Collector local) y `prometheus` (v3.1.0, config
`despliegue/observabilidad/prometheus.yml`, retención 15 días, volumen `aportaya-datos-prometheus`). Las
configuraciones se montan desde el clon (Coolify usa `--project-directory` en la raíz). Trazas (Tempo) y logs (Loki)
siguen fuera del stack de Coolify. Nombres verificados el 2026-12-12 con el jar real de notificaciones empujando por
OTLP: `aportaya_outbox_pendientes`, `aportaya_outbox_fallidos`, `aportaya_outbox_edad_mas_viejo_segundos` y
`aportaya_outbox_publicaciones_total`, con la etiqueta `service_name`
(`docs/trabajo/2026-12-12-l4-config-despliegue/evidencia/H3-metricas-outbox.txt`).

**Correo por Gmail: lo que hay que saber.**

1. Encender: `NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api` con las cuatro `GMAIL_*` cargadas, y redesplegar. La fila
   `CORREO_GMAIL_API` del catálogo `notificaciones.proveedor_mensajeria` nace **inactiva** y no se toca en la base: la
   habilita solo esta variable.
2. Comprobar: `notificaciones` `UP` en `/actuator/health/readiness`; un aviso por CORREO (por ejemplo, el de cambio de
   acceso de operador) termina con `estado = 'ENVIADO'` y `id_mensaje_proveedor` de Gmail en
   `notificaciones.envio_notificacion`. Si queda en `PENDIENTE` con `codigo_error`, el código dice por qué:
   `CREDENCIAL_RECHAZADA`, `CUOTA_AGOTADA`, `MENSAJE_RECHAZADO`, `PROVEEDOR_NO_DISPONIBLE`, `DESTINATARIO_INVALIDO`.
3. Cuota de Gmail: 1 envío por segundo como máximo en el catálogo (60 por minuto por usuario según la cuota oficial).
   Una cuenta de Gmail también tiene un tope diario de envíos: si se supera, los envíos quedan en `CUOTA_AGOTADA`.
4. **Riesgo de duplicado (ambigüedad A1):** la API de Gmail no tiene clave de idempotencia. Cada envío lleva un
   `Message-ID` fijo derivado de su clave, así que un reintento del mismo envío tiene el mismo `Message-ID`. Eso no
   garantiza que no llegue dos veces: si Gmail aceptó el envío pero no contestó a tiempo (`TIEMPO_AGOTADO`), la
   persona puede recibir el correo repetido.
5. Apagar: `NOTIFICACIONES_CORREO_PROVEEDOR=simulado` y redesplegar. Los envíos por CORREO que ya estaban en cola
   terminan en cola muerta (`SIN_PROVEEDOR_PARA_CANAL`); no salen por el simulador.

## El portal del socio, por primera vez (2026-12-25)

El portal (`apps/portal-socios`) tiene su Dockerfile y su bloque en `scripts/generar_compose.py`, que escribe
`despliegue/coolify/portal-socios.yml`. **Todavía no se desplegó.** El orden importa (ver «Dos cosas de Coolify que
cuestan caro»):

1. Cargar `PUBLICIDAD_ENTREGA_PEPPER` y `PORTAL_SOCIOS_URL` en las variables de `aportaya-api`.
2. Instalar en el host la versión nueva de `despliegue/host/reconstruir-si-cambio.sh`: construye `aportaya/portal-socios:test`.
   A mano:

   ```bash
   cd /opt/aportaya/repo && /opt/aportaya/bin/generar-clientes.sh
   docker build -f apps/portal-socios/docker/Dockerfile.portal-socios \
     --build-arg CONF_NGINX=apps/portal-socios/docker/nginx.desplegado.conf -t aportaya/portal-socios:test .
   ```
3. Crear en Coolify la aplicación `aportaya-portal-socios` con ese compose y su dominio, el mismo de `PORTAL_SOCIOS_URL`.
4. Comprobar: la página abre, `/api/v1/socios/mios` sin sesión responde 401 y en «Chats con clientes» dice «Mensajes en vivo».

Las fotos de los productos de demostración se copian una vez al almacén, con el `mc` que ya apunta al MinIO de TEST:

```bash
for n in almacen tecnologia hogar; do
  mc cp --attr Content-Type=image/png herramientas/iconos-3d/maestros/$n.png <alias>/aportaya-archivos/demo/$n
done
```

## Tableros y alarmas: variables del carril E6 (2026-12-25)

El compose agrega dos servicios: `grafana` (tableros sobre el Prometheus que ya estaba) y `alarmas` (revisa las reglas de
`despliegue/alertas/reglas.yml` cada minuto y deja un aviso en la campana del backoffice). Plan y evidencia:
`docs/trabajo/2026-12-25-e6-observabilidad-proveedores/`.

| Variable | La lee | ¿Secreta? | Valor | Sin ella / mal cargada |
| --- | --- | --- | --- | --- |
| `GRAFANA_ADMIN_PASSWORD` | `grafana` | **sí** | 16 caracteres o más, generada fuera del repositorio | Grafana no arranca y lo dice en su log. El resto sigue igual. Se aplica solo en el **primer** arranque: después se cambia desde Grafana |
| `TABLEROS_URL` | `grafana` y `notificaciones` | no | vacía por ahora; `http://localhost:3310` si se entra por túnel; una `https://…` si se publica | vacía: la pantalla Proveedores dice que falta configurar la dirección. Un valor que no sea `https` (o `localhost`) → **notificaciones no arranca** |
| `GRAFANA_PUERTO_LOCAL` | `grafana` | no | `3310` (por omisión) | si está ocupado en el servidor, Grafana no levanta: poner otro |
| `GRAFANA_COOKIE_SEGURA` | `grafana` | no | `false` por túnel; `true` si se publica por https | `true` por túnel: no deja entrar |
| `ALARMAS_BD_CLAVE` | `migrar` (la fija) y `alarmas` (la usa) | **sí** | 24 caracteres o más | las alarmas que leen la base no se evalúan; `alarmas` queda **no sano** |
| `ALARMAS_SERVICIO_TELEFONO`, `ALARMAS_SERVICIO_CLAVE`, `ALARMAS_SERVICIO_TOTP_SEMILLA` | `alarmas` | **sí** (las dos últimas) | las escribe el guion de cuentas de servicio | se calcula pero no se avisa: el log lo dice y `alarmas` queda **no sano** |
| `ALARMAS_CORREO_HABILITADO` | `alarmas` | no | `true` o `false` (omisión: `false`) | las alarmas críticas llegan solo a la campana. No encender hasta que `identidad` tenga `POST /identidad/avisos/superusuarios` (E13) |
| `ALARMAS_VIGIA_HABILITADO` | `notificaciones` | no | `true` o `false` (omisión: `true`) | en `false`, si el servicio `alarmas` se cae no se entera nadie |

**Crear la cuenta de las alarmas.** `despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh` conoce el servicio `alarmas` (rol
`SERVICIO_ALARMAS`, que solo puede emitir avisos de alerta). Se corre con el argumento `alarmas`, después de desplegar el
esquema, y deja las tres variables en `/opt/aportaya/secretos/alarmas-cuenta-servicio-test.env`. Vence a los 90 días, como las demás.

**Entrar a Grafana.** No tiene dirección pública: el puerto queda atado al propio servidor. Desde tu máquina,
`ssh -L 3310:127.0.0.1:3310 <usuario>@<servidor>`, y abrir `http://localhost:3310` con `admin` y la clave. Los tableros son de solo
lectura: se cambian en `despliegue/observabilidad/grafana/generar_tableros.py`. Publicarlo con dominio es decisión de Pablo.

**Cuánto ocupa** (30 minutos, 107 muestras, los 17 servicios encendidos con tráfico de prueba y los cuatro tableros abiertos; no es la
máquina de TEST ni carga de usuarios):

| Servicio | Mediana | Máximo | Tope |
| --- | --- | --- | --- |
| `grafana` | 286 MiB | 354 MiB | 512 MiB |
| `prometheus` | 177 MiB | 243 MiB, y seguía subiendo | 512 MiB |
| `otel-collector` | 144 MiB | 170 MiB | 256 MiB |
| `alarmas` | 14 MiB | 17 MiB | 96 MiB |

Conviene mirar «Memoria de Prometheus» (tablero «Java y base de datos») el primer día: en media hora no llegó a su techo. Si se acerca
al tope, lo primero a recortar en `despliegue/observabilidad/prometheus.yml` son los tramos de `http_server_requests_milliseconds_bucket`
(14.559 de 21.645 series). También los usan los indicadores de operación del backoffice: con menos tramos, el p95 es menos fino.

Prometheus guarda 15 días o 2 GB, lo que se cumpla primero.

**Memoria de los servicios que reciben y entregan archivos.** `publicidad` y `conversaciones` piden **640 MiB** (128 más cada uno,
**256 MiB más en total** en el servidor): lo que se recibe queda en `/tmp`, que en el contenedor también es memoria. `identidad` sigue
con 1024 MiB y Java toma menos (35 %). `publicidad`, `conversaciones` y `kyc`
arrancan Java con su propio porcentaje y con el recolector en serie (`JDK_JAVA_OPTIONS` del compose, generado desde el descriptor).
Antes de desplegar, comprobar que el servidor tiene ese lugar. Mediciones en `docs/trabajo/2026-12-26-s6-archivos/evidencia/`.

**Alarma de prueba.** Con todo levantado, pedirla y comprobar que una persona la vio: `docs/operacion/alarmas/ALR-43-prueba-de-alarmas.md`.

**Comprobar después del despliegue.** `grafana` y `alarmas` sanos (`alarmas` tarda hasta tres minutos); los cuatro tableros con datos;
y en el log de `alarmas`, una línea por vuelta sin errores. Los umbrales son **provisorios** (`apto_produccion: false`).
