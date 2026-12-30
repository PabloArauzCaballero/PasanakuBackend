# Reporte — unión de la octava tanda y pase a `dev` y `test`

> **AVANCE: 9 / 11 — 81,8 %.** Los once PR están en `dev` y en `test`, con el mismo contenido. Faltan los dos controles de iPhone.

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Guía: [DESPLIEGUE.md](./DESPLIEGUE.md) · Rama: `claude/f1-octava-final-20261229`
- Peldaño: con pruebas dirigidas (4). No se levantó en el servidor de TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Unidos #1214, #1216 a #1221, #1223 y #1224 | `git merge-base --is-ancestor` por punta | las nueve están |
| H1.S1.M2 | Unido #1222 | ídem | `c065426df` está |
| H1.S1.M3 | Unido #1215, con el texto de la devolución pendiente | ídem | `b1660efa7` está |
| H2.S1.M3 | Revisión independiente | lectura de `14ede9983` y de `14ede9983..ea5fd6626` | accesos y pantallas APRUEBA; dinero NO APRUEBA por `corrige_id` y, corregido, APRUEBA |
| H1.S1.M4 | Una cuenta suspendida paga su cuota con saldo; no retira ni transfiere | `SalidasPorOrigenRepositorioTest` en los corredores de la CI | PASS |
| H1.S1.M5 | Bitácora reservada: sin permiso no aparece; con permiso, sin detalle | `CU58BitacoraReservadaTest` y `CUBitacoraDeAccesosTest` en la CI | PASS |
| H2.S1.M1 | Servicios: compilación, formato, reglas propias y los cuatro corredores | [CI](./evidencia/ci-y-fusiones.txt) | PASS |
| H2.S1.M2 | Portal y app: lint, pruebas, builds, recorridos y goldens | [CI](./evidencia/ci-y-fusiones.txt) | PASS |
| H3.S1.M2 | `test` con el contenido de `dev` (#1233 y #1236) | `git diff origin/dev origin/test` | vacío |

## A medias
### H2.S1.M4 — Integración continua completa
- Qué anda: 23 controles en verde sobre `4ba7f4e0c`.
- Qué no anda: nada en rojo; «Release iOS» y «navegación en simulador iOS» no terminaron.
- Qué falta exactamente: que esos dos terminen en verde.
- Dónde quedó: `dev`, corriendo en GitHub.

### H3.S1.M1 — Fusionar a `dev`
- Qué anda: #1232, #1234 y #1235 están fusionados.
- Qué no anda: el criterio pide `dev` en verde y faltan los dos controles de iPhone.
- Qué falta exactamente: lo mismo que H2.S1.M4.
- Dónde quedó: `dev` en `4ba7f4e0c`.

## Pendiente
ninguna

## Choques resueltos en la unión
- **Suspensión y cribado:** una cuenta suspendida sigue pagando su cuota con saldo; no retira ni transfiere.
- **Bitácora reservada:** sin permiso la fila no aparece; con permiso, los controles sobre personas salen sin detalle.
- **`corrige_id`:** dos ramas lo agregaron al mismo mapa del modelo y ganaba la última. La corrección de una restitución
  apuntaba a la tabla de cotizaciones. Va por módulo, `verificar_boveda.py` rechaza claves pisadas, y las 942 claves foráneas de
  la unión son las mismas que suman las once ramas.
- **Jefatura de cumplimiento:** hereda `INCIDENTE_AFECTADOS_GESTIONAR`, como manda `SegregacionDeFuncionesTest` (D6).
- **App:** queda un solo aviso de turno demorado.
- **Portal:** liberar las salidas de una persona llama a su ruta y no a la de negocios.
- **Contratos:** identidad 4.1.0, núcleo financiero 4.3.0, kyc 3.1.0, auditoría 3.0.0, garantía 7.1.0, aportes 5.2.0, grupos
  3.22.0, cumplimiento 5.2.0, tarifas 8.1.0.

## Evidencia
- [Checks de `dev`, PR fusionados y comparación con `test`](./evidencia/ci-y-fusiones.txt).
- [Portal y app sobre `0f1847a65`](./evidencia/portal-y-app-0f1847a65.txt), anterior a la unión completa.

## No cubierto
- Kafka y Docker en la Mac: esas pruebas las corre la integración continua.
- La pila completa levantada y la vuelta atrás.
- Cómo se comporta una app ya instalada frente a los contratos incompatibles.

## Desvíos del plan
- Se fusionó antes de que terminara la integración continua: lo ordenó el dueño, con la revisión de regresiones aprobada. La
  corrida posterior marcó tres fallas, corregidas en #1235.
- H2.S1.M1 y H2.S1.M2 pedían la corrida en la Mac. En la Mac se corrió lo dirigido; la suite completa la corrió la CI.

## Riesgos residuales
- Una cuota cuya plata el grupo ya entregó y se reversa sin saldo no vuelve por reembolso, por el cierre ni por CU-245 mientras no
  se decida cómo pagarla. Queda como aviso en el registro del servicio.
- Una entrega con restitución que el banco devuelve responde `AP-CU14-01`, un texto falso, y esa plata queda sin asentar.
- Sin dos personas en Seguridad, una en Tesorería, una en Finanzas y dos en Contabilidad, los administradores conservan plata,
  tarifas y claves: la siembra solo avisa.
- El correo de ingreso del personal no tiene tope por red, solo por persona y el de la parte interna. Ahora se pasa la IP, pero
  ese camino no la usa.

## Decisiones y ambigüedades
- **Cumplimiento:** ¿«con permiso, sin detalle» vale para todo lo reservado? Hoy vale solo para los controles sobre personas.
- **Decidido por el dueño (2026-12-30):** quien esperaba la plata de un reverso cobra a medida que se recupera; Tesorería pide el
  cierre y Contabilidad lo aprueba. Se implementa en la novena tanda.
- **El dueño, antes de encender el reverso de cuotas por QR:** si el grupo ya gastó la plata, la devolución no entra al saldo.
