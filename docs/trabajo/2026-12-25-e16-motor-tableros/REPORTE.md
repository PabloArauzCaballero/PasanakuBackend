# Reporte — Motor de tableros del negocio (E16)

> **AVANCE: 20 / 44 — 45,5 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md)
- Ramas: `claude/e16-motor-tableros-20261225` (documentos), y de código, sin PR: `-h2` `a3e3e6940`, `-h3` `00ed94ab0` y `-h5` `39c8d65c7`, aprobadas por R6; `-h4` `734fc2559`, `-h6` `92e907baa` y `-h7` `a931f0bdc`, sin aprobar todavía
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
| H3.S1.M11 | Descarga en PDF (`-h4`, `734fc2559`) | ídem, y medición en la imagen de producción | 73 pruebas; `evidencia/h4-pdf.txt` y `h4-csv-libreoffice.txt` |
| H1.S2.M3 | Un día perdido vuelve solo, también en `kyc` (`-h5`, `39c8d65c7`) | `integrationTest` de `comun-mensajeria` | `evidencia/h5-recuperacion.txt` |
| H1.S2.M10 | El reporte no delata un período oculto por la variación | `integrationTest` de `auditoria` | ídem |
| H1.S2.M1 | ADR-098 con los diez puntos de R6 | lectura | aprobado por R6 |
| H1.S2.M2 | Una cifra por moneda; una base con datos viejos se actualiza sin perder filas (`-h6`) | `sql/aplicar.sql` dos veces | `evidencia/h6-esquema-y-cola.txt` |
| H1.S2.M4 | Cada hueco dice por qué no hay dato | pactos en los dos lados y prueba visual | ídem |
| H1.S2.M5 | Un valor que cambió se agrega como corrección; el anterior queda | `integrationTest` de `auditoria` | ídem |
| H1.S2.M7 | Un mensaje repetido, o llegado con el servicio apagado, deja un solo valor | `*CUIndicadoresPorKafka*`, con Kafka y rol reales | ídem |
| H1.S2.M11 | Las personas activas de un día ya no aumentan al recalcularse | `*CUIndicadoresDeIdentidad*` | falla sin el arreglo (daba 2), pasa con él |
| H1.S2.M8 | Nadie deduce lo que hizo una persona restando valores visibles (`-h7`) | `*CUOcultamiento*`, con el rol real | `evidencia/h7-ocultamiento.txt` |
| H1.S2.M12 | Un importe con todas sus operaciones reversadas deja de publicarse | `*CUIndicadoresRetirados*` | `evidencia/h7-ocultamiento.txt` |
| H3.S1.M12 | Una descarga lenta no deja sin PDF a los demás | `*TurnosDePdf*` | `evidencia/h4-pdf.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4, áreas por cargo | TODO | Los permisos de E13 en `dev`. Es obligatorio antes de producción |
| H1.S2.M6 y M9 | TODO | Nada |
| H1.S2.M13, usuario en el evento de período abierto | TODO | Que #1048 de E11 entre a `dev` |
| H1.S3, H2 y el resto de H3 | TODO | Lo anterior |

## Evidencia
`evidencia/h1-s1-rojo.txt` (siete pruebas fallando antes del arreglo) y `evidencia/h1-s1-verde.txt`.
Artifact de capturas: ninguno. Se generan con el comando de arriba en `.playwright/backoffice/visual/l13/`, y todavía no hay PR ni corrida de CI donde publicarlas.

## No cubierto
- La suite completa de `auditoria` corrió antes de sumar las dos pruebas de rol real; después se corrieron las dirigidas.
- El CI no corrió. Del backoffice se corrieron las pruebas de configuración, explicaciones y tableros, no todas.
- Las pruebas visuales usan respuestas simuladas. La del tablero se corrió para Finanzas; Comercial y Sistemas no se repitieron.
- Ningún indicador de hoy se compone de otros ni tiene desgloses: esas dos defensas del ADR-098 se escriben con los primeros que los tengan (H1.S3.M5).
- El orden de llegada de mensajes de distintos períodos no se probó con varias particiones de Kafka; las decisiones de un indicador se toman de a una.
- Si la base se cae mientras `auditoria` lee la cola: no se probó.
- El límite de 60 segundos del PDF se mira en cada fila: una consulta trabada antes de dar la primera la corta el tope de la base, y ningún servicio usa todavía esta pieza.
- El CSV no se abrió en Excel, solo en LibreOffice. El PDF no se probó con un lector de pantalla ni con un validador PDF/UA: se comprobó que la estructura está y es correcta.
- Los escáneres del CI todavía no ven PDFBox: miran los `gradle.lockfile` de los servicios, y ninguno la usa aún.

## Desvíos del plan
- El cambio C1 quedó sin el filtro por área: va con H1.S1.M4.
- Se sumaron cinco microtareas por hallazgos y por pedidos de la orquestadora y de R6.

## Riesgos residuales
- Una foto del momento (dinero en mora, personas con cupo activo) no se puede recuperar: ese día queda como hueco.
- Un reverso hecho más de siete días después del cierre no corrige el tablero. La cifra oficial es la del libro.
- Si el trabajo no corre justo el séptimo día, las áreas no ven ese importe hasta que se vuelva a publicar ese período a mano.
- En `aportes` solo se cuentan las personas que alguna vez emitieron una orden de cobro. La tasa de mora, que pide 20, puede quedar oculta más de lo necesario.
- `-h7` se despliega con todos los servicios: mientras uno no cuente personas, sus indicadores con mínimo quedan ocultos para las áreas.
- Si alguien importa el CSV eligiendo «:» como separador, «a:+ 1+1» queda sin marcar. En LibreOffice es texto; en Excel no se probó.
- `AUDITORIA_LEER` sigue abriendo todas las áreas hasta H1.S1.M4.
- La consulta del último valor por grupo u organizador ignora de quién es. Hoy nadie guarda esos valores; se corrige cuando exista el primero.
- Antes de desplegar `-h6` hay que crear los temas `aportaya.<servicio>.indicador_sin_valor` y sus `.DLT`.
- El relleno de demostración ya no inventa «usuarios activos» hacia atrás: en `dev` y TEST esa serie empieza el día que se despliega.
- `scripts/test_listar_topicos.py` tiene tres fallas en `conversaciones` y `notificaciones`. Ya estaban en la base de la rama y son de otros módulos: no se tocaron.

## Decisiones y ambigüedades
- D1 a D6 rigen con la recomendación del PLAN, como provisorias, según la orquestadora. Falta la respuesta del usuario.
- FINANCE_MANAGER no ve importes diarios hasta que E13 confirme que dirige Tesorería o Contabilidad. Dirección espera al usuario.
- Quién aprueba las metas queda abierto: E13 crea el permiso sin asignarlo.
- Corrección: informé que el reporte «baja» valores ocultos. Es una fuga latente, porque CU-58 no genera el archivo.
