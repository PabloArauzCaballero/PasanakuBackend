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
| Días para exigir la deuda y años de prescripción (`aportaya.garantia.deuda.dias-para-exigir` y `anios-de-prescripcion`) | Cumplimiento | Sin definir, y sin variable de entorno en el compose |
| Quién cubre la diferencia si el fondo ya gastó un recargo que se devolvió (ALR-13) | Pablo | Pendiente |
| Cuentas contables del fondo (`CUENTA_LOGICA_FONDO_DEL_GRUPO_*`, `CUENTA_LOGICA_CUENTA_POR_COBRAR_AL_MOROSO_*` y `CUENTA_LOGICA_CAJA_CUSTODIA_POR_LIQUIDAR_*`) | Contabilidad (ambigüedad A5 del mapeo) | Supuesto, solo en bolivianos |

## 2. Código que falta

| Qué falta | Por qué importa |
|---|---|
| Adaptador de `SaldoDelFondoEnElMayor` | El saldo del fondo se lee del libro (91.1.5). Sin él no se cierra ni se evalúa nada |
| Adaptador de `CriterioDeResiduo` | Decide a quién van los centavos: nivel de puntualidad y orden del sorteo, que son de otros servicios |
| Crear el fondo de cada grupo | Ningún código crea fondos: solo existen los que cargan las semillas |
| Quien llame a `AporteAlFondoDelModeloA` | Al cobrar una cuota, separar la parte del fondo |
| Quien llame a `CoberturaAutomatica` | Cubrir la cuota de quien no pagó, pasados los días de gracia |
| Quien llame a `RecargoPorMoraAutomatico` | Aplicar y anular el recargo |
| Quien llame a `RecuperacionDeLaDeudaConElFondo` | Devolverle al fondo lo que paga el moroso |
| Quien llame a `SolvenciaPeriodicaDeLosFondos` | Es una tarea periódica sin horario |
| Quien inicie `CierreDelCicloDelFondo` | Hoy nadie escucha en `garantia` que un grupo terminó (`grupos.ciclo_cerrado`). Solo lo vuelve a correr la autorización del reparto de recargos |
| Oyente de `garantia.devolucion_calculada` en `entregas` | **Es la plata de cada persona:** sin oyente, el cierre calcula devoluciones que no llegan a nadie |
| Oyente de `garantia.cobertura_sin_saldo` | El fondo no alcanzó: alguien tiene que saberlo |
| Oyente de `garantia.fondo_en_alerta` | El fondo está bajo el umbral |

## 3. Código que está mal frente a lo decidido

- **El reparto de lo incobrable** (`CierreDelCiclo`). Hoy lo divide entre todos los que aportaron, incluido quien no pagó. Lo decidido (ADR-056 A5) es: primero se compensa con lo
  que el fondo le iba a devolver al propio moroso; el resto, en partes iguales **solo entre los que cumplieron**; el moroso no recibe devolución mientras deba.
- **El cierre no cuadra después de una cobertura** (`CierreDelCicloDelFondo`). Exige que el saldo del libro sea igual al disponible del fondo, pero el asiento de la cobertura deja en
  el fondo la deuda del moroso. Ejecutado por R1: después de cubrir 50, el libro da 60,00 y la billetera del fondo 10,00. Hay que comparar 2.1.03 menos 1.2.02; si no, un fondo que cubrió algo no se
  cierra nunca.
- **`garantia.deuda_abonada` solo asienta.** Lo que paga el moroso tiene que mover también la billetera del fondo, en la misma transacción que el asiento.
- **La devolución del grupo perfecto (CU-29) y el cierre del ciclo** son dos caminos para el mismo fondo. Antes de encender hay que probar que un grupo no puede pasar por los dos.

## 4. Antes de encenderlo en cualquier entorno

Pendiente (T11-2, sin escribir en `dev`): la cobertura automática tiene que aplicar solo sobre expedientes abiertos y tomar el mismo candado del
expediente que la anulación. Hay un cambio guardado en el commit `b64c2471c` y revertido; no se trae hasta que se levante T11-2.

1. Un ciclo completo con un fondo creado por el código, no sembrado: aporte, mora, cobertura, recuperación, cierre y devolución acreditada a cada persona.
2. El saldo del libro, el del fondo y lo devuelto, iguales al centavo.
3. Cada paso repetido dos veces, sin duplicar nada; y con el servicio que escucha apagado y vuelto a encender.
4. Los nuevos oyentes de dinero, dentro de la alarma ALR-11.
5. Borrar `GuardiaDelModeloA` y su lista, en el mismo cambio que agrega la última pieza.
