# Plan — dec7 correcciones impares, mitad A (primera mitad de las filas abiertas)

- Fecha: 2026-12-10 · Repo: monorepo · Rama: `claude/dec7-corrimp-a-20261210` (desde `origin/pablo/tren2-20261210`) · Predecesor: `2026-12-10-dec5-correcciones-impares`
- Resultado observable: las 9 primeras filas realmente abiertas del plan dec5 (según el estado vigente en `2026-11-21-plan-correcciones`, que ya incluye lo cerrado por dec6) quedan HECHO (contra doble declarado cuando depende de otro servicio, regla 65) o con su estado real.
- Kill-test: las pruebas dirigidas de cada fila no existen o fallan.

## Alcance
- IN: H1.S2.M2, H1.S2.M3, H3.S1.M3, H3.S1.M4, H3.S1.M5, H3.S1.M6, H3.S2.M1, H3.S2.M2, H3.S4.M5 (las 9 primeras abiertas en orden de aparición; las filas del plan dec5 que dec6 ya cerró como HECHO no se tocan).
- OUT: segunda mitad (H3.S5.M2 en adelante: otra sesión), H3.S3.M8, H3.S8.M7, DROP/CONTRAER en TEST/producción, despliegues.
- Decisiones: recomendadas / D1–D32, registradas como supuesto «a confirmar con Pablo».

## H1 — Cierre de filas
**CA:** cada fila tiene su estado real con salida literal en `evidencia/`.
**DoD:** `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-10-dec7-corrimp-a/PLAN.md`
**Estado:** A MEDIAS

### H1.S1 — Filas
| ID | Microtarea (fila origen) | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H3.S1.M5 · confirmado del pozo cuadrado contra el mayor (puerto + doble) | CUADRA / DIFIERE / SIN_MAYOR; vacío nunca es CUADRA | `integrationTest --tests '*CU132RecaudoTest'` | HECHO contra doble |
| H1.S1.M2 | H3.S1.M6 · pago tardío: primero la deuda con el fondo, luego la cuota, sobrante a la billetera | suma del reparto = pago; garantia caída falla cerrado | `test --tests '*AplicacionDelPagoTardioTest'` | HECHO contra doble |
| H1.S1.M3 | H3.S2.M2 · endpoint del aviso firmado del proveedor de desembolso | firma inválida 401; duplicado no repite efecto | prueba web dirigida | HECHO contra doble |
| H1.S1.M4 | H3.S2.M1 · entrega sin pasos humanos | pozo completo → autoriza y emite sola | prueba dirigida | A MEDIAS · **2026-12-10 (dec8-lote9):** sin codigo en esta sesion: exige camino de actor SISTEMA en `CU22LiquidarEntrega` y `CU28EmitirDesembolso`, encadenar `EntregaAutomatica`, endpoints manuales a 410 y reescribir 40+ pruebas; no cabe sin falsear el DoD. Supuesto a confirmar con Pablo sin cambio |
| H1.S1.M5 | H3.S1.M3 · compensación y DLT del aporte QR | ver origen | prueba dirigida | HECHO |
| H1.S1.M6 | H3.S1.M4 · pago automático opcional | ver origen | prueba dirigida | A MEDIAS · **2026-12-10 (dec8-lote9):** sin codigo en esta sesion: la preferencia cruza modelo (`generar_ddl.py`), bobeda, catalogo de datos, jOOQ y un endpoint nuevo en el contrato (gateway, Postman, catalogo de operaciones), mas el trabajo ShedLock y un puerto de saldo contra `nucleo-financiero` (doble, regla 65). Decision y diseno registrados en la fila de origen; falta ejecutarlo |
| H1.S1.M7 | H3.S4.M5 · votaciones del reemplazo por invitación | ver origen | prueba dirigida | HECHO contra doble |
| H1.S1.M8 | H1.S2.M2 · campos del cliente retirados de los DTO | ver origen | prueba dirigida | A MEDIAS · **2026-12-10 (dec8-lote9):** sin codigo en esta sesion: retirar `diasMora`/`montoInvolucrado`/posiciones/`deducciones` del cliente exige adaptadores reales y version nueva de contrato (96.4) entre cumplimiento, garantia, aportes y entregas |
| H1.S1.M9 | H1.S2.M3 · matriz negativa: huecos | ver origen | `verificar_matriz_negativa.py` | A MEDIAS · **2026-12-10 (dec8-lote9):** 49 de los 67 huecos ya los habian cerrado otras sesiones; esta cierra 10 mas con pruebas reales de actor ajeno (calificar/responder/denunciar/listar resenas y sugerir: `CU141CU142ActorAjenoTest` 5/5 contra PostgreSQL; resenas del portal: `CU150AnaliticaDelSocioTest` 6/6; subir documento de socio y canje de invitacion de otro grupo y descarga de exportacion ajena: tres pruebas web dirigidas). `verificar_matriz_negativa.py`: TOTAL con=287 huecos=2, tope bajado a organizador 2. Quedan `aprobarTarea` y `anotarEjecucion` (organizador): hallazgo PRODUCT_BUG preexistente, `CU96EjecutarTarea.aprobar/anotarEjecucion` no comprueban que quien actua organice el grupo de la tarea (cualquier titular del permiso ORGANIZADOR opera sobre tareas de cualquier grupo). No se corrige aqui: `servicios/organizador` se contrae por D25 y arreglarlo exige leer a `grupos` (contrato nuevo); queda registrado como riesgo. Evidencia `dec8-lote9/evidencia/m9-*` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Filas L con contrato nuevo entre servicios | No caben todas | Se cierran contra doble, declarado; el resto queda A MEDIAS con las cuatro respuestas |
