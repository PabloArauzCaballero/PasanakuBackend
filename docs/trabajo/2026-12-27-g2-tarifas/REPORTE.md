# Reporte — Tarifas: nombres del catálogo, tarifa explícita, simulación pública y controles

> **AVANCE: 38 / 38 — 100 %.**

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
| H1.S9.M1 a M5 | Lo que entra es lo que se avisó: se guarda al avisar y se compara al entrar; lo publicado no se edita; el servicio y la base usan la misma función y el mismo redondeo | `*CU34LoAvisadoTest`, `*CU34MismaCuentaTest` | 0 fallas · antes y después en `evidencia/preaviso-en-la-base.txt` |
| H1.S9.M6 | La consulta previa lista recarga, retiro y compra y pide confirmar lo que no es gratuito; otra cuenta las filas que el esquema nuevo no admite | `psql -f despliegue/diagnosticos/tarifario_antes_del_esquema.sql` | SEGUIR y PARAR · `evidencia/diagnosticos.txt` |
| H1.S9.M7 | Textos del backoffice, ejemplo del simulado e instructivo | `ng test`, `vitest run` | 0 fallas · `evidencia/pruebas.txt` |
| H1.S10.M1 a M4 | El plazo de un aviso empieza cuando se da y no se acorta; editar, avisar y poner en vigencia toman la misma fila; código, versión y fecha de cierre no se mueven | `*CU34ElAvisoNoSeAcortaTest`, `*CU34ReglasDeLaBaseTest` | 0 fallas · `evidencia/pruebas.txt`, `evidencia/sin-el-cambio.txt` |
| H1.S10.M5 | La consulta previa frena solo por la versión que rige y su código incluye redondeo e impuestos; el instructivo es un archivo que se ensaya | `psql -f docs/operacion/corregir-tarifario-en-preaviso.sql` | corrido entero · `evidencia/instructivo-de-preaviso.txt` |
| H1.S10.M6 | Pruebas del impuesto simulado, del redondeo entre bordes y de los precios avisados | `*CU30SimulacionPublicaTest`, `*CU34MismaCuentaTest` | 0 fallas |
| H1.S11.M1 a M3 | Publicar, poner en vigencia y corregir a la vez se esperan sin trabarse; el cierre no va para atrás y el código de un hecho publicado queda fijo | `*CU34ALaVezTest`, `*CU34ReglasDeLaBaseTest` | 0 fallas · `evidencia/pruebas.txt` |
| H1.S11.M4 | El instructivo solo guarda con `confirmar=si`, y el archivo de cambios no puede guardar a medias | `psql -f docs/operacion/corregir-tarifario-en-preaviso.sql` | corrido con cada caso · `evidencia/instructivo-de-preaviso.txt` |
| H1.S12.M1 a M3 | Dos relevos seguidos dejan sus cierres en orden; el cierre no va al futuro, con un minuto de margen entre réplicas; el instructivo dice cómo empezar una edición a mano | `*CU34ALaVezTest`, `*CU34ReglasDeLaBaseTest` | 0 fallas · `evidencia/pruebas.txt` |
| H1.S7.M1 | Regresión de los módulos tocados | Gradle por partes, `verificar_*.py`, `test_controles_en_rojo.py` | `evidencia/pruebas.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| #1139 | Fuera del alcance | Decisión de Contabilidad |

## Orden de despliegue
1. Las tres consultas de `despliegue/diagnosticos/` (`tarifario_antes_del_esquema.sql`, `porcentajes_fuera_de_rango.sql` y `tarifario_vigente_incompleto.sql`), con el rol dueño. Las tres tienen que decir SEGUIR.
   - La de tarifas dice PARAR por `COMPRA_A_ALIADO` hasta sembrar: se corre de nuevo después del paso 2.
   - También dice PARAR si la recarga, el retiro o la compra tienen una tarifa que no es gratuita: desde esta versión esa tarifa se cobra. Una persona mira los valores y los confirma con `-v confirmado=<código>`.
2. Esquema y semilla, con el rol dueño: la semilla completa la versión 1 del tarifario y es la única que puede.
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
| Redondeo | El de la política del concepto. La comparación de precios usa ese mismo redondeo |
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
- Un incremento de punta a punta desde el backoffice: publicar copia los precios de la versión anterior y todavía no hay pantalla ni ruta para cargar otros.

## Desvíos del plan
- Los números: `nucleo-financiero` 3.48.0, porque 3.46.0 y 3.47.0 ya están tomados, y R-TAR-29.
- Se sumó H1.S8, en un commit aparte que se puede sacar solo.
- La limpieza de `CU30SimulacionPublicaTest` cambia el código del tarifario usado: cada caso arranca sin una versión anterior con la cual comparar.

## Riesgos residuales
- Un ambiente donde rija otra versión que la 1: la semilla no la completa. La consulta previa lo dice y hay que publicar una versión con lo que falte.
- Si cambia la moneda, quién paga o sobre qué se calcula, se pide preaviso aunque el importe baje. Donde el precio varía con el importe, también si el redondeo nuevo puede dar un centavo más.
- Una versión avisada con preaviso antes de este esquema no tiene guardado qué se avisó: si sube, se avisa otra vez. La consulta previa las lista.
- Si dos personas corrigen a mano el mismo concepto de la misma versión en el mismo momento, la base puede rechazar a una para no trabarse: no queda nada a medias y se repite. No pasa si la edición empieza tomando la versión, como dice el instructivo.
- Para cargar o corregir los precios de una versión se sigue `docs/operacion/corregir-tarifario-en-preaviso.md`, con el rol dueño.

## Decisiones y ambigüedades
Para la persona dueña del producto:
1. **Mínimo de días de preaviso.** Ningún documento ni parámetro lo define: la semilla usa 30 en la versión 1, sin una fuente. Se exige más de cero.
2. **Desde cuándo corre el plazo.** Corre desde el aviso de la versión que entra. No se cuenta el de otra versión intermedia.
3. **Un concepto nuevo gratuito** no cuenta como suba. Si se publica como `NUEVO_CONCEPTO` lleva igual su preaviso, por el tipo elegido.
4. **Los tramos** de una versión futura: el «hasta» no incluye el importe y el «desde» sí; al cargarlos, el «desde» de uno es el «hasta» del anterior.
5. **El método del IVA** no se tocó: lo define Contabilidad.
6. **La carga de precios desde el backoffice** (CU-34, paso 1) no existe todavía. Hace falta decidir si se hace, y con qué aprobación.
7. **La comisión de entrega (`COM_ENTREGA`)**, abajo.

### `COM_ENTREGA`: cómo se corregiría
La semilla guarda 0.3, 0.35 y 0.25, y en esa columna 0.3 es 30 %. La descripción de la semilla dice 0,3 %, que es 0.0030. No se cambió nada: el valor lo decide la persona dueña del producto. Hoy ningún servicio cotiza ese concepto por `cotizarComision`.

Con sus tramos, el piso de Bs 10 y el techo de Bs 50 que ya tiene, darían:

| Bolsa (Bs) | Como está | Con 0.0035, 0.0030 y 0.0025 |
|---|---|---|
| 100 | 35,00 | 10,00 |
| 1.000 | 50,00 | 10,00 |
| 6.000 | 50,00 | 18,00 |
| 12.000 | 50,00 | 30,00 |
| 30.000 | 50,00 | 50,00 |

Si se confirma 0,3 %:
1. No se edita la versión 1 ni se cambia su semilla en una base que ya la tiene: rige, y los grupos creados con ella la tienen congelada (R-TAR-02, R-TAR-07).
2. Se publica la versión 2 como `REDUCCION`, con su acta, y se cargan 0.0030 en el concepto y 0.0035, 0.0030 y 0.0025 en los tramos, con el instructivo de arriba. No sube para ningún importe, así que entra sin preaviso. En la misma versión conviene que el «hasta» de cada tramo sea el «desde» del que sigue.
3. Los grupos nuevos congelan la versión 2. Los que ya existen siguen con la 1: su `snapshot_conceptos` y su `hash_snapshot` no se tocan, porque son la prueba de lo que se pactó.
4. Para una base nueva, la semilla se corrige en el mismo cambio que publica la versión 2, y se saca el aviso conocido de `verificar_porcentajes.py`.

Lo que decide la persona dueña del producto: el valor, y qué pasa con los grupos que ya tienen la versión 1. Se puede dejarlos como están, cobrarles la menor de las dos (pide un cambio en el servicio, que guarde las dos referencias) o devolver la diferencia con CU-33 en cada entrega.
