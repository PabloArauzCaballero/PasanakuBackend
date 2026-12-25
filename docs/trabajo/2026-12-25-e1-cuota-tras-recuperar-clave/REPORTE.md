> **AVANCE: 5 / 6 — 83,3 %.**

# Reporte — Quien recuperó su clave puede pagar la cuota de un grupo en el que ya estaba

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h22`, encima de #1060 (8b516fd6e)
- Peldaño: `TESTED` contra dobles del contrato de `identidad` y de `grupos`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | En la espera se paga la cuota de un grupo anterior. Si entró después, en el mismo segundo o no se sabe cuándo, AP-CU21-17 y ningún pago. Con el dato ilegible, AP-CU21-14 | `*CU21CuotaTrasRecuperarLaClave*` | PASS |
| H1.S1.M2 | Se lee `participaDesde`; ausente o ilegible queda vacía | `*HechosDeGruposPorHttp*` | PASS |
| H1.S1.M3 | En la espera, el pago automático encendido sigue encendido, se apaga sin pedir nada y no se vuelve a encender | `*CU21PagoAutomaticoDeLaPersona*` | PASS |
| H1.S1.M4 | AP-CU21-17 deja de estar reservado, en el contrato y en CU-21 | `verificar_criterios.py` | rc=0 |
| H1.S1.M5 | Regresión de `aportes` y `auditoria` | cinco corredores | 0 fallas |

## A medias
### H1.S1.M6 — Con `identidad` y `grupos` reales
- Qué anda: `aportes`, contra dobles que cumplen lo acordado con E17.
- Qué no anda: `identidad` todavía no firma la confirmación en la espera, así que hoy no se puede pagar esa cuota.
- Qué falta exactamente: unir con la rama de E17 (`claude/e17-acceso-personas-20261225-h7`) y recorrerlo por HTTP.
- Dónde quedó: en esta rama; compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Caso 2: el automático encendido antes sigue cobrando | Va en #1061, donde vive el cobro. Hoy está apagado | La base de #1061 |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

- **Dinero (regla 91.6):** no cambia importes, asientos ni reversas; decide si el pago se admite. La misma clave repetida devuelve el mismo pago: un solo registro. Los rechazos no dejan ninguno.

## No cubierto
- La firma real de `claveRecuperadaEn` y la fecha real de ingreso al grupo.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- **Van juntas:** si entra la excepción de `identidad` sin esto, se podría pagar cualquier cuota en la espera. Si entra esto sin aquella, la persona sigue sin poder pagar.
- **Con `CUOTA_EXIGIR_SEGUNDO_FACTOR=false` un pago sin evidencia no mira la espera**, porque la hora viaja adentro de la evidencia (R1). En producción ese valor impide arrancar. En TEST hoy está en `false`: la espera no se da por probada hasta encenderlo.
- Con `grupos` anterior a `participaDesde`, en la espera se rechazan todas. Es a propósito.

## Decisiones y ambigüedades
- Decisión provisoria de la orquestadora; a confirmar con el usuario.
- Entrar en el mismo segundo de la recuperación cuenta como «después», porque la hora viaja en segundos.
