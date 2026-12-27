# Reporte — Tarifas: nombres del catálogo, tarifa explícita, simulación pública y controles

> **AVANCE: 18 / 18 — 100 %.**

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-g2-tarifas-20261227`, sobre `b192dbb85`, con `dev` `4d162bbba` unido
- Peldaño: pruebas con PostgreSQL real en los módulos tocados. Nada de esto se probó en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M5 | Recarga y retiro se cotizan con el nombre del catálogo; la comisión del QR en el local es una política escrita (cero); el pacto de la compra se prueba de los dos lados; el rechazo del retiro dice desde cuándo se puede; instructivo de la espera | `:nucleo-financiero:integrationTest`, `:tarifas:webTest` | 0 fallas · `evidencia/pruebas.txt` |
| H1.S2.M1 a M3 | `COM_COMPRA` gratuita en la semilla; una operación sin tarifa es AP-CU30-01 en los dos servicios; `verificar_tarifas.py` en CI | `verificar_tarifas.py`, `sembrar.sql` dos veces | 4 operaciones comprobadas; ningún precio cambia · `evidencia/pase-de-base-anterior.txt` |
| H1.S3.M1 y M2 | `GET /comisiones/costo` con la misma cuenta que la cotización, sin escribir; límite de pedidos en Kong | `*CU30SimulacionPublicaTest`, `regenerar.sh --rapido` | 0 fallas; generados al día |
| H1.S4.M1 | Consulta previa: tarifas completas | `psql -f despliegue/diagnosticos/tarifario_vigente_incompleto.sql` | SEGUIR completa, PARAR incompleta · `evidencia/diagnosticos.txt` |
| H1.S5.M1 | Una versión nueva se compara con la que rige: AP-CU34-08 si le falta una tarifa, AP-CU34-07 si es más vieja | `*CU34*` | 0 fallas |
| H1.S6.M1 y M2 | R-TAR-29, tres CHECK, y su consulta previa | `*CU30RechazosTest`, `psql -f despliegue/diagnosticos/porcentajes_fuera_de_rango.sql` | 0 fallas; SEGUIR y PARAR · `evidencia/diagnosticos.txt` |
| H1.S8.M1 a M3 | El preaviso (R-TAR-08) se mide contra la versión que rige, con la misma función en el servicio y en la base | `*CU34PreavisoContraLaQueRigeTest` | 0 fallas · `evidencia/preaviso-en-la-base.txt` |
| H1.S7.M1 | Regresión de los módulos tocados | Gradle por partes, `verificar_*.py`, `test_controles_en_rojo.py` | `evidencia/pruebas.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| #1139 | Fuera del alcance | Decisión de Contabilidad |

## Orden de despliegue
1. Las dos consultas de `despliegue/diagnosticos/`, con el rol dueño. Las dos tienen que decir SEGUIR. La de tarifas dice PARAR por `COMPRA_A_ALIADO` hasta sembrar: se corre de nuevo después del paso 2.
2. Esquema y semilla.
3. `nucleo-financiero` 3.48.0.
4. `tarifas` 6.5.0 y el gateway.

`nucleo-financiero` va antes que `tarifas`: con los nombres del catálogo funciona contra las dos versiones de `tarifas`. Al revés, entre uno y otro despliegue las cargas y los retiros se rechazarían, sin mover plata.
Para volver atrás: primero `tarifas`, después `nucleo-financiero`. La semilla y el esquema pueden quedar.

## Plata (regla 91.6)
| Punto | Cómo queda |
|---|---|
| Asientos y cuadre | No cambian. El pago con QR acredita al negocio el importe entero; recarga, retiro y compra cobran 0,00 como antes |
| Idempotencia | La clave de la comisión sale del pago; repetir la cotización devuelve la misma |
| Reversa | Sin cambios. Una operación sin tarifa se rechaza antes de escribir |
| Redondeo | El de la política del concepto. La comparación de precios usa el valor sin redondear |
| Moneda | Todo importe viaja con la suya; `NUMERIC` en la base y `BigDecimal` en Java |

## Evidencia
- `evidencia/pruebas.txt`: conteos por módulo.
- `evidencia/sin-el-cambio.txt`: qué pruebas fallan al sacar cada cambio.
- `evidencia/pase-de-base-anterior.txt`: base anterior sembrada y el SQL nuevo dos veces, con los conceptos de antes y de después.
- `evidencia/diagnosticos.txt` y `evidencia/preaviso-en-la-base.txt`: salidas de `psql`.
- Capturas: ninguna, sin cambio visual.

## No cubierto
- El orden de despliegue se razonó con el código y los pactos; no se ensayó con los servicios levantados.
- La ruta pública no se probó a través de Kong en marcha.
- El trigger del preaviso mira el pasaje a `VIGENTE` de una versión existente. Una fila insertada ya vigente (semilla) no pasa por ahí, igual que antes.

## Desvíos del plan
- Los números: `nucleo-financiero` 3.48.0, porque 3.46.0 y 3.47.0 ya están tomados, y R-TAR-29.
- Se sumó H1.S8, en un commit aparte que se puede sacar solo.
- La limpieza de `CU30SimulacionPublicaTest` cambia el código del tarifario usado: cada caso arranca sin una versión anterior con la cual comparar.

## Riesgos residuales
- Un ambiente donde rija otra versión que la 1: la semilla no la completa. La consulta previa lo dice y hay que publicar una versión con lo que falte.
- Si cambia quién paga, sobre qué se calcula o cómo se redondea, se pide preaviso aunque el importe baje.
- El backoffice no se tocó. Su texto de AP-CU34-01 habla solo del plazo, y AP-CU34-08 no tiene texto propio: conviene sumarlos antes de publicar una versión nueva.

## Decisiones y ambigüedades
Para la persona dueña del producto:
1. **Mínimo de días de preaviso.** Ningún documento ni parámetro lo define: la semilla usa 30 en la versión 1, sin una fuente. Se exige más de cero.
2. **Desde cuándo corre el plazo.** Corre desde el aviso de la versión que entra. No se cuenta el de otra versión intermedia.
3. **Un concepto nuevo gratuito** pide preaviso, como todo concepto nuevo.
4. **Los tramos** de una versión futura: el «hasta» no incluye el importe y el «desde» sí; al cargarlos, el «desde» de uno es el «hasta» del anterior.
5. **El método del IVA** no se tocó: lo define Contabilidad.
