> **AVANCE: 6 / 6 — 100 %.**
>
> Actualizado el 2026-12-27: Encendido en /tarifas para cargar y retirar saldo. Web: 139 unitarias, 13 de accesibilidad y 29 e2e en verde, capturas miradas. El recorrido usa un doble del gateway; el endpoint público se probó aparte (CU30SimulacionPublicaTest). Falta recorrerlo en un ambiente levantado. Las secciones de abajo describen el estado anterior; el detalle vigente está en [el reporte del cierre](../2026-12-27-cierre-ramas/REPORTE.md).

# Reporte — `/tarifas` deja de mostrar un costo falso (condición 145)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h19`
- Peldaño: `VERIFIED` en la página; `TESTED` en el simulador, con la respuesta del gateway simulada

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El simulador usa los hechos del tarifario; una prueba los compara con la semilla | `ng test --include='src/**/operaciones-cotizables.spec.ts'` | PASS; con un hecho viejo puesto a propósito, falla |
| H1.S1.M2 | Todo error dice «No pudimos calcularlo ahora»; solo dice que no hay costo si el tarifario contestó cero; monto validado en su campo | `yarn workspace @aportaya/web test:front` y `test:a11y` | PASS, 129 y 11 |
| H1.S1.M3 | Cuatro estados, tres tamaños, dos temas | recorrido del simulador, 7 pruebas, 36 capturas miradas | PASS |
| H1.S2.M1 | Cada frase nueva está respaldada por la app | ver «Qué se verificó» | PASS |
| H1.S2.M2 | `/tarifas`, preguntas, tutorial y descripción ya no prometen el cotizador | `playwright test` (sitio completo) | PASS, 53 |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M3 | BLOQUEADO | La simulación pública de solo lectura en `tarifas` (E1, condición 146). El recorrido para reponer está en `evidencia/simulador-de-costos.e2e.ts.txt` |

## Qué se verificó en la app
- Cargar: `pantalla_recargar.dart:130`, el botón es «ver el costo» hasta que hay cotización.
- Retirar: `pantalla_retirar_flujo.dart:152`, igual.
- Cobrar el turno: `tarjeta_de_entrega.dart:93` muestra el pozo, cada descuento y el neto. **La persona no confirma nada**, así que el texto no lo dice.

## Hallazgo: la comisión por turno está prometida y nadie la descuenta (condición 147)
Lo decide el usuario; no se tocó nada de esto.
- La prometen: `apps/movil/lib/pantallas/identidad/texto_del_contrato.dart:242` a `:249`, y el tarifario `infra/seeders/minimos/04-tarifario.json:2` y `:297` (concepto `COM_ENTREGA`).
- Lo contradice: `servicios/entregas/.../DeudaCubiertaPorElFondo.java:12`, «la única deducción que admite una entrega (decisión de Pablo): ni comisiones…». Nadie cotiza `ENTREGA_FONDO_ACREDITADA` en dev ni en #1121.
- El sitio web no menciona el 0,30 % en ningún lado.

## Evidencia
```text
typecheck exit 0 · lint exit 0 · build exit 0
test:front  Tests  129 passed (129)
test:a11y   Tests  11 passed (11)
playwright  53 passed (36.2s)
simulador   7 passed (19.3s), corrido antes de sacarlo de la página
Con ORDEN_RETIRO en lugar de RETIRO_EJECUTADO:
⎯⎯⎯⎯⎯⎯⎯ Failed Tests 1 ⎯⎯⎯⎯⎯⎯⎯
 FAIL   web  src/app/verificadores/operaciones-cotizables.spec.ts > operaciones que cotiza el simulador > ORDEN_RETIRO está en el catálogo de hechos y tiene tarifa en GENERAL
AssertionError: expected [ 'ENTREGA_FONDO_ACREDITADA', …(6) ] to include 'ORDEN_RETIRO'
      Tests  1 failed | 21 passed (22)
```
- Artifact de capturas: ninguno todavía; las capturas se miraron en local y las del sitio las repite la CI.

## No cubierto
- La cotización contra `servicios/tarifas` real: el simulador se probó con respuestas simuladas.
- Después de sacar el simulador de la página se acortaron dos frases suyas; las cubren las pruebas de componente, sin captura nueva.
- Lector de pantalla real y servidor de TEST.
- Las pantallas de la app se leyeron, no se ejecutaron.

## Desvíos del plan
El simulador queda corregido y fuera de la página, por decisión de la orquestadora para TEST.

## Riesgos residuales
`simulador-de-costos.ts` no lo usa ninguna página hasta la condición 146. Sus pruebas siguen corriendo.

## Decisiones y ambigüedades
- Si la comisión por turno se cobra o no: a confirmar con el usuario (condición 147).
