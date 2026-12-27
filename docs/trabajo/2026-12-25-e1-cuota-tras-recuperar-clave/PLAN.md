# Plan — Quien recuperó su clave puede pagar la cuota de un grupo en el que ya estaba

- Fecha: 2026-12-25 · Servicio: `aportes` · Predecesor: #1060 (`…-h8`) · Con: E17 (`identidad` y `grupos`, rama `…-e17-acceso-personas-20261225-h7`)
- Resultado observable: en las 24 horas después de recuperar la clave, la persona paga su cuota de siempre; la de un grupo al que entró después, no.
- Kill-test: con una evidencia que dice que la clave se recuperó, `aportes` cobra la cuota de un grupo al que se entró después.

## Hallazgos
- #1080 frena por 24 horas todo lo que pide segundo factor tras recuperar la clave. Con #1060, pagar la cuota también lo pide: sin una excepción, esa persona cae en mora.
- Quien tomó la cuenta podría meterla en un grupo propio y pagarse a sí mismo. Por eso la excepción solo vale para grupos anteriores.
- `AP-CU21-17 GRUPO_POSTERIOR_A_LA_CLAVE` ya está reservado.
- Pago automático: en #1060 solo se guarda la preferencia; el cobro está en #1061, apagado.

## Reparto (decisión provisoria de la orquestadora, la informa al usuario)
| Caso | Dónde |
|---|---|
| 1. La cuota de un grupo donde ya estaba se paga, con el código | `aportes`, acá |
| 2. El automático encendido antes sigue cobrando | #1061 |
| 3. En la espera no se enciende ni se suma otro grupo | `identidad`, E17. Acá se rechaza igual, por si la evidencia llegara |
| 4. Apagarlo se puede siempre | `aportes`, acá |

## Alcance
- IN: leer `claveRecuperadaEn` de la evidencia y `participaDesde` de `grupos`, y rechazar lo que corresponde. OUT: firmar la evidencia y publicar la fecha (E17); #1061.
- Ambigüedades: la decisión es provisoria hasta que el usuario la confirme.

## H1 — La cuota de siempre se paga
**CA:** Dada una persona que recuperó su clave hace menos de 24 horas, cuando confirma la cuota de un grupo anterior, entonces se cobra; si entró después, se rechaza sin cobrar. **DoD:** por HTTP con el rol real y la firma verificada. **Estado:** A MEDIAS (falta H1.S1.M6)

### H1.S1 — Los cambios
**CA:** ante la duda, no se cobra. **DoD:** los de abajo. **Estado:** A MEDIAS (falta H1.S1.M6)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Casos 1 y 3 en `aportes` | Antes: 201. Después, en el mismo segundo o sin fecha: AP-CU21-17 y ningún pago. Dato ilegible: AP-CU21-14 | `*CU21CuotaTrasRecuperarLaClave*` | HECHO |
| H1.S1.M2 | Leer `participaDesde` | Se lee; ausente o ilegible queda vacía | `*HechosDeGruposPorHttp*` | HECHO |
| H1.S1.M3 | Caso 4 | Apagar no pide nada | `*CU21PagoAutomaticoDeLaPersona*` | HECHO |
| H1.S1.M4 | Contrato y caso de uso | AP-CU21-17 deja de estar reservado | `verificar_criterios.py` | HECHO |
| H1.S1.M5 | Regresión de `aportes` | 0 fallas | cinco corredores | HECHO |
| H1.S1.M6 | Con `identidad` y `grupos` reales | El recorrido completo | en la rama de E17 | DESCARTADO |
