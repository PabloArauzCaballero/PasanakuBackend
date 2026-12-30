# Qué falta para encender el modelo A («Tu garantía vuelve»)

El modelo A es el fondo de garantía del grupo: cada persona aporta un poco más, el fondo cubre a quien no paga y al terminar se devuelve
([ADR-056](<../Arquitectura/ADR-056 Tu garantía vuelve y la puntualidad vale plata.md>)). Está **apagado** (`MODELO_A_HABILITADO=false`) y espera la opinión de Cumplimiento
(decisión T11-2 de Pablo). Las reglas están escritas; lo que sigue es lo que falta. Es la única lista: si aparece algo más, va acá.

Mientras falte algo de la sección 2, `garantia` **no arranca** con el modelo encendido, en ningún entorno (`GuardiaDelModeloA`). `ModeloACompletoContratoTest` compara esa lista
con el código.

## 1. Decisiones

| Qué | Quién | Estado |
|---|---|---|
| Opinión sobre el fondo segregado y la captación (L-01), la cobertura y la subrogación (L-02) y el recargo (L-03) | Cumplimiento y asesor legal | Pendiente |
| Valores de `APORTE_FONDO_GRUPO`, `DIAS_DE_GRACIA`, `TASA_DE_RECARGO`, `TOPE_DEL_RECARGO`, `UMBRAL_DE_SOLVENCIA_DEL_FONDO` y `UMBRAL_DE_DISOLUCION_POR_MORA` | Pablo y Cumplimiento, en el backoffice | Sin cargar: el catálogo trae los códigos sin valores |
| Días para exigir la deuda y años de prescripción (`aportaya.garantia.deuda.dias-para-exigir` y `anios-de-prescripcion`) | Cumplimiento | Sin definir: las variables `GARANTIA_DEUDA_*` existen y están vacías |
| Id de la cuenta del plan en la que vive cada fondo (`MODELO_A_CUENTA_DEL_FONDO_BOB`) | Contabilidad | Sin definir |
| Quién absorbe lo incobrable cuando supera lo que pusieron quienes cumplieron (hoy el cierre se frena) | Pablo | Pendiente |
| Quién cubre la diferencia si el fondo ya gastó un recargo que se devolvió (ALR-13) | Pablo | Pendiente |
| Cuentas contables del fondo (`CUENTA_LOGICA_FONDO_DEL_GRUPO_*`, `CUENTA_LOGICA_CUENTA_POR_COBRAR_AL_MOROSO_*` y `CUENTA_LOGICA_CAJA_CUSTODIA_POR_LIQUIDAR_*`) | Contabilidad (ambigüedad A5 del mapeo) | Supuesto, solo en bolivianos |

## 2. Código que falta

| Qué falta | Por qué importa |
|---|---|
| Adaptador de `CriterioDeResiduo` | Decide a quién van los centavos: nivel de puntualidad (`transparencia`) y orden del sorteo (`grupos`). Sin él no se cierra ningún fondo |
| Quien llame a `AporteAlFondoDelModeloA` | **aportes no cobra el aporte al fondo:** nadie crea la obligación `APORTE_FONDO_GARANTIA`, ni `garantia` anota el `APORTE_PERIODICO` cuando se cobra |
| La cuota cubierta, en `aportes` | **aportes no marca la cuota cubierta** (`monto_cubierto_garantia`): quien no pagó puede pagarla después de que el fondo ya la cubrió |
| Quien llame a `RecargoPorMoraAutomatico` | `aportes` ya cobra un recargo por mora que entra al fondo (D34); llamar además a esta regla cobraría dos. Falta decidir cuál queda |
| Quien llame a `RecuperacionDeLaDeudaConElFondo` | **aportes no cobra la reposicion del moroso:** nadie crea la obligación `REPOSICION_COBERTURA` ni avisa que se pagó |
| Borrar `CierreDelCicloDelFondo` y su `garantia.devolucion_calculada` | Lo reemplaza `CierreDelFondoDelModeloA`; el viejo reparte mal y no cuadra |
| Recargos por repartir en el fondo | El cierre automático se frena: el reparto pide dos firmas y falta engancharlo antes |
| Reversa de una cobertura, de una recuperación y de un cierre | Solo existe la anulación del recargo |
| Oyente de `garantia.cobertura_sin_saldo` | El fondo no alcanzó: alguien tiene que saberlo |
| Oyente de `garantia.fondo_en_alerta` | El fondo está bajo el umbral |

## 3. Configuración que el servicio exige encendido

`MODELO_A_CUENTA_DEL_FONDO_BOB` (id de la cuenta del plan), `GARANTIA_DEUDA_DIAS_PARA_EXIGIR` y `GARANTIA_DEUDA_ANIOS_DE_PRESCRIPCION`.
Ninguna tiene valor por omisión. En `nucleo-financiero`, las cuentas lógicas del fondo (`CUENTA_LOGICA_FONDO_DEL_GRUPO_*` y las otras).

## 4. Antes de encenderlo en cualquier entorno

1. Un ciclo completo con un fondo creado por el código, no sembrado: aporte, mora, cobertura, recuperación, cierre y devolución acreditada a cada persona.
2. El saldo del libro, el del fondo y lo devuelto, iguales al centavo.
3. Cada paso repetido dos veces, sin duplicar nada; y con el servicio que escucha apagado y vuelto a encender.
4. Los nuevos oyentes de dinero, dentro de la alarma ALR-11.
5. Borrar `GuardiaDelModeloA` y su lista, en el mismo cambio que agrega la última pieza.
