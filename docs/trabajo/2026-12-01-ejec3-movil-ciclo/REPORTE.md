# Reporte — EJEC-3: la app móvil recorre el ciclo central del MVP

> **AVANCE: 22 / 27 — 81,5 %.** (1 DESCARTADO, 4 A MEDIAS). «Cobrar mi turno» (M-01) existe y está probado contra un doble en tres niveles; contra el backend real se ejercitaron sus caminos de error, pero **su camino feliz real está bloqueado**: falta la lectura `GET /entregas/mi-cobro` en `entregas` y las semillas no pasan la titularidad. Aporte (paso 5) PASS real con asiento cuadrado.

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec3-movil-ciclo` (base `dev` @ da44e755)
- Peldaño por área: app «Cobrar mi turno» `VERIFIED_FUNCTIONAL_ONLY` contra doble + caminos de error reales; M-04 `TESTED`; ciclo real: ingreso y aporte `VERIFIED`, crear grupo/unirse parcialmente por API. Peldaño del trabajo: **`TESTED`** (el más bajo de lo que está en alcance).

## Estado por paso del ciclo

| Paso | Resultado | Cómo |
|---|---|---|
| 1 Alta/KYC/ingreso | **A MEDIAS** — ingreso PASS real; alta nueva + KYC BLOQUEADO | CU-04 por la UI web real (`POST /sesiones 200`, billetera 200). Alta CU-01/02 necesita minio (quay.io bloqueado por el proxy) y verificación de correo. |
| 2 Grupo | **A MEDIAS** — PASS real por API + contrato de organizador por UI | Contrato de organizador aceptado por la UI (habilitado=true). `POST /grupos` 202 y reintento con la misma clave → mismo `grupoId`. El formulario web de Flutter no aceptó el texto automatizado (Playwright). |
| 3 Unirse | **A MEDIAS** — PASS real (API + UI) | Enlace 201, 3 solicitudes 201, 3 aprobaciones 200 por API; firma del reglamento por la **UI real** (`POST …/reglamento/firma 200`). La pantalla `/g/:codigo` no se recorrió. |
| 4 Inicio y sorteo | **DESCARTADO (sorteo)** — decisión de negocio | La orquestadora informó que el orden deja de ser por sorteo. Se observó el grupo en `CONFORMADO` real (4/4 y todas las firmas); `iniciar` responde AP-CU69-17 coherente en el reintento. |
| 5 Aporte | **PASS real** | UI real: `POST /aportes/obligaciones/{id}/pago-con-saldo → 201`, «Tu aporte quedó registrado · Pagado». Asiento 26 cuadrado. Duplicado → 422 AP-CU21-01. |
| 6 Cobrar mi turno | **A MEDIAS** — PASS contra doble; real: errores PASS, feliz BLOQUEADO | Real: `GET /entregas/mi-cobro → 404` (no existe) y la app lo dice sin inventar; `POST /cuentas-bancarias → 422 AP-CU18-01` pegado al campo titular, datos conservados. Feliz real imposible: ver «Bugs/huecos de backend». |

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | Infra base (postgres, pgbouncer, redis, kafka) | `docker compose -f despliegue/compose/base.yml --profile base up -d --wait postgres pgbouncer redis kafka` | rc=0, 4 healthy |
| H0.S1.M2 | Esquema + catálogos + semillas dev | `psql -f aplicar.sql`, `60_semillas/sembrar.sql`, `61_dev/sembrar_dev.sql` | 0/0/0; 463 tablas |
| H0.S1.M3 | (M-06) QR_INTEROP activo en dev | `select codigo, activo from aportes.proveedor_pago` | `QR_INTEROP | t` |
| H0.S1.M4 | 11 jars (+ cumplimiento) | `./gradlew :servicios:<s>:bootJar …` | rc=0 |
| H0.S1.M5 | Clientes Dart regenerados + baseline | `./gradlew generateOpenApiClients` + `dart analyze --fatal-infos` | No issues found |
| H0.S1.M6 | 11 servicios healthy | readiness por servicio | [evidencia/entorno-servicios.txt](evidencia/entorno-servicios.txt) |
| H0.S1.M7 | App web compilada contra el stack | `flutter build web --profile --no-web-resources-cdn --dart-define=API=http://localhost:4200/api/v1` | rc=0 |
| H0.S1.M8 | Tópicos Kafka (276) + cuentas de servicio | `kafka-topics --create` (kafka:9092) + `aprovisionar_cuentas_servicio_test.sh` | sin 401; garantia healthy |
| H2.S1.M1–M6, M8 | Puerto, adaptador real, doble, pantalla, formulario, ruta+acceso, integration_test, aviso sin lectura | `flutter test test/pasanaku/cobrar_mi_turno_test.dart` | +11 All tests passed ([evidencia](evidencia/test-cobrar-mi-turno.txt), re-corrida tras cambios: +11) |
| H2.S1.M7 | Capturas cobro (4 anchos × 2 temas × 6 estados) | `flutter test test/capturas/ejec3_capturas_test.dart --update-goldens` | +54, sin desborde con texto 130 % |
| H3.S1.M1–M2 | (M-04) AP-CU60-11 → «Esperando la primera cuota: faltan N de M», quiénes, sorteo apagado con motivo | `flutter test test/pasanaku/detalle_del_grupo_test.dart` | +18 ([evidencia](evidencia/test-detalle-del-grupo.txt)) |
| H4.S1.M1 | (F-01) Matriz `PantallaDelGrupo` 360/768/1280 × claro/oscuro × datos/cargando/error | ídem capturas | 18 PNG miradas |
| H1.S1.M5 | Paso 5 aporte real con asiento | UI + SQL de solo lectura | [evidencia/paso5-dinero.txt](evidencia/paso5-dinero.txt) |
| H5.S1.M1 | Gates | ver abajo | [evidencia/gates.txt](evidencia/gates.txt) |
| H5.S1.M2 | Reporte, push y mensaje | `git push` | rama con SHA (ver mensaje de cierre) |

## A medias

### H1.S1.M1 — Paso 1 alta/KYC
- Qué anda: ingreso CU-04 real por la UI web (captura `paso1-ingreso-390-light.png`), sin MFA (cuentas semilla).
- Qué no anda: alta de una persona nueva y su KYC.
- Qué falta exactamente: minio (la imagen está en quay.io, bloqueado por el proxy de la nube; Docker Hub no la tiene) para subir documento y selfie; código de verificación de correo; aprobar el KYC con la cuenta de backoffice `+59171000091`.
- Dónde quedó: sin código propio; receta del stack en `evidencia/stack/override_jars.py`.

### H1.S1.M2 / H1.S1.M3 — Crear grupo y unirse por la UI
- Qué anda: contrato de organizador (UI real), `POST /grupos` (API real, idempotente), enlace + 3 solicitudes + 3 aprobaciones (API real), firma del reglamento (UI real), grupo `CONFORMADO`.
- Qué no anda: completar por automatización los campos de texto de Flutter web (`fill`/`type`/`insertText` pierden caracteres: el nombre llegó como «P»). No es un defecto de la app comprobado: es del arnés.
- Qué falta exactamente: recorrer el formulario y `/g/:codigo` a mano o en un dispositivo (Patrol), o con un arnés que escriba en el `<input>` de edición de Flutter.
- Dónde quedó: `evidencia/pasos-2-3-4-api.txt`, capturas `paso2-*`, `paso3-*`.

### H1.S1.M6 — Paso 6 «Cobrar mi turno» contra el backend real
- Qué anda: contra el real, la ruta abre; `GET /entregas/mi-cobro` 404 → aviso honesto + formulario de cuenta; `POST /cuentas-bancarias` 422 AP-CU18-01 → mensaje en el campo «Nombre del titular», datos preservados (`paso6-cuenta-titular-no-coincide-390-light.png`). Contra el doble: los cinco escenarios y registrar → confirmar → espera de seguridad.
- Qué no anda: registrar una cuenta real con éxito y ver una entrega real.
- Qué falta exactamente: (1) EJEC-1/2 publican la lectura (contrato propuesto en [evidencia/contrato-propuesto-mi-cobro.yaml](evidencia/contrato-propuesto-mi-cobro.yaml)); (2) una persona con documento hasheado con pimienta (alta+KYC real, o arreglar la semilla en el generador); (3) una entrega fondeada (portal, EJEC-4).
- Dónde quedó: `apps/movil/lib/pantallas/pasanaku/cobro/**`, compila, tests verdes.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | DESCARTADO | Decisión de negocio (orquestadora, 2026-12-01): orden por calificación, no por sorteo. M-04 (H3) quedó escrito y probado **antes** del aviso; puede quedar obsoleto. |

## Evidencia
- Tests: [test-cobrar-mi-turno.txt](evidencia/test-cobrar-mi-turno.txt), [test-detalle-del-grupo.txt](evidencia/test-detalle-del-grupo.txt), [gates.txt](evidencia/gates.txt):
```text
$ dart analyze --fatal-infos          → No issues found!
$ dart format --set-exit-if-changed   → Formatted 689 files (0 changed)
$ verificar_frontend.py movil         → TODO OK
$ flutter test test/pasanaku test/unidad test/navegacion   → 00:58 +531: All tests passed!
$ flutter test test/widget test/contrato test/identidad test/billetera → 02:08 +449: All tests passed!
```
- Entorno: [entorno-servicios.txt](evidencia/entorno-servicios.txt) (readiness 200 × 10, entrada pública sin token 401).
- Red y consola del recorrido real: [red-y-consola-recorrido.txt](evidencia/red-y-consola-recorrido.txt).
- Dinero (regla 91.6) del paso 5, [paso5-dinero.txt](evidencia/paso5-dinero.txt):
```text
obligación: PAGADO | esperado 500.00 | pagado 500.00 | pendiente 0.00 | BOB
asiento 26 (PAGO, CONFIRMADO):
  2.1.01 Dinero electrónico por pagar — usuarios | debe 500.00 | haber 0.00   | BOB
  2.1.02 Dinero electrónico por pagar — grupos   | debe 0.00   | haber 500.00 | BOB
cuadre: debe 500.00 = haber 500.00, diferencia 0.00
duplicado (misma cuota, clave nueva): 422 AP-CU21-01; asientos en la ventana: 1
```
  Redondeo: no aplica (importe exacto en centavos; la app no calcula importes: muestra los del servidor como cadena). Reversa: no ejercitada (ver «No cubierto»).

### Índice de capturas (todas miradas)
| Paso / pantalla | Archivo(s) en `evidencia/capturas/` | Lo que se vio |
|---|---|---|
| 1 ingreso real | `paso1-ingreso-390-light.png` | Billetera real tras ingresar; tutorial encima |
| 2 crear grupo | `paso2-contrato-organizador-390-light.png`, `paso2-crear-grupo-formulario-390-light.png`, `paso2-organizador-no-habilitado-390-light.png` | Contrato de organizador; formulario (nombre truncado por el arnés) |
| 3 unirse | `paso3-integrante-debe-firmar-390-light.png`, `paso3-reglamento-390-light.png`, `paso3-integrante-firmo-390-light.png` | 4/4 cupos; reglamento real; «Firmó» |
| 5 aporte | `paso5-aportar-390-light.png` (Bs 0,00, defecto previo), `paso5-aportar-antes-390-light.png`, `paso5-aporte-registrado-390-light.png` | «Tu aporte quedó registrado · Pagado» |
| 6 cobrar real | `paso6-cobrar-real-390-light.png`, `paso6-cuenta-titular-no-coincide-390-light.png` | Aviso de lectura ausente; error en el campo titular |
| 6 cobrar (doble) | `app/cobrar-{datos,neto-cero}-{360,390,768,1280}-{light,dark}.png`, `app/cobrar-{sin-cuenta,vacio,error,cargando}-{360,1280}-{light,dark}.png` | Pozo, cada descuento, neto; espera de seguridad; vacío orienta; error con reintento; esqueleto |
| M-04 | `app/primera-cuota-{360,1280}-{light,dark}.png` | «faltan 2 de 3», quiénes, botón apagado con motivo |
| F-01 | `app/grupo-{datos,cargando,error}-{360,768,1280}-{light,dark}.png` | 18 capturas, sin desborde |

## No cubierto
- Camino feliz real de CU-18 (registrar → verificar → disponibilidad) y cualquier entrega real: solo contra el doble.
- `designarCuentaPrincipal`: la app no lo llama (la primera cuenta queda principal según CU18RegistrarCuentaDestino:81).
- Idempotencia con la **misma** clave en el aporte: la clave la genera la app; se probó el duplicado con clave nueva (422) y la idempotencia de `POST /grupos` con la misma clave.
- Reversa / contra-asiento de un aporte: no ejercitada.
- Recarga por QR (QR_INTEROP): no recorrida; el aporte de la app es con saldo.
- Patrol (`integration_test/entrega_test.dart`): solo analizado, no ejecutado (no hay dispositivo).
- Capturas reales en 768/1280 y tema oscuro: solo las de la app con doble; el recorrido real fue a 390 claro.
- Lector de pantalla real: no; solo semántica de Flutter vista en el árbol de accesibilidad.

## Desvíos del plan
- H3.S1.M1: no se usó `aportes.consultarPrimeraCuota` porque exige `@Permiso("SERVICIO_GRUPOS")` (AportesController:115); se usa `detalle.cuposPendientes` del 422 AP-CU60-11.
- Stack: jars en `eclipse-temurin:21-jre` en vez de las imágenes del Dockerfile (receta en `evidencia/stack/override_jars.py`); 3 particiones por tópico en vez de 1 (orden por clave igual); proxy local de mismo origen para la web (CORS); `cumplimiento` agregado (la licencia de CU-20 la responde ese servicio).
- `EstadoDeTramite` se cambió por `BarraDePasos`: desborda 28 px a 390 dentro de una tarjeta (pasos de 88 px fijos, paquete de diseño fuera de alcance).
- Se agregó `extra` (overrides) a `test/capturas/ayudas_de_captura.dart` (compatible).

## Bugs y huecos de backend (registrados, NO corregidos — fuera de alcance)
1. **Falta la lectura del beneficiario** en `entregas.yaml` 2.2.0: no hay GET de mi entrega ni de mis cuentas. Repro: `GET /api/v1/entregas/mi-cobro?grupoId=<id>` con token → 404 AP-VAL-05. Propuesta: `evidencia/contrato-propuesto-mi-cobro.yaml`.
2. **Semillas dev sin pimienta en el documento**: `sql/61_dev/02-usuarios-y-billeteras.sql:37` guarda `sha256('USR000001')`, pero `VerificarTitularidad` compara `sha256(numero + pimienta)`. Repro: `POST /api/v1/cuentas-bancarias` con el nombre y el documento de la semilla → 422 AP-CU18-01. Se corrige en el generador de semillas.
3. **CORS del gateway local sin `Idempotency-Key`**: desde `http://localhost:4200` el preflight de `POST /grupos` falla («Request header field idempotency-key is not allowed»). Afecta a cualquier cliente web.
4. **`entregas` registra dato del usuario en `usr=` del MDC**: `CuentasBancariasController:51` llama `Traza.marcarCasoDeUso("CU-18", cuerpo.getEntidadFinanciera())`; el log muestra `usr=Banco de prueba`.
5. **`aportaya.identidad.revocacion` no está en `listar_topicos.py`** (lo crea `despliegue/host/crear-topicos.sh`): sin él todos los servicios responden 401.
6. **`/grupos/participaciones` devuelve `nombre: null`** para grupos semilla (visto por API).
7. `verificarCuentaDestino` acepta un `metodo` libre del propio titular: la persona se auto-verifica (supuesto de la app: `DECLARACION_TITULAR`).

## Riesgos residuales y deuda
- Defectos previos de la app vistos y **no** corregidos: `/pasanaku/obligaciones/:id/aportar` sin `?monto=` muestra «Aportar Bs 0,00» (rutas_operacion.dart:79); el tutorial de la billetera queda superpuesto al navegar a otra ruta; `GET /usuarios/yo/foto-de-perfil` 404 ensucia la consola.
- `RelojDePlazo` a 360 con texto 130 % queda apretado y repite «Faltan 20 h» (paquete de diseño).
- `DesgloseDeCobro` fija la etiqueta «Neto» (no parametrizable sin tocar el paquete).
- A 1280 las pantallas nuevas ocupan todo el ancho, igual que las existentes.
- M-04 puede quedar obsoleto con el orden por calificación.

## Decisiones y ambigüedades
- Contrato propuesto `GET /entregas/mi-cobro` (EJEC-1/2 y Pablo).
- `metodo = DECLARACION_TITULAR` para verificar la cuenta (Pablo).
- Línea de tiempo de 4 pasos (Programada → Autorizada → Depositando → Entregada) que agrupa los 11 estados de `entrega_fondo`; bloqueos y anulaciones como aviso (Pablo).
- Sin turno: el texto dice «cuando el grupo tenga su orden de cobro» (sin «sorteo», por pedido de la orquestadora).

## Seguridad (regla 90.6) — superficie tocada en la app
- Amenaza: mostrar el número de cuenta o datos de otros; inventar importes. Control: solo `numeroEnmascarado` (CuentaEnmascarada), importes del servidor como cadena (`esCero` compara texto), sin montos de otros en M-04 (test «Sin montos de otros»). El número viaja en claro solo en el cuerpo del POST (contrato SEG-007), nunca en URL ni log (test «sin cifrado»: el cuerpo no lleva `numeroCifrado`).
- Riesgo residual: la autorización la decide el servidor; la UI no la reemplaza.
- Secretos: clave dev, huella y cuentas de servicio viven solo en el scratchpad de la sesión, fuera del repo. Las capturas muestran nombres e importes **sintéticos** de las semillas.
