# Reporte — Motor de tableros del negocio (E16)

> **AVANCE: 49 / 64 — 76,6 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md)
- Ramas: `claude/e16-motor-tableros-20261225` (documentos), y de código, sin PR: `-h2` `a3e3e6940`, `-h3` `00ed94ab0`, `-h5` `39c8d65c7` y `-h4` `90e255815` (PR #1096; R6 aprobó hasta `ac0655ea0`), aprobadas por R6; `-h6` `cbcdcc825` y `-h7` `0b0aa3ccd`, aprobadas por R5; `-h8` `b5927d606` (Tesorería), la revisa R2; `-h9` `37b559685` (evolución), sobre `-h8`, la revisa R5; `-h10` `eecb362b8` y `-h11` `a195226d3`, y siguen `-h12` a `-h19`. R6 aprobó hasta `-h17` (`dcb5959fb`) y R5 `-h18` (`1d58a6a05`); y `-h20` (`-h19` unida a `dev`, `e404c59a0`); `-h23` (`7cb4fe73f`, unida a `8c647da7f`) la aprobaron R5 y, en dinero, R7; falta R6. `-h24` (`924aa0e1a`) la leyó R7. `-h25` (`47c6754f7`) la aprobó R5; `-h26` le suma la versión nueva de la tasa de mora y está sin revisar
- Peldaño de evidencia: `TESTED` en H1.S1, en lo cerrado de H1.S2 y en las descargas; el resto, sin código

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | Inventario con 17 fallas o contradicciones | lectura de `dev` | [INVENTARIO.md](./INVENTARIO.md) |
| H0.S1.M2 | Catálogo de 78 indicadores | cruce con la semilla 23 | PASS, `evidencia/h0-cruce-catalogo.txt` |
| H1.S1.M1 | El reporte de indicadores aplica el mínimo de casos | `integrationTest --tests '*CU58Semillas*'` | falla sin el arreglo, pasa con él |
| H1.S1.M2 | La serie oculta cada punto con pocos casos y no dice cuántos eran | `integrationTest --tests '*CU98*'` | ídem |
| H1.S1.M3 | No se comparan versiones distintas | ídem | ídem |
| H1.S1.M5 | Un mes ya no se compara con un día | ídem | ídem |
| H1.S1.M6 | La pantalla de reportes no promete un archivo | `visual-reportes.e2e.ts` | 12 de 12, capturas miradas |
| H3.S1.M10 | Descarga en CSV que no ejecuta fórmulas (`-h3`, `00ed94ab0`) | `:plataforma:comun-documentos:check` y LibreOffice | 43 pruebas; 0 fórmulas en 16 combinaciones, el control da de 2 a 16 |
| H3.S1.M11 | Descarga en PDF (`-h4`, `90e255815`) | ídem, y medición en la imagen de producción | 73 pruebas; `evidencia/h4-pdf.txt` y `h4-csv-libreoffice.txt` |
| H1.S2.M3 | Un día perdido vuelve solo, también en `kyc` (`-h5`, `39c8d65c7`) | `integrationTest` de `comun-mensajeria` | `evidencia/h5-recuperacion.txt` |
| H1.S2.M10 | El reporte no delata un período oculto por la variación | `integrationTest` de `auditoria` | ídem |
| H1.S2.M1 | ADR-098 con los diez puntos de R6 | lectura | aprobado por R6 |
| H1.S2.M2 | Una cifra por moneda; una base con datos viejos se actualiza sin perder filas (`-h6`) | `sql/aplicar.sql` dos veces | `evidencia/h6-esquema-y-cola.txt` |
| H1.S2.M4 | Cada hueco dice por qué no hay dato | pactos en los dos lados y prueba visual | ídem |
| H1.S2.M5 | Un valor que cambió se agrega como corrección; el anterior queda | `integrationTest` de `auditoria` | ídem |
| H1.S2.M7 | Un mensaje repetido, o llegado con el servicio apagado, deja un solo valor | `*CUIndicadoresPorKafka*`, con Kafka y rol reales | ídem |
| H1.S2.M11 | Las personas activas de un día ya no aumentan al recalcularse | `*CUIndicadoresDeIdentidad*` | falla sin el arreglo (daba 2), pasa con él |
| H1.S2.M14 | Un reverso resta en el mes en que ocurre; el de la operación no cambia (`-h7`) | `*CUReversoEnSuFecha*`, `*CUReversosDeGarantia*` | `evidencia/h7-ocultamiento.txt` |
| H1.S2.M8 | Con todo lo que ve un área, ninguna cuenta deja a menos de cinco personas (`-h7`) | `*CUAtaque*` y `*CUOcultamiento*`, con el rol real | `evidencia/h7-ocultamiento.txt` |
| H1.S2.M12 | Un importe con todas sus operaciones reversadas deja de publicarse | `*CUIndicadoresRetirados*` | `evidencia/h7-ocultamiento.txt` |
| H3.S1.M12 | Una descarga lenta no deja sin PDF a los demás | `*TurnosDePdf*` | `evidencia/h4-pdf.txt` |
| H1.S3.M1 | Tesorería ve el dinero de clientes, la custodia, la cobertura y lo pendiente, por moneda (`-h8`) | `*CUIndicadoresDeTesoreria*` | cuadra con el mayor, `evidencia/h8-tesoreria.txt` |
| H1.S3.M7 | Lo entregado a participantes, desde el asiento de cada entrega (`-h8`) | `*CUIndicadoresDeTesoreria*` | ídem |
| H1.S3.M9 | Una compra ya no mejora la cobertura, y se ve si falta plata en custodia (`-h8`) | `*CUIndicadoresDeTesoreria*` | falla sin los negocios, pasa con ellos; `evidencia/h8-correcciones.txt` |
| H1.S3.M10 | De «aportes cobrados» menos «pagó tarde» ya no sale lo de quienes pagaron a tiempo (`-h8`) | `*CUAtaque*` | tres semillas; el control sí los encuentra; ídem |
| H1.S3.M11 | La cobertura en dos números y su diferencia en plata, que también marca lo que sobra (`-h12`, `b482f8352`) | `*CUIndicadoresDeTesoreria*`, backoffice y `tableros-por-rol.e2e.ts` | 757, 1.840 y capturas miradas; sin revisar todavía |
| H1.S3.M12 | Una comisión retenida ya no tapa un faltante: se ve lo que queda sin explicar (`-h13`, `2ddd81375`) | `*CUIndicadoresDeCustodia*`, backoffice y `tableros-por-rol.e2e.ts` | 758 y 1.840, 0 fallas; sin contar lo retenido, falla |
| H1.S3.M13 | Un moroso que paga o al que el fondo le cubre la cuota ya no aparece como faltante, y se ve hace cuántos días espera lo que va en camino (`-h13`, `fc7a05dd8`) | `*CUIndicadoresDeCustodia*`, backoffice y `tableros-por-rol.e2e.ts` | 759 y 1.840, 0 fallas; sin el arreglo, falla; `evidencia/h13-custodia.txt` |
| H1.S3.M5 | Dirección y Contabilidad ven ingresos, gastos y resultado con lo asentado (`-h14`, `170149e02`) | `*CUIndicadoresDeResultado*` | 762 y 1.840, 0 fallas; `evidencia/h14-h15.txt` |
| H1.S3.M14 | Un fondo de garantía sobregirado ya no tapa lo que les falta a las personas, y se ve por cuánto está en negativo (`-h15`, `fa79aab02`) | `*CUIndicadoresDeCustodia*`, backoffice y `tableros-por-rol.e2e.ts` | 764 y 1.844, 0 fallas; sin el arreglo, falla; ídem |
| H1.S3.M16 | Restando dos cierres ya no se estima a quien salió: ningún saldo llega a las áreas (`-h16`) | `*CUAtaque*`, auditoría completa | 95, 107 y 161, 0 fallas; sin la regla, falla; `evidencia/h16.txt` |
| H1.S3.M17 | Lo que debe un moroso ya no tapa plata que les falta a las personas (`-h16`) | `*CUIndicadoresDeCustodia*` | 765, 0 fallas; sin el arreglo, falla; ídem |
| H1.S3.M18 | La cobertura ya no dice «1 veces» al lado de «Falta plata» (`-h17`, `dcb5959fb`) | `:plataforma:comun-dominio:test` y núcleo completo | 114 y 766, 0 fallas; garantía, 212 |
| H2.S1.M1 | Una persona guarda su tablero, lo cambia, lo copia o lo borra por la API; otra no puede tocarlo (`-h18`, `1d58a6a05`) | `*CU240*`, `TablerosWebTest` | auditoría completa: 95, 116 y 172, 0 fallas; `evidencia/h18.txt` |
| H2.S1.M2 | Lo comparte con un área que ya ve todos sus indicadores; quien pierde el permiso deja de verlo (`-h18`) | `*CU241*` | ídem |
| H2.S1.M3 | La pantalla para armar, ver, copiar, borrar y compartir un tablero; se arma solo con el teclado y dice antes de compartir qué no ve cada área (`-h19`, `cc05c9aa7`) | `tableros-propios.e2e.ts` | 4 recorridos y 35 capturas miradas por muestreo; `evidencia/h19.txt` |
| H2.S1.M6 | La jefatura del área toma un tablero sin dueña, con rastro de las dos personas (`-h19`) | `*CU241*`, `TablerosWebTest` | ídem |
| H2.S1.M7 | A un área que no ve todo el tablero se le hace una copia sin esas tarjetas (`-h21`, `c5a8cd280`) | `pantallas.spec.ts`, `tableros-propios.e2e.ts` | `evidencia/h20-h21.txt` |
| H1.S2.M13 | La mora cuenta a la persona aunque nunca haya emitido una orden de cobro (`-h22`, `bbe4fa0b6`) | `*PersonasDeLaCuota*`, `*CalendarioDeAportes*`, pacto en los dos lados | `evidencia/h22.txt` |
| H2.S1.M8 | Lo que no cierra va arriba y lleva a su tarjeta; un período vacío deja ver el anterior (`-h23`, `7cb4fe73f`) | los dos E2E de tableros | 24 de 24; `evidencia/h23.txt` |
| H1.S2.M15 | Las cuotas en dólares ya no quedan fuera de la mora sin avisar (`-h24`, `924aa0e1a`) | `*CUIndicadoresDeMora*` | `evidencia/h24.txt` |
| H3.S1.M13 | Una persona no puede juntar más de tres descargas vivas (`claude/e16-descargas-por-persona-20261225`) | `:plataforma:comun-documentos:test` | 76, 0 fallas; sin el tope, falla. Aprobado por R5 |
| H1.S3.M2, M3, M6 | Cada número muestra su evolución, el mismo mes del año pasado y desde cuándo hay datos (`-h9`) | `tableros-por-rol.e2e.ts`, `packages/ui`, `*CUOcultamiento*` | `evidencia/h9-evolucion.txt` |
| H1.S3.M4 | Del número a su lista, solo si el cargo puede abrirla (`-h10`) | `tableros-por-rol.e2e.ts -g lista` | `evidencia/h10-h11.txt` |
| H1.S3.M8 | Un importe que es casi todo de una persona no se publica a las áreas (`-h11`) | `*CUAtaque*`, `*CUOcultamiento*` | ídem |
| H1.S3.M19 | La tarjeta dice «Dato operativo, no contable» en los nueve importes que no salen del libro (`-h25`, `47c6754f7`) | `fuera-del-libro.spec.ts` | `evidencia/h25.txt` |
| H2.S1.M9 | La copia de un tablero no choca con la de otro de igual versión (`-h25`) | `compartir-tablero.spec.ts` | falla sin el arreglo, pasa con él |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4, áreas por cargo | TODO | Los permisos de E13 en `dev`. Es obligatorio antes de producción |
| H1.S2.M6 y M9 | TODO | Nada |
| Resto de H1.S3, H2 y H3 | TODO | Lo anterior |

## Evidencia
`evidencia/h1-s1-rojo.txt` (siete pruebas fallando antes del arreglo) y `evidencia/h1-s1-verde.txt`.
Artifact de capturas: ninguno. Se generan con el comando de arriba en `.playwright/backoffice/visual/l13/`, y todavía no hay PR ni corrida de CI donde publicarlas.

La función para la alarma está en `claude/e16-alarma-custodia-20261225`.

## No cubierto
- En el celular, la barra de arriba corta el título a una letra («T.»). Es del marco común, no de los tableros, y el título completo está debajo.
- La pantalla del armador se probó contra un servidor simulado y sin lector de pantalla real. Falta el recorrido con `auditoria` de verdad.
- `TABLERO_COMPARTIR` no está en `dev`: hasta que entren los permisos de E13, nadie puede compartir.
- `CU10ConsultaConcurrenciaTest` (consulta al banco de recargas, ajena a este trabajo) falló una vez en una corrida completa y pasó en otra completa y en tres sola. Causa sin demostrar; una hipótesis es el trabajo programado de otra prueba, que mira las mismas órdenes.
- Un saldo guardado por una versión anterior a `-h16` se publicaría a las áreas (R5): `-h6` a `-h17` tienen que entrar juntas.
- Riesgos ya no ve el dinero en mora, Comercial el volumen comprometido ni Finanzas (si no ve el libro) el saldo invertido. A Riesgos le queda la tasa de mora.
- «Resultado con lo asentado» no es la ganancia definitiva: faltan los gastos que el ERP todavía no asienta. Si un cierre de año mueve ingresos a resultados, habrá que excluirlo.
- La cuenta de custodia mira totales por cuenta: dentro de 2.1.02 un grupo en negativo todavía puede tapar a otro, y lo mismo entre personas en 2.1.01.
- «Sin explicar, con lo ya en custodia» queda en falta después de que paga un moroso: ningún asiento pasa 1.1.02 a 1.1.01. Lo tiene que definir Contabilidad.
- Una cuenta en dólares con otro código, puesta por configuración, queda fuera de la cuenta de custodia (P3 de R1).
- El gráfico no se probó con un lector de pantalla real ni en el celular con el dedo: sí con teclado, con axe y en capturas.
- La suite completa de `auditoria` corrió antes de sumar las dos pruebas de rol real; después se corrieron las dirigidas.
- El CI no corrió. Del backoffice se corrieron las pruebas de configuración, explicaciones y tableros, no todas.
- Las pruebas visuales usan respuestas simuladas. La del tablero se corrió para Finanzas; Comercial y Sistemas no se repitieron.
- Ningún indicador que vean las áreas se compone de otros ni tiene desgloses: esas defensas del ADR-098 se escriben con los primeros que los tengan (H1.S3.M15).
- El orden de llegada de mensajes de distintos períodos no se probó con varias particiones de Kafka; las decisiones de un indicador se toman de a una.
- Si la base se cae mientras `auditoria` lee la cola: no se probó.
- El límite de 60 segundos del PDF se mira en cada fila: una consulta trabada antes de dar la primera la corta el tope de la base, y ningún servicio usa todavía esta pieza.
- El CSV no se abrió en Excel, solo en LibreOffice. El PDF no se probó con un lector de pantalla ni con un validador PDF/UA: se comprobó que la estructura está y es correcta.
- Los escáneres del CI todavía no ven PDFBox: miran los `gradle.lockfile` de los servicios, y ninguno la usa aún.

## Desvíos del plan
- El cambio C1 quedó sin el filtro por área: va con H1.S1.M4.
- La primera regla de ocultamiento, que decidía valor por valor, se reemplazó entera: R5 dedujo un dato por tres caminos.
- Se sumaron siete microtareas por hallazgos y por pedidos de la orquestadora y de R6.

## Riesgos residuales
- Tomar un tablero no comprueba que la dueña se haya ido, porque `auditoria` no lo sabe. Pide `TABLERO_COMPARTIR` y el permiso del área, y queda en la bitácora.
- Si alguien agrega una reprogramación que mueva la gracia de un aporte ya vencido, esa deuda contaría como nueva en otro mes. Hoy ningún código lo hace.
- Una foto del momento (dinero en mora, personas con cupo activo) no se puede recuperar: ese día queda como hueco.
- **Antes de producción hay que cargar `TABLEROS_MARGEN_MINIMO` en Coolify con un valor propio.** El del repositorio (25) es público, y el manual pide que no lo sea.
- La dominancia se mide mes por mes: un reverso grande puede dejar la suma de dos meses dominada por una persona. Se puede estimar, no despejar.
- Las listas no filtran por fecha: la pantalla dice que muestran todo lo registrado. Los indicadores sin lista propia (mora, comisiones, retiros) no tienen enlace; el libro de asientos de E11 puede cubrir varios.
- Una cobertura del fondo reversada no guarda la fecha: si pasa después de publicado el mes, ningún mes la resta. Hoy ningún código escribe ese estado.
- Las áreas empiezan de cero: ven desde el primer mes que cierre después del despliegue. Rellenar meses viejos no los publica, y el primer año completo es 2027.
- Un mes que no llega al mínimo en su semana no se publica nunca, y ese año queda sin total. Con pocos clientes, las áreas van a ver mucho «oculto».
- Los porcentajes y promedios de un día no se ven, tampoco para Tesorería, Contabilidad y Auditoría: los ven por mes.
- Las cuotas abiertas antes de `-h22` siguen sin su persona hasta que ese participante tenga una cuota nueva o emita una orden: mientras tanto se puede ocultar de más.
- `-h7` se despliega con todos los servicios: mientras uno no cuente personas, sus indicadores con mínimo quedan ocultos para las áreas.
- Si alguien importa el CSV eligiendo «:» como separador, «a:+ 1+1» queda sin marcar. En LibreOffice es texto; en Excel no se probó.
- `AUDITORIA_LEER` sigue abriendo todas las áreas hasta H1.S1.M4.
- La consulta del último valor por grupo u organizador ignora de quién es. Hoy nadie guarda esos valores; se corrige cuando exista el primero.
- Antes de desplegar `-h6` hay que crear los temas `aportaya.<servicio>.indicador_sin_valor` y sus `.DLT`.
- El relleno de demostración ya no inventa «usuarios activos» hacia atrás: en `dev` y TEST esa serie empieza el día que se despliega.

## Decisiones y ambigüedades
- Un área que no ve algún indicador no se puede elegir al compartir: primero se sacan esas tarjetas o se hace una copia sin ellas. Lo confirmó la orquestadora.
- Lo retenido es 4.1.01, 4.1.02, 2.2.01 y 2.2.02, menos lo devengado sin cobrar (1.2.01). Decisión provisoria de la orquestadora; a confirmar con Contabilidad. Cuando exista el traspaso a la empresa hay que restar su cuenta de destino, porque ese asiento no baja el ingreso.
- La cobertura cuenta como respaldo lo que está en 1.1.02, porque el fondo de garantía asienta ahí los aportes y su deuda ya se cuenta. Si para Contabilidad eso no es respaldo, cambia la fórmula. A confirmar con Contabilidad.
- «Dinero de clientes» sigue sin incluir a los negocios: tienen su propio número. A confirmar con Contabilidad.
- D1 a D6 rigen con la recomendación del PLAN, como provisorias, según la orquestadora. Falta la respuesta del usuario.
- FINANCE_MANAGER se trata como un área, sin importes diarios. E13 confirmó que dirige Tesorería y tiene sus mismos permisos; la orquestadora lo dejó así hasta que decida el usuario. Se cambia en un solo lugar: `TABLEROS_CARGOS_QUE_VEN_EL_LIBRO`. Dirección espera lo mismo.
- Corrección: di por faltante el asiento de la entrega del fondo. Está en `dev` desde hoy; mi rama partió de antes.
- Quién aprueba las metas queda abierto: E13 crea el permiso sin asignarlo.
- Corrección: informé que el reporte «baja» valores ocultos. Es una fuga latente, porque CU-58 no genera el archivo.
