> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Tesorería ve los retiros que todavía no salieron (condición 133)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h23`, con la ruta de E1 (`-h31`, `3461e1566`, sobre #1113)
- Peldaño de evidencia alcanzado: `TESTED`. La pantalla se probó contra respuestas simuladas; la ruta la prueba E1 contra la base real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La lista pide página por página, del que más espera al más nuevo | `yarn test:front` | PASS, 1855 |
| H1.S1.M2 | Desde 24 horas dice «Un día o más», con texto; a las 23 no. Cargando, vacío, error y sin acceso resueltos | mismo comando | PASS |
| H1.S1.M3 | Operación → Recargas y retiros → Retiros pendientes. Sin `AUDITORIA_LEER` no monta | mismo comando | PASS |
| H1.S1.M4 | Sin violaciones de accesibilidad con datos y con error | `yarn test:a11y` | PASS, 110 |
| H1.S1.M5 | Revisada en 390, 834 y 1440 px, claro y oscuro, cinco estados | `playwright test visual-retiros-pendientes` | PASS, 30 capturas miradas por muestreo |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt). Artifact de capturas: ninguno todavía; las genera `visual-retiros-pendientes.e2e.ts` en `.playwright/backoffice/visual/retiros-pendientes/`.

**Seguridad (90.6).** Amenaza: que alguien sin permiso vea retiros ajenos. Control: el servidor exige `AUDITORIA_LEER` y la ruta de la pantalla también; la
fila no trae nombre, cuenta ni destino, y no se puede descargar. Prueba: 403 sin tabla, y la ruta no monta sin el permiso.

**Dinero (91.6).** No mueve plata: solo lectura, sin acciones en la fila.

## No cubierto
- La pantalla contra el servidor real levantado.
- Navegación con lector de pantalla.

## Desvíos del plan
- Cambió la prueba «F2.L4.M01: no hay ruta de bandeja ni de aprobación de retiros». Esa decisión sacó la aprobación humana, que sigue sin existir; la
  condición 133 pide la lista. Ahora exige que la única ruta de retiros sea la de solo lectura.
- «Recargas de saldo» pasó a un grupo «Recargas y retiros»: Operación ya tenía las ocho pestañas que admite.

## Riesgos residuales
- Los filtros miran la página cargada, no todos los retiros; la ayuda del buscador lo dice.

## Decisiones y ambigüedades
- El número de retiro se muestra entero y se puede copiar (revisión de R2): cortado con «…» no se leía con teclado ni al tocar.
- La marca cuenta desde que se pidió, aunque el retiro siga en la espera de seguridad de la cuenta; esa fecha se muestra al lado.
