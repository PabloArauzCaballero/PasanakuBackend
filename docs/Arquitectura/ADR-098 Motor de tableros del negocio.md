---
tags:
  - arquitectura
  - adr
titulo: "ADR-098 — Motor de tableros del negocio"
estado: propuesta
fecha: 2026-12-25
---

# ADR-098 — Motor de tableros del negocio

## Contexto

CU-98 ya publica 35 indicadores: nueve servicios calculan los suyos, los mandan por outbox y `auditoria` los guarda.
Faltan la evolución visible, el motivo de «sin dato», el valor en vivo, la separación por área, un armador, metas,
avisos y descarga. El inventario y sus fallas están en `docs/trabajo/2026-12-25-e16-motor-tableros/INVENTARIO.md`.

## Decisión

1. **Se amplía `auditoria`. No hay servicio nuevo.** Los datos, el dueño y la cadencia son los de CU-98. Ninguna de las
   razones de la regla 98.7 para separar un servicio se cumple.
2. **Cada servicio calcula sobre sus datos y publica el resultado.** Ningún tablero lee la base de otro ni llama a otro
   servicio al abrirse. Los totales de dinero los calcula solo `nucleo-financiero`, desde el mayor.
3. **Catálogo cerrado y versionado.** Un tablero guarda códigos de indicador, tipo de gráfico, período y desglose,
   elegidos de listas del servidor. No hay SQL, fórmulas ni texto que llegue a una consulta. Si cambia el sentido, sube
   la versión: no se compara una versión con otra y el corte se marca en el gráfico.
4. **Una foto por período cerrado.** El trabajo diario publica los últimos 7 días, no solo ayer: un día perdido vuelve
   solo si la cifra se puede reconstruir. Si no se puede, queda el hueco con su motivo.
5. **Las correcciones se agregan, no pisan.** Un valor que cambió entra como corrección con su fecha y el anterior queda.
6. **Valor en vivo, solo cantidades.** El período en curso va en otra tabla, que sí se actualiza, marcado «en curso» y
   con su hora. Son cantidades de toda la plataforma en temas no sensibles. Los importes salen con el día cerrado.
7. **«Sin dato» viaja con su motivo**, por un tema nuevo. El tema actual no cambia y sus consumidores siguen igual.
8. **La moneda es parte de la identidad del valor.** Una cifra por moneda; nunca se suman ni se convierten. Un total al
   que le falta una parte no se publica.
9. **Gráficos propios en `packages/ui`, en SVG.** Son cuatro formas (línea, barras, cifra y tabla). Una librería suma
   peso y superficie, y la tabla equivalente, el teclado y los dos temas habría que hacerlos igual.
10. **El PDF usa lo que defina E15** para el extracto. Hasta entonces hay CSV.

## Permisos

- El área se resuelve en el servidor, por indicador y en cada lectura: tablero propio, compartido, serie, desglose,
  descarga, reporte y aviso pasan por la misma comprobación.
- Compartir un tablero comparte su armado, no sus datos. Quien no puede ver un indicador recibe esa tarjeta como «sin
  permiso», sin valor.
- **Quien pierde un cargo deja de recibir datos en el momento**, también en lo que ya tenía guardado: los tableros y los
  avisos no guardan permisos, los preguntan cada vez.
- Los permisos los crea E13. `AUDITORIA_LEER` deja de abrir todas las áreas cuando los nuevos estén en `dev`.

## Privacidad: que no se pueda deducir

**Qué cuenta el mínimo.** Cuenta **personas distintas**, no operaciones: una persona con cinco retiros es un caso. Cada
indicador declara en el catálogo qué cuenta: personas, comercios, grupos, o «ninguno» si no hay nadie detrás (pedidos
al servidor, días cerrados). Hoy varios cuentan operaciones: cambiarlos sube su versión.

**Dónde se decide.** Una sola vez, en `auditoria`, al guardar el valor. La fila queda marcada como visible u oculta, y
pantalla, serie, descarga, reporte y aviso leen esa marca. Ninguna salida decide por su cuenta.

| Cómo se podría deducir | Defensa |
|---|---|
| Total menos los desgloses visibles | Si se oculta una sola parte, se oculta también la siguiente más chica, hasta que lo oculto sume el mínimo |
| Mes menos los días visibles | La misma regla en el tiempo: días contra su mes y meses contra su año. Si el mes ya se publicó y un día queda oculto, se ocultan días suficientes de ese mes |
| Una foto en vivo menos la anterior | En vivo no hay importes ni temas sensibles |
| Dos filtros parecidos | No hay filtros libres ni combinados: un corte por vez, de una lista cerrada, ya calculado y con partes que no se superponen |
| La moneda | Es un desglose como cualquier otro: en dólares puede haber una sola persona. «Las cantidades totales se muestran siempre» no vale por moneda |
| Un aviso que se va probando | No se admite umbral sobre un valor oculto o sin permiso, y no se avisa por un valor que quedó oculto. El permiso se vuelve a mirar al enviar. El correo no lleva la cifra |
| El valor viejo contra el corregido | Se muestra que hubo corrección y su fecha. El valor viejo lo ve solo Auditoría |
| La meta, el color o el orden | Con el valor oculto no salen cantidad de casos, variación, cumplimiento de meta ni color. Las tarjetas van en el orden del tablero, nunca por valor |

Una cantidad de toda la plataforma se muestra aunque sea chica, salvo en temas sensibles: mora, sanciones, fraude y
cumplimiento.

**Reportes de operación sospechosa.** No entran al catálogo ni como parte de otro número. `REPORTES_EN_PLAZO` los excluye
en su consulta y en el texto de su fórmula, y una prueba siembra uno y comprueba que la cifra no cambia.

## Descarga

- Mismos permisos, mismo ocultamiento y mismo período que la pantalla.
- Queda registrado quién la pidió, qué bajó y cuándo. El archivo vence.
- En CSV, un texto que empieza con `=`, `+`, `-` o `@` se neutraliza para que la planilla no lo ejecute.

## Qué pasa cuando algo falla

| Falla | Resultado |
|---|---|
| Un servicio no publicó | Sus indicadores muestran «sin dato» con la fecha del último; el resto del tablero sigue |
| El mismo mensaje llega dos veces | Un solo valor |
| `auditoria` caída | Los mensajes esperan en el outbox y en Kafka; al volver se guardan |
| El valor en vivo quedó viejo | Se muestra con su hora y como atrasado |

## Alternativas descartadas

- **Servicio de tableros aparte:** otra base, otro despliegue y otra guardia para los mismos datos.
- **Consultar a cada servicio al abrir el tablero:** hasta doce llamadas por pantalla y sin historia.
- **Usar Grafana para el negocio:** consulta fuentes técnicas, y su permiso es por carpeta y no por indicador.

## Consecuencias

- Cambia el esquema de `auditoria`: moneda, corrección, motivo, valor en curso, tableros, metas y avisos.
- El dinero del día no se ve hasta el cierre. Quien opera Tesorería lo sigue en sus bandejas, no en el tablero.
- La regla del mes contra los días puede ocultar un día que por sí solo tenía casos suficientes.
- Contar personas obliga a revisar los 35 indicadores actuales.

## Pendiente de confirmar

Las respuestas del usuario a D1–D6 (PLAN de E16) y quién aprueba las metas: E13 deja ese permiso creado y sin asignar.
