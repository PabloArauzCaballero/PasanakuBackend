# H2.S1.M1 — Descubrimiento: la cuenta de cobro que ya existe

Fecha: 2026-12-04. Peldaño: `DISCOVERED` (rutas leídas, nada cambiado en este paso).

## Backend (`servicios/entregas`, contrato `entregas.yaml` 2.12.0)

| Pieza | Dónde | Qué hace |
|---|---|---|
| Alta de la cuenta | `aplicacion/CU18RegistrarCuentaDestino.java` (`registrar`) · `POST /cuentas-bancarias` | Cifra, hashea y enmascara el número en el servidor (SEG-007, R-SEG-01); la cuenta queda `PENDIENTE`; la primera es principal. Titular = quien registra (R-SEG-02, `TitularDeLaBilletera` pregunta a identidad). Tope `aportaya.cuentas.maximo-por-usuario: 3`. |
| Pedido de verificación del titular | `CU18RegistrarCuentaDestino.verificar` · `POST …/{id}/verificacion` | Registra el método pedido; la cuenta SIGUE `PENDIENTE` (una autodeclaración nunca verifica, 2.5.0). |
| Verificación por operador | `CU18VerificarPorOperador` · `POST …/{id}/verificacion-operador` | P-25: operador de backoffice, no titular (R-DES-08 también en la base), step-up v2 acto `VERIFICAR_CUENTA_DESTINO`, fila append-only en `verificacion_cuenta_destino`, guarda `bloqueada_hasta = ahora + enfriamiento`. |
| Enfriamiento | `application.yml:71` `aportaya.cuentas.enfriamiento: PT24H` · `dominio/VentanaDeEnfriamiento.java` | **Ya definido**: no hace falta DECISION_REQUIRED. Se guarda al verificar (invariante 8). |
| Disponibilidad | `CU18RegistrarCuentaDestino.disponibilidad` · `GET …/{id}/disponibilidad` | Dice cuánto falta del enfriamiento. |
| Principal | `designarPrincipal` · `POST …/{id}/principal` | Una sola por usuario (R-BIL-17, índice único parcial). |
| Lectura enmascarada | `infraestructura/LecturaDelBeneficiarioRepositorio.miCuenta` | La principal, o la última verificada; solo `numero_enmascarado`. La usa `GET /entregas/mi-cobro?grupoId=` (necesita un grupo). |
| Gateway | `plataforma/gateway/src/main/resources/rutas.yml:97` | `/api/v1/cuentas-bancarias/**` ya rutea a entregas: dos rutas nuevas bajo ese prefijo no tocan el gateway. |

**Lo que falta para D3:** (1) leer la cuenta SIN grupo (el perfil no tiene grupo); (2) validar en TEST sin operador ni
step-up (no hay verificador real, F3.L2.M03). No hay perfil `local` en entregas (`src/main/resources` sin
`application-local.yml`).

## App (`apps/movil`)

| Pieza | Dónde | Qué hace |
|---|---|---|
| Puerto | `lib/pantallas/pasanaku/cobro/dominio/puerto_del_cobro.dart` | `miCobro(grupoId)`, `registrarCuenta`, `disponibilidad`. |
| Adaptador real | `cobro/dominio/cobro_por_api.dart` | Cliente generado de entregas. |
| Doble declarado | `cobro/dominio/cobro_simulado.dart` (`--dart-define=COBRO_SIMULADO`) | Escenarios del cobro. |
| Formulario | `cobro/formulario_de_cuenta.dart` + `campos_de_cuenta.dart` | Alta con errores mapeados por campo (AP-CU18-01/03/04/05). |
| Sección del cobro | `cobro/seccion_de_cuenta.dart` | Sin cuenta o rechazada: formulario. Con cuenta: `CuentaEnmascarada` + estado/disponibilidad. **«Cobrar mi turno» ya no la vuelve a pedir si la lectura trae una cuenta.** |
| Átomo | `packages/diseno_flutter/lib/atomos/cuenta_enmascarada.dart` | Muestra el enmascarado. |
| Retiro | `lib/pantallas/billetera/pantalla_retirar.dart` | Usa `destino_de_retiro` de nucleo-financiero (instrumento de fondeo, otro modelo): no es la cuenta de cobro de entregas y queda fuera de este trabajo. |
| Perfil | `lib/pantallas/identidad/pantalla_perfil.dart` (CORR-B) | Sin entrada de cuenta de cobro. |
