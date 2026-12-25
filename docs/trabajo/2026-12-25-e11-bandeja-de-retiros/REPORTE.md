# Reporte — Bandeja de retiros en el backoffice (E11)

> **AVANCE: 6 / 9 — 66,7 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h6`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Permiso `RETIRO_VER` para los seis roles que ya ven recargas | `generar_semillas.py`; la base de prueba se siembra con él | PASS |
| H1.S1.M2 | Lista por cursor: en curso, del más viejo al más nuevo; `TODOS`, al revés; dos pedidos en el mismo instante no se saltean | `integrationTest --tests '*CU11BandejaDeRetiros*'` | PASS, 5/0 |
| H1.S1.M3 | Filtros por estado y antigüedad; `trabados` cuenta en toda la base; filtro inválido 422 `AP-CU11-21` | ídem | PASS |
| H1.S1.M4 | Una fila de rastro por titular con el rol real `svc_nucleo_financiero`; sin origen no se lee; 401 y 403 | ídem y `webTest --tests '*BandejaDeRetirosWeb*'` | PASS, 3/0 |
| H1.S2.M1 | Pantalla con cargando, datos, vacío, sin permiso y error; axe sin violaciones | `yarn test:front` | PASS, 1828 |
| H1.S2.M2 | Menú «Recargas y retiros» y ruta: sin `RETIRO_VER` no aparece ni monta | ídem | PASS |

## A medias
### H1.S2.M3 — Tres anchos y dos temas
- Qué anda: 18 capturas tomadas en local (datos, vacío y error). Miradas: datos en móvil, tablet y escritorio, vacío y error en móvil.
  En tablet el identificador quedaba fuera de la vista: se corrió a la cuarta columna y se volvió a mirar.
- Qué no anda: nada conocido.
- Qué falta exactamente: que el CI las publique como artifact y enlazarlas.
- Dónde quedó: `apps/backoffice/e2e/visual-retiros.e2e.ts`.

### H1.S3.M1 — Generados, controles y regresión
- Qué anda: generados al día y controles en verde; regresión completa de `nucleo-financiero` en `evidencia/regresion.txt`.
- Qué no anda: nada conocido.
- Qué falta exactamente: integrar `dev` cuando entren #976 y #1006 y repetir la regresión sobre esa unión.
- Dónde quedó: la rama, que compila.

### H1.S3.M2 — REPORTE y PR
- Qué anda: este reporte.
- Qué no anda: no hay PR; la rama está apilada sobre trabajo que todavía no está en `dev`.
- Qué falta exactamente: que entren #976, #1006 y la retención en reclamo (`-h3`).
- Dónde quedó: la rama, subida.

## Pendiente
Ninguna.

## Evidencia
- `evidencia/regresion.txt`.
- Artifact de capturas: todavía no hay; sale del CI del PR.

## Seguridad
- Amenaza: alguien sin permiso mira retiros ajenos, o se filtra a dónde cobra una persona.
- Control: `@Permiso("RETIRO_VER")` en `RutasDeRetirosDeOperacion`; la fila no trae a la persona ni su cuenta de destino.
- Prueba: `BandejaDeRetirosWebTest.negativos` y `lista`; `CU11BandejaDeRetirosTest.dejaRastroPorTitular`.
- Riesgo residual: quien tiene el permiso ve importes de todas las billeteras, igual que en recargas. Queda registrado.

## No cubierto
- La pantalla contra el servicio real: las pruebas de pantalla usan un servidor simulado y las del servicio, PostgreSQL real.
- Un retiro que quedó trabado de verdad con un proveedor: en las pruebas la antigüedad se escribe en la base.

## Desvíos del plan
- F2.L4.M01 había quitado la bandeja junto con la aprobación. Las dos pruebas que lo cuidaban ahora exigen que no exista ruta de
  aprobación y que la lista pida su permiso.

## Riesgos residuales
- El aviso dice qué hacer (consultar con el banco), pero ninguna pantalla lo resuelve: destrabar depende de la reconciliación.
- Los retiros de los negocios (`/billeteras-de-socio`) no están en esta lista.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Quién lo confirma |
|---|---|---|
| Desde cuándo un retiro está trabado | 30 minutos, con `RETIRO_TRABADO_DESPUES_DE` | Tesorería |
| Quién ve la bandeja | Los mismos seis roles que ven recargas | El usuario |
