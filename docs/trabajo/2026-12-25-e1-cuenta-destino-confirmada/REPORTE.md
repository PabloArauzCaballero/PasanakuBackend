> **AVANCE: 6 / 6 — 100,0 %.** Para que la persona lo use falta la pantalla (E2).

# Reporte — Registrar o cambiar la cuenta donde cobro pide mi segundo factor

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h17`, desde `dev` · Condición 65
- Peldaño de evidencia: `TESTED`, con el rol real de la base y el validador de producción; quien firma es un doble, y los dos servicios están unidos por su pacto

## Completado
| ID | Qué se logró | Prueba | Resultado |
|---|---|---|---|
| H1.S1.M1 | `identidad` emite la confirmación `CUENTA_DESTINO`, con la huella del pacto y dirigida solo a `entregas`. Sin decir para qué cuenta, no se abre | `CU04StepUpPorPropositoTest`, `LigaduraDeCuentaTest` | PASS |
| H1.S1.M2 | Sin confirmar no se registra ninguna cuenta (AP-CU18-17). Doce confirmaciones que no valen se rechazan (AP-CU18-18) sin guardar nada | `CU18CuentaConfirmadaTest` | PASS |
| H1.S1.M3 | Elegir la principal también se confirma. Si mientras tanto la principal cambió, hay que confirmar de nuevo | `CU18CuentaConfirmadaTest` | PASS |
| H1.S1.M4 | Contrato `entregas` 6.0.0. La app de hoy recibe un 422 que le pide actualizarse, y un pedido sin cuerpo no cae en 415 | `CuentaPorConfirmarWebTest`, `CuentasBancariasControllerWebTest` | PASS |
| H1.S1.M5 | Apagar la confirmación fuera de un perfil de prueba impide arrancar | `GuardiaDeConfirmacionDeCuentaTest` | PASS |
| H1.S1.M6 | Regresión: `entregas` 494 pruebas, `identidad` 1.027, `nucleo-financiero` 1.276 (lee el mismo pacto) y `auditoria` 315, 0 fallas | los cinco corredores | PASS |

Salida: `evidencia/pruebas.txt`.

## A medias
ninguna.

## Pendiente
ninguna microtarea de este plan.

## Seguridad (regla 90.6)
- **Amenaza:** alguien con la sesión de una persona registra su propia cuenta y se queda con el cobro. **Control:** segundo factor ligado a esa cuenta, exigido en el servidor (`CuentaDestinoConfirmada`). Se suma a la titularidad, la verificación y el enfriamiento, que siguen igual.
- **Amenaza:** usar la confirmación de una cuenta para otra, o la de otro acto. **Control:** huella con persona, número, banco, tipo y moneda; propósito y destinatario propios.
- **Amenaza:** averiguar el número a partir de lo que se confirma. **Control:** se resume con la pimienta del servicio; no se devuelve en claro.
- **Riesgo residual:** con la confirmación de «principal» robada y dentro de sus cinco minutos, se podría repetir ese mismo cambio si la principal volviera a ser la de antes. Es la cuenta que la persona confirmó.

## Dinero (regla 91.6)
No mueve plata ni genera asientos: no aplica ninguno de los cinco puntos. Reintentar un registro devuelve la misma cuenta.

## Esquema (regla 97.7)
El `CHECK` de `identidad.desafio_step_up.proposito` admite un valor más. Aplicado dos veces sobre una base con el esquema anterior: rc=0. No hay semillas.

## Entre servicios (regla 98.8)
- Saltos: la app pide a `entregas`, después a `identidad`, y vuelve a `entregas`. Ninguno nuevo entre servicios.
- Orden: base, `identidad` 2.9.0, `entregas` 6.0.0, app. Al revés, nadie puede registrar una cuenta.
- Interruptor: `CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR`, encendido si no se dice nada. TEST va con `false` hasta que entre la rama -h7 de E2: si no, nadie puede cargar desde la app la cuenta donde cobra.
- Quién consume `registrarCuentaDestino`: solo la app (`apps/movil/lib/pantallas/pasanaku/cobro/dominio/cobro_por_api.dart`). La vieja recibe 422 AP-CU18-17, que le pide actualizarse, y no se guarda nada. `designarCuentaPrincipal` no tiene hoy ningún cliente.
- El número de versión de `identidad` (2.9.0) es provisorio: lo fija quien integra.

## No cubierto
- El commit final con la app: E2 recorrió la versión anterior (`b45d09093`, mismo contrato) con su app y los servicios reales, con código correcto, incorrecto, repetido y vencido, cortes y la espera de 24 h. Funcionó.
- Que la espera de 24 h tras recuperar el acceso bloquee este propósito: es de E17, y se prueba al unir su rama.

## Desvíos del plan
- El máximo de cuentas (AP-CU18-06) se avisa al preparar, antes de pedir el código: lo pidió E2.
- Se hizo primero sobre las otras ramas de E1 (-h15) y se rehízo desde `dev` para que entre suelta.
- La prueba web se partió en dos archivos por el límite de líneas.
- Aparte de lo previsto, se cuidó el pedido sin cuerpo de una app anterior: con el contrato nuevo respondía 415 en vez del motivo.

## Decisiones y ambigüedades
- Se creó un propósito nuevo y no se reusó `CAMBIO_CUENTA`: ese no se liga a ninguna cuenta y ningún servicio lo acepta. Acordado con E17.
