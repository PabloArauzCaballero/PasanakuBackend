# Pregunta para Contabilidad (#1139): método y redondeo del IVA

El sistema calcula con lo cargado para cada fecha. Hoy está cargado: **IVA 13 % «por dentro»** (`INCLUIDO_EN_PRECIO`, sobre el
total facturado) e **IT 3 % sobre el neto** (`SOBRE_PRECIO`). Cada impuesto se redondea al centavo con la mitad hacia arriba.

| Caso (con IT 3 % sobre el neto) | IVA «por dentro» (cargado) | IVA «por fuera» |
|---|---|---|
| Un precio de Bs 10,50 que ya incluye los impuestos | IVA 1,37 · IT 0,27 · neto 8,86 | IVA 1,18 · IT 0,27 · neto 9,05 |
| Un neto de Bs 10,00 al que se suman | IVA 1,54 · IT 0,30 · se cobra 11,84 | IVA 1,30 · IT 0,30 · se cobra 11,60 |

Las cifras las comprueba `CifrasDeLaPreguntaDelIvaTest`.

Preguntas:

1. ¿El IVA se calcula «por dentro» o «por fuera»?
2. ¿El IT va sobre el neto (como está cargado) o sobre el total facturado?
3. ¿Se redondea cada impuesto al centavo con la mitad hacia arriba (1,365 → 1,37)?
4. ¿Desde qué fecha rige?

**Recomendación:** confirmar IVA «por dentro» y la mitad hacia arriba, que es lo cargado. Sobre qué base va el IT no tenemos una
fuente en el repositorio: lo tiene que decir el área tributaria.

Las tarifas que hoy se siembran incluyen los impuestos: lo que paga la persona no cambia con la respuesta; cambia cuánto se
declara como impuesto. En una tarifa que los sume aparte sí cambia el total.

## Texto para el dueño (cinco líneas)

> Hoy calculamos el IVA 13 % sobre el total que paga la persona y el IT 3 % sobre lo que queda sin impuestos.
> En una comisión de Bs 10,50 eso es IVA 1,37, IT 0,27 y Bs 8,86 para la empresa.
> Si el IVA fuera «por fuera» sería IVA 1,18 y Bs 9,05 para la empresa; la persona paga lo mismo.
> Pedimos a Contabilidad confirmar el método, la base del IT, el redondeo y desde qué fecha rige.
> Recomendamos dejar lo cargado hasta que respondan.
