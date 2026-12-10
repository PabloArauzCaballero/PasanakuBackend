> **AVANCE: 2 / 14 — 14,3 %.** (filas de la lista del lote: 2 pasan a HECHO; 12 siguen A MEDIAS con causa)

# Reporte — dec8 lote8

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (sin filas propias) · Rama: `claude/dec8-lote8-20261210` (base `pablo/tren3-20261210`)
- Peldaño de evidencia alcanzado: `TESTED` en `transparencia`, `publicidad`, `grupos` y `auditoria` (pruebas dirigidas en verde contra PostgreSQL 16 local; sin E2E ni regresión de módulo completa).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| corr-h3d H2.S1.M3 | «Grupo perfecto» se otorga una vez por ciclo (`UNIQUE(clave_idempotencia)`), un solo evento por outbox aunque el evento llegue dos veces; cerrado contra DOBLE de `PeriodosDelCiclo` | `./gradlew :servicios:transparencia:integrationTest --tests '*GrupoPerfecto*'` | PASS 3/3 · `evidencia/h2s1m3-grupo-perfecto.txt` |
| corr-h12 H1.S1.M5 | misma verificación (fila espejo) | ídem | PASS |

Corrección: la fila H2.S1.M3 decía «sin código / no se hizo la tabla»; estaba vencida: tabla, repositorio y caso de uso ya existían (dec7-corrimp-b).

## A medias
### corr-h12 H1.S1.M2 — matriz negativa
- Qué anda: huecos 16→2 (tope bajado). 8 de `publicidad` con pruebas web nuevas (`webTest`: 1/1, 6/6, 4/4); `canjearInvitacion` y `descargarExportacion` vinculados a pruebas existentes contra la base (`CU69CanjeTest` 9/9, `AutorizacionNegativaTest` 3/3). EXCEPCIONES intacta.
- Qué no anda: `organizador.aprobarTarea` y `anotarEjecucion` — **PRODUCT_BUG real**: no validan titular de la tarea (`AutomatizacionRepositorio.java:92`, sin RLS); cualquier ORGANIZADOR opera tareas ajenas.
- Qué falta exactamente: decisión de negocio sobre quién es titular de una tarea (el modelo solo conoce grupo) y, con ella, el filtro en el `WHERE` + prueba negativa. No se inventó.
- Dónde quedó: rama indicada; compila; verificación estática `verificar_matriz_negativa.py` con 2 huecos.

### Filas que siguen A MEDIAS sin cambio de código (causa verificada)
- backoffice H1.S1.M2, H1.S1.M3, H6.S1.M3: exigen credencial y segundo factor del operador de TEST (solo Pablo).
- backoffice H4.S1.M5: decisión de diseño sobre exportaciones (regla 98.1) abierta.
- corr-h12 H1.S1.M3 y H1.S1.M6: contratos cruzados entre servicios (endpoint nuevo en `grupos`; versión mayor de `garantia`/`entregas`); no se hicieron a medias.
- dec3 H1.S1.M6: contraer→retirar es acción destructiva sobre TEST/producción. H1.S1.M8: causa del intermitente sin demostrar.
- tanda2-b H3.S1.M1 y H3.S1.M2: ~25 fichas de RLS/tokens/dinero; no abordadas en este lote.
- dec2 H2.S4.M1: filas que exigen Flutter SDK, teléfono real o credencial.
Para cada una: qué anda = lo ya registrado en su plan; qué falta = lo escrito arriba; dónde quedó = solo documentación.

## Pendiente
Ninguna fila nueva creada (regla 1 de la tanda).

## Evidencia
`evidencia/h2s1m3-grupo-perfecto.txt`, `h1s1m2-publicidad-web.txt`, `h1s1m2-vinculos-reales.txt`, `h1s1m2-matriz-despues.txt` (todas salidas literales del runner/script, sin datos personales).

## No cubierto
Sin mutación de las 4 pruebas nuevas; sin regresión completa de los módulos; los gates globales de la lista se corrieron al cierre (ver abajo). Contra lo real: adaptador/disparador/consumo de «Grupo perfecto».

## Desvíos del plan
Ninguno.

## Riesgos residuales
Tarea de `organizador` operable por cualquier ORGANIZADOR (servicio en retiro).

## Decisiones y ambigüedades
- Supuesto a confirmar con Pablo: vincular `canjearInvitacion` y `descargarExportacion` a pruebas que ya rechazan al ajeno contra la base (el recurso ajeno del canje = invitación de otro grupo/revocada, AP-CU69-05).
- Titularidad de tarea en `organizador`: ambigüedad abierta, a Pablo.
