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
| Adaptador de `NivelDelParticipante` | El porcentaje del aporte al fondo depende del nivel de puntualidad y `transparencia` no expone esa consulta. Sin él no se calcula ningún aporte |
| Grupos ya iniciados al encender | No reciben fondo: solo nace para grupos cuyo primer periodo no venció |
| Recargos por repartir en el fondo | **no hay reparto de recargos cuando quedan deudas vivas:** el cierre se frena, se reintenta cada hora y lo muestra ALR-86. El reparto pide sus dos firmas y sale por CU-29, que no reparte si queda deuda viva: **decisión del dueño** sobre quién reparte en ese caso (recomendado: que el cierre nuevo incluya los recargos ya firmados, según lo pagado) |
| Pantalla para devolver partidas a aclarar | La operación existe (`/garantia/partidas-a-aclarar`, dos personas); el backoffice no tiene pantalla. Una partida sin quién la pagó (hecho anterior al campo `participanteId`) no se puede devolver desde ahí |
| Reversa de una cobertura, de una recuperación, de un cierre y de una partida ya devuelta | Solo existe la anulación del recargo. La reversa de un cobro cuya partida ya se devolvió deshace el resto y la anota en ALR-86; **decisión del dueño** sobre quién cubre lo que salió dos veces (recomendado: registrarlo como deuda de esa persona con ese fondo, con descargo) |
| `GET /grupos/{grupoId}/destinatarios-de-avisos` | **grupos no expone los destinatarios de los avisos del fondo:** `notificaciones` ya escucha, pero no tiene a quién preguntarle |

## 3. Configuración que el servicio exige encendido

`MODELO_A_CUENTA_DEL_FONDO_BOB` (id de la cuenta del plan), `GARANTIA_DEUDA_DIAS_PARA_EXIGIR` y `GARANTIA_DEUDA_ANIOS_DE_PRESCRIPCION`.
Ninguna tiene valor por omisión. En `nucleo-financiero`, las cuentas lógicas del fondo (`CUENTA_LOGICA_FONDO_DEL_GRUPO_*` y las otras).

## 4. Antes de encenderlo en cualquier entorno

1. Un ciclo completo con un fondo creado por el código, no sembrado: aporte, mora, cobertura, recuperación, cierre y devolución acreditada a cada persona.
2. El saldo del libro, el del fondo y lo devuelto, iguales al centavo.
3. Cada paso repetido dos veces, sin duplicar nada; y con el servicio que escucha apagado y vuelto a encender.
4. Los nuevos oyentes de dinero, dentro de la alarma ALR-11.
5. Borrar `GuardiaDelModeloA` y su lista, en el mismo cambio que agrega la última pieza.

Además, resueltos estos tres puntos, que dependen de decisiones del dueño y hoy no están resueltos:

- **El sobrante devuelto y reversado no frena el cierre.** La plata salió del pozo del grupo, no de la billetera del fondo, así que
  el cuadre del fondo no lo ve: solo queda la marca y la alarma ALR-86 (leído en el código, sin prueba).
- **La marca `PARTIDA_DEVUELTA_REVERSADA` no tiene salida.** Nadie puede darla por resuelta. Con una reposición deja el fondo
  frenado por cuadre; con un aporte, que solo llega a un fondo ya cerrado, no frena nada y queda solo en la alarma.
- **La devolución a mano por CU-29 no compara con el libro.** Puede devolver un fondo que el cierre automático frenaría
  (leído en el código, sin prueba).
