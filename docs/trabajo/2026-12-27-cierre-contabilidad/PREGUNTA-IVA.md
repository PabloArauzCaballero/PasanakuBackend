# Pregunta para Contabilidad (#1139): método y redondeo del IVA

El sistema calcula el IVA con el método que esté cargado para cada fecha. Hoy está cargado «por dentro» (`INCLUIDO_EN_PRECIO`),
13 %, redondeando cada impuesto al centavo con la mitad hacia arriba. Necesitamos que lo confirmen.

| Caso | «Por dentro»: 13 % del total facturado | «Por fuera»: 13 % del neto |
|---|---|---|
| Un precio de Bs 10,50 que ya incluye el IVA | IVA Bs 1,37 · neto Bs 9,13 | IVA Bs 1,21 · neto Bs 9,29 |
| Un neto de Bs 10,00 al que se suma el IVA | IVA Bs 1,49 · se cobra Bs 11,49 | IVA Bs 1,30 · se cobra Bs 11,30 |

Preguntas:

1. ¿El IVA de nuestras facturas se calcula «por dentro» o «por fuera»?
2. ¿Se redondea cada impuesto al centavo con la mitad hacia arriba (1,365 → 1,37)?
3. ¿Desde qué fecha rige? Las facturas de comisiones nacidas antes conservan el método que regía ese día.

**Recomendación:** confirmar «por dentro» y la mitad hacia arriba. Es lo que ya está cargado y coincide con la forma habitual de
facturar el IVA en Bolivia; la referencia normativa la tiene que dar el área tributaria.

Con las tarifas que hoy se siembran (todas con el impuesto incluido en el precio) lo que paga la persona no cambia con ninguna
respuesta: cambia cuánto de ese importe se declara como impuesto. En una tarifa que sume el impuesto aparte sí cambiaría el total.
