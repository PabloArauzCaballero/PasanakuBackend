# Inventario — tableros, indicadores y fórmulas que ya existen (E16)

Base: `origin/dev` en `d3d7f9ca5`. Leído en el código, salvo C2, C3, C4 y C16, que se
**reprodujeron** contra PostgreSQL (`evidencia/h1-s1-rojo.txt`), y la consulta de C1.

## 1. Qué hay

| Pieza | Dónde | Qué hace |
|---|---|---|
| Catálogo de definiciones | `auditoria.definicion_indicador`, semilla `infra/seeders/minimos/23-indicadores-tableros.json` | 35 indicadores `v1` con fórmula, fuente, dueño, mínimo de casos y vigencia |
| Valores guardados | `auditoria.indicador_kpi` (solo agrega) | Un valor por indicador y período cerrado: día, mes o año |
| Cálculo | `CalculadorDeIndicadores` en 9 servicios | Cada servicio calcula sobre SUS datos y publica `<modulo>.indicador_calculado` por outbox, a las 02:15 |
| Registro | `RegistroDeIndicadores` + `ConsumidorDeIndicadoresKafka` (auditoria) | Guarda lo que llega; un repetido no duplica |
| API | `GET /indicadores` (CU-98) | Valor, meta, variación, serie; filtra por familia en el servidor |
| Pantallas | backoffice `rutas/tablero`: financiero, comercial, sistemas | Tarjetas y un embudo. **Sin gráfico de evolución**, aunque la serie llega |
| Bandejas del inicio | `dominio/bandejas.ts` | «Hay pendientes» o «al día», sin número |
| Reportes | CU-58, `19-reportes-y-retencion.json` | Incluye «Indicadores de plataforma» |
| Estados financieros | `erp` CU-106 | Balance y resultado del mes, sellados |
| Colas de cumplimiento | `ConsultarTableroDeCumplimiento` | Listas paginadas; no son indicadores |
| Otros números propios | `transparencia.metrica_grupo`, `organizador.evaluacion_desempeno`, estadísticas de socio en `publicidad`, `tarifas.liquidacion_ingresos` | Cada uno con su cálculo |
| Grafana | `despliegue/observabilidad/grafana` | En `dev` solo la fuente de datos. Es de E6 y mide sistemas |

No hay librería de gráficos ni de PDF. Para CSV ya existe `packages/ui/src/exportar-listado`.

**Conclusión:** el motor no se hace de cero. Se amplía CU-98 en `auditoria`, que ya respeta la regla 98.
No hace falta un servicio nuevo.

## 2. Fallas y contradicciones

| # | Qué pasa | Dónde | Efecto |
|---|---|---|---|
| C1 | **El reporte «Indicadores de plataforma» saca el valor crudo**, sin el mínimo de casos ni el filtro por área | `19-reportes-y-retencion.json`, `consulta_base` | Fuga latente: hoy CU-58 no genera el archivo (C17), pero saldría el día que lo genere |
| C2 | **La serie no aplica el mínimo de casos en cada punto**: solo mira el período pedido | `IndicadorRepositorio.serieDe` | Se ven valores viejos que debían ir ocultos |
| C3 | Con el valor oculto se devuelve igual la cantidad exacta de casos | `CU98PublicarTablero.publicar` | Dice «son 3» |
| C4 | **La serie y la variación mezclan versiones de la definición** | `serieDe`, `anteriorA` no miran la versión | Un cambio de fórmula parece una mejora |
| C5 | **Casi todos los cargos ven todas las áreas**: `AUDITORIA_LEER` abre las cinco familias y la tienen Tesorería, Contabilidad, Riesgos, Fraude, Seguridad y otros | `FamiliasVisibles`, `10-roles-y-permisos.json` | Contradice «cada cargo ve su área» |
| C6 | `TABLERO_VER` («visualización ejecutiva») existe y está asignado, pero ningún endpoint lo acepta | `IndicadoresController` | Jefatura de operaciones lo tiene y no puede ver ningún tablero |
| C7 | **Retención a 60 días** se calcula al día siguiente del cierre, cuando los 60 días no pasaron, y nunca se recalcula | `IndicadoresComercialesRepositorio.retencion` | Siempre da menos de lo real |
| C8 | **Comisiones cobradas**: el catálogo dice «transacciones COBRO_COMISION»; el código suma la cuenta 4.1. Nada en `nucleo-financiero` registra ese tipo | `IndicadoresDelMayorRepositorio` | La fórmula escrita no es la que se usa |
| C9 | Lo comercial y lo financiero solo cuentan bolivianos y no avisan que dejan afuera los dólares. Garantía e inversiones, en cambio, no publican si hay dos monedas | `MONEDA = Moneda.BOB` en 3 servicios | Un total incompleto se muestra como completo |
| C10 | «Usuarios activos» son dos cosas con el mismo nombre: cupo vigente (`grupos`) y sesión usada (`identidad`) | dos calculadores | Dos áreas discuten el mismo número |
| C11 | «Dinero en mora» dice «al cierre del período», pero toma el saldo del momento en que corre | `IndicadoresDeMora` | Un trabajo atrasado cambia la cifra |
| C12 | Los turnos van por fecha **prevista** y las entregas por fecha **real** | `IndicadoresDeTurnosRepositorio`, `IndicadoresDeEntregasRepositorio` | No coinciden entre sí |
| C13 | «Recaudado» sale de pagos en `cierre_diario` y del mayor en los tableros | esquema, regla 91.1.5 | Dos fuentes para el mismo dinero |
| C14 | Hay dos tablas de tickets: `auditoria.ticket_soporte` y `conversaciones.ticket_atencion` (rama de E5) | esquema | Soporte puede contarse dos veces |
| C15 | En `dev` no encontré quién registre el asiento de un **retiro**; el indicador lo busca en el mayor | `CU11RetirarSaldo`, `ResolucionDeRetiro` | «Saldo retirado» queda sin dato hasta que entre lo de E1 (`AsientoEspejoDeSalida`) |
| C16 | **Un mes se compara con un día**: los períodos se comparan como texto y «2026-10-31» es menor que «2026-11» | `IndicadorRepositorio.serieDe` | La variación del mes sale mal y la serie mezcla días y meses |
| C17 | CU-58 registra la exportación pero no genera ni entrega ningún archivo; la pantalla ofrecía el formato y prometía «archivos cifrados» | `CU58EjecutarReporte`, `formulario-de-ejecucion.ts` | Nadie puede bajar un reporte |

## 3. Lo que falta

- **Un día perdido no se recupera solo.** El trabajo diario publica únicamente ayer. El relleno corre al arrancar y
  depende de variables; `kyc` ni siquiera las tiene configuradas.
- **El motivo de «sin dato» se pierde.** El servicio lo sabe, pero un indicador sin valor no se publica.
- **Una cifra corregida no se puede guardar**: el índice único descarta el segundo valor. CU-98 pide registrar la corrección.
- **No hay valor en vivo**: solo períodos cerrados.
- **Cumplimiento tiene familia y ningún indicador.** Soporte, Marketing, Contabilidad y Operaciones, tampoco.
- No hay armador, metas cargadas, avisos por umbral, descarga del tablero ni enlace a la lista que explica el número.
