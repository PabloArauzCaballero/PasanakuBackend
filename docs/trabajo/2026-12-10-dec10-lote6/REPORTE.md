> **AVANCE: 4 / 8 filas cerradas (HECHO): l3l5 H3.S1.M4, l3l5 H1.S1.M7 y los espejos dec6-a H1.S1.M16 y H1.S1.M15. Quedan A MEDIAS: l3l5 H1.S2.M7 (+ dec6-a H1.S1.M4), l4l6 H1.S4.M4 (+ dec6-b H3.S1.M2).**

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/dec10-lote6-20261210
- Peldaño: H3.S1.M4 VERIFIED (Playwright real, red simulada declarada). H1.S1.M7 TESTED (flutter test 22/0; falta la mirada en iPhone). Resto sin tocar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| l3l5 H3.S1.M4 / dec6-a H1.S1.M16 | Pantalla CU-132 con 4 estados, 3 viewports × 2 temas | `npx playwright test e2e/visual-parametros-financieros.e2e.ts --workers=1 --retries=0` | 17 passed; vitest configuracion 56/0; capturas en evidencia/capturas (móvil oscuro revisada) |
| l3l5 H1.S1.M7 / dec6-a H1.S1.M15 | El secreto de la invitación no viaja en `/ingreso` ni `/registro`; queda en el almacén seguro y la URL lleva un marcador | `flutter test` de 5 archivos + `flutter analyze` | 22/0 y sin problemas; evidencia/H1S1M7-canje-flutter.txt. IPHONE: ver nota en la fila |

## A medias
### l3l5 H1.S2.M7 (espejo dec6-a H1.S1.M4) — sorteo con entropías reveladas
- Qué anda: dominio `EntropiaDeParticipantes` con sus pruebas (dec7).
- Qué no anda: sin endpoints de compromiso/revelación ni tabla. CU-60 está retirado desde 2026-12-02: CU-137 ordena por calificación y el sorteo solo desempata dentro de la transacción de inicio, así que el protocolo no tiene dónde engancharse hoy.
- Qué falta exactamente: decisión de Pablo sobre dónde va la fase de compromisos antes de iniciar el grupo (DECISION_REQUIRED); luego tabla en docs/entidades + DDL + jOOQ + 2 endpoints + prueba contra Postgres real + gates.
- Dónde quedó: sin cambios en esta vuelta.

### l4l6 H1.S4.M4 (espejo dec6-b H3.S1.M2) — anexo L6 M05–M11
- Qué anda: lo ya descrito en la fila (M07 y cliente de M06/M08/M11).
- Qué no anda: M05 release Flutter, M09 exportación con permiso y bitácora, M06/M10 del lado Java.
- Qué falta exactamente: lo de la fila; no se abordó en esta vuelta.
- Dónde quedó: sin cambios.

## Pendiente
Ninguno fuera de lo anterior.

## Evidencia
evidencia/capturas/*.png (Playwright), evidencia/H1S1M7-canje-flutter.txt.
Gates corridos: verificar_criterios (sin divergencias), verificar_matriz_negativa (310 con, 0 huecos), verificar_boveda (TODO OK). No se corrieron testBarrido, spotless ni generadores: no hay cambios en Java ni contratos.

## No cubierto
E2E con red simulada (no contra backend real). Canje en iPhone real. Goldens de Flutter no tocados (no hay cambio visual en Flutter más que el flujo). Cambio no visual en la tarjeta de ingreso.

## Desvíos del plan
Ninguno.

## Riesgos residuales
Las dos filas A MEDIAS siguen abiertas pese al pedido de cerrarlas hoy.

## Decisiones y ambigüedades
- Sorteo con participantes vs. CU-137 (sorteo retirado): contradicción a confirmar con Pablo antes de construir la fase de compromisos.
