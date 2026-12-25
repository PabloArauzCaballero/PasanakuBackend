> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Lo apartado para una inversión lo libera solo el servicio de inversiones (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h7`
- Peldaño de evidencia alcanzado: `TESTED` (por HTTP, PostgreSQL real y rol de producción; sin probar en TEST)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La persona no suelta ninguna retención | `integrationTest --tests '*CU13*'` de nucleo-financiero | 105 pruebas, 0 rojas |
| H1.S1.M2 | Inversiones suelta solo lo de una orden de inversión | el mismo comando | incluido |
| H1.S1.M3 | Los dos lados del pacto firman como servicio | `contractTest` de los dos servicios | verde |
| H1.S1.M4 | Repetir una liberación no devuelve dos veces | el mismo comando de M1 | mismo cuerpo, un solo evento |

**Qué pasaba.** `inversiones` liberaba con la sesión de la persona. Con el rol real de la base eso falla siempre, y sin sesión (un
reintento automático) también. Y dejar que la persona lo haga no es una salida: puede soltar la plata, retirarla y que el aliado
confirme después una inversión que ya no se puede cobrar.

**Arreglo.** Quien sabe si la orden murió es `inversiones`, así que la ruta es solo suya y firma como servicio.

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
nucleo-financiero, integración completa:  939 pruebas, 0 rojas, 0 salteadas
inversiones, integración completa:        163 pruebas, 0 rojas, 0 salteadas
check, webTest, contractTest y cobertura de los dos servicios: verde
```

**Dinero (regla 91.6).**
1. Asientos: ninguno. Liberar devuelve lo apartado a disponible, sin movimiento en el libro.
2. Repetición: dos pedidos seguidos dan el mismo cuerpo y un solo evento `retencion_liberada`.
3. Cuadre desde el libro (movimientos menos retenciones vigentes): 700,00 y 300,00 apartados; después de liberar, 1000,00 y 0,00.
4. Reversa: no aplica, no hay asiento.
5. Redondeo: no hay divisiones.

**Entre servicios (regla 98.8).** Un salto: `inversiones` → `nucleo-financiero`. Si `nucleo-financiero` no contesta, la
instrucción queda pendiente y se reintenta, como antes; mientras tanto la plata sigue apartada, y vence sola en su fecha.

**Seguridad (regla 90.6).** Amenaza: que la persona, u otro servicio, suelte plata que no está libre. Control: permiso
`SERVICIO_INVERSIONES` en la ruta, y motivo y referencia comprobados en `CU13LiberarRetencionDeInversion`. El motivo y la referencia
no cambian después de retener; el estado, que sí cambia, va en la escritura.

- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- No se probó en TEST. Invertir está apagado ahí.
- No se corrieron los dos servicios juntos: cada uno, contra el mismo pacto.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- `CU13RetenerSaldo.liberar` y `ejecutar`, los que cerraban con la sesión del titular, quedan sin uso en producción. No se
  borraron porque varias pruebas los usan.
- La base no impone todavía quién suelta cada retención: es la condición 130.

## Decisiones y ambigüedades
- El contrato pasa a 3.11.0, provisoria: la definitiva la da F1 al turno. A la persona le cambia un 422 por un 403; ninguna app usa esta ruta.
