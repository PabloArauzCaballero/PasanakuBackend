# H7.S2.M1 — Checklist de activación en Inicio (2026-12-09)

`ChecklistDeInicio` (`apps/movil/lib/pantallas/billetera/checklist_de_inicio.dart`) arma los pasos
desde datos reales y usa la molécula `ChecklistDeActivacion` ya existente. Se inserta en
`cuerpo_de_saldo.dart` entre «Lo retenido…» y «Tus pasanakus».

| Paso | Cuándo está hecho | Fuente |
|---|---|---|
| Sumá plata a tu billetera | hay un movimiento `CREDITO` en la página de movimientos de la pantalla | `movimientosBilleteraProvider` |
| Sumate a tu primer pasanaku | `misGruposProvider` no está vacío | `/grupos/participaciones` |

- Se oculta con los dos hechos; no muestra nada mientras cualquiera de las dos lecturas carga o falla
  (un tilde falso sería peor que ninguno).
- Tocar el paso pendiente lleva a `billetera.recargar` o a `/pasanaku/unirse-a-un-grupo`.

## Desvíos y ambigüedades
- El plan pedía tres pasos (identidad, grupo, recarga). Quedan **dos**: no existe un dato de «identidad
  verificada» en Inicio (a Inicio solo se llega con la cuenta activa) y el contrato de movimientos no trae
  el tipo (recarga / cobro de turno): no se adivina por la glosa. «Plata que entró» = cualquier `CREDITO`.
  Si el único crédito está en una página de movimientos más vieja, el paso se ve pendiente de más
  (lado seguro). A confirmar con Pablo / el responsable del contrato si se quiere «primera recarga» exacta.

## Pruebas
- `test/widget/checklist_de_inicio_test.dart`: 7 pruebas (correcto / límite / inválido): persona nueva
  «0 de 2 listos»; con grupo y crédito se oculta; solo un débito no cuenta; cargando o error → nada.
- `test/goldens/h8_break_ui_test.dart` (billetera al 200 %): ajustado (baja hasta «Tus pasanakus») y golden
  regenerado y mirado: sin desborde, la checklist asoma bajo las acciones apiladas.

## Capturas (3 progresos × 3 viewports × 2 temas, y el Inicio real vacío y con datos)
`evidencia/despues/billetera/checklist-{0-de-2,1-de-2,2-de-2-oculta}__{360,412,600}__{claro,oscuro}.png` y
`inicio-con-checklist__{vacio,datos}__{360,412,600}__{claro,oscuro}.png` (30 PNG, no versionados).
Mirado (hojas de contacto a baja resolución de los 3 progresos en 360 claro / 600 oscuro y del Inicio vacío en
los 3 viewports × 2 temas, más 4 capturas a tamaño completo): 0 de 2 (círculos vacíos), 1 de 2 (tilde + tachado +
barra al 50 %, no solo color), 2 de 2 (nada, a propósito); en el Inicio la tarjeta se lee bien en claro y oscuro y
no tapa «Tus pasanakus». No cubierto: las 18 + 12 capturas no se miraron una por una a tamaño completo (las de
412 de los progresos y las de «datos» se miraron por muestra); sin teléfono real.
