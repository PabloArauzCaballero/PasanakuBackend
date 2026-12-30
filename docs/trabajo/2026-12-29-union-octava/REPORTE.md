# Reporte — unión de la octava tanda y pase a `dev` y `test`

> **AVANCE: 2 / 11 — 18,2 %.** Los once PR están unidos; las pruebas del conjunto siguen en marcha. Nada en `dev` ni en `test`.

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Guía: [DESPLIEGUE.md](./DESPLIEGUE.md) · Rama: `claude/f1-octava-final-20261229`
- Peldaño: escrito y compilado (2 a 3). No se levantó en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Unidos #1214, #1216 a #1221, #1223 y #1224 | `git merge-base --is-ancestor` por punta | las nueve están |
| H1.S1.M2 | Unido #1222 | ídem | `c065426df` está |

## A medias
### H1.S1.M3 — Unir #1215
- Qué anda: la punta aprobada `c009f3298` está unida.
- Qué no anda: a quien tiene una devolución pendiente se le anota «ya se devolvió».
- Qué falta exactamente: unir la corrección de ese texto.
- Dónde quedó: rama `claude/f1-reversos-octava-20261228`; la unión compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4, H1.S1.M5, H2.S1.M1 | TODO | la corrida de servicios sobre la punta final |
| H2.S1.M2 | TODO | la corrida del portal y la app sobre la punta final |
| H2.S1.M3 | TODO | revisión de lo que cambió después de `14ede9983` |
| H2.S1.M4, H3.S1.M1, H3.S1.M2 | TODO | la integración continua en verde |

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
- [Portal y app sobre `0f1847a65`](./evidencia/portal-y-app-0f1847a65.txt), anterior a la unión completa.
- Revisión de cruces sobre `14ede9983`: accesos y pantallas APRUEBA; dinero NO APRUEBA por `corrige_id`, corregido después.

## No cubierto
- Kafka y Docker en la Mac: esas pruebas las corre la integración continua.
- La pila completa levantada y la vuelta atrás.
- Cómo se comporta una app ya instalada frente a los contratos incompatibles.

## Desvíos del plan
ninguno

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
- **El dueño:** cómo se le paga a quien esperaba la plata de un reverso, y quién cierra esos casos si hay una persona por cargo.
- **El dueño, antes de encender el reverso de cuotas por QR:** si el grupo ya gastó la plata, la devolución no entra al saldo.
