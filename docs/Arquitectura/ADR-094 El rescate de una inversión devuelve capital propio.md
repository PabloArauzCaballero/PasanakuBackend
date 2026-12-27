---
tags:
  - arquitectura
  - adr
  - contabilidad
  - inversiones
titulo: "ADR-094 — El rescate de una inversión devuelve capital propio; el rendimiento espera a que conste recibido"
estado: propuesta
fecha: 2026-12-25
---

# ADR-094 — El rescate de una inversión devuelve capital propio

> El usuario decidió (2026-12-25) que las inversiones no se abren a la gente hasta resolver el rescate. La contención de
> abajo ya está escrita. Lo contable son **opciones para Contabilidad**: nada de eso está implementado.

## Contexto

La plata invertida por todas las personas está en una sola cuenta de custodia por moneda. El rescate se comparaba contra ese
total. Quien rescataba con ganancia cobraba 1005,63 habiendo puesto 1000, y los 5,63 salían del capital de otra persona: la
siguiente ya no podía cobrar sus 1000. Se reprodujo con dos personas y el rol real del servicio.

No existe ningún movimiento que diga «el aliado entregó este rendimiento». El libro no puede distinguir una ganancia
recibida de plata ajena.

## Decisión (contención, implementada)

1. **Cada rescate dice de qué orden sale** y no puede superar lo que queda del capital de esa orden. Lo garantiza la base
   (`R-BIL-39`), con candado por orden: dos rescates simultáneos no la cruzan. Cuenta también los
   reversos: una inversión ya rescatada no se reversa (`AP-CU14-07`) y un rescate reversado devuelve su capital a la orden.
2. **Capital y rendimiento son dos instrucciones.** El capital vuelve en el momento. El rendimiento queda pendiente, con
   su importe a la vista de la persona, en el reporte fiscal y en un medidor. No se inventa ni se adelanta.
3. **Invertir viene apagado** en todos los ambientes (`INVERSIONES_ORDENES_HABILITADAS`, en falso). Los rescates siguen.

## Motivo

La garantía vive en la base porque es el último lugar donde todavía vale (regla 91.2): un reintento, un script o un servicio
atrasado no la saltean. El tope es por orden y no por persona: si comparara el total de la persona, un rescate parcial con
ganancia se pagaría con el capital que ella misma dejó invertido y el último rescate no alcanzaría.

## Alternativas descartadas

- **Poner la ganancia de nuestra plata.** Es un crédito de la empresa a la persona que nadie autorizó ni tiene cuenta.
- **Frenar el rescate entero hasta que llegue la ganancia.** Retiene el capital de la persona sin necesidad.
- **Una billetera de custodia por persona.** Resuelve lo mismo con más cuentas y obliga a migrar las posiciones abiertas.

## Lo que tiene que decidir Contabilidad

### 1. La cuenta que falta

El plan no tiene una cuenta para la plata de las personas que está en manos del aliado. Por eso invertir y rescatar no
generan asiento.

Mientras tanto, y sin cambiar la decisión de arriba: una inversión nueva se rechaza también en el libro (`AP-CU24-02`), y un
rescate se paga igual pero el control de CU-192 lo informa como movimiento sin asiento. Cuando la billetera de custodia de
inversión declare su cuenta, los dos nacen con su asiento sin tocar el código, y los anteriores se agregan con
`docs/operacion/control-previo-del-libro-agregar.sql`. **Pregunta abierta para el usuario:** si los rescates siguen así hasta que
exista la cuenta, o se frenan (`INVERSIONES_RESCATES_HABILITADOS`).

| Opción | Qué implica |
| --- | --- |
| A. Pasivo separado: «fondos de usuarios invertidos» | La plata sigue siendo de la persona; se reclasifica desde el pasivo de billeteras. Falta decidir el activo de enfrente si el efectivo sale hacia el aliado |
| B. Cuentas de orden, fuera de balance | Vale si el contrato dice que la inversión es de la persona y nosotros solo tramitamos. Depende del contrato con el aliado |
| C. Seguir sin asiento | No recomendada: la custodia no se puede conciliar contra el mayor |

Recomendación técnica: **A**, sujeta al contrato con el aliado, que hoy no existe.

### 2. Cuándo se reconoce el rendimiento de la persona

| Opción | Qué implica |
| --- | --- |
| A. Cuando el aliado lo entrega y se concilia con el banco | Nada se promete antes de estar cobrado (regla 91.3). La persona espera |
| B. Cuando el aliado confirma la liquidación | Más rápido, pero deja una cuenta por cobrar al aliado y su riesgo es nuestro |
| C. Por devengo diario | Muestra ganancias que todavía no existen |

Recomendación técnica: **A**. Es la que hoy se cumple de hecho.

### 3. Lo que depende de las anteriores

- **Cómo entra lo recibido.** Un movimiento nuevo hacia la custodia, por orden, con la referencia del aliado e idempotente.
  Recién ahí el tope pasa a ser capital **más** rendimiento recibido y se pagan los pendientes.
- **Pérdidas.** Si vuelve menos que el capital, la diferencia queda hoy en la custodia y nadie la da de baja. Falta el asiento.
- **Interés, impuesto y comisión.** El comprobante ya los separa. Falta a qué cuentas van y quién retiene (DR-INV-03 y 04).
- **Dólares.** La custodia es por moneda y el plan solo tiene cuentas en bolivianos para esto.

## Consecuencias

- Un rescate con ganancia **no termina** hasta que se resuelva el punto 3: queda «por acreditar» con el capital ya pagado.
- El libro rechaza un rescate sin orden. Un `inversiones` anterior a este cambio no acredita nada hasta actualizarse: la
  instrucción queda pendiente y se reintenta.
- Corregir algo ya acreditado de más se hace con contra-asiento, nunca editando.

## Cómo se verifica

- `CU12RescateDeOtroTest`: dos personas, por HTTP y con el rol real del servicio; ninguna cobra lo de la otra.
- `CU12RescateTest`: rechazos de la base y dos rescates a la vez sobre la misma orden.
- `CU14ReversoDeInversionTest`: reversar y rescatar, en los dos órdenes y a la vez, paga una sola vez.
- `CU125CapitalPropioTest`: parciales con ganancia, pérdida, y que el reintento no toque el rendimiento pendiente.
- `CU121ApagadoTest`: con el interruptor apagado no hay inversiones nuevas y los rescates siguen.

## Ver también

[[CU-125 Liquidar el rescate y acreditar al titular]] · [[CU-121 Aceptar las condiciones y ordenar una inversión]] · [[CU-24 Registrar el asiento contable de una operación]] · [[_Arquitectura]]
