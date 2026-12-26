> **AVANCE: 21 / 21 — 100 %.** Las suites pasan. El ensayo general de alarmas también, con el arreglo de E6.

# Reporte — Los plazos de Cumplimiento avisan antes de vencer y al vencer (condición 266, E18)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-plazos-de-cumplimiento-20261226`, sobre `dev` más la unión c801b368c
- Peldaño de evidencia: REGRESSION_VERIFIED en local. No se probó en un servidor. Va a PRODUCCIÓN, después de TEST.

Una persona de Cumplimiento ve en una sola pantalla lo que venció y lo que vence pronto, y recibe un aviso en los dos momentos. Vencer no
cambia nada solo: ni limita una cuenta ni abre un expediente.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los números viven en un solo lugar (`plazo_de_cumplimiento`, R-UIF-24) | `:servicios:cumplimiento:integrationTest --tests '*Plazos*'` | PASS |
| H1.S1.M2 | Los seis tipos: lejos no salen, cerca salen por vencer, pasados salen vencidos, atendidos no salen | el mismo | PASS |
| H1.S1.M3 | El día termina a la medianoche de Bolivia | el mismo | PASS |
| H1.S1.M4 | Un reporte que nadie generó aparece con su fecha; uno de antes de que rija el control no se reclama | el mismo | PASS |
| H1.S1.M5 | Sin el plazo de las alertas, en producción no arranca y dice qué falta; en desarrollo y TEST sí | el mismo | PASS |
| H1.S1.M6 | Con los seis vencidos no cambia ninguna fila ni sale ningún evento | el mismo | PASS |
| H1.S2.M1 | La alarma recibe solo cantidades por tipo; ningún servicio puede llamar a esa función | el mismo | PASS |
| H1.S2.M2 | ALR-63 y ALR-64, reservadas de Cumplimiento, con su procedimiento | `:plataforma:comun-pruebas:contractTest --tests '*Alarmas*'` | PASS |
| H1.S2.M3 | ALR-64 dispara con el evaluador real, llega al oficial de Cumplimiento y se resuelve al atenderlo | `bash despliegue/ensayos/alarmas/ensayo_alarmas.sh` | PASS para ALR-64 |
| H1.S3.M1 | Lectura paginada, lo más vencido primero, sin decir de quién es; 401 y 403 | `:servicios:cumplimiento:webTest --tests '*Plazos*'` | PASS |
| H1.S3.M2 | Pantalla «Plazos», con el enlace a donde se atiende si la sesión lo puede abrir | `corepack yarn test:front`, `test:a11y` | PASS |
| H1.S3.M3 | Tres anchos y dos temas, capturas miradas | `playwright test e2e/visual-plazos.e2e.ts` | PASS |
| H2.S1.M1 | Una revisión hecha dice quién, cuándo, resultado y respaldo; no se cambia, y nadie registra la suya ni firma por otro (R-UIF-25) | `integrationTest --tests '*Revision*' --tests '*CU06*'` | PASS |
| H2.S1.M2 | Registrarla la saca de los plazos; la próxima fecha es la misma que calcula la pantalla | el mismo | PASS |
| H2.S1.M3 | Repetir el pedido devuelve la que hay; ocho personas a la vez dejan una sola | el mismo | PASS |
| H2.S1.M4 | No cambia el riesgo, la diligencia, las alertas ni los casos, y no sale ningún evento | el mismo | PASS |
| H2.S1.M5 | 401, 403, 404, y rastro de quién miró el riesgo de una persona | `webTest --tests '*Revision*'` | PASS |
| H2.S2.M1 | Registrar desde Plazos, con cada error en su campo y sin perder lo escrito | `corepack yarn test:front`, `test:a11y` | PASS |
| H2.S2.M2 | Tres anchos y dos temas, capturas miradas | `playwright test e2e/visual-plazos.e2e.ts` | PASS |
| H2.S3.M1 | Leer los planes de continuidad, con el permiso de registrar pruebas | `integrationTest --tests '*PlanesDeContinuidad*'`, `webTest` | PASS |
| H2.S3.M2 | Elegir el plan por el nombre de su proceso | `corepack yarn test:front` | PASS |

## A medias
ninguna

## Pendiente
ninguna dentro de este plan.

## Cómo seguir
Trabajo en pausa desde el 2026-12-26, por decisión de la orquestadora: primero `dev` y TEST. Acá no queda nada a medias. Al retomar:
1. Esperar el visto de R4 sobre el H2, que todavía no leyó, y el de sus suites.
2. Unir con `dev` y con las versiones de `cumplimiento` de las otras ramas (3.2.0 a 3.4.0), regenerar y volver a correr las suites.
3. Pendiente aparte: `cumplimiento` no se entera de que una persona cerró su cuenta, y su revisión vencería igual.

## Evidencia
- [`evidencia/pruebas.txt`](./evidencia/pruebas.txt) y [`evidencia/esquema.txt`](./evidencia/esquema.txt).
- Capturas: 54, revisadas por muestra en cada ancho y tema. No están en el repo; van como artifact cuando haya PR.

### Seguridad (regla 90.6)
- Amenaza: que el aviso o la pantalla digan de quién es una alerta o una revisión.
- Control: la función devuelve tipo, fecha y una referencia que no es la persona. La alarma ve solo cantidades y es reservada.
- Prueba: `PlazosDeCumplimientoRepositorioTest`, `PlazosWebTest` y `AlarmasContratoTest`.
- Riesgo residual: quien tiene `CUMPLIMIENTO_REPORTAR` (oficial y gerente de Cumplimiento) ve que existen alertas sin analista y su severidad.

## No cubierto
- El aviso por correo y teléfono de punta a punta, en un servidor. Se probó el evaluador, con su destinatario.
- ALR-63 se probó en la función y en el contrato, no disparando en el ensayo.
- Reportes con otra periodicidad (diaria, semanal): hoy no hay ninguno. Aparecerían «sin plazo definido», sin aviso.
- Personas dadas de baja: `cumplimiento` no sabe que se fueron, y su revisión de conocimiento seguiría venciendo.

## Desvíos del plan
- El H2 se agregó al cierre, a pedido de la orquestadora.
- El plan de continuidad se elige en el formulario y no con un enlace desde Plazos: quien ve Plazos no puede registrar pruebas, y quien las
  registra no ve Plazos.
- La comparación automática del perfil ya no da una revisión por hecha: la cierra una persona. Ese proceso hoy no lo llama nadie.
- Los números los escribe el servicio desde su configuración, en vez de una semilla: cambiarlos no necesita tocar la base.

## Riesgos residuales
- «Hace falta algo más» solo deja constancia. La pantalla lleva a la ficha para pedir la medida, pero nada obliga a pedirla.
- Subir el riesgo de alguien con dos firmas no existe todavía: es la condición 295.
- Para registrar una prueba de continuidad todavía hay que pegar el identificador de quien la ejecutó y el del acta.
- **Al desplegar va a sonar ALR-64:** las semillas traen tres planes de continuidad con su prueba vencida desde el 2026-07-01. Es cierto: no hay
  ninguna prueba registrada.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | A quién confirmar |
|---|---|---|
| Cuántas horas puede esperar una alerta sin analista | Sin definir; obligatorio en producción | Cumplimiento |
| Días de aviso: revisión 30, reclamo 2, reporte 5, continuidad 30 | Provisorios, por configuración | Cumplimiento |
| Abrir un hallazgo de auditoría al vencer | No; solo se avisa | Cumplimiento |
| Limitar la cuenta por una revisión vencida (texto original de CU-06) | No; ningún trabajo lo pide solo | Cumplimiento |
| Casos, hallazgos, diligencias, licencias, observaciones y contratos con terceros | Quedan afuera | Orquestadora |
