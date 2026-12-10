> **AVANCE: 2 / 11 — 18,2 %.** (filas de la lista: 2 HECHO, 9 A MEDIAS por hardware o persona; no son microtareas propias.)

# Reporte — dec9 lote8
- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec9-lote8-20261210` (desde `pablo/tren4-20261210`)
- Peldaño de evidencia: `VERIFIED_FUNCTIONAL_ONLY` en las dos filas cerradas (corren contra el doble con estado y Prism, no contra servicios reales).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| dec7 H1.S1.M1 | Entrega simulada del frontend en verde | `ENTREGA_INSTALAR=0 bash scripts/entrega_simulada.sh frontend` | 17/17 PASS, «TODOS LOS PASOS EN VERDE» (`../2026-12-10-dec7-endurecimiento/evidencia/entrega-frontend-dec9/RESUMEN.md`); aceptación 19/19 con `AXE_ESTRICTO=1` (`.../aceptacion-completa/corrida.log`) |
| dec7 H1.S1.M3 | axe de backoffice y web sin violaciones (parte automática) | pasos 12 y 16 de la entrega + aceptación estricta | PASS |

Causa raíz de las 8 pruebas en rojo (reproducida en aislamiento con F2 sola): el doble no tenía `GET /grupos/solicitudes`, `/grupos/solicitudes-escaladas`, `/identidad/tutoriales/progreso` ni `/desembolsos`; la pantalla de admisión consulta la bandeja y su `httpResource.value()` en error dejaba el esqueleto «Cargando» (TEST_BUG: doble obsoleto). F4: el texto del estado vacío era el viejo (el producto pasó a «decisión directa»); se actualizó sin debilitar la exigencia. `aceptacion.sh` ya no usa `powershell.exe` en Linux y baja por PID lo que lanza. Un OOM-kill de `ng serve` fue por procesos huérfanos míos (ya bajados).

## A medias
Las nueve restantes dependen de hardware o de Pablo en persona; no hay código por escribir. Cada una conserva sus cuatro respuestas en su fila.
- rediseno-bancario H5.S3.M1 (perfil `flutter run --profile` en iPhone), H6.S2.M10 (cámara real), H6.S4.M6 (splash nativo y biometría reales): **Qué anda** lo ya demostrado en su fila (dobles y goldens); **qué no anda/falta** la corrida en dispositivo, con su comando «TEST:» escrito en la fila; **dónde quedó** sin cambios de código.
- dec3 H2.S2.M2, H3.S3.M1, H4.S1.M1: exigen AVD/teléfono, navegador sobre cuentas con permisos del stack real (P2, 403 AP-SEG-01) y simulador; sin cambios.
- dec5/dec6 H1.S1.M8: compartir y abrir la galería en un teléfono (Pablo); sin doble válido (regla 65).

## Pendiente
Ninguna fila sin empezar.

## Evidencia
`../2026-12-10-dec7-endurecimiento/evidencia/entrega-frontend-dec9/` (RESUMEN y 17 logs) y `.../aceptacion-completa/` (corrida literal; capturas y trazas retiradas por tamaño, se regeneran con el mismo comando).

## No cubierto
Todo contra el doble: nada integra con los servicios reales. Sin lector de pantalla ni teléfono. Las capturas de la aceptación no se inspeccionaron una a una en esta pasada (solo axe y aserciones).

## Desvíos del plan
Sin plan propio por la regla de la tanda. `generarClienteAngular` quedó con modelos desfasados en el contenedor; se regeneró limpio (directorio ignorado por git, sin cambio versionado).

## Riesgos residuales
`httpResource.value()` lanza en error: la pantalla de admisión queda en «Cargando» si la bandeja falla en producción. No se corrigió (fuera de alcance); anotado.

## Decisiones y ambigüedades
Ninguna decisión de negocio. Supuesto: la bandeja de escaladas del doble está vacía (no hay reloj en el doble).
