# Plan — Cada porcentaje sembrado dice su unidad y tiene tope

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: condición 147 (comisión del turno)
- Resultado observable: un PR que siembra 0.3 donde hacía falta 0.003 se frena en CI, con el concepto y la unidad en el mensaje.
- Kill-test: cambiar `valor_recargo` de 2.0 a 200 en `02-politicas.json` y que CI siga en verde.

## Hallazgos
- `COM_ENTREGA` se sembró 0.3 / 0.35 / 0.25 pensando en «0,3 %» (lo dice el comentario del propio seeder). `CalculoDeComision`
  multiplica directo, así que cobraría 30 %, cortado por el máximo de Bs 50. Hoy ningún servicio cotiza ese hecho.
- En la base conviven dos unidades sin que nada lo diga: fracción (`concepto_tarifa`, `regla_tarifa`, `impuesto`,
  `modelo_scoring`) y porcentaje (`politica_mora`, `proveedor_pago`, `estrategia_cobranza`, `proveedor_mensajeria`).

## Alcance
- IN: `scripts/verificar_porcentajes.py`, su paso en CI y una prueba del recargo por mora con la política sembrada.
- OUT: el valor del turno (decide el usuario: 0,30 % parejo o tramos; va como versión nueva), el cálculo, el esquema.
- Ambigüedades: los topes por concepto son propuesta técnica, no tarifas. Solo el 3 % de mora sale de una norma ya aplicada
  (R-GRP-22). Los demás los confirma el dueño de negocio.

## H1 — El control
**CA:** Dado un seeder mínimo con un porcentaje fuera de su rango o sin unidad declarada, cuando corre CI, entonces falla y lo nombra.
**DoD:** autoprueba y corrida real en verde; el kill-test en rojo.
**Estado:** HECHO

### H1.S1 — Script y paso de CI
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unidad, piso y tope por concepto | fuera de rango o sin declarar falla | `python3 scripts/verificar_porcentajes.py --self-test` → todo OK | HECHO |
| H1.S1.M2 | El error conocido del turno no pasa si alguien lo cobra | en cuanto un servicio cotiza el hecho, falla | caso de la autoprueba | HECHO |
| H1.S1.M3 | Paso en CI | el paso corre con cambios en `infra` | `grep verificar_porcentajes .github/workflows/ci.yml` | HECHO |
| H1.S1.M4 | El único porcentaje que se cobra hoy, corrido en el servicio | con la política sembrada, 500 paga 10,00 y 8.000 paga 100,00 | `*CU21RecargoSembrado*` y regresión de `aportes` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un precio cargado por el backoffice no pasa por acá | medio | queda anotado como deuda: el tope también debería vivir en el servicio |
