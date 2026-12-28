# Arreglos de dinero 2 · plan

Base: `290c6a3e5e`, junto con la séptima tanda (`e0a422605a`). Rama: `claude/f1-arreglos-dinero-2-20261227`. Va en la octava tanda.

| N.º | Qué hace | Dónde | Prueba |
| --- | --- | --- | --- |
| 1 | El código del retiro de un negocio dice cuenta, destino, monto, moneda y clave, y el servidor lo exige en todos los entornos. El cambio de la cuenta del negocio, igual | `portal-socios`, `nucleo-financiero`, `identidad`, compose | `codigo-del-retiro.spec.ts`, `CU149CambioDeCuentaConfirmadoTest`, `CU12ConfirmacionCruzadaTest` |
| 2 | Pedir el código de ingreso va de a uno por persona, entre réplicas también | `identidad` | `EnvioDelCodigoALaVezRepositorioTest` |
| 3 | El minuto entre correos se cuenta aparte para entrar y para confirmar; los topes del día no cambian | `identidad` | `CupoDeCorreosRepositorioTest`, `DesafioPorCorreoTest` |
| 4 | El código por correo vale en la sesión que lo pidió | `identidad`, `comun-web`, `comun-dominio` | `CodigoPorSesionRepositorioTest` |
| 5 | Si falta esperar para otro código, el ingreso dice desde cuándo (`AP-CU04-15`, `detalle.desde`) | `identidad`, `backoffice`, `portal-socios` | `CU194SesionDeEnrolamientoTest`, `SesionesControllerWebTest`, `errores.spec.ts` |
| 6 | Qué hacer si `aplicar.sql` encuentra frenos repetidos | `docs/operacion` | corrida en una base aparte |
| 7 | Sin respuesta al pagar la cuota, la app deja comprobar ese mismo pago | `movil` | `cuota_en_duda_test.dart` |
| 8 | Una factura de compra anulada no sale en «Al día» | `backoffice` | `tablas-de-compras.spec.ts` |

No cambia qué operaciones piden código: pagar la cuota con saldo y comprar entre personas siguen sin pedirlo. Los retiros de negocios
siguen apagados.
