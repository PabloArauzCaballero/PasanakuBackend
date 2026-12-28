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
10. **Un módulo común escribe lo que se descarga**, en CSV y en PDF: `plataforma/comun-documentos`. Lo usan tableros,
    reportes, extractos y libros contables.

## Motivo

CU-98 ya tiene los datos, el dueño y la cadencia: ampliarlo evita otra base, otro despliegue y otra copia de las cifras, y
deja en un solo lugar la regla de quién puede ver cada número.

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
al servidor, días cerrados). Las personas se guardan en un campo aparte de la
cantidad de operaciones, así que las series siguen con la misma versión. Quien no se puede identificar no se cuenta: el error es
ocultar de más. Pasa en `aportes`, que conoce a la persona recién cuando emitió una orden de cobro.

**A quién se le oculta** (provisorio, falta que lo confirme el usuario; configurable). Tesorería, Contabilidad y Auditoría
ven los importes de cualquier período aunque haya una sola persona detrás: ya ven cada movimiento en el libro, y ocultarles el
total no protege a nadie. Las demás áreas, Dirección incluida hasta que responda el usuario, ven lo publicado.

**La regla de fondo: una publicación por mes, congelada.** Lo que ven las áreas de un indicador con mínimo sale de una sola
tabla, `indicador_publicado`, que solo agrega y admite una fila por indicador, moneda y período.

1. El mes se decide una vez, la noche siguiente al séptimo día del cierre, con lo calculado hasta ese día. Si no llegó al
   mínimo, no sale nunca: publicado más tarde, se podría comparar con lo que ya se veía.
2. El día no se muestra. Dice que se publica por mes.
3. El año es la cuenta de sus meses publicados, nunca otro cálculo: la suma si es un importe, el
   promedio con el peso de cada mes si es una tasa. Si falta un mes, no hay año.
4. Un reverso, y todo lo que aparece tarde, entra en el mes en que ocurre. Lo publicado no cambia, y a las áreas no se les
   dice que hubo una corrección.
5. Una tasa se muestra si llegan al mínimo los que sí **y** los que no: 24 de 25 habla de una persona tanto como 1 de 25.
6. Todo saldo (lo que hay al cierre) y lo que compara saldos (dinero en mora, saldo invertido, volumen comprometido, cobertura del fondo, recuperación de lo cubierto, dinero de clientes y en custodia) es solo para
   los tres cargos del libro. Un indicador compuesto nuevo se calcula de lo ya publicado, o es solo para el libro.

**A quién cuenta el mínimo de un mes.** A quien operó **ese** mes y no se le deshizo dentro de él. Quien solo tuvo un reverso
de otro mes no cuenta: sumando los dos meses su operación se cancela, y quedarían a la vista los pocos que no se cancelan.

**Por qué ningún saldo es para las áreas.** Restando dos cierres se ve a quien entró y también a quien salió. Contar a todos los
que cambiaron entre un cierre y el siguiente tampoco alcanza: cinco personas que entran en junio y salen en julio tapan los dos
meses, pero entre mayo y julio se cancelan y queda a la vista la única que cambió. Habría que comparar cada cierre con todos los
publicados antes, y eso no lo sabe el servicio que cuenta. Lo decide `auditoria` al guardar, con la marca `esSaldo`, aunque el
servicio no lo pida. `CUAtaqueAUnSaldoTest`.

*Por qué alcanza.* En cualquier cuenta con varios meses, el último que se usa tiene cinco personas o más con operaciones
propias que ningún mes anterior contiene y que ningún mes posterior, porque no se usa, puede cancelar. Por eso ninguna suma o
resta deja a menos de cinco. Lo comprueba `CUAtaqueALosTablerosTest`: pasa un año de operaciones inventadas por el registro y
el tablero reales, junta todo lo que ve un área y resuelve el sistema de ecuaciones. Falla si alguna combinación habla de
cuatro personas o menos. Encontró dos fugas que la primera versión de esta regla todavía tenía: el reverso que cancela y el
mes publicado fuera de plazo.

**Dominancia: cinco personas no alcanzan si una puso casi todo.** Un importe se publica a las áreas solo si lo que aportan todos
menos los dos más grandes es al menos el *p* % de lo que aportó el más grande. Es la regla del *p* %, que recomienda el
*Handbook on Statistical Disclosure Control* (Centro de Excelencia europeo en SDC, 2.ª edición, agosto de 2025, §4.2.1, tabla 4.3).

- *Por qué no alcanza mirar si uno pasa del 75 %.* Quien puso la segunda parte más grande resta la suya y estima la primera casi
  exacta. En el ejemplo del manual, con 50.000 y 49.000 de un total de 100.000, erra por 2 %. El manual llama inadecuada a la
  regla (1, *k*) por eso.
- *El valor.* 25, que equivale a la regla (2, 80) según el mismo manual. Es para desarrollo y TEST. El manual pide no publicar el
  parámetro y este repositorio es público: en producción se carga otro en `TABLEROS_MARGEN_MINIMO` y no se escribe en ningún
  documento. Se cambia en un solo lugar.
- *Quién lo mide.* El servicio dueño manda el margen junto con las personas, y `auditoria` decide. El margen no sale en la
  API. Lo que no se sabe de quién es cuenta como de una sola persona. Un importe sin medir no se publica.
- *Una razón entre importes* lleva el margen más chico de los dos.
- La tarjeta dice que casi todo es de una sola persona, sin decir cuántas hay.

**Personas distintas las cuenta el servicio dueño.** `auditoria` recibe cuántas, nunca quiénes.

| Cómo se podría deducir | Defensa |
|---|---|
| Mes menos sus días | Las áreas no ven días |
| Año menos sus meses | El año es la suma de lo que ya se ve |
| Valor viejo contra corregido | Lo publicado no cambia ni avisa que cambió |
| Un mes sumado a otro que lo reversa | El mínimo no cuenta a quien solo tuvo un reverso |
| Un saldo menos el de otro cierre | Todo saldo es solo del libro |
| El segundo que más puso resta lo suyo | Dominancia: tiene que quedarle un margen |
| Un importe menos otro que está adentro (lo cobrado menos lo cobrado tarde) | El que contiene a otro que las áreas ven es solo del libro. Si algún día se muestran los dos, la diferencia necesita su propio mínimo y su propio margen. `CUAtaqueDeUnoDentroDeOtroTest` |
| Un importe por una razón que lo contiene | Lo que combina saldos es solo del libro; un compuesto sale de lo publicado |
| Total menos los desgloses visibles | Todavía no hay desgloses. Al sumarlos: si se oculta una parte, se oculta también la siguiente más chica |
| Una foto en vivo menos la anterior | En vivo no hay importes ni temas sensibles |
| Dos filtros parecidos | No hay filtros libres ni combinados: un corte por vez, de una lista cerrada |
| La moneda | Es otra publicación, con su propio mínimo |
| Un aviso que se va probando | No se admite umbral sobre un valor oculto o sin permiso. El permiso se vuelve a mirar al enviar. El correo no lleva la cifra |
| La meta, el color o el orden | Con el valor oculto no salen cantidad de casos, variación, cumplimiento de meta ni color. Las tarjetas van en el orden del tablero |

**Lo que esta regla no cubre.**
- La dominancia se mide mes por mes. Si un reverso grande cancela casi todo un mes, la suma de los dos meses puede quedar
  dominada por una persona aunque cada mes no lo esté: se puede estimar, no despejar.
- La dominancia mide importes. Un promedio (días hasta el desembolso) o un porcentaje de obligaciones solo tiene el mínimo de
  personas.
- Una cobertura del fondo reversada no guarda cuándo se reversó: si pasa después de publicar el mes, las áreas siguen viendo el
  importe de ese mes y ningún mes lo resta. Hoy ningún código escribe ese estado.
- El atacante conoce solo los tableros. Quien además sabe por otro lado el importe de cuatro de las cinco deduce el quinto.

Una cantidad de toda la plataforma se muestra aunque sea chica, salvo en temas sensibles: mora, sanciones, fraude y
cumplimiento.

**Reportes de operación sospechosa.** No entran al catálogo ni como parte de otro número. `REPORTES_EN_PLAZO` los excluye
en su consulta y en el texto de su fórmula, y una prueba siembra uno y comprueba que la cifra no cambia.

## Descarga

- Mismos permisos, mismo ocultamiento y mismo período que la pantalla.
- Queda registrado quién la pidió, qué bajó y cuándo. El archivo vence. Eso lo guarda cada servicio; el módulo común
  devuelve cantidad de filas, bytes y huella.
- **CSV.** Un texto no se ejecuta como fórmula, se abra con el separador que se abra. Probado en LibreOffice con coma,
  punto y coma, tabulador, barra, espacio y dos puntos. Hay un formato para personas (`;` y coma decimal, como lee una planilla en español) y
  uno para sistemas.
- **PDF.** Texto real y etiquetado para lectores de pantalla, encabezado y número en cada página, totales, y código de
  verificación con su QR.

### Librería para el PDF: Apache PDFBox 3.0.8

| Alternativa | Licencia | Por qué sí o por qué no |
|---|---|---|
| **Apache PDFBox 3.0.8** | Apache 2.0 | Permite etiquetar el documento y trae una fuente libre con tildes y ñ. Hay que armar las páginas a mano |
| iText | AGPL o comercial | La AGPL obliga a publicar el código del servicio, o a pagar |
| OpenPDF | LGPL / MPL | Sirve, pero su licencia pide más cuidado y no aporta algo que falte |
| Imprimir desde el navegador | — | Sin huella ni rastro, y cada navegador da otro archivo |

- **Peso:** 3,8 MB en tres archivos. OSV no lista vulnerabilidades (2026-12-25). `commons-logging` se excluye: repite clases
  de `spring-jcl`, que ya está en cada servicio.
- **Solo genera.** Nunca abre un PDF: una prueba admite solo las clases que escriben, y ningún otro módulo puede compilar
  contra la librería. El
  módulo va separado de `comun-archivos` para que los servicios que reciben archivos de la gente no la lleven.
- **Fuente:** Liberation Sans, licencia SIL OFL 1.1, incluida en PDFBox y embebida. Un emoji sale como «?».
- **Tope de 100 páginas**, unas 3.700 filas. Pasarlo es un error que ofrece partirlo por meses o el CSV completo,
  nunca un documento cortado ni un saldo final de un listado incompleto. Medido con
  la imagen de producción:

| Páginas | Memoria mínima que alcanzó | Tiempo con media CPU |
|---|---|---|
| 98 | 24 a 32 MB | 17 s; 30 s con dos a la vez |
| 199 | 48 MB | no medido |
| 403 | 96 MB | 39 s |

- Por el tiempo, un documento largo se genera en segundo plano y no dentro del pedido. Hasta dos a la vez por servicio: el
  tercero se rechaza en el acto para que se reintente.
- Ese cupo dura lo que tarda en generarse, con 60 segundos de máximo, y no lo que tarda la descarga. El PDF terminado (0,5 MB)
  queda en memoria hasta entregarse, así que cada persona tiene uno a la vez hasta que termina de bajarlo.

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

## Cómo se verifica

Las pruebas de `auditoria`: áreas (`AreasVisiblesTest`, `IndicadoresPermisosWebTest`), ocultamiento
(`CUAtaqueALosTablerosTest`), metas (`CUMetasTest`) y avisos (`CUAvisosDeUmbralTest`).

## Consecuencias

- Cambia el esquema de `auditoria`: moneda, corrección, motivo, valor en curso, tableros, metas y avisos.
- Un mes puede quedar sin publicar para las áreas que no son las tres de dinero, y ese año queda sin total. La tarjeta dice el
  motivo.
- Las áreas empiezan de cero: ven desde el primer mes que cierre después del despliegue, y el primer año completo es el
  siguiente.
- Seis indicadores de importe pasan a la versión 2, porque un reverso ahora resta el día en que ocurre.
- El dinero del día no se ve hasta el cierre. Quien opera Tesorería lo sigue en sus bandejas, no en el tablero.
- Contar personas obliga a revisar los 35 indicadores actuales.

## Pendiente de confirmar

Las respuestas del usuario a D1–D6 (PLAN de E16), que tres cargos vean los importes diarios sin ocultar.

## Decidido

**Las metas las aprueba Dirección** (dueño, 2026-12-27). El cargo `DIRECCION` con `TABLERO_META_APROBAR` lo crea la tarea
de cargos (`claude/f1-cierre-roles-20261227`); `DIRECCION` ve todas las áreas de tableros.
