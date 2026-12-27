# Plan — Corrida 10: el extracto de cuenta sobre la base de dinero

- Fecha: 2026-12-25 · Predecesor: #1162 (`e49283b03`) · Trabajo de origen: E15, contabilidad y extracto
- Resultado observable: una persona baja su extracto en PDF o planilla desde la app, y quien lo recibe comprueba en la web que es auténtico.
- Kill-test: pedir el extracto de un mes con movimientos y sumar los renglones; si no da el saldo de la app, no está hecho.

## Alcance
- IN: unir servidor (`78135a7f4`), web y backoffice (`dabc32f69`) y app (`054419fcd`) sobre `e49283b03`; el aviso de una cuenta que todavía no existía; después, #995 (E10), la `-h16` de E5 y #1076 (E11), cuando estén sobre la misma base.
- OUT: reembolsos por QR, control diario, reportes contables. El extracto de una cuenta suspendida queda apagado (`CUENTA_SUSPENDIDA_BAJA_SU_EXTRACTO=false`).
- Ambigüedades: si una persona con la cuenta suspendida puede bajar su extracto. Supuesto: no, se le dice que lo pida a Soporte. Confirma: el dueño.

## H1 — La unión funciona
**CA:** Dado un período con movimientos, cuando la persona baja el extracto, entonces cierra al centavo con su saldo.
**DoD:** suites de los servicios tocados, frontend y esquema en verde, y revisión de la unión.
**Estado:** A MEDIAS

### H1.S1 — Unir y probar
**CA:** compila, sin deriva y sin fallas. **DoD:** las filas de abajo. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir servidor, web y app | Sin choques pendientes; generados al día | `./gradlew testClasses` y `scripts/regenerar.sh` | HECHO |
| H1.S1.M2 | Esquema y semillas | Aplica en una base vacía; semillas dos veces | pasos 7 a 11 del trabajo «base» de CI | HECHO |
| H1.S1.M3 | Período anterior a la cuenta | No se emite y dice qué día se abrió | `integrationTest --tests '*CU15CuentaNueva*'` | HECHO |
| H1.S1.M4 | Suites de los servicios tocados, en la punta final | 0 fallas | `integrationTest`, `check` | HECHO (cierre 2026-12-27): `./gradlew test webTest integrationTest`, y `nucleo-financiero` repetido tras el arreglo |
| H1.S1.M5 | Frontend | lint, tipos, pruebas y accesibilidad | `yarn lint`, `typecheck`, `test:front`, `test:a11y` | HECHO (cierre 2026-12-27): `lint`, `typecheck`, `test:front`, `test:a11y` y pruebas de la app |
| H1.S1.M6 | Sumar #995, #1076, la 203 de E6, la `-h16` de E5 y la corrida 9 | Mismas pruebas sobre la unión nueva | las anteriores | HECHO (cierre 2026-12-27): corrida 9, condición 203, #995, #1076 y `-h16` en la punta de la rama |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Android e iOS no se compilaron en este entorno | El archivo podría no guardarse en un teléfono | Los trabajos de la app en CI y una prueba en un equipo |
| Contratos con número ya tomado | Clientes que no coinciden | Números dados por la coordinación: núcleo 3.29.0, identidad 2.27.0 |
