> **AVANCE: 5 / 10 — 50,0 %.** (filas de mi lista HECHO / total; las otras 5 están A MEDIAS con causa y «TEST:»).

# Reporte — dec9 lote5

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec9-lote5-20261210` (desde `pablo/tren4-20261210`)
- Peldaño de evidencia: `TESTED` (pruebas dirigidas y suites de los servicios tocados en verde, contra base real y dobles declarados). No hay `VERIFIED` de ningún cambio entre servicios reales: falta el stack levantado (ver «No cubierto»).
- Supuestos «a confirmar con Pablo»: ver «Decisiones».

## Completado
| ID (plan) | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H2.S1.M4 (dec6-corr-h12) y H1.S1.M3 (dec3-correcciones-a) | BOLA de las tareas del organizador cerrado: `programar`/`aprobar`/`anotarEjecucion` exigen ser administrador del grupo (ruta nueva de `grupos`); `organizador` 2→0 huecos | `CU96TareaAjenaTest` 3/3 (base real), `AdministradoresDeGrupoPorHttpTest` 3/3, `AdministradorDelGrupoWebTest` 7/7, `verificar_matriz_negativa.py` rc=0 | PASS, `evidencia/h2s1m4-*.txt` |
| H5.S1.M2 (dec6-corr-h12) | Anunciante tipo ORGANIZADOR por usuario creador con KYC (`publicidad` 2.0.0) | `publicidad` test+webTest+integrationTest, `CreadorDeGrupoWebTest`, `CU20CreoUnGrupoTest`, `yarn typecheck`, esquema ×2 | PASS, `evidencia/h5s1m2-*.txt` |
| H1.S1.M3 (dec3-correcciones-c) | `iniciarDisolucion` lee las cifras de sus dueños (`garantia` 4.0.0) | `garantia` test+webTest+integrationTest | PASS, `evidencia/h1s1m3-garantia.txt` |
| H3.S1.M1 (dec6-corr-h12) | `diasMora`/`montoInvolucrado` leídos de `aportes` (`garantia` 5.0.0, `aportes` 2.2.0) y `liquidarEntrega` retirado (`entregas` 5.0.0) | `CU67ObligacionParaDeclaracionTest` 3/3, pacto 5/5, adaptador 3/3, `CU25DeclararConLaObligacionDeSuDuenoTest` 4/4, suites completas de aportes/garantia/entregas | PASS, `evidencia/h3s1m1-pruebas.txt` |

## A medias
### H4.S1.M1 — recargo por mora
- Qué anda: cuenta `FONDO_DE_GARANTIA`; `IngresoAlFondo`.
- Qué no anda: `DestinoDelCobro.FONDO_GARANTIA` sigue acreditando el recargo al fondo.
- Qué falta exactamente: DECISION_REQUIRED (Pablo/Contabilidad): D1 de tableros contradice H3.S3.M4 («al perjudicado»); luego cambio con asientos, idempotencia, cuadre y reversa.
- Dónde quedó: sin cambios de código.

### H1.S1.M5 (correcciones-c) — contracción de las tablas del organizador
- Qué anda: D25 + BOLA + `publicidad` + código de `CONTRAER_H5S1M3`. Qué no anda: las 6 tablas en TEST. Qué falta: aplicarlo con respaldo restaurado (97.3.6): TEST en la fila. Dónde quedó: rama del lote, compila.

### H1.S1.M6 (correcciones-c) — e2e intermitente
- Qué anda: 120/120 repeticiones y 36/36 e2e (sesión previa). Qué no anda: sin reproducción local. Qué falta: trace de un fallo de CI (TEST en la fila). Dónde quedó: sin cambios.

### H6.S3.M4 (tableros-por-rol) — pantalla Sistemas → Tráfico
- Qué anda: indicadores contra Prometheus real (6 pruebas). Qué no anda: la pantalla en navegador. Qué falta: stack + Prometheus + capturas (TEST en la fila). Dónde quedó: sin cambios.

### H1.S1.M4 (cierres-2) — triage
- Depende de Pablo/TEST/CI; sin código pendiente. TEST en la fila.

## Pendiente
Ninguno.

## Evidencia
`evidencia/h2s1m4-*.txt`, `h5s1m2-*.txt`, `h1s1m3-garantia.txt`, `h3s1m1-pruebas.txt`.

## No cubierto
- Ningún recorrido contra servicios reales levantados juntos (grupos↔organizador, grupos↔publicidad, aportes↔garantia): solo dobles declarados (regla 65) y bases reales por servicio. Falta además prueba de caída de un dependido con contenedor apagado (98.8.4) y traza con `correlationId`.
- TEST/producción: el renombre `organizador_id`→`usuario_creador_id` NO se aplica con `aplicar.sql` en una base existente (`CREATE TABLE IF NOT EXISTS`): hace falta `ALTER TABLE publicidad.anunciante RENAME COLUMN` aprobado por Pablo.
- Cambios de contrato incompatibles (`publicidad` 2.0.0, `garantia` 4.0.0 y 5.0.0, `entregas` 5.0.0) sin periodo de convivencia (DEV, D del 2026-12-02): revisar el orden de despliegue.
- Capturas/visual: el único cambio de UI es un nombre de campo del formulario de anunciantes (typecheck, sin captura).

## Desvíos del plan
Se corrigió un TEST_BUG ajeno (`ResenasAjenasWebTest`, `RecursoAjenoDeResenasWebTest` sin `@MockitoBean PropiedadDeAnunciante`).

## Riesgos residuales
Falla cerrado de varias lecturas entre servicios (503) si `grupos`, `identidad` o `aportes` están caídos; `publicidad` hereda el 503 de `identidad`.

## Decisiones y ambigüedades (a confirmar con Pablo)
- Dueño de una tarea automatizada = administrador del grupo (preguntado a `grupos`).
- Anunciante ORGANIZADOR = usuario creador con KYC ≠ NINGUNO (se asume que «aprobado» no exige COMPLETO).
- Cada cifra de dinero la afirma su dueño (aportes, entregas, mayor); `AP-CU25-11/12` y `AP-CU110-01/05` redefinidos.
- Destino del recargo por mora: ver H4.S1.M1.
