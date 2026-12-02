# Plan — EJEC-3: la app móvil recorre el ciclo central del MVP

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend (solo `apps/movil/**`, `clientes/dart/**`, esta carpeta)
- Rama: `claude/mvp-ejec3-movil-ciclo` (base `dev` @ da44e755) · Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu
- Predecesor: `2026-10-30-arenas-e-inicio-75` (H3.S2.M1 quedó TODO)
- Resultado observable: una persona beneficiaria abre «Cobrar mi turno» desde su grupo, registra y verifica su cuenta
  bancaria destino (con la ventana de enfriamiento explicada), y ve su entrega con el detalle línea por línea y su
  estado; el organizador ve «esperando la primera cuota» con el sorteo bloqueado y el motivo; y el ciclo 1–6 se
  recorre en Flutter web contra el stack local.
- Kill-test: buscar «Cobrar mi turno» en `apps/movil/lib` → si no hay pantalla ni llamada a `/cuentas-bancarias`,
  M-01 no está hecho.

## Alcance
- IN: `apps/movil/lib/**`, `apps/movil/test/**`, `apps/movil/integration_test/entrega_test.dart`, `clientes/dart/**`
  (regenerados), `docs/trabajo/2026-12-01-ejec3-movil-ciclo/**` (plan, reporte, evidencia, receta del stack).
- OUT: `servicios/**` (EJEC-1/2), `apps/backoffice/**` (EJEC-4), `despliegue/**`, `sql/**`. Un bug de backend se
  registra con reproducción y se sigue contra un doble.
- Ambigüedades registradas:
  1. **No existe lectura de la entrega ni de las cuentas del beneficiario** en `entregas.yaml` v2.2.0 (solo
     `registrarCuentaDestino`, `verificarCuentaDestino`, `consultarDisponibilidad`, `designarCuentaPrincipal`, y las
     de operador). Supuesto: la app programa contra un **contrato de consumidor propuesto**
     (`GET /entregas/mias`, ver `evidencia/contrato-propuesto-entregas-mias.yaml`) detrás de un puerto, con un doble
     declarado en tres niveles (regla 65). Confirmar con EJEC-1/2 (dueños de `servicios/entregas`) y Pablo.
  2. `verificarCuentaDestino` recibe `metodo` libre (maxLength 20) sin catálogo; el único valor en el repo es
     `MICRODEPOSITO` (CuentasBancariasControllerWebTest:219), que la app NO hace. Supuesto: la app manda
     `DECLARACION_TITULAR` (lo que de verdad pasa: la persona declara que es suya). Confirmar con Pablo; riesgo
     anotado: el titular se auto-verifica.
  3. Estados de entrega que pidió la orquestadora (pendiente/autorizada/ejecutada/desembolsada) vs. la base
     (`entrega_fondo.estado`: PROGRAMADA, LISTA_PARA_ENTREGA, CONFIRMADA, AUTORIZADA, EN_PROCESO_DESEMBOLSO, ENTREGADA,
     BLOQUEADA_*, RECHAZADA_POR_BENEFICIARIO, ANULADA, REVERSADA). Supuesto: la app muestra la línea de tiempo
     «Programada → Autorizada → En desembolso → Entregada» agrupando los códigos reales; los bloqueos se muestran
     como aviso con motivo. Confirmar con Pablo.

## H0 — Entorno local
**CA:** Dado el contenedor de la nube, cuando se levanta el stack, entonces la base tiene esquema y semillas dev, los
servicios del ciclo responden y la app compila para web.
**DoD:** salidas pegadas en `evidencia/entorno-servicios.txt`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Infra base (postgres, pgbouncer, redis, kafka) | 4 contenedores healthy | `docker compose … up -d --wait` rc=0 | HECHO |
| H0.S1.M2 | Esquema + catálogos + semillas dev | ≥300 tablas | conteo `information_schema.tables` | HECHO |
| H0.S1.M3 | (M-06) QR_INTEROP activo en dev | `activo = t` | `select codigo, activo from aportes.proveedor_pago` | HECHO |
| H0.S1.M4 | Jars de los servicios del ciclo + gateway | 11 jars | `./gradlew …:bootJar` rc=0 | HECHO |
| H0.S1.M5 | Clientes Dart regenerados + baseline analyze | `No issues found!` | `dart analyze --fatal-infos` | HECHO |
| H0.S1.M6 | Servicios del ciclo arriba (jars en `eclipse-temurin:21-jre`, receta `evidencia/stack/override_jars.py`) | readiness UP | readiness por servicio | HECHO — evidencia/entorno-servicios.txt (10/10 + cumplimiento) |
| H0.S1.M8 | (descubierta) Tópicos de Kafka + cuentas de servicio (`aprovisionar_cuentas_servicio_test.sh`, secretos fuera del repo) | Sin 401 por lista de revocaciones; garantia arranca | llamada autenticada 200 | HECHO — 276 tópicos; ver REPORTE §Evidencia |
| H0.S1.M7 | App Flutter web compilada contra el gateway local | build web rc=0 | `flutter build web --profile --no-web-resources-cdn` | HECHO (desvío: proxy de mismo origen por CORS) |

## H2 — «Cobrar mi turno» (M-01, S1)
**CA:** Dado un integrante con turno, cuando entra a «Cobrar mi turno», entonces ve su cuenta destino (o el
formulario para registrarla), la ventana de enfriamiento con cuánto falta, y su entrega con bruto, cada deducción con
su descripción, neto y estado; los importes en decimal exacto con moneda; con estados de carga, vacío y error.
**DoD:** `flutter test test/pasanaku/cobrar_mi_turno_test.dart` verde (tres niveles del doble), `dart analyze
--fatal-infos`, lint del paquete, capturas 360/390/768/1280 × claro/oscuro miradas. **Estado:** HECHO contra doble; real A MEDIAS (H1.S1.M6)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Puerto `PuertoDelCobro` + adaptador real `CobroPorApi` (registrar, verificar, disponibilidad) | Llama a `DefaultApi` de entregas con el contrato real | `flutter test test/pasanaku/cobrar_mi_turno_test.dart` (grupo «adaptador real») | HECHO — evidencia/test-cobrar-mi-turno.txt |
| H2.S1.M2 | Lectura propuesta `GET /entregas/mi-cobro` + doble `CobroSimulado` | 3 niveles: correcto, límite (neto 0, sin deducciones, sin turno), inválido | mismo test (grupo «pantalla contra el doble») | HECHO — contra DOBLE |
| H2.S1.M3 | Pantalla «Cobrar mi turno»: entrega línea por línea + estado + 4 estados | Pozo, cada descuento y neto del servidor; sin float | test de widget | HECHO |
| H2.S1.M4 | Formulario de cuenta destino: error por campo, sin doble envío, datos preservados | 422 → mensaje en campo; botón bloqueado | test de widget («registrar y confirmar», «inválido: 422 AP-CU18-01») | HECHO |
| H2.S1.M5 | Ruta `/pasanaku/grupos/:grupoId/cobrar` + acceso desde el detalle del grupo | Botón visible para integrante del grupo | `flutter test test/pasanaku/detalle_del_grupo_test.dart` (grupo «acceso a cobrar mi turno») | HECHO — evidencia/test-detalle-del-grupo.txt |
| H2.S1.M6 | `integration_test/entrega_test.dart` alineado a los textos reales | Busca textos que existen | `dart analyze --fatal-infos` → No issues found | HECHO (no ejecutado: Patrol necesita dispositivo) |
| H2.S1.M7 | Capturas de «Cobrar mi turno» (4 anchos × 2 temas × datos/carga/vacío/error) | Miradas | `flutter test test/capturas/ejec3_capturas_test.dart --update-goldens` → +54 | HECHO — miradas en hojas de contacto |
| H2.S1.M8 | (descubierta) Sin la lectura propuesta (404 real) se avisa y se deja registrar la cuenta | Real: aviso + formulario; 422 AP-CU18-01 al campo | test «límite real» + recorrido real | HECHO |

## H3 — Esperando la primera cuota (M-04 = arenas H3.S2.M1)
**CA:** Dado un grupo CONFORMADO sin sorteo, cuando el organizador abre el detalle y faltan primeras cuotas, entonces
ve «Esperando la primera cuota: faltan N de M» y el botón de sorteo deshabilitado con el motivo; sin montos de otros.
**DoD:** `flutter test test/pasanaku/detalle_del_grupo_test.dart` verde. **Estado:** HECHO — posiblemente obsoleto: el orden deja de ser por sorteo (orquestadora 2026-12-01)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | ~~Proveedor sobre `aportes.consultarPrimeraCuota`~~ → `errorDelSorteo` conserva `detalle.cuposPendientes` de AP-CU60-11 | La app sabe qué cupos faltan | test de widget | HECHO — desvío: `consultarPrimeraCuota` exige `SERVICIO_GRUPOS` (AportesController:115) |
| H3.S1.M2 | La pantalla del sorteo muestra «Esperando la primera cuota: faltan N de M», quiénes, y el botón apagado con motivo | AP-CU60-11 → bloqueado; AP-CU60-12 → mensaje | `flutter test test/pasanaku/detalle_del_grupo_test.dart` (grupo «esperando la primera cuota») | HECHO |

## H4 — Matriz de capturas de `PantallaDelGrupo` (F-01)
**CA:** Existen y se miraron las capturas 360/768/1280 × claro/oscuro × datos/cargando/error. **DoD:** PNG +
índice en el reporte. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Harness de capturas de `PantallaDelGrupo` con doble de detalle | 18 PNG | `flutter test test/capturas/ejec3_capturas_test.dart` | HECHO — 18 PNG grupo-* miradas |

## H1 — Ciclo 1–6 en Flutter web contra el stack local
**CA:** Cada paso del ciclo se recorre en Chromium contra los servicios reales, o se declara contra doble con motivo.
**DoD:** capturas por paso + respuestas HTTP pegadas (sin PII). **Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Paso 1 alta/ingreso (+ KYC aprobado por API de backoffice) | Ingresa al inicio | captura + respuesta | A MEDIAS — ingreso real PASS; alta nueva + KYC BLOQUEADO (minio/quay.io) |
| H1.S1.M2 | Paso 2 crear grupo | Grupo creado | captura + respuesta | A MEDIAS — contrato de organizador por la UI real; `POST /grupos` real por API (el formulario web no aceptó texto automatizado) |
| H1.S1.M3 | Paso 3 unirse | Cupo ocupado | captura + respuesta | A MEDIAS — solicitudes/aceptación reales por API; firma del reglamento por la UI real |
| H1.S1.M4 | Paso 4 inicio (≥75 %) y sorteo | Turnos creados | captura + respuesta | DESCARTADO — orquestadora 2026-12-01: el orden ya no es por sorteo; se observó CONFORMADO real |
| H1.S1.M5 | Paso 5 aporte | Obligación pagada + asiento | captura + respuesta + consulta del mayor | HECHO — UI real `pago-con-saldo` 201, asiento 26 cuadrado, duplicado 422 |
| H1.S1.M6 | Paso 6 cobrar mi turno | Cuenta registrada; entrega visible | captura | A MEDIAS — real: 404 de la lectura + 422 AP-CU18-01 en campo; camino feliz solo contra doble (semilla sin pimienta) |

## H5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Gates: analyze + lint + tests de lo tocado | rc=0 | evidencia/gates.txt | HECHO |
| H5.S1.M2 | REPORTE.md + push + mensaje a la orquestadora | Rama con SHA | `git push` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| quay.io bloqueado (minio) | KYC con documentos no sube archivos | KYC se aprueba por API del backoffice; se declara |
| Cuentas de servicio entre servicios (TOTP) sin aprovisionar en local | grupos/entregas no hablan con identidad | intentar el guion de aprovisionamiento en local; si no, doble declarado |
| Sin lectura de entrega en el contrato | la pantalla no puede mostrar datos reales | puerto + doble declarado + contrato propuesto |
