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
ven los importes del día cerrado aunque haya una sola persona detrás: ya ven cada movimiento en el libro, y ocultarles el
total no protege a nadie. Dirección queda afuera hasta que responda el usuario. Las demás áreas no reciben importes diarios: solo del mes cerrado, con el mínimo.

**Dónde se decide.** Una sola vez, en `auditoria`, al guardar el valor, para cada uno de esos dos públicos. Pantalla,
serie, descarga, reporte y aviso leen esa decisión. Ninguna salida decide por su cuenta.

**Lo que ya se mostró no se vuelve a ocultar.** Quien lo vio lo puede haber bajado. Cada valor guarda desde cuándo es
visible, y lo que se retiene es siempre lo que todavía no salió: si un día quedó oculto y publicar el mes lo delata, el
que no se publica es el mes.

**Personas distintas de un conjunto las cuenta el servicio dueño.** Tres personas del lunes y tres del martes pueden ser
las mismas tres, así que `auditoria` no suma cantidades de personas. El servicio manda, con el mes, cuántas personas
distintas hubo en los días que quedaron ocultos; sin ese dato, el mes no se publica.

| Cómo se podría deducir | Defensa |
|---|---|
| Total menos los desgloses visibles | Si se oculta una sola parte, se oculta también la siguiente más chica, hasta que lo oculto sume el mínimo |
| Mes menos los días visibles | Fuera de los tres cargos no hay importes diarios. Para cantidades y porcentajes, el mes se retiene si delata un día oculto |
| Un indicador menos otro | El catálogo declara qué indicadores componen a cuál (ingresos = comisiones + publicidad; resultado = ingresos − gastos). El grupo se decide junto: si se oculta una parte sola, se oculta también otra parte o el total |
| Un saldo menos el del día anterior | En un saldo cuenta el menor entre quienes lo **movieron** y quienes lo tienen: muchos lo pueden haber movido y quedar uno solo |
| El saldo de cierre del mes | Es el del último día: si ese día quedó oculto, el mes se retiene |
| Un día que llega después de publicado su mes | No se muestra: achicaría lo que falta |
| Una foto en vivo menos la anterior | En vivo no hay importes ni temas sensibles |
| Dos filtros parecidos | No hay filtros libres ni combinados: un corte por vez, de una lista cerrada, ya calculado y con partes que no se superponen |
| La moneda | Es un desglose como cualquier otro: en dólares puede haber una sola persona. «Las cantidades totales se muestran siempre» no vale por moneda |
| Un aviso que se va probando | No se admite umbral sobre un valor oculto o sin permiso, y no se avisa por un valor que quedó oculto. El permiso se vuelve a mirar al enviar. El correo no lleva la cifra |
| El valor viejo contra el corregido | Las áreas ven un importe una semana después del cierre, cuando ya no se recalcula. Si aun así se corrige, no ven el valor nuevo. Quien ve el libro ve los dos |
| Un importe cuyas operaciones se reversaron todas | Manda lo calculado más tarde: deja de publicarse y dice que se corrigió |
| La meta, el color o el orden | Con el valor oculto no salen cantidad de casos, variación, cumplimiento de meta ni color. Las tarjetas van en el orden del tablero, nunca por valor |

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

## Consecuencias

- Cambia el esquema de `auditoria`: moneda, corrección, motivo, valor en curso, tableros, metas y avisos.
- Un mes puede quedar sin publicar para las áreas que no son las tres de dinero. La tarjeta dice el motivo.
- El dinero del día no se ve hasta el cierre. Quien opera Tesorería lo sigue en sus bandejas, no en el tablero.
- Contar personas obliga a revisar los 35 indicadores actuales.

## Pendiente de confirmar

Las respuestas del usuario a D1–D6 (PLAN de E16), que tres cargos vean los importes diarios sin ocultar y quién aprueba las metas: E13 deja ese permiso creado y sin asignar.
