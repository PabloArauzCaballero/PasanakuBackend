# Reporte — dec11 lote11: las tres fichas que faltaban del anexo L4 (M13, M10, M20)

> **AVANCE: 3 / 3 fichas del lote (F1.L4.M13, F1.L4.M10, F1.L4.M20) — 100,0 %.** Con ellas `l4l6 H1.S3.M9` pasa a HECHO y `plan_status.py` da **l4l6 30/30**, dec6-tanda2-b 11/11 y cierre-tanda2 5/5 (salida literal abajo). Las filas espejo `dec6 H3.S1.M1` y `cierre-tanda2 H1.S1.M5` se cierran citando la fila de origen.

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (una línea, apunta a la lista; sin microtareas propias) · Rama: `claude/dec11-lote11-20261210` (sobre `origin/pablo/tren9-20261210` + merge de `origin/dev` y de `tren9`)
- Peldaño de evidencia alcanzado: **TESTED** por ficha (regla 30): pruebas de integración dirigidas contra PostgreSQL 16 real, con el comportamiento observado en la propia prueba (filas, eventos, estados HTTP de los controladores reales en los `webTest`). No hay un E2E por HTTP con identidad + kyc + notificaciones + Kafka levantados a la vez: eso queda en «No cubierto». Ninguna ficha declara `VERIFIED` ni «listo».
- Evidencia: [`evidencia/`](./evidencia/) — una salida por ficha y `suites-finales.txt`.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| F1.L4.M13 | **Sin enumeración de cuentas.** El alta (`POST /usuarios`) y el código de correo (`POST /usuarios/verificaciones/correo`) responden **igual** para un teléfono, correo o documento libre o ya registrado: mismo 202, misma forma de cuerpo, mismo margen de tiempo (piso de 800 ms). A quien escribe no se le escribe nada; al **dueño** se le avisa por su correo verificado («alguien intentó abrir una cuenta con tus datos…») con tope de 3 avisos por persona y por día. Las mismas validaciones (clave, contrato, licencia, tope del piloto, código confirmado) corren con el dato ya registrado, para que un error no lo delate | `./gradlew :servicios:identidad:integrationTest --tests '*CU01CuentaYaExisteTest' '*CU01CorreoDeCuentaAjenaTest' '*CU01VerificacionCorreoTest' '*CU01DocumentoEnKycTest' '*CU04SinEnumeracionTest'` + `kyc` + `notificaciones` + `flutter test` | PASS (`evidencia/M13-alta-uniforme-identidad.txt`, `M13-M10-identidad-integracion-final.txt`, `M13-pacto-kyc-y-notificaciones.txt`, `flutter-suite.txt`) |
| F1.L4.M10 | **Personal interno acotado.** `PATCH`/`desbloquear` de `/usuarios-internos/{id}` con el id de un participante responden **404** y no tocan nada; el JOIN a `usuario_interno` es obligatorio; `estado` solo alterna ACTIVO↔SUSPENDIDO de personal interno (una baja no se reactiva con un PATCH); un rol fuera de la lista blanca (PARTICIPANTE, ORGANIZADOR, ANUNCIANTE, `SERVICIO_*`, ámbito GRUPO) **403**; `RotacionDeRolesInternos` borrada | `... :servicios:identidad:integrationTest --tests '*CU08PersonalInternoAcotadoTest'` + `webTest '*UsuariosInternosPersonalAcotadoWebTest'` | PASS 5/5 y 3/3 (`evidencia/M10-personal-interno-acotado.txt`); `grep -rn RotacionDeRolesInternos servicios/identidad --include=*.java --include=*.yaml` → 0 |
| F1.L4.M20 | **Evidencia del expediente inmutable.** Subir una foto a un expediente APROBADA/RECHAZADA/VENCIDA responde **409 AP-CU01-08** (antes 422) y la foto anterior queda intacta; cada foto es una **fila de `kyc.foto_expediente`** (append-only: trigger + `REVOKE UPDATE, DELETE` al rol de kyc; un `UPDATE` y un `DELETE` directos se bloquean); la **recaptura** (RECHAZADA o VENCIDA, ninguna abierta) abre una **verificación nueva** y la anterior conserva fotos y estado; APROBADA o en curso no se recaptura (AP-CU01-12) | `... :servicios:kyc:integrationTest --tests '*CUEvidenciaInmutableTest'` + `webTest '*UsuariosSubirDocumentoWebTest'` + `:plataforma:comun-web:webTest` | PASS 10/10 (`evidencia/M20-evidencia-inmutable-kyc.txt`) |

Cada comportamiento tiene sus tres niveles (regla 65 donde el otro lado es un doble): **correcto**, **límite** y **inválido**; la lista exacta por prueba está en las salidas de `evidencia/`.

### Medición declarada de M13 (DoD)

```text
MEDICION F1.L4.M13 alta · libre ms=[610, 611, 609, 609, 610] media=609.8 · registrado ms=[610, 610, 610, 608, 609] media=609.4 · diferencia=0.4
MEDICION_LOGIN existente=113.4ms inexistente=107.6ms      (CU04SinEnumeracionTest, hash señuelo de dec7)
```

Margen declarado: 250 ms de diferencia entre medias (la prueba falla por encima). El piso de 800 ms (`aportaya.identidad.sin-enumeracion.piso-ms`, `IDENTIDAD_PISO_RESPUESTA_MS`) es el que iguala al alta y al código de correo; en la prueba de tiempo se usa 600 ms.

### Qué se cambió (por pieza)

- **identidad** — `CU01RegistrarUsuario` / `AperturaDelAlta`: el teléfono, el correo y el documento repetidos ya no lanzan `AP-CU01-03`; juntan a sus dueños y devuelven el «señuelo» (identificador que no existe + el estado que habría tenido, tras hashear la clave como el alta real). `SolicitarVerificacionCorreo`: con cuenta, prepara la solicitud igual (límites, idempotencia, estado) pero **no manda el código a quien escribe**: avisa al dueño. `AvisoDeAltaAjena` (tope en `identidad.tope_de_consulta`, el contador persistente de la búsqueda por teléfono) y `AvisarAlDuenioDelCorreo`. Contrato `identidad.yaml` **2.3.0** (semántica, sin cambio de forma) con la descripción y los códigos que ya no salen.
- **kyc** — `DisponibilidadDeDocumento.titularId` (aditivo, interno, kyc **1.1.0**) para poder avisarle al dueño del documento; pacto `contratos/pactos/identidad-kyc-documento-disponibilidad.json`. `ExpedienteRepositorio` reescrito (inserción append-only con la precondición en la sentencia), `foto_expediente`, recaptura en `CU02IniciarVerificacion` / `AperturaDelExpediente`, `claveDeFoto` lee la evidencia de ESA verificación.
- **notificaciones** — el sobre `identidad.aviso_de_acceso_solicitado` v1 acepta un segundo evento notificable, `ALTA_CON_TUS_DATOS_INTENTADA`, con su plantilla `…_CORREO` (seed en `infra/seeders/minimos/15-eventos-y-plantillas.json`, SQL regenerado).
- **plataforma** — `ConflictoDeEstado extends ErrorDeNegocio` con `estadoHttp() = 409`; el manejador global usa `e.estadoHttp()` (sin handler nuevo, 298 líneas como antes).
- **esquema** — entidad `foto_expediente` en `docs/entidades/16_kyc.puml`, en `APPEND_ONLY` de `scripts/modelo.py`; `generar_ddl.py` produce tabla, FK, índice con nombre, trigger y `REVOKE`. 380 tablas (cifras citadas actualizadas en README y planes).
- **apps/movil** — el paso del código del correo suma «Ya tengo una cuenta» y un texto neutro (igual para todos); se quitó el camino muerto «ese correo ya tiene una cuenta» (`cuentaExistente`); la subida de fotos explica el 422 («Si ya tenías una cuenta… ingresá o escribinos a soporte») y el 409. **apps/portal-socios no tiene flujo de alta ni de código de correo** (`grep -rln "registrarUsuario\|solicitarVerificacionCorreo\|usuarios/verificaciones" apps/portal-socios` → vacío): no hay pantalla que ajustar.
- **clientes / simulado** — `generateOpenApiClients` y `yarn workspace @aportaya/simulado build` corridos y resultado commiteado (los clientes Dart no cambian de forma; cambian 2 ejemplos del simulado).

## A medias

Ninguna ficha queda a medias. Los límites están en «No cubierto» y «Riesgos residuales».

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Criterios de la bóveda de CU-11 (4 pruebas de `SegundoFactorStepUpLigadura…` sin criterio) | fuera de esta lista | `verificar_criterios.py` falla 4 veces **también en `origin/pablo/tren9-20261210` sin mi cambio** (corrida en un worktree limpio, abajo): son del lote que escribió esas pruebas; lo cierra su dueño en el CU-11 |
| Prueba en iPhone / firma de Pablo | no aplica a esta lista | — |

## Evidencia

```text
$ python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-11-21-tanda2-l4l6/PLAN.md   → TOTAL: 30/30 microtareas HECHO (100.0%)
$ ... dec6-tanda2-b/PLAN.md → 11/11 (100.0%)      $ ... cierre-tanda2/PLAN.md → 5/5 (100.0%)
$ python3 scripts/verificar_matriz_negativa.py   → TOTAL con=310 huecos=0
$ python3 scripts/verificar_boveda.py            → TODO OK
$ python3 scripts/generar_gateway.py --verificar → exit 0 (sin diff)
$ ./gradlew testBarrido                          → exit 0
$ python3 scripts/verificar_criterios.py         → 4 FALLAS, todas CU-11 · nucleo-financiero (idénticas en origin/pablo/tren9-20261210)
```

Índice de `evidencia/`: `M13-alta-uniforme-identidad.txt`, `M13-M10-identidad-integracion-final.txt` (con las dos mediciones), `M13-pacto-kyc-y-notificaciones.txt`, `M10-personal-interno-acotado.txt`, `M20-evidencia-inmutable-kyc.txt`, `suites-finales.txt`, `flutter-suite.txt`. Capturas: los 6 goldens de `h10_alta_correo_visual_test` regenerados con `--update-goldens` en Linux (Flutter 3.44.8) en `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/`, **mirados** en claro y oscuro a 360, 412 y 600 dp con texto al 130 %: el botón «Ya tengo una cuenta» entra sin recorte y sin cambiar el orden del foco.

Flutter: `flutter analyze` → *No issues found*; `dart format --set-exit-if-changed lib test` → exit 0; `flutter test` completo 2351 pasan; los 20 que fallan sin `--dart-define=PAGOS_DE_PRUEBA=true` (recarga, cuenta de cobro) pasan con ese flag (49/49, como lo corre `ci.yml:851`); queda `test/capturas/rediseno/inventario_test.dart` (`/pasanaku/unirse/pendiente` sin captura), que no toca este cambio (no cambié rutas ni su inventario).

## No cubierto

- **Subida de fotos tras un alta que no se hizo.** El alta devuelve un `tokenDeAlta` válido para un `usuarioId` que no existe. Si esa persona sube fotos con él, kyc responde 422 «sin expediente abierto» (la app lo explica), mientras que un alta real responde 201. Es un segundo oráculo, más caro: exige completar el alta con documento, capturar fotos y subirlas. Se cierra con un marcador cifrado en el token que solo kyc lea, o con una consulta de kyc a identidad por servicio; ambos exigen decisión de contrato (no se inventó).
- **Login inmediato tras el alta.** Quien intenta con un teléfono ya registrado y su propia clave no puede ingresar (la cuenta no es suya); con uno libre sí. Es inherente a que el alta no verifica el celular; el límite lo ponen el tope del piloto (D31) y el aviso al dueño.
- **E2E por HTTP** con identidad, kyc, notificaciones y Kafka levantados: el aviso viaja por outbox y lo consume `notificaciones` solo en pruebas contra el consumidor y el despacho reales; no se observó un correo saliendo.
- **Cambio de estado de la cuenta en una recaptura.** Se probó en kyc que se abre la verificación nueva y que emite `kyc.verificacion_iniciada`; no se ejercitó cómo reacciona identidad a ese evento para una cuenta cuya verificación previa fue RECHAZADA.
- **`POST /usuarios/{id}/verificacion` (autenticada)** sigue devolviendo `AP-CU01-03` con `campo = documento` cuando el documento es de otra persona: es una ruta con sesión propia, fuera del alcance «rutas públicas» de la ficha.
- Cobertura de accesibilidad con lector de pantalla del botón nuevo: solo semántica por texto y teclado/foco de Flutter, sin lector.

## Desvíos del plan

- La ficha M10 pide «quitar `estado` del contrato de actualización»: no se quitó. `estado` es el caso de uso dueño de la suspensión/reactivación del personal (con step-up, bitácora y roles que no vuelven); quitarlo dejaba al backoffice sin cómo suspender. El riesgo real (activar a un participante saltando el KYC) queda cerrado por el 404 y por la precondición de la escritura (solo ACTIVO↔SUSPENDIDO). **Supuesto a confirmar con Pablo.**
- La ficha M10 pide «lista blanca de roles asignables por quien asigna»: se implementó la lista blanca ya existente en `RolesParaPersonalInterno` (los roles de personal interno) y se cambió su rechazo de 422 AP-CU08-08 a **403**, como pide el CA. Una lista por rol de quien asigna exige un catálogo que no existe y una decisión de negocio (no se infirió, 97.5.4). **Supuesto a confirmar con Pablo.**
- Se borraron la prueba `reemplazoPorDiferencia` (CU08BajaYVencimientoTest) y la `losRolesAjenosNoSeAsignan` (UsuariosInternosLecturaRepositorioTest): probaban el reemplazo diferido que la ficha manda borrar (`RotacionDeRolesInternos`, ya con 410 desde R2-01); su criterio de la bóveda se reemplazó por los de `CU08PersonalInternoAcotadoTest`. Dos pruebas de `CU01Test` y una del alta con documento repetido cambiaron su aserción del 422 retirado a «un solo efecto» (no se debilitó lo que protegían).
- Pruebas separadas por el límite de 300 líneas: `BaseDeCorreoDelAlta` + `CU01CorreoDeCuentaAjenaTest`, `UsuariosInternosPersonalAcotadoWebTest`, `ConflictoDeEstadoWebTest`.
- Se corrigió una prueba de `tren9` que no compilaba (`CU08ExportacionDelPersonalTest` pasaba un hasheador al constructor que dec11-lote3 ya había quitado).

## Riesgos residuales

- La enumeración por tiempo depende del piso de 800 ms: si el alta real tarda más (kyc lento), el margen se rompe; el piso es configuración, no código.
- `foto_expediente` crece una fila por foto subida; no hay retención declarada (la evidencia legal no se purga: decisión de cumplimiento pendiente).
- Para una verificación decidida, la cola de revisión lee la foto de `foto_expediente`; los punteros `url_*` del documento siguen siendo del documento y reflejan la última captura.
- `verificar_criterios.py` seguirá en rojo hasta que el dueño de CU-11 cierre sus 4 criterios.

## Decisiones y ambigüedades

| Decisión (supuesto a confirmar con Pablo) | Dónde |
|---|---|
| Alta uniforme: respuesta HTTP idéntica + aviso al dueño con tope de 3/día/persona; **«Pablo delegó “lo más recomendado”, 2026-12-10»** | `AperturaDelAlta`, `AvisoDeAltaAjena` |
| El aviso reusa el sobre v1 de `identidad.aviso_de_acceso_solicitado` con un segundo evento notificable (no se creó un evento ni una cola nuevos) | `AvisoDeAccesoDeOperador` (notificaciones) |
| `estado` se conserva (ver Desvíos) · lista blanca = roles de personal interno, 403 (ver Desvíos) | `GestionarUsuariosInternos`, `GobiernoDeAccesos` |
| Recaptura permitida solo con RECHAZADA o VENCIDA y ninguna abierta | `RegistroRepositorio.puedeRecapturar` |

Texto del aviso y copia de la app: redacción propia, **a confirmar con Pablo** (producto).
