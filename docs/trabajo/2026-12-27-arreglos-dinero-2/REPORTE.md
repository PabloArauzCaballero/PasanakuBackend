# Arreglos de dinero 2 · dónde quedó

Detenido por orden del dueño el 2026-12-28, 01:00 UTC. Rama `claude/f1-arreglos-dinero-2-20261227`, desde `290c6a3e5e`, ya junta con la séptima
(`e0a422605a`). **No está lista para entrar a una tanda:** después de juntar con la séptima no se corrieron las pruebas del servidor.

## Hecho

Los ocho puntos de `PLAN.md` están escritos, con sus pruebas, contratos (identidad 2.43.0, nucleo-financiero 3.56.0), pacto (versión 4) y
documentos.

## Pruebas corridas

| Qué | Cuándo | Resultado |
| --- | --- | --- |
| `identidad` y `nucleo-financiero` completos, `comun-web`, `comun-dominio` (3.230) | antes de juntar | verde |
| `portal-socios` completo (197), con tipos | después de juntar | verde |
| `backoffice` completo (2.803), con tipos | después de juntar | 2.794 verdes; los 9 de `entrada-estricta` pasaron al construir el simulado |
| `movil`: cinco archivos de la cuota (95) y `dart analyze` | después de juntar | verde |
| Quitar cada arreglo y ver la prueba en rojo | portal (5), backoffice (2), app (6) | rojo en todos |
| `frenos-repetidos.sql`: ensayo, valor equivocado, corrección y reaplicar el índice | base aparte | bien |

## Falta

1. Con la séptima ya junta: `spotlessApply`/`spotlessCheck`, compilar y probar `identidad` y `nucleo-financiero`; `contractTest` y `testBarrido`.
2. `SesionesEsperaDelCodigoWebTest.java` es nuevo (se separó de `SesionesControllerWebTest.java`, que pasaba las 300 líneas) y no se compiló.
3. Quitar cada arreglo del servidor y ver el rojo:
   - `EnvioDelCodigoDeIngreso.java`: el candado de la persona.
   - `CodigosDeDesafioEnBase.java`: la condición `DEL_MISMO_LADO`.
   - `OperacionAConfirmar.java`: la sesión en la huella.
   - `CierreDeIntento.java`: `detalle.desde`.
   - `ConfirmacionDeCuentaDelNegocio.java` y `LigaduraDeRetiro.java`: la ligadura de `CAMBIO_CUENTA`.
4. `python3 scripts/verificar_*.py` y `bash scripts/regenerar.sh` completo, sin diferencias.
5. `flutter test` completo de `apps/movil`, y una captura de la cuota en duda (`fallo_del_aporte.dart`).
6. `packages/ui/src/fecha/fecha.ts`: `desdeCuando` se prueba desde el portal; falta su prueba en `fecha.spec.ts`.
7. Los e2e de `portal-socios` (`e2e/portal.e2e.ts`, `e2e-test/retiro-con-segundo-factor.e2e.ts`) se adaptaron y no se corrieron.

## Despliegue

Esquema de la séptima → portal de negocios → `identidad` → `nucleo-financiero` → app. `SOCIOS_RETIRO_EXIGIR_LIGADO` queda fijo en `true`;
`SOCIOS_RETIROS_HABILITADOS` sigue apagado. El cambio de cuenta desde el portal todavía no tiene pantalla. La app necesita `aportes` 4.16.0.
