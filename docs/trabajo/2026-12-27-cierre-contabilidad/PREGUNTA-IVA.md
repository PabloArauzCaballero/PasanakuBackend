# Pregunta para Contabilidad (#1139): método y redondeo del IVA

> **2026-12-30 — decisión del dueño, PROVISORIA y solo para pruebas:** la semilla carga el IVA «por dentro» (10,50 → IVA 1,37 ·
> IT 0,27 · neto 8,86), con la fecha de cada factura. Contabilidad todavía tiene que confirmar. Lo de abajo describe la
> situación anterior. Una base ya sembrada no cambia sola: se corre `docs/operacion/cambiar-un-impuesto.sql`.

**Hoy rige la cuenta de siempre** (la misma que en `dev`): cada impuesto por separado sobre la comisión, con redondeo
bancario; si el precio ya lo incluye se saca con `alícuota / (1 + alícuota)` y si no, se suma. El `tipo_calculo` cargado
(IVA `INCLUIDO_EN_PRECIO`, IT `SOBRE_PRECIO`) **no se usa** todavía.

Está disponible, **sin encender**, otra cuenta que sí usa `tipo_calculo`, con la mitad hacia arriba. Se enciende desde una
fecha futura con `docs/operacion/cambiar-un-impuesto.md`.

| Caso | Hoy | «Por dentro» (IT sobre el neto) | «Por fuera» (IT sobre el neto) |
|---|---|---|---|
| Un precio de Bs 10,50 que ya incluye los impuestos | IVA 1,21 · IT 0,31 · se cobra 10,50 | IVA 1,37 · IT 0,27 · neto 8,86 | IVA 1,18 · IT 0,27 · neto 9,05 |
| Un neto de Bs 10,00 al que se suman | IVA 1,30 · IT 0,30 · se cobra 11,60 | IVA 1,54 · IT 0,30 · se cobra 11,84 | IVA 1,30 · IT 0,30 · se cobra 11,60 |

Las cifras las comprueban `CifrasDeLaPreguntaDelIvaTest` y `CU30ImpuestosDeLaSemillaTest` (con la semilla).

Preguntas:

1. ¿El IVA se calcula «por dentro» o «por fuera»?
2. ¿El IT va sobre el neto (como está cargado) o sobre el total facturado?
3. ¿Se redondea cada impuesto al centavo con la mitad hacia arriba (1,365 → 1,37)?
4. ¿Desde qué fecha rige?

**Recomendación:** no encender nada hasta que respondan. La cuenta de hoy se mantiene sola. Sobre qué base va el IT no
tenemos una fuente en el repositorio: lo tiene que decir el área tributaria.

Las tarifas que hoy se siembran incluyen los impuestos: lo que paga la persona no cambia con la respuesta; cambia cuánto se
declara como impuesto. En una tarifa que los sume aparte sí cambia el total.

## Texto para el dueño (cinco líneas)

> Hoy, de una comisión de Bs 10,50 declaramos IVA 1,21 e IT 0,31, y eso no cambia con este despliegue.
> Si el IVA fuera «por dentro» sería IVA 1,37 e IT 0,27, y Bs 8,86 para la empresa.
> Si fuera «por fuera» sería IVA 1,18 e IT 0,27, y Bs 9,05; en los tres casos la persona paga lo mismo.
> Pedimos a Contabilidad confirmar el método, la base del IT, el redondeo y desde qué fecha rige.
> La cuenta nueva queda lista y apagada hasta que respondan.
