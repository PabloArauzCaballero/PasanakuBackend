> **AVANCE: 8 / 37 — 21,6 %.**

# Reporte — Ola 3 del marketplace: chat cliente ↔ socio (orquestadora)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Lotes: [LOTES-OLA-3.md](./LOTES-OLA-3.md)
- Rama: `claude/marketplace-ola3-plan` (desde `origin/claude/marketplace-ola1-plan`, porque #613 no está mergeado) · PR #619 a `dev`, sin merge
- Peldaño de evidencia alcanzado: **H3.S0 (orquestadora) en `TESTED`** — esquema aplicado e invariantes probadas en
  PostgreSQL 16 real, esqueleto compilado y arrancado con pruebas dirigidas en verde. La CI del PR se registra en
  H3.S0.M9. Las subtareas H3.S1–H3.S5 (lotes) están en `UNKNOWN`: no se empezaron.
- Cálculo del avance: `python3 .claude/hooks/plan_status.py --path …/OLA-3/PLAN.md` → `evidencia/h3-avance.txt`.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S0.M1 | ADR-070 (servicio, justificación 98.7) y ADR-071 (protocolo WebSocket), indexados en `_Arquitectura.md` | `python3 -I scripts/verificar_boveda.py` | PASS, 0 fallas · `evidencia/h3-verificar-boveda.txt` |
| H3.S0.M2 | CU-151…158 con 13 secciones, ≥ 4 flujos alternativos, errores correlativos y ≥ 3 escenarios gherkin; índice (129 CU) | `python3 -I scripts/verificar_boveda.py` | PASS, 0 fallas · `evidencia/h3-verificar-boveda.txt` |
| H3.S0.M3 | Modelo `17_conversaciones.{puml,md}` (12 tablas), `modelo.py` (módulo 17, esquema, prefijo, FK, append-only), R-CHT-01…05 en `Restricciones.md`, DDL regenerado | `python3 scripts/generar_ddl.py && git diff --exit-code -- sql/ scripts/ despliegue/` | PASS, «Sin pendientes», EXIT=0 sin diff · `evidencia/h3-deriva.txt` |
| H3.S0.M4 | Esquema aplicado en PostgreSQL 16 real; R-CHT y unicidades en tres niveles | `psql -f aplicar.sql` · `psql -f evidencia/h3-invariantes.sql` | PASS, EXIT=0 · 44 PASS / 0 FAIL · `evidencia/h3-esquema-aplicar.txt`, `evidencia/h3-invariantes-resultado.txt` |
| H3.S0.M5 | Contrato `conversaciones.yaml` 0.1.0 (27 operaciones, códigos de error en el encabezado) y `protocolo/tiempo-real-v1.md`; interfaz de servidor generada | `./gradlew :servicios:conversaciones:compileJava` | PASS, EXIT=0 · `evidencia/h3-esqueleto-gradle.txt` |
| H3.S0.M6 | Esqueleto `servicios/conversaciones` por `nuevo_servicio.py`: puertos congelados, cinco `Rutas*` 501 con `@Permiso`, controlador; pruebas de esqueleto por lote | `./gradlew :servicios:conversaciones:spotlessCheck test webTest integrationTest testBarrido` | PASS: ArquitecturaTest 5/5, SeguridadWebTest 6/6, EsqueletoWebTest 48/48, EsqueletoDeTiempoRealWebTest 6/6, ArranqueTest 2/2 (arranca, sondas 200 UP), BarridoTest 2/2 · `evidencia/h3-esqueleto-gradle.txt`, `evidencia/h3-esqueleto-arranque.txt` |
| H3.S0.M7 | Cableado generado: Kong (16 servicios), compose de Coolify, catálogo de operaciones y de datos, postman, inventario, metadata, carriles; permiso `CONVERSACIONES_MODERAR` sembrado | `generar_gateway.py --verificar`, `test_generar_gateway.py`, `verificar_limites_compose.py`, `inventario_endpoints.py --check`, `verificar_carriles.py`, `verificar_pruebas_web.py`, `verificar_seguridad.py` | PASS, todos EXIT=0 · `evidencia/h3-cableado-kong-compose.txt`, `evidencia/h3-cableado-catalogos.txt`, `evidencia/h3-gates-ci-locales.txt` |
| H3.S0.M8 | `LOTES-OLA-3.md`: L1–L4 con archivos exactos, contratos entre lotes (puertos y eventos), CA, DoD y prompt completo | script de «Verificación de disjunción» | PASS: `{'L1': 36, 'L2': 25, 'L3': 19, 'L4': 4} repetidos: {} … cruce con la Ola 1: []` · `evidencia/h3-s0-m8-disjuncion.txt` |

## A medias

### H3.S0.M9 — PR a dev con CI esperada
- Qué anda: PR #619 abierto contra `dev` con todo lo de arriba; la sesión está suscripta a su actividad.
- Qué no anda: la CI todavía no terminó al escribir este reporte; no hay veredicto.
- Qué falta exactamente: esperar los checks, clasificar cada rojo (regla 80.4) y corregir los atribuibles a este
  cambio; registrar el resultado en `evidencia/h3-ci.txt` y pasar M9 a `HECHO` solo con la CI sin rojos reales.
- Dónde quedó: rama `claude/marketplace-ola3-plan`, compila, pruebas dirigidas en verde.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1–M9 | TODO | Ejecutora del lote L1 con el prompt de `LOTES-OLA-3.md` |
| H3.S2.M1–M7 | TODO | Ejecutora del lote L2 |
| H3.S3.M1–M6 | TODO | Ejecutora del lote L3 |
| H3.S4.M1–M3 | TODO | Ejecutora del lote L4 (y el esqueleto `apps/portal-socios` de la Ola 2 para montarlo) |
| H3.S5.M1 | BLOQUEADO — `DECISION_REQUIRED` | Proyecto Firebase/APNs de Pablo (A4). Mientras tanto el push corre contra un doble declarado en tres niveles en L2 (regla 65) |
| H3.S5.M2 | TODO | Pantalla de moderación de denuncias en el backoffice (fuera del tope de cuatro lotes; el backend queda en L1) |
| H3.S5.M3 | TODO | TestFlight de la Ola 3, después de L1–L4 en TEST |

## Evidencia

```text
$ python3 scripts/generar_ddl.py && git diff --exit-code -- sql/ scripts/ despliegue/   # 2.a corrida
sql/ generado: 386 tablas · 776 claves foráneas · 908 índices · 616 CHECK
Sin pendientes a nivel de datos.
EXIT=0

$ psql … -f aplicar.sql   # PostgreSQL 16 real
EXIT=0

$ psql … -f evidencia/h3-invariantes.sql   # datos sintéticos, ROLLBACK
 pass | fail
   44 |    0

$ ./gradlew :servicios:conversaciones:spotlessApply :servicios:conversaciones:spotlessCheck :servicios:conversaciones:test :servicios:conversaciones:webTest :servicios:conversaciones:testBarrido --no-daemon
BUILD SUCCESSFUL in 29s
bo.aportaya.conversaciones.ArquitecturaTest tests 5 f 0 e 0 s 0
bo.aportaya.conversaciones.web.SeguridadWebTest tests 6 f 0 e 0 s 0
bo.aportaya.conversaciones.web.EsqueletoWebTest tests 48 f 0 e 0 s 0
bo.aportaya.conversaciones.web.EsqueletoDeTiempoRealWebTest tests 6 f 0 e 0 s 0
bo.aportaya.conversaciones.BarridoTest tests 2 f 0 e 0 s 0

$ ./gradlew :servicios:conversaciones:integrationTest :servicios:conversaciones:testBarrido --no-daemon
BUILD SUCCESSFUL in 41s
bo.aportaya.conversaciones.ArranqueTest tests 2 f 0 e 0 s 0

$ python3 -I scripts/verificar_boveda.py
TODO OK
EXIT=0
```

Índice de `evidencia/`: `h3-esquema-aplicar.txt` · `h3-invariantes.sql` · `h3-invariantes-resultado.txt` · `h3-deriva.txt` ·
`h3-verificar-boveda.txt` · `h3-esqueleto-gradle.txt` · `h3-esqueleto-arranque.txt` · `h3-cableado-kong-compose.txt` ·
`h3-cableado-catalogos.txt` · `h3-gates-ci-locales.txt` · `h3-s0-m8-disjuncion.txt` · `h3-avance.txt`.

## No cubierto

- El esqueleto no tiene comportamiento: ninguna regla de negocio del chat está implementada ni probada de punta a punta.
- Las R-CHT se probaron con SQL directo como `pasanaku` (dueño), no a través del servicio con `svc_conversaciones`;
  los permisos del rol sí se comprobaron (`has_table_privilege`), su uso real lo ejercita L1.
- El arranque se probó en el `ArranqueTest` (Spring Boot real en puerto aleatorio, sondas por HTTP), no en el compose
  ni detrás de Kong. La ruta de Kong del WebSocket todavía no existe (lote L2).
- Los ejemplos del simulado de `conversaciones` no se generaron (el script necesita `yarn install` con Yarn 4 por
  corepack); quedan en la lista de L3. La CI no los exige.
- `registrar_esquemas.py extraer --verificar` da 3 derivas de `nucleo_financiero`: **preexistentes** (las mismas en
  `origin/claude/marketplace-ola1-plan`), fuera de alcance. Conversaciones todavía no emite eventos.

## Desvíos del plan

- **Prefijo de restricciones `R-CHT` en vez de `R-CON`:** `R-CON` ya existía (Consumidor financiero). Se corrigió en el
  modelo, la ficha, el PLAN y `Restricciones.md` antes del primer commit.
- **Permiso `CONVERSACIONES_MODERAR`** (no `MODERAR_CONVERSACIONES`): sigue el patrón de `PUBLICIDAD_MODERAR`.
- **Esqueleto web partido en dos archivos** (`EsqueletoWebTest` de L1 y `EsqueletoDeTiempoRealWebTest` de L2) para
  que ningún archivo de prueba sea de dos lotes.
- **Configuración de los servicios dueños** con el patrón existente `aportaya.servicios.publicidad` (`URL_PUBLICIDAD`),
  no un bloque propio.
- **Cifras de la bóveda actualizadas** en `README.md`, `docs/Seguridad.md` y nueve planes (tablas, CU, restricciones,
  ADR), porque `verificar_boveda.py` y `verificar_seguridad.py` las controlan.

## Riesgos residuales

- **Choque de generados con #596 (`kyc`, módulo 16):** `sql/00_base`, `15_infra`, `aplicar.sql`, `kong*.yml`, compose,
  catálogos y `RutaEnPrefijoContratoTest` (este PR lo deja en 16; con `kyc` serán 17). Quien mergea segundo regenera
  con los scripts; nunca a mano.
- **Contrato de miembros del socio (Ola 2) inexistente:** la autorización del lado del socio corre contra un doble;
  hasta que la Ola 2 publique el evento de miembros con rol y versión, la bandeja del socio no puede declararse verificada.
- **Tokens de dispositivo:** viven en `identidad.dispositivo`; `notificaciones` no puede leerlos (98.1.1). L2 tiene que
  resolver el contrato o dejarlo como brecha.
- **Teselas de OpenStreetMap:** la política de uso del servidor público no admite tráfico intenso; si el chat crece,
  hace falta un proveedor de teselas con ADR.
- **PR sobre la rama de #613:** el diff contra `dev` incluye los commits de la Ola 1 hasta que #613 se mergee.

## Decisiones y ambigüedades

| # | Decisión o supuesto | Confirma |
|---|---|---|
| Reservas | Módulo 17, CU-151…159, ADR-070/071, prefijo `R-CHT` (para no chocar con `kyc` y la Ola 2) | Pablo / orquestadora Ola 2 |
| C1 | Atienden chats ADMIN y ATENCIÓN; VENTAS no | Pablo / Ola 2 |
| C2 | Carpetas del socio, compartidas por su equipo | Pablo |
| C3 | Visto apagado recíproco | Pablo |
| C4 | Push sin texto ni nombre | Pablo / legal |
| C5 | Retención 730 días y ventana de borrado `PT1H` como configuración | Legal |
| C6 | Moderación por `MODERADOR_CONTENIDO` con `CONVERSACIONES_MODERAR`, viendo solo el mensaje y su contexto | Pablo / cumplimiento |
| C7 | Nombre visible = nombre de pila + inicial | Pablo / identidad |
| C8 | 30 mensajes y 10 adjuntos por minuto | Pablo |
| C9 | Imagen JPEG/PNG/WebP ≤ 10 MB; audio M4A/AAC/Ogg ≤ 5 MB y ≤ 5 min | Pablo |
| C10 | Mapa con teselas OSM y atribución; ubicación `DECIMAL(8,5)` | Pablo |
| ADR | ADR-070 y ADR-071 quedan `aceptada` con «pendiente de confirmación de Pablo», como ADR-061/062/063 | Pablo |
