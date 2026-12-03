# Reporte — EJEC-18 · Botones de pasarela simulada (recibir y cargar pagos) solo en TEST/dev

> **AVANCE: 4 / 14 — 28,6 %.**

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec18-pasarela-simulada` (desde `origin/claude/nice-mayer-29szbv` `0709782d3`)
- Peldaño de evidencia: backend aportes `TESTED` (dirigidos contra PostgreSQL real + doble de pasarela + doble de grupos); app y backoffice `UNKNOWN` (sin empezar).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Contrato: 4 operaciones nuevas «solo local/test» bajo `/qr/simulador/` y sus esquemas; compila | `./gradlew :servicios:aportes:compileJava` | PASS (`evidencia/H1-S1-M2-dirigidos.txt`, la compilación es la primera etapa) |
| H1.S1.M2 | `CU100SimularPagosDePasarela` reusa `CU100EmitirAvisoDePagoSimulado` (firma → CU-100 real); idempotencia por orden; objeto chequeado | `./gradlew :servicios:aportes:integrationTest --tests '*CU100SimularPagosDePasarela*' --tests '*CU100AvisoSimulado*' --tests '*CU100PasarelaSimulada*'` | PASS 17/17 (`evidencia/H1-S1-M2-integracion.txt`) |
| H1.S1.M3 | Rutas HTTP en `PasarelaSimuladaController`: 200 dueño, 404 ajeno sin cuerpo, 401, 403 por rol, 400 cuerpo, 422 `AP-CU100-13` | `./gradlew :servicios:aportes:webTest --tests '*PagosSimuladosWebTest*' --tests '*AvisoSimuladoWebTest*'` | PASS 13/13 (`evidencia/H1-S1-M3-webTest.txt`) |
| H1.S1.M4 | En production/staging/sin perfil/modo real no existe ni el controlador ni el caso de uso nuevo | `./gradlew :servicios:aportes:test --tests '*PasarelaSimuladaPerfil*' --tests '*ArquitecturaTest*'` | PASS 5/5 + 8/8 (`evidencia/H1-S1-M4-perfil.txt`) |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | TODO | regenerar derivados (clientes, postman, catálogo, inventario) |
| H2.S1.M1–M3 | TODO | Flutter 3.44.8 (clonándose) |
| H3.S1.M1–M3 | TODO | — |
| H4.S1.M1–M3 | TODO | — |

## Evidencia
Ver `evidencia/`. Base local: PostgreSQL 16 (contenedor `ejec18-pg`, 127.0.0.1:5433, `sql/aplicar.sql` exit 0) para `generateJooq`; Testcontainers con `postgres:16` de `mirror.gcr.io`.

## No cubierto
- Todo lo verificado es contra el DOBLE de la pasarela; nada prueba un proveedor real (P-04).
- La pertenencia «pago → persona» se probó contra el doble declarado de `grupos`, no contra `grupos` corriendo.

## Desvíos del plan
Ver PLAN §«Desvíos registrados» (D1 una sola clase implementa `QrApi`; D2 `alcance` explícito; D3 vista en el caso de uso).

## Riesgos residuales
- El doble guarda las órdenes en memoria: tras reiniciar aportes, los pagos viejos dejan de mostrar el botón (se informa como 404/vacío, no como error).

## Decisiones y ambigüedades
- A1 (DECISION_REQUIRED, Pablo): pagar desde el backoffice una cuota SIN pago. No se implementa; el lote confirma los pagos con orden simulada abierta. Ver PLAN.
- A2 (Pablo): en P-06 la obligación queda PAGADO por el saldo; el aviso confirma la orden. La app solo dice «confirmado por la pasarela» con aviso PROCESADO leído del servidor.
- A3: la persona puede simular la confirmación de SU pago (BILLETERA_OPERAR + pertenencia), nunca la de otro.
