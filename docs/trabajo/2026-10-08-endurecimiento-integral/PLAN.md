# Pasanaku — Carril 1 principal: plan integral de producto, dinero y operación

**Fecha:** 8 de octubre de 2026. **País y moneda:** Bolivia, BOB. **Estado:** planificación; implementación pendiente. **Prioridad:** principal. **Dependencias de los carriles 2 y 3:** ninguna.

Este documento es autosuficiente y contiene el trabajo obligatorio para completar el producto solicitado. Los otros dos carriles son accesorios: se pueden cancelar, ejecutar después o no ejecutar sin impedir la terminación de este carril. Los tres documentos son planes, no constancias de implementación, autorización financiera ni pruebas ejecutadas.

## 1. Resultado que debe producir este carril

Entregar un recorrido funcional, persistente, auditable y probado desde la solicitud de habilitación de un administrador hasta el cierre de un grupo, incluyendo pagos, invitaciones, admisión humana, recomendación de riesgo, sorteo, compraventa del derecho al turno, entrega del pozo completo, retiros, inversiones voluntarias, rescates, QR y cargos. El recorrido debe funcionar primero con proveedores simulados y servicios de dominio reales. La salida con dinero real tendrá una habilitación separada por capacidad y evidencia.

Se incluyen aquí el mock server, su cableado, la contabilidad, la auditoría productiva, los controles de seguridad, el algoritmo mínimo explicable, la conciliación, las interfaces y todas las pruebas esenciales. Ninguna de estas responsabilidades se delega a un carril accesorio.

### 1.1 Reglas confirmadas por el dueño del producto

1. El backoffice aprueba o rechaza la habilitación de una persona para actuar como administrador.
2. Una persona habilitada crea un grupo y queda como administrador de ese grupo en la misma operación lógica.
3. No se agrega una segunda aprobación humana del grupo por interpretación de la solicitud original. La activación sí necesita controles de cupo, calendario, contratos y cobertura.
4. El administrador propone aceptar o rechazar a un candidato. El backoffice avala o modifica esa decisión y conserva la autoridad final sobre la admisión.
5. El algoritmo recomienda y explica. No activa membresías, no sanciona y no sustituye al backoffice.
6. Cada invitación genera un token único, de uso controlado y asociado a su grupo.
7. Recibir mesa significa recibir el pozo completo del turno. La empresa aporta el faltante.
8. Deben evaluarse las inversiones voluntarias y el dinero temporalmente disponible de los grupos.
9. Toda la operación se diseña para Bolivia y bolivianos.

### 1.2 Recomendaciones de diseño que necesitan decisión comercial antes de dinero real

| Tema | Recomendación para construir y simular | Condición antes de ofrecerlo realmente |
| --- | --- | --- |
| Respaldo del pozo | Compromiso empresarial financiado y reservado antes de activar el grupo | Contrato, naturaleza jurídica, capital y liquidez disponibles |
| Comisión por servicio | Cobro separado del principal del pozo | Tarifa, impuestos, consentimiento y tratamiento de incumplimiento de esa tarifa |
| Inversión voluntaria | Producto contratado con banco o SAFI autorizado | Alianza, facultades propias, titularidad y proceso de distribución |
| Dinero de grupos | Mantenerlo disponible; inversión desactivada inicialmente | Dictamen, consentimiento válido, derechos sobre intereses y prueba de liquidez |
| Venta del turno | Cesión de un derecho de cobro; vendedor conserva aportes pendientes | Validez y límites de la cesión, elegibilidad, responsabilidad y contrato |
| Comisión sobre ganancias | Solo si existe base contractual y regulatoria; después de costos y pérdidas anteriores | Método, referencia, impuestos y facultad de cobrarla |
| Ganancias al organizador | No crear comisiones ni tránsito de dinero por el organizador | Cualquier cambio exige una decisión explícita frente a la regla RN18 existente |

Estos valores son supuestos de diseño reversibles para la simulación. No se presentan como decisiones comerciales ya aprobadas.

## 2. Estructura de los tres carriles e independencia

| Carril | Responsabilidad | Puede escribir en | Necesita otro carril para empezar o terminar |
| --- | --- | --- | --- |
| 1 — Principal | Producto completo y sus controles obligatorios | Repositorios productivos, después de inventario y elección del checkout | No |
| 2 — Secundario | Laboratorio financiero local con datos sintéticos | Proyecto autónomo `Pasanaku-Laboratorio-Financiero` | No |
| 3 — Secundario | Kit autónomo de revisión de evidencias y capacitación | Proyecto autónomo `Pasanaku-Kit-Evidencias` | No |

Reglas de independencia:

- Este carril no importa bibliotecas, archivos, contratos, parámetros ni resultados de los secundarios.
- Sus pruebas y pipeline no ejecutan los secundarios. Su definición de terminado no menciona entregables secundarios como requisito.
- Los secundarios no editan esquemas, APIs, librerías, locks, CI, configuración ni documentación controlada por este carril.
- Cada secundario lleva sus fixtures sintéticos y su propia forma de ejecución. No necesita levantar Pasanaku.
- Si una investigación accesoria resulta útil, su adopción será un cambio nuevo, revisado y probado por el principal. No se añade un paso obligatorio de integración al cierre.
- Independencia técnica no elimina las dependencias legítimas de este carril respecto de autorizaciones, proveedores, financiación y decisiones humanas para operar dinero real.

```mermaid
flowchart LR
  A[Carril 1: producto completo] --> A1[Entrega simulada integral]
  A1 --> A2[Habilitación real por capacidad]
  B[Carril 2: laboratorio autónomo] --> B1[Escenarios y análisis locales]
  C[Carril 3: kit autónomo] --> C1[Revisión y capacitación locales]
```

No hay flechas entre carriles porque no existe dependencia de ejecución, compilación, datos ni aceptación.

## 3. Base técnica revisada y límites de lo conocido

La revisión de planificación identificó:

- `PasanakuBackend`: Java/Gradle, PostgreSQL, jOOQ y servicios `identidad`, `organizador`, `grupos`, `aportes`, `garantia`, `entregas`, `nucleo-financiero`, `auditoria`, `cumplimiento`, `tarifas`, `erp`, `transparencia`, `notificaciones` y `publicidad`.
- `PasanakuFrontend`: Angular para web/backoffice y Flutter para móvil; workspaces Yarn; clientes derivados de contratos.
- `packages/simulado`: mock existente basado en Prism y ejemplos OpenAPI. Sirve para contratos; por sí solo no demuestra el ciclo persistente completo.
- Backend con tareas agregadas `verificar`, `integrationTest`, `contractTest`, `sagaTest`, `e2eTest`, `generateJooq` y `generateOpenApiClients`.
- Frontend con scripts `dev:mock`, `dev:movil`, `dev:backoffice`, `dev:web`, `lint`, `typecheck`, `test:front`, `test:a11y`, `build` y `humo:recorrido`.
- El script actual `humo` contiene `|| true`. No puede usarse como puerta de aceptación que falle ante errores. Corregir el comportamiento dentro del alcance o utilizar un runner que propague fallos.
- Hay varios checkouts y cambios locales en el frontend, incluidas capturas y documentación. Preservarlos; elegir base y registrar estado antes de desarrollar. No usar un reset global ni asumir que todas las carpetas contienen el mismo HEAD.

Esta lectura no certifica que cada módulo ya implemente correctamente el negocio. Cada microtarea empieza localizando el equivalente existente y registrando la brecha. No crear un segundo ledger, un segundo organizador o un catálogo de contratos paralelo por conveniencia.

### 3.1 Documentación que debe reconciliarse

| Evidencia existente | Tensión con la solicitud | Acción dentro del principal |
| --- | --- | --- |
| `docs/entidades/08_garantia_incumplimiento.md` | Fondo mutual/de miembros, límites y agotamiento | Separar ese mecanismo del compromiso corporativo solicitado |
| CU-23, cobertura de incumplimiento | Puede bloquear entrega cuando falta fondo | Financiar el compromiso antes de activar; mantener deuda de entrega e incidente si falla |
| CU-22, liquidación y entrega | Puede deducir cargos del pozo | Definir principal completo y cobro separado, o resolver formalmente bruto/neto |
| CU-20, creación de grupos | Posible excepción de autogestión | Alinear creación con habilitación previa del administrador |
| CU-90, organizadores | Base de onboarding y contrato | Reutilizar y ampliar su resolución humana y vigencia |
| CU-97, riesgo y alertas | Puede estar centrado en seguimiento | Extender a admisión y exposición sin convertirlo en autoridad final |
| CU-50 y billetera/custodia | Base de conciliación y respaldo | Completar conciliación de proveedor, banco y ledger |

Localizar las rutas exactas en el checkout elegido antes de editar; los nombres de CU aquí son referencias de inventario.

## 4. Modelo financiero recomendado

### 4.1 Separaciones necesarias

Mantener diferenciados titularidad, registro, disponibilidad y responsabilidades para:

1. Saldo de usuario disponible y retenido.
2. Aportes de cada grupo y turno.
3. Caja y reserva empresarial que respaldan los faltantes.
4. Posiciones voluntarias de inversión de cada titular.
5. Ingresos, gastos y obligaciones fiscales de la empresa.

Una separación de cuentas contables no demuestra por sí misma protección jurídica frente a insolvencia. El contrato y la custodia deben establecer a quién pertenece cada activo y quién tiene derecho a restitución. Tampoco basta una cuenta bancaria única con etiquetas internas sin análisis legal.

La garantía del pozo no garantiza la rentabilidad ni el principal de una inversión. Un DPF bancario y cuotas de un fondo administrado por SAFI tienen contratos, riesgos y registros diferentes. La plataforma no debe emitir un supuesto DPF propio por cambiar el nombre de una deuda.

### 4.2 Magnitudes mínimas de control

Para un grupo simple de `N` miembros, aporte `c` y un receptor por turno:

- Pozo por turno: `P = N × c`.
- Volumen completo del ciclo: `N × P = N² × c`.
- Exposición futura del receptor que cobra en el turno `k`, si aún debe sus aportes posteriores: `(N − k) × c`.
- Faltante de caja del turno: `max(0, P − aportes confirmados y utilizables para ese turno)`.
- La cobertura empresarial se reconoce por el faltante real y confirmado según corte; un aporte pendiente no es caja confirmada.
- La reserva de cobertura y los límites deben considerar todo el ciclo, correlaciones y otros grupos; no solo el próximo pago.
- Una recuperación futura reduce pérdida final si ocurre, pero no financia el pago de hoy.
- Capital para absorber pérdidas y liquidez para pagar a tiempo son controles distintos.

**Ejemplo sintético:** 12 personas, Bs 500, pozo Bs 6.000, volumen Bs 72.000. El primer receptor mantiene Bs 5.500 de aportes futuros. Al concluir seis entregas, la exposición futura de esos seis receptores es Bs 18.000. La suma de exposiciones medidas en el momento individual de cada cobro es Bs 33.000; es una magnitud diferente y no se suma a los Bs 18.000.

### 4.3 Política inicial de inversión de dinero de grupos

La función queda desactivada para dinero real. Sí se documenta y simula su comparación en este carril con un caso mínimo propio, sin utilizar el laboratorio secundario.

Ejemplo ilustrativo: Bs 600.000 disponibles al inicio de una ventana de siete días, tasa nominal hipotética de 4% anual y base 365 producen `600000 × 0,04 × 7 / 365 = Bs 460,27` antes de costos, impuestos y pérdidas. Es un supuesto favorable de cobro concentrado; no una oferta ni una previsión. La ganancia potencial se compara con el costo de demora, liquidación, custodia y cobertura. No se usa como fuente segura para financiar la garantía.

La habilitación futura requiere demostrar: titularidad, consentimiento, instrumentos permitidos, plazo, calendario de caja, concentración, rescate bajo estrés, atribución de rendimientos y pérdidas, impuestos y plan de continuidad. La fecha contractual de entrega no cambia por haber invertido el dinero.

## 5. Gobierno, permisos y decisiones humanas

### 5.1 Actores

| Actor | Facultades | Restricciones |
| --- | --- | --- |
| Participante | Solicitar, aportar, recibir, ofertar, comprar, retirar e invertir según habilitación | No actuar por otro titular ni modificar resoluciones |
| Administrador habilitado | Crear y gestionar sus grupos; proponer admisiones/rechazos | No aprobarse a sí mismo ni decidir por el backoffice |
| Analista de backoffice | Evaluar y preparar resolución con evidencia | Acceso por rol y ámbito; conflicto de interés declarado |
| Aprobador de backoffice | Resolver admisión y habilitación según competencia | No cambiar asientos ni omitir restricciones legales y de titularidad |
| Tesorería | Gestionar financiación, conciliación y contingencia | No aprobar sola sus propias excepciones materiales |
| Cumplimiento | Revisar restricciones, origen y reportes según normativa aplicable | No exponer al administrador información confidencial de monitoreo |
| Auditor | Consultar evidencia autorizada | Sin mutaciones de negocio |
| Operador técnico | Diagnosticar y ejecutar procedimientos autorizados | Sin botón genérico para acreditar dinero |

Recomendar doble control para pagos manuales extraordinarios, cambios de límites financieros, liberación excepcional de fondos y modificaciones de tarifas. Los umbrales reales son decisiones de gobierno pendientes, no constantes inventadas.

### 5.2 Resolución de admisión

1. El candidato solicita ingreso directamente o utiliza una invitación.
2. Se valida identidad, token si corresponde, vigencia del grupo y duplicidad.
3. El administrador registra propuesta y motivo.
4. El motor genera recomendación con datos disponibles, versión, razones y límites de confianza.
5. El backoffice recibe propuesta y recomendación como insumos diferenciados.
6. Una persona autorizada acepta, rechaza o pide más información. Puede apartarse del administrador o del algoritmo mediante motivo registrado.
7. La resolución se guarda antes de producir el efecto de membresía; ambos quedan correlacionados y recuperables.
8. Se notifica al usuario con lenguaje comprensible y un mecanismo de revisión. No revelar señales reservadas de fraude o datos de terceros.

Un vencimiento, un error del motor o una demora de backoffice nunca se convierte automáticamente en aceptación. Una decisión favorable puede quedar con efecto pendiente si falta una condición técnica o financiera; la interfaz debe distinguir resolución, ejecución y motivo. No se presenta al sistema como habiendo rechazado silenciosamente al miembro.

### 5.3 Auditoría mínima de cada decisión

Registrar `decisionId`, caso, grupo, candidato seudonimizado cuando corresponda, propuesta del administrador, recomendación, decisión final, identidad y rol efectivos del decisor, instante UTC, motivo estructurado y texto controlado, evidencia referenciada, versión de política, versión del agregado, correlación y efectos emitidos.

Las revisiones crean resoluciones nuevas vinculadas a la anterior. Proteger la cadena contra alteración con controles de acceso, almacenamiento de evidencia y anclajes verificables; un hash sin custodia de la referencia no garantiza integridad por sí solo. No registrar tokens, secretos, documentos completos o información personal innecesaria en logs.

## 6. Máquinas de estados propuestas

Los nombres siguientes son vocabulario de diseño. Reconciliarlos con los enums y contratos existentes antes de programar.

| Objeto | Transiciones principales | Regla de seguridad |
| --- | --- | --- |
| Habilitación administrador | BORRADOR → SOLICITADA → EN_REVISION → APROBADA / RECHAZADA; luego SUSPENDIDA / REVOCADA | Suspensión define gestión de grupos existentes y sustitución, sin apropiarse de sus fondos |
| Grupo | BORRADOR → EN_FORMACION → LISTO_PARA_ACTIVAR → ACTIVO → CERRANDO → CERRADO | Activación requiere roster, contratos, calendario y capacidad empresarial reservada |
| Invitación | EMITIDA → CONSUMIDA / VENCIDA / REVOCADA | Una invitación consumida no puede usarse de nuevo |
| Solicitud de ingreso | SOLICITADA → PROPUESTA_ADMIN → PENDIENTE_BO → ACEPTADA / RECHAZADA / REQUIERE_DATOS | La membresía activa requiere resolución humana favorable vigente |
| Sorteo | PREPARADO → COMPROMETIDO → EJECUTADO → PUBLICADO | Resultado único por versión de roster; no repetir por resultado inconveniente |
| Pago externo | CREADO → PENDIENTE → CONFIRMADO / RECHAZADO / DESCONOCIDO | DESCONOCIDO requiere consulta o conciliación; no reenvío ciego |
| Entrega | PROGRAMADA → FONDEANDO → LISTA → ENVIADA → CONFIRMADA | Sin confirmación de liquidación no se declara entregada |
| Oferta | BORRADOR → PUBLICADA → RESERVADA → LIQUIDANDO → VENDIDA | Cancelación y vencimiento compiten con compra mediante versión atómica |
| Cesión | CREADA → VALIDADA → FONDOS_RETENIDOS → TITULO_ASIGNADO → LIQUIDADA | Compensaciones según punto de irreversibilidad; no devolución ciega tras pago exitoso |
| Retiro | SOLICITADO → RETENIDO → ENVIADO → PAGADO / RECHAZADO / DESCONOCIDO | Saldo reservado no se gasta simultáneamente |
| Inversión | COTIZADA → CONSENTIDA → ORDENADA → PENDIENTE → CONFIRMADA / FALLIDA | Saldo enviado no permanece disponible y posición solo existe al confirmarse |
| Rescate | SOLICITADO → VALIDADO → PENDIENTE_PROVEEDOR → LIQUIDADO | Solicitar retiro no equivale a tener dinero disponible |

Cada transición necesita actor permitido, precondiciones, versión esperada, efecto contable, evento, idempotencia, expiración y compensación. Documentar además transiciones prohibidas y recuperación tras reinicio.

## 7. Cobertura exacta del pedido original

Se usa un identificador único porque el pedido repite el número 10.

| ID | Capacidad | Comportamiento exigido | Hito dueño |
| --- | --- | --- | --- |
| F01 | Solicitar ingreso | Solicitud individual con estado y revisión | H5 |
| F02 | Cargar saldo | Mock cableado; acreditación solo tras confirmación válida | H3–H4 |
| F03 | Solicitar ser administrador | Expediente y resolución humana | H5 |
| F04 | Aprobación por backoffice | Habilita administrador y resuelve admisión; bitácora íntegra | H5–H6 |
| F05 | Crear grupo | Creador habilitado queda administrador; activación financiera separada | H5–H7 |
| F06 | Recibir aceptación/rechazo | Token único de invitación y resultado notificable | H5 |
| F07 | Proponer aceptación/rechazo | Admin propone; backoffice decide | H5–H6 |
| F08 | Algoritmo de recomendación | Explicación, versión, SIN_DATOS y revisión humana | H6 |
| F09 | Sortear turnos | Roster congelado, evidencia y resultado único | H7 |
| F10 | Crear oferta con precio | Derecho válido, precio BOB, vencimiento y cargos | H9 |
| F11 | Vender turno | Cesión liquidada con responsabilidades explícitas | H9 |
| F12 | Ver ofertas | Solo ofertas elegibles, vigentes y no liquidadas | H9 |
| F13 | Comprar turno | Reserva atómica, pago y título sin doble venta | H9 |
| F14 | Recibir mesa | Pozo completo, cobertura empresarial y comprobante | H8 |
| F15 | Retirar saldo | Reserva, beneficiario validado y conciliación | H4 |
| F16 | Invertir voluntariamente | DPF o fondo real diferenciado; mock ambos | H10 |
| F17 | Solicitar rescate | Plazo, liquidación, restricciones y saldo confirmado | H10 |
| F18 | Transferir por QR | Destinatario verificable, consentimiento y confirmación | H4 |
| F19 | Cobrar comisión | Tarifa versionada, desglose, impuestos y reversos | H11 |
| F20 | Pagar intereses | Devengo y cobro real separados; fuente contractual | H10–H11 |
| F21 | Cobrar regalía de rentabilidades | Comisión sobre resultado elegible, sin cobrar aportes como ganancia | H11 |

## 8. Arquitectura y contratos del principal

### 8.1 Propiedad funcional propuesta

Reutilizar los propietarios actuales cuando el inventario lo confirme: identidad para autenticación, organizador para habilitación, grupos para roster y membresías, aportes para obligaciones, garantía para cobertura, entregas para liquidación del pozo, núcleo financiero para ledger, tarifas para cotizaciones de cargos, auditoría para evidencia y cumplimiento para controles reservados.

La ubicación de inversiones y cesiones requiere un ADR después de buscar equivalentes. Un módulo nuevo se justifica por propiedad y ciclo de vida, no porque el plan enumere una función nueva. Ningún servicio lee o escribe directamente las tablas de otro, tampoco para reportes.

### 8.2 Contratos mínimos de escritura

Cada comando monetario debe incluir identificador de operación, clave de idempotencia, actor autenticado, moneda, monto decimal, referencia de cotización cuando aplique, versión esperada, correlación y consentimiento pertinente. El servidor obtiene identidad y permisos de credenciales verificadas, no de un `actorId` editable enviado por el cliente.

Importes JSON como cadenas decimales, por ejemplo `{"amount":"500.00","currency":"BOB"}`. Definir precisión interna, escala al liquidar y regla de redondeo por producto; para BOB el importe liquidado se expresa a centavos. El cálculo de intereses y cuotas puede necesitar más precisión intermedia.

Idempotencia con unicidad persistida por actor/ámbito/operación/clave. Misma clave y mismo contenido devuelve el resultado original; misma clave con contenido diferente se rechaza. La retención de la clave debe cubrir reintentos y conciliación, no un TTL arbitrario insuficiente.

### 8.3 Eventos

Envelope versionado con `eventId`, tipo, versión, agregado y versión del agregado, instante, productor, correlación, causalidad y payload mínimo. Outbox transaccional y consumidores con inbox o deduplicación equivalente. Entrega al menos una vez; los efectos de negocio no se duplican. No prometer exactamente una vez en toda la red.

Eventos de referencia: administrador habilitado, propuesta registrada, resolución emitida, membresía activada, invitación consumida, sorteo publicado, aporte confirmado, cobertura reservada/aplicada, entrega confirmada, oferta reservada, cesión liquidada, inversión confirmada, rescate liquidado y cargo contabilizado. Son conceptos a mapear, no nombres de APIs ya existentes.

### 8.4 Saga y recuperación

Retener dinero antes de enviar pagos o comprar derechos; registrar la intención antes del efecto externo; usar referencia estable con el proveedor; consultar estados ambiguos; compensar solo cuando se conoce qué ocurrió. El registro de una resolución debe sobrevivir a una caída del consumidor que activa la membresía.

Las compensaciones son nuevas operaciones y asientos inversos; no borran historia. No introducir transacciones distribuidas de dos fases. La concurrencia se controla con restricciones de base de datos y versiones, además de validaciones de aplicación.

## 9. Mock server y cableado solicitado

### 9.1 Dos modos claramente identificados

1. **Mock de contrato:** conservar Prism para respuestas, ejemplos, errores y compatibilidad OpenAPI de Angular y Flutter.
2. **Entorno integrado con proveedores simulados:** gateway y servicios reales de Pasanaku, base de datos de prueba y adaptadores externos simulados con estado. Este modo demuestra dinero, resoluciones, eventos y persistencia.

El mock externo cubre pagos, consulta de liquidación, QR del proveedor, DPF, cuotas de fondo y rescates mediante contratos internos de adaptador. Esos contratos se etiquetan como simulados; no se atribuyen a un banco sin documentación oficial. La implementación real futura se adapta al proveedor elegido.

### 9.2 Capacidad mínima del simulador

- Almacenar operaciones y reiniciar conservando el estado cuando el escenario lo requiera.
- Reloj controlable de prueba, calendario de feriados configurable y tiempos de corte explícitos.
- Semillas reproducibles para escenarios; aleatoriedad determinista restringida al entorno de prueba.
- Confirmación inmediata, pendiente, rechazo, timeout antes/después de liquidación, respuesta perdida y disponibilidad intermitente.
- Webhooks firmados con clave de prueba; firma inválida, repetición, desfase temporal y mensajes desordenados.
- Consulta por referencia externa estable; idempotencia del lado simulado.
- DPF con vencimiento y reglas de retiro; fondo con valor de cuota, corte de orden, comisiones y rescate demorado.
- Herramienta local de reinicio de fixtures aislada por ejecución; inaccesible en producción.
- Identidades ficticias para miembro, administrador, analista, aprobador y auditor.
- Ninguna credencial, teléfono, documento o cuenta bancaria real en ejemplos.

### 9.3 Cableado

Registrar una matriz por aplicación: ambiente, base URL, gateway, emisor de identidad, adaptador de pagos e inversiones y fuente de configuración. Flutter, Angular y backoffice deben utilizar sus clientes reales contra el ambiente elegido. No incrustar estados felices en widgets para aparentar integración.

La configuración productiva rechaza adaptadores simulados, claves de prueba y endpoints de fixtures. El entorno de demo muestra de forma persistente que los importes y operaciones son simulados. Los controles de fallos del simulador no se incorporan a los flujos normales del participante.

## 10. Plan de ejecución detallado

### 10.1 Convenciones

Cada fila es una microtarea inicialmente **TODO**. El encabezado `Hn` es el hito y `Hn.Sn` la subtarea. **CA** describe aceptación con Dado/Cuando/Entonces; **DoD** identifica una observación verificable y su evidencia. El código `E-...` identifica un artefacto futuro en `docs/trabajo/<fecha>-endurecimiento-integral/evidencias/`; no indica que ya exista.

Una microtarea se declara HECHO solo cuando cumple CA y DoD. Estados permitidos: TODO, EN CURSO, HECHO, A MEDIAS, BLOQUEADO y DESCARTADO con motivo. Progreso: HECHO dividido por total comprometido vigente; los descartes se informan por separado. No contar una UI escrita como flujo verificado.

#### H1. Inventario, límites y decisiones base

**Entrada:** este documento y acceso a los checkouts. **Salida:** base identificada, mapa de brechas y contratos de negocio trazables.

##### H1.S1. Establecer una base de trabajo reproducible

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H1.S1.M1 | Registrar repos, ramas, HEAD y cambios locales | Dado varios checkouts, cuando se elige base, entonces quedan identificados y se preserva trabajo ajeno | E-H1-01: inventario con salida de `git status --short` y HEAD de cada repo elegido | HECHO |
| H1.S1.M2 | Mapear F01–F21 a código, CU, contratos y pruebas | Dado cada capacidad, cuando se inspecciona, entonces se distingue existente, parcial y ausente con ruta | E-H1-02: matriz con evidencia para las 21 capacidades | HECHO |
| H1.S1.M3 | Resolver contradicciones de garantía, comisiones y autogestión | Dada una regla antigua incompatible, cuando se propone cambio, entonces conserva trazabilidad a la nueva regla | E-H1-03: ADR con antes/después y consecuencias financieras | DESCARTADO · superada por `docs/Arquitectura/ADR-051 Garantía del pozo, comisión y autogestión.md` (propuesta E-H1-03 formalizada el 2026-10-11) y luego por `ADR-056` (2026-11-21, la empresa ya no respalda el pozo): la trazabilidad regla antigua → regla nueva quedó en esa cadena de ADR; superada; confirmar con Pablo |
| H1.S1.M4 | Registrar decisiones comerciales abiertas y modo simulado | Dado un parámetro no aprobado, cuando se usa en demo, entonces está marcado sintético y no habilita producción | E-H1-04: registro de decisiones con dueño y capacidad bloqueada | HECHO |

#### H2. Ledger, custodia lógica y cimientos transaccionales

##### H2.S1. Conservar dinero y trazabilidad

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H2.S1.M1 | Reconciliar cuentas y tipos monetarios | Dado wallet, grupo, garantía e inversión, cuando se contabilizan, entonces titular y disponibilidad son inequívocos | E-H2-01: plan de cuentas y prueba de asientos balanceados por moneda | HECHO |
| H2.S1.M2 | Implementar disponible, retenido y liquidado | Dado Bs 500 disponibles, cuando se retienen Bs 300, entonces solo Bs 200 pueden gastarse | E-H2-02: prueba persistente de doble gasto concurrente rechazado | HECHO |
| H2.S1.M3 | Persistir idempotencia y huella de petición | Dada la misma clave, cuando hay reintento igual o modificado, entonces se reutiliza o rechaza sin duplicar | E-H2-03: prueba de concurrencia con un efecto contable | HECHO |
| H2.S1.M4 | Completar outbox, deduplicación y reversos | Dado un evento repetido o caída tras commit, cuando se recupera, entonces se conserva un solo efecto y toda la historia | E-H2-04: prueba de reinicio y compensación sin borrar asientos | HECHO |
| H2.S1.M5 | Separar proyección y fuente de verdad | Dada una proyección atrasada, cuando se autoriza un débito, entonces manda el saldo autorizado por el ledger | E-H2-05: observación de rechazo aun con caché que muestra saldo anterior | HECHO |

#### H3. Simulación externa y ambiente integrado

##### H3.S1. Construir el mock solicitado sin sustituir el dominio

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H3.S1.M1 | Completar ejemplos de contrato en Prism | Dado un contrato vigente, cuando se usa un ejemplo, entonces valida con su esquema y catálogo de errores | E-H3-01: reporte de validación de ejemplos por capacidad | HECHO |
| H3.S1.M2 | Implementar proveedor simulado persistente | Dada una operación pendiente, cuando el proceso reinicia, entonces conserva referencia, estado y resultado | E-H3-02: prueba de reinicio con consulta posterior | HECHO |
| H3.S1.M3 | Incorporar inyección de fallos y reloj | Dado un pago liquidado con respuesta perdida, cuando se consulta, entonces devuelve la liquidación original | E-H3-03: escenario reproducible con semilla y cronología | HECHO |
| H3.S1.M4 | Cablear móvil, web y backoffice | Dada una acción desde cada cliente, cuando se ejecuta, entonces llega al dominio y produce persistencia visible tras recarga | E-H3-04: recorrido con red, correlación y lectura posterior | HECHO — dec11 lote12 (2026-12-11), supuesto a confirmar con Pablo: se cierra contra el stack local REAL de 17 servicios + Kong (buzón y S3 contra dobles declarados) y el móvil contra doble (regla 65), no contra un iPhone. Cliente backoffice por red real: `yarn playwright test -c playwright.real.config.ts recorrido-del-ciclo` → 3 passed, solo los 4xx declarados del ingreso (`docs/trabajo/2026-12-10-dec11-lote12/evidencia/H3.S1.M4-backoffice-ciclo-real.txt`). Cliente API con lectura posterior y tres niveles (válido, límite, inválido: 422/403/404/410 esperados) en `docs/trabajo/2026-12-10-dec11-lote12/evidencia/H14.S1.M1-recorrido.salida.txt` (18/18 PASS, correlación X-Request-Id y traza). Móvil: `flutter test` completo 2417 verdes (`docs/trabajo/2026-12-10-dec11-lote12/evidencia/H14.S1.M4-flutter-test.txt`). El sitio web público no consume API de dominio. Corregido de paso un test desactualizado (pantalla de postulaciones retirada, D25). |
| H3.S1.M5 | Aislar configuración de prueba | Dada configuración productiva con adaptador mock, cuando arranca, entonces falla con motivo explícito | E-H3-05: prueba de arranque negativo | HECHO |

#### H4. Cargas, retiros y transferencias

##### H4.S1. Completar la operación de saldo

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H4.S1.M1 | Acreditar recarga confirmada | Dada recarga pendiente, cuando llega confirmación válida, entonces acredita una vez; antes mantiene pendiente | E-H4-01: extracto antes/después y webhook duplicado sin segundo abono | HECHO |
| H4.S1.M2 | Validar webhooks y estado del proveedor | Dada firma inválida o estado contradictorio, cuando llega el mensaje, entonces no acredita y abre discrepancia | E-H4-02: evidencia de cero cambios de saldo y alerta correlacionada | HECHO |
| H4.S1.M3 | Ejecutar retiro con retención | Dado retiro y transferencia simultáneos, cuando compiten por el mismo saldo, entonces no exceden disponible | E-H4-03: prueba concurrente y reconciliación del resultado | HECHO |
| H4.S1.M4 | Resolver pago con resultado desconocido | Dado timeout tras liquidación, cuando se recupera la conexión, entonces consulta referencia y evita segundo envío | E-H4-04: proveedor con una sola liquidación y ledger coincidente | HECHO |
| H4.S1.M5 | Transferir por QR interno | Dado QR válido, cuando el usuario confirma destinatario e importe, entonces transfiere una vez y entrega comprobante | E-H4-05: prueba de QR vencido, alterado y reutilizado según su modalidad | HECHO |
| H4.S1.M6 | Diferenciar QR interno e interoperable | Dado un QR bancario, cuando no existe proveedor habilitado, entonces no se afirma interoperabilidad ni se procesa como usuario interno | E-H4-06: verificación de tipos, rutas y mensajes del cliente | HECHO · 2026-12-08 `yarn vitest run pruebas/qr-interno-vs-interoperable.spec.ts` (packages/simulado) → 9/9 (tipos, rutas y mensajes; `evidencia/cierre-20261208/H4.S1.M6-spec-qr-cliente.log`). No cubierto: la prueba Dart hermana `apps/movil/test/unidad/errores_qr_test.dart` no se ejecutó (sin Flutter en esta sesión) |
#### H5. Administradores, grupos, invitaciones y membresías

##### H5.S1. Implementar autoridad y pertenencia

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H5.S1.M1 | Completar solicitud de habilitación | Dado usuario identificado, cuando solicita ser admin, entonces crea expediente único consultable | E-H5-01: expediente persistido y rechazo de duplicidad activa | HECHO |
| H5.S1.M2 | Resolver habilitación humana | Dado aprobador autorizado, cuando aprueba o rechaza, entonces guarda motivo y versión; solicitante no puede autoaprobarse | E-H5-02: matriz de permisos ejercitada y resolución auditable | HECHO |
| H5.S1.M3 | Crear grupo y asignar creador | Dado admin habilitado, cuando crea, entonces grupo y rol del creador quedan consistentes; sin habilitación se rechaza | E-H5-03: prueba de fallo intermedio sin grupo huérfano | HECHO |
| H5.S1.M4 | Emitir y consumir invitación única | Dado token aleatorio vigente, cuando dos peticiones intentan consumirlo, entonces solo una lo consume | E-H5-04: prueba atómica, expiración y revocación sin token en logs | HECHO |
| H5.S1.M5 | Solicitar ingreso y registrar propuesta | Dado candidato elegible, cuando admin propone aceptar o rechazar, entonces queda pendiente del backoffice | E-H5-05: propuesta persistida sin activar membresía | HECHO |
| H5.S1.M6 | Ejecutar la resolución final | Dada decisión humana aceptada, cuando se procesa dos veces, entonces activa una membresía; rechazo no activa ninguna | E-H5-06: resolución, evento y membresía correlacionados | HECHO |
| H5.S1.M7 | Revisar decisiones y sustituir administrador | Dada revisión o suspensión, cuando se procesa, entonces crea nueva resolución y mantiene obligaciones existentes identificadas | E-H5-07: historial completo y procedimiento de continuidad del grupo | HECHO |

Tokens: generador criptográfico con al menos 128 bits de entropía; preferir 256 bits. Guardar hash con protección adicional gestionada como secreto, no token en texto plano. Limitar intentos, vigencia y ámbito. Evitar token en logs, analítica y cabeceras de referencia de enlaces; si un enlace lo transporta, canjearlo inmediatamente y retirarlo de la navegación. Invitación consumida crea una solicitud, no aprobación. Reemisión revoca o conserva la anterior según regla explícita, nunca accidentalmente.

#### H6. Motor explicable y auditoría de decisiones

##### H6.S1. Recomendar sin desplazar al backoffice

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H6.S1.M1 | Definir entradas mínimas y procedencia | Dado un dato de riesgo, cuando se usa, entonces tiene origen, fecha, consentimiento aplicable y calidad | E-H6-01: diccionario de variables y variables excluidas | HECHO |
| H6.S1.M2 | Implementar reglas versionadas | Dado el mismo snapshot y política, cuando se evalúa, entonces devuelve recomendación y razones reproducibles | E-H6-02: casos deterministas con versión y explicación | HECHO |
| H6.S1.M3 | Manejar SIN_DATOS y caída del motor | Dada información insuficiente, cuando se evalúa, entonces informa incertidumbre sin rechazo automático | E-H6-03: caso de revisión manual disponible y membresía no activada | HECHO |
| H6.S1.M4 | Registrar apartamiento humano | Dada recomendación de rechazo, cuando BO acepta con motivo, entonces conserva ambas decisiones y autor efectivo | E-H6-04: evidencia de decisión final humana y efecto consistente | HECHO |
| H6.S1.M5 | Proteger y consultar bitácoras | Dada resolución registrada, cuando alguien intenta modificarla, entonces se impide y la revisión usa nuevo registro | E-H6-05: verificación de permisos y detección de alteración de evidencia | HECHO |

Primera versión: reglas comprensibles sobre identidad verificada, cumplimiento de obligaciones, exposición agregada, concentración, incidentes confirmados y capacidad. No inventar una probabilidad de impago a partir de puntos. No usar atributos sensibles ni proxies sin justificación; no usar reclamos como sanción automática. La evaluación de equidad y utilidad se revisa con datos adecuados y base permitida. No entrenar y validar sobre el mismo período ni ignorar que no se observa el resultado de solicitantes rechazados.

#### H7. Activación, calendario y sorteo

##### H7.S1. Comprometer un ciclo que pueda cumplirse

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H7.S1.M1 | Congelar reglas, roster y calendario | Dado grupo listo, cuando se prepara activación, entonces contratos, aportes, fechas y zona horaria quedan versionados | E-H7-01: snapshot y rechazo de edición incompatible posterior | HECHO |
| H7.S1.M2 | Reservar capacidad empresarial | Dados dos grupos que compiten por capacidad, cuando activan simultáneamente, entonces no sobreasignan respaldo | E-H7-02: prueba de concurrencia y reserva identificada por ciclo | HECHO |
| H7.S1.M3 | Validar calendario y cortes | Dado feriado o vencimiento local, cuando se calcula, entonces la fecha contractual y la de liquidación se muestran explícitas | E-H7-03: casos de calendario con UTC y America/La_Paz | HECHO |
| H7.S1.M4 | Ejecutar sorteo verificable | Dado roster congelado, cuando se sortea, entonces cada miembro aparece una vez y existe un solo resultado vigente | E-H7-04: reconstrucción autorizada del resultado y prueba de reinicio | HECHO |
| H7.S1.M5 | Evitar repetición selectiva del sorteo | Dado resultado inconveniente o fallo tras persistir, cuando se reintenta, entonces devuelve el original y registra el intento | E-H7-05: prueba de prohibición de reroll y cronología de compromiso | HECHO |

Usar una permutación uniforme con aleatoriedad criptográfica y protocolo auditado de compromiso/revelación. La evidencia debe impedir elegir semillas después de conocer resultados o abortar repetidamente hasta favorecer a alguien. No registrar un secreto prematuramente ni prometer verificabilidad pública sin un diseño que la permita. Los tests estadísticos ayudan a detectar errores, pero no prueban por sí solos ausencia de manipulación.

#### H8. Aportes, respaldo empresarial y entrega completa

##### H8.S1. Cumplir el pozo en cada turno

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H8.S1.M1 | Generar y cobrar obligaciones | Dado ciclo activo, cuando vence un aporte, entonces identifica titular, turno, monto y estado sin duplicación | E-H8-01: calendario de obligaciones y conciliación de cobros | HECHO |
| H8.S1.M2 | Calcular faltante al corte | Dado pozo Bs 6.000 y Bs 5.000 confirmados, cuando cierra el corte, entonces solicita Bs 1.000 de empresa | E-H8-02: cálculo con pendientes excluidos y referencias de aportes | HECHO |
| H8.S1.M3 | Aplicar cobertura empresarial | Dada reserva financiada, cuando cubre, entonces mueve fondos corporativos y conserva exposición y responsable | E-H8-03: asientos y evidencia de caja respaldando el movimiento | HECHO |
| H8.S1.M4 | Entregar el pozo completo | Dado fondeo completo, cuando liquida, entonces beneficiario recibe Bs 6.000 de principal una sola vez | E-H8-04: ledger, confirmación externa y comprobante coincidentes | HECHO |
| H8.S1.M5 | Tratar aporte tardío y recuperación | Dada cobertura anterior, cuando entra aporte tardío, entonces aplica la regla contractual sin doble cobro ni doble entrega | E-H8-05: trazabilidad de recuperación y saldo de exposición actualizado | HECHO |
| H8.S1.M6 | Gestionar falta extraordinaria de caja | Dado respaldo insuficiente sobre compromiso existente, cuando se detecta, entonces abre incidente, conserva deuda y ejecuta contingencia | E-H8-06: simulacro con responsables, obligaciones y comunicación verificables | HECHO |

No cancelar una obligación ya asumida mediante un cambio de bandera ni convertir el impago de una comisión en descuento oculto del pozo. Si la empresa no puede financiar la promesa, impedir nuevos grupos y escalar los existentes; la tecnología no crea capital. La recuperación frente a un miembro requiere título válido, reglas de cobro y debido proceso; cubrir un faltante no autoriza automáticamente sanciones ni préstamos forzosos.

#### H9. Ofertas y compraventa del derecho al turno

##### H9.S1. Negociar con titularidad y liquidación consistente

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H9.S1.M1 | Definir objeto contractual de la cesión | Dado turno por cobrar, cuando se ofrece, entonces se distingue derecho cedido de aportes y membresía | E-H9-01: ficha contractual y escenarios de responsabilidad | HECHO |
| H9.S1.M2 | Crear y publicar oferta | Dado titular válido, cuando fija precio, entonces valida moneda, vigencia, cargos y ausencia de otra oferta activa incompatible | E-H9-02: pruebas de titular ajeno, turno pagado y oferta duplicada | HECHO |
| H9.S1.M3 | Mostrar ofertas elegibles | Dado comprador, cuando consulta, entonces ve monto, fecha, precio, cargos y restricciones sin datos privados innecesarios | E-H9-03: captura y respuestas filtradas según permisos | HECHO |
| H9.S1.M4 | Reservar oferta y saldo concurrentemente | Dados dos compradores, cuando compran simultáneamente, entonces uno obtiene reserva y el otro respuesta consistente | E-H9-04: prueba concurrente con una sola reserva y sin retenciones huérfanas | HECHO |
| H9.S1.M5 | Liquidar pago y cambio de titular | Dada reserva válida, cuando la saga termina, entonces vendedor cobra y comprador recibe el derecho una vez | E-H9-05: ledger, titularidad y eventos coincidentes tras reinicio | HECHO |
| H9.S1.M6 | Resolver vencimiento, cancelación y disputa | Dada compra en curso, cuando compite con cancelación, entonces una transición vence según versión y se resuelven retenciones | E-H9-06: prueba de carreras en el punto de liquidación | HECHO |

La oferta expira antes del punto de cierre de beneficiario del turno. Una cesión no cambia por sí sola deudor de aportes, administrador ni membresía. Si el comprador debe ser miembro, pasar por el mismo backoffice antes de comprar. Descuento de precio no se anuncia como rentabilidad segura. No habilitar reventas encadenadas o fraccionamiento hasta tener alcance contractual y contable específico.

#### H10. Inversiones voluntarias, DPF, fondos y rescates

##### H10.S1. Acceder a productos diferenciados mediante aliado

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H10.S1.M1 | Modelar producto, emisor y condiciones | Dado DPF o fondo, cuando se consulta, entonces identifica titularidad, riesgo, costos, plazo y fuente de datos | E-H10-01: contratos y pantallas diferenciadas con fecha de cotización | HECHO |
| H10.S1.M2 | Capturar consentimiento y enviar orden | Dado saldo libre, cuando invierte voluntariamente, entonces reserva importe y guarda condiciones aceptadas | E-H10-02: prueba de saldo retenido y consentimiento versionado | HECHO |
| H10.S1.M3 | Confirmar posición sin duplicar saldo | Dada confirmación del proveedor, cuando se procesa, entonces reconoce depósito o cuotas y elimina disponibilidad del importe enviado | E-H10-03: conciliación de posición, efectivo y operación | HECHO |
| H10.S1.M4 | Calcular y mostrar DPF | Dados principal, tasa y base contractual, cuando devenga, entonces distingue devengado, pagado, impuestos y vencimiento | E-H10-04: cálculo independiente y liquidación simulada al vencimiento | HECHO |
| H10.S1.M5 | Valorar cuotas de fondo | Dadas cuotas y valor publicado, cuando actualiza, entonces muestra fecha, variación y eventual pérdida sin promesa fija | E-H10-05: caso de caída de valor y dato desactualizado visible | HECHO |
| H10.S1.M6 | Solicitar y liquidar rescate | Dado producto con plazo de rescate, cuando se solicita, entonces informa corte y mantiene pendiente hasta confirmación de fondos | E-H10-06: rescate demorado y rechazo de doble disponibilidad | HECHO |
| H10.S1.M7 | Mantener inversión de grupos desactivada | Dado saldo afectado a pozo, cuando se intenta invertir, entonces rechaza; una simulación separada permite comparar caja | E-H10-07: prueba del bloqueo y cálculo comparativo mínimo propio | HECHO |

No habilitar rescate anticipado de un DPF que no lo permita. Donde exista, mostrar penalización e impuestos según contrato y validación fiscal. La posibilidad de obtener liquidez vendiendo o cediendo un instrumento es distinta de cancelarlo con el emisor. Las cuotas pendientes de rescate dejan de estar libres para nuevas órdenes según la regla del administrador.

#### H11. Comisiones, intereses y participación en rentabilidades

##### H11.S1. Cobrar y distribuir con base comprobable

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H11.S1.M1 | Cotizar tarifa antes de confirmar | Dada operación gravada por servicio, cuando se confirma, entonces usuario vio importe, base, impuestos y neto con versión | E-H11-01: cotización y cargo coincidentes, incluida expiración | HECHO |
| H11.S1.M2 | Contabilizar y revertir cargos | Dada operación fallida según contrato, cuando corresponde devolución, entonces revierte cargos una vez mediante asiento nuevo | E-H11-02: extracto de operación y contrapartidas fiscales aplicables | HECHO |
| H11.S1.M3 | Distribuir intereses confirmados | Dado interés pagado por emisor, cuando se acredita, entonces coincide con titular, período y retenciones | E-H11-03: conciliación contra liquidación externa y devengo | HECHO |
| H11.S1.M4 | Calcular comisión por resultado | Dadas pérdidas previas y aportes nuevos, cuando evalúa, entonces cobra solo beneficio elegible según contrato | E-H11-04: casos de pérdida, recuperación y suscripción por lotes | HECHO |
| H11.S1.M5 | Emitir comprobantes y reporte fiscal | Dado movimiento con tratamiento definido, cuando se informa, entonces principal, comisión, impuesto e interés son separables | E-H11-05: comprobante y exportación reconciliados con ledger | HECHO |

Para una eventual comisión de éxito, definir referencia, períodos, marca máxima previa neta de comisión, tratamiento de entradas/salidas y cristalización. Ejemplo sintético: 100 cuotas, marca previa 110, valor antes de éxito 112 y 10% sobre incremento elegible generan Bs 20; cuota neta 111,80. No convertir este ejemplo en tarifa comercial. Si el producto aliado no admite ese cargo, la funcionalidad real permanece inhabilitada o se utiliza otra remuneración expresamente permitida y contratada.

#### H12. Interfaces completas y comunicación al usuario

##### H12.S1. Completar app y backoffice con estados verificables

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H12.S1.M1 | Conectar bandejas de grupos y admisiones | Dado participante/admin/BO, cuando entra, entonces ve sus acciones, autoridad y estado real | E-H12-01: recorrido por roles sin acciones ajenas disponibles | HECHO |
| H12.S1.M2 | Separar saldos y posiciones | Dado dinero retenido, invertido o del grupo, cuando consulta saldo, entonces no aparece como gastable personal | E-H12-02: capturas con cifras reconciliadas y etiquetas claras | HECHO — dec11 lote12: billetera del titular con dinero retenido contra el stack real, 3 viewports × claro/oscuro, capturas MIRADAS (390 oscuro, 1440 claro): disponible Bs 500,00 «Sin separar», retenido Bs 900,00 «No gastable», total Bs 1.400,00, con aviso de que el dinero de grupo e invertido no es gastable personal; sin desborde, sin 4xx ni errores de consola (`docs/trabajo/2026-12-10-dec11-lote12/evidencia/H12.S1.M2-billetera-matriz.json`). Cuadre contra el mayor (`docs/trabajo/2026-12-10-dec11-lote12/evidencia/H12.S1.M2-conciliacion.txt`): usuarios 7.039,50 = 2.1.01, grupos 3.500,00 = 2.1.02, fondo 100,00 = 2.1.03, ingresos 8,81 = 4.1.01, impuestos 1,69 = 1,37 + 0,32; 38 asientos, 0 descuadrados. |
| H12.S1.M3 | Completar estados de red y recuperación | Dado timeout, offline o éxito no confirmado, cuando vuelve, entonces consulta la operación y evita duplicarla | E-H12-03: sesión de navegación con recuperación y persistencia | HECHO |
| H12.S1.M4 | Verificar accesibilidad y adaptación | Dado móvil/escritorio, teclado y lector, cuando opera los flujos críticos, entonces mantiene foco, semántica y objetivos utilizables | E-H12-04: evidencia WCAG 2.2 AA y revisión móvil según plataforma | HECHO — dec11 lote18 (2026-12-11), evidencia en `docs/trabajo/2026-12-11-dec11-lote18/evidencia/` y reporte en `docs/trabajo/2026-12-11-dec11-lote18/REPORTE.md`. Web (`apps/web`), portal del socio y backoffice con Playwright + axe-core (sin dependencia nueva: `axe-core` ya está en el lockfile): 0 violaciones serious/critical en claro y oscuro sobre ingreso, inicio, billetera, retiro, modal de productos, cola KYC y ficha, conciliación de custodia (formulario y diálogo); recorrido SOLO con teclado (Tab/Shift+Tab/Enter/Escape) con foco visible en cada parada, orden y foco atrapado en los modales; `ariaSnapshot` de Chromium como doble declarado del lector de pantalla (regla 65). App Flutter: `test/a11y/flujos_criticos_a11y_test.dart` con `androidTapTargetGuideline`, `iOSTapTargetGuideline`, `labeledTapTargetGuideline`, `textContrastGuideline` y `bySemanticsLabel` en ingreso, alta, inicio, grupo, aporte, pago con QR y retiro, en claro y oscuro, más el caso inválido que prueba que las guías fallan. Defectos del producto hallados y arreglados con su prueba: (1) el foco se perdía en `<body>` al pasar del paso de credenciales al del código en el ingreso del backoffice y del portal (`packages/ui/src/foco/foco.ts`); (2) `ap-monto` ponía `aria-label` sobre un elemento sin rol y la cifra visible es `aria-hidden`: los importes quedaban mudos para un lector (ahora `role="img"`, kill-test en `kill-test-monto-sin-rol.txt`). NO ejercita: TalkBack/VoiceOver reales en un teléfono ni zoom/reflujo al 400 %; el árbol de Chromium y la semántica de Flutter son dobles del lector. Supuesto a confirmar con Pablo: ninguno de negocio.
| H12.S1.M5 | Verificar visualmente los flujos | Dadas pantallas y estados tocados, cuando se revisan, entonces no hay recortes, superposiciones o errores de consola/red sin explicar | E-H12-05: capturas inspeccionadas por viewport y tema admitido | HECHO |

Pantallas mínimas: saldo y extracto; recarga; retiro; confirmar QR; solicitud de admin; creación y activación de grupo; invitación; solicitud y estado; propuesta admin; bandeja BO con evidencia; sorteo y calendario; aportes; entrega y cobertura; mercado de turnos; confirmación de cesión; catálogo de inversión; detalle de posición; rescate; comisiones e intereses; reclamo. No añadir controles técnicos del mock a esas pantallas.

Al ejecutar cambios visuales, aplicar las skills correspondientes de Flutter, estado UX, accesibilidad, responsive y prueba visual. Leer las instrucciones vigentes en ese momento; este plan no acredita que se hayan aplicado a una implementación aún inexistente.

#### H13. Conciliación, privacidad, seguridad y continuidad

##### H13.S1. Operar y recuperar sin perder obligaciones

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H13.S1.M1 | Conciliar ledger, proveedor y banco | Dada diferencia o movimiento huérfano, cuando concilia, entonces identifica causa, responsable y resolución sin fabricar abonos | E-H13-01: lote con tres fuentes y discrepancias resueltas por evidencia | HECHO |
| H13.S1.M2 | Probar permisos y aislamiento | Dado usuario de otro grupo/ámbito, cuando intenta leer o actuar, entonces se rechaza sin revelar datos | E-H13-02: matriz de autorización negativa, incluido acceso de servicios | HECHO |
| H13.S1.M3 | Aplicar protección de datos y secretos | Dados logs, URLs y eventos, cuando se inspeccionan, entonces no contienen tokens ni PII innecesaria | E-H13-03: revisión de muestras sintéticas y rotación de secretos ensayada | HECHO |
| H13.S1.M4 | Restaurar backup y reanudar eventos | Dado punto de recuperación acordado, cuando restaura, entonces ledger y operaciones se reconcilian antes de reabrir | E-H13-04: ensayo con tiempos observados y diferencias explicadas | HECHO |
| H13.S1.M5 | Implementar alarmas y procedimientos | Dada brecha de caja, atraso, cola detenida o conciliación vencida, cuando ocurre, entonces alerta al responsable y activa procedimiento | E-H13-05: inyección de incidente y registro de respuesta | HECHO |
| H13.S1.M6 | Aplicar restricciones y reclamos con debido proceso | Dado caso en revisión, cuando se gestiona, entonces no equivale automáticamente a sanción firme o deuda ejecutable | E-H13-06: trazabilidad de reclamo, resolución y efecto permitido | HECHO |

Definir SLO por capacidad y medirlo: demora de confirmación, antigüedad de pendientes, frescura de conciliación, cumplimiento de entrega, espera de revisión humana y recuperación. No inventar SLA contractuales. Registrar fecha local y UTC; no interpretar días de mercado como días corridos sin definición.

#### H14. Recorrido integral y pruebas de fallos

##### H14.S1. Demostrar las 21 capacidades con persistencia

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H14.S1.M1 | Ejecutar ciclo feliz completo | Dado grupo sintético, cuando completa ciclo y operaciones voluntarias, entonces F01–F21 tienen evidencia y saldos conciliados | E-H14-01: reporte por capacidad con IDs y persistencia después de recarga | HECHO (2027-01-01), con el criterio cambiado por decisión del dueño («Probar lo que hoy existe», ver la nota bajo la tabla): F01, F02, F04–F09, F14, F15, F18 y F19 tienen recorrido contra la pila real; F03 quedó reemplazado por D25. F06, F07, F08 y F03: corrida 53193355628, MAL 0 ([evidencia](evidencia/H14.S1.M1-admision-20270101.txt)). Los demás: evidencia de dec11 lote12 y del 30/12 citada en la nota. F03: lo que respalda el reemplazo es la decisión D25 del dueño, citada por el ADR-072 (que sigue en estado «propuesta»): «Se elimina el organizador profesional (postulación, habilitación, contrato, evaluación, CU-90). El creador del grupo, con KYC aprobado, lo administra sin custodia»; F03 era `postularOrganizador` (CU-90) y hoy responde 410. Lo que no entra está en M6–M10. |
| H14.S1.M2 | Ejecutar grupo con mora y cobertura | Dado primer receptor que deja de aportar, cuando avanzan turnos, entonces empresa cubre y se conserva la obligación de recuperación | E-H14-02: flujo temporal con caja y exposición por turno | HECHO — `evidencia/carril-G/integracion-dinero.json`, casos `H14.S1.M2-*` (corrida del 2026-10-10, 17 PASS: el primer receptor no aporta en ningún turno; la empresa cubre, la exposición sube por turno, la recuperación se asienta una vez y el libro cuadra); no se volvió a correr en la unión |
| H14.S1.M3 | Ejecutar carreras y eventos duplicados | Dados pagos, ofertas y resoluciones concurrentes, cuando se fuerzan fallos, entonces no hay doble dinero, título o membresía | E-H14-03: matriz de fallos y resultados observados | HECHO — `evidencia/carril-G/integracion-dinero.json`, casos `H14.S1.M3-*` (corrida del 2026-10-10, 10 PASS: pagos, fondeos, ejecuciones, compras, canjes y resoluciones concurrentes y evento repetido, sin doble dinero, título ni membresía); no se volvió a correr en la unión |
| H14.S1.M4 | Ejecutar regresión contractual y visual | Dado diff final, cuando corren gates afectados, entonces clientes y UI mantienen contratos y estados | E-H14-04: salidas de runners y capturas del mismo commit | HECHO — dec11 lote12 (mismo commit): `flutter test` completo de apps/movil con Flutter 3.44.8 en Linux, 2417 verdes y 1 omitido, rc=0 (`docs/trabajo/2026-12-10-dec11-lote12/evidencia/H14.S1.M4-flutter-test.txt`; los maestros de los goldens del retiro faltaban —ignorados por .gitignore—, se generaron con --update-goldens, se miraron y se versionaron con add -f). Runners de web/backoffice/simulado en verde en el clon limpio (22/22, `docs/trabajo/2026-12-10-dec11-lote12/evidencia/H14.S1.M5-RESUMEN-clon-limpio.md`). Capturas del mismo commit: tablero de sistemas y billetera en 3 viewports × 2 temas, miradas. |
| H14.S1.M5 | Preparar paquete de entrega simulada | Dado entorno limpio soportado, cuando sigue el README, entonces reproduce el recorrido con fixtures propios | E-H14-05: ejecución desde instalación limpia y reporte de límites | HECHO — dec11 lote12: `scripts/entrega_simulada.sh` en modo completo (frontend y backend) en un clon limpio de la rama → 22 pasos PASS, «TODOS LOS PASOS EN VERDE» (`docs/trabajo/2026-12-10-dec11-lote12/evidencia/H14.S1.M5-RESUMEN-clon-limpio.md`, `H14.S1.M5-entrega.log`). Se corrigieron tres defectos que solo un clon limpio revela: faltaba generar los clientes OpenAPI, el override del ensayo no cubría conversaciones y kyc, y `verificar_rutas_frontend.py` tenía una entrada vencida; el modo backend usa en Linux el stack por jars + recorrido del ciclo central. Límite declarado: buzón, S3 y pasarelas son dobles; no corrió en la Mac de Pablo. |
| H14.S1.M6 | Ofertar, vender y comprar un turno con precio (F10–F13) | Dado un turno, cuando se vende, entonces se liquida una sola vez con su precio | Recorrido contra la pila real | BLOQUEADO — DECISION_REQUIRED (dueño): no existe en el producto. La subasta y el mercado de `entregas` se retiraron y sus operaciones responden 410 (`../2026-11-21-tanda2-l2/REPORTE.md`, L2.S1.M1). |
| H14.S1.M7 | Invertir y pedir rescate (F16, F17) | Dado saldo, cuando se invierte y se rescata, entonces el libro cuadra | Recorrido contra la pila real | BLOQUEADO — DECISION_REQUIRED (dueño, con Contabilidad): ordenar está apagado (ADR-094). Lo cubre `CU121ApagadoTest`: con el interruptor apagado la orden se rechaza con AP-CU121-09 y el rescate con AP-CU124-08. |
| H14.S1.M8 | Pagar intereses y cobrar regalía (F20, F21) | Dada una rentabilidad, cuando se liquida, entonces intereses y comisión quedan separados | Recorrido contra la pila real | BLOQUEADO — DECISION_REQUIRED (dueño): esperan la base legal (H15). |
| H14.S1.M9 | Avisar el resultado de la admisión (parte de F06) | Dada una solicitud resuelta, cuando backoffice decide, entonces la persona recibe un aviso | Corrida de `scripts/ciclo_admision_recorrido.py` con avisos nuevos mayores que cero | HECHO (2027-01-01): corrida 53209891792 de `scripts/ciclo_admision_recorrido.py`, con la admisión humana encendida: avisos nuevos `aceptada=1 rechazada=1`, `MAL: 0` ([salida](../2027-01-01-aviso-admision/evidencia/recorrido.txt)). En `dev` con #1300. Hallazgo previo: se publican los 2 eventos `grupos.admision_resuelta`, ningún servicio los consume y no nace aviso. La persona rechazada no se entera. |
| H14.S1.M10 | Que los motivos de la recomendación digan solo lo medido (parte de F08) | Dada una persona sin historial, cuando se explica la recomendación, entonces no afirma zona ni grupos compartidos | Corrida del mismo guion sin esos motivos | HECHO (2027-01-01): corrida 53209891792 de `scripts/ciclo_admision_recorrido.py`, con la admisión humana encendida: motivos solo `SIN_DATOS_*`, sin zona, grupos compartidos, monto ni riesgo parecido; `MAL: 0` ([salida](../2027-01-01-aviso-admision/evidencia/recorrido.txt)). En `dev` con #1300. Hallazgo previo: a una persona nueva se le anota «hay gente de tu zona» y «ya compartiste grupo con alguien de ahi», porque las afinidades son el valor neutro (`MapeoDePostulacion`) y el corte es su promedio (`MotivoDelPuntaje`). |

**H14.S1.M1, decisión del dueño (2027-01-01): «Probar lo que hoy existe».** El CA de la tabla se conserva como estaba («F01–F21 tienen evidencia»); desde esta decisión la fila exige evidencia de lo encendido, y F10–F13, F16/F17 y F20/F21 van en M6–M8, abiertas. El aviso del resultado de la admisión (F06) y los motivos de la recomendación (F08) van en M9 y M10, también abiertas.

**Evidencia de lo que no se volvió a correr hoy:** ciclo central y saldos conciliados (F01, F04, F05, F09, F14, F19): `../2026-12-10-dec11-lote12/evidencia/H14.S1.M1-recorrido.salida.txt` y `H12.S1.M2-conciliacion.txt`, y las corridas del 30/12 (`evidencia/H14.S1.M1-*-20261230.txt`, con F02, F15 y F18).

**Texto anterior de H14.S1.M1, se conserva:** A MEDIAS — dec11 lote12. **Qué anda:** el ciclo central completo contra el stack real de 17 servicios + Kong, 18/18 PASS (alta+KYC, grupo, sorteo verificable, aportes con duplicado, periodo 2 por trabajo programado y Kafka duplicado, entrega, cuenta destino, reversa con contra-asiento, rótulos de avisos) y saldos conciliados contra el mayor con 0 asientos descuadrados (`docs/trabajo/2026-12-10-dec11-lote12/evidencia/H14.S1.M1-recorrido.salida.txt`, `H12.S1.M2-conciliacion.txt`); cubre F01, F04, F05, F09, F14 y F19 de la matriz F01–F21. **Qué no anda:** F01–F21 no tienen todos evidencia: F10–F13 (oferta, venta y compra de turno) no existen en el producto (matriz E-H1-02, decisión comercial abierta); F20 y F21 (intereses y regalía) dependen de H15 (base regulatoria, decisión de negocio, fuera de esta tanda); F02, F15, F16, F17 y F18 existen pero el guion no los recorre. **Qué falta exactamente:** (1) decisión de Pablo sobre F10–F13 y H15; (2) agregar al guion `scripts/ciclo_central_recorrido.py` los pasos de recarga con confirmación, retiro, transferencia, inversión y rescate y pegar su salida. **Dónde quedó:** rama `claude/dec11-lote12-20261210`, sin cambios de código de producto; guion verde. Comando: `bash despliegue/ensayos/ciclo_central_stack.sh && python3 scripts/ciclo_central_recorrido.py`. **2026-12-30:** recorrido otra vez contra la pila real sobre `dev`: ciclo central 17/17 PASS, ciclo completo hasta grupo FINALIZADO y variante en que alguien se va, con el libro cuadrado; y las operaciones voluntarias F02 (recarga), F15 (retiro), F18 (transferencia) 10/10 (`evidencia/H14.S1.M1-*-20261230.txt`, `scripts/ciclo_voluntarias_recorrido.py`). **Ya no falta el punto (2) salvo inversión:** F16/F17 no se pueden recorrer porque ordenar está apagado por decisión del dueño (2026-12-25, ADR-094); se comprobó que se niega (AP-CU121-01). **Sigue faltando:** F10–F13 (compraventa de turno, decisión comercial del dueño), F16/F17 (encender la inversión, lo decide el dueño con Contabilidad) y F20–F21 (H15, base regulatoria). · **2027-01-01:** sigue A MEDIAS por F10–F13, F16/F17 y F20–F21 (decisiones del dueño); esta fila tampoco cita evidencia de F03 y F06–F08 (`../2027-01-01-tareas-sueltas/REPORTE.md`).

#### H15. Habilitación regulatoria, comercial y financiera real

##### H15.S1. Convertir una capacidad simulada en servicio habilitado

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H15.S1.M1 | Cerrar mapa jurídico por operación | Dadas actividades efectivas, cuando asesores revisan, entonces identifican autorizaciones, responsables y restricciones | E-H15-01: dictamen fechado y matriz de capacidades permitidas | BLOQUEADO · DECISION_REQUIRED: ¿Quién es el asesor jurídico y qué operaciones (custodia, recargas, inversión) autoriza antes de operar con dinero real? · Registrado 2026-12-09 (D30): sigue BLOQUEADO fuera del código; depende de asesor jurídico a designar por Pablo. Mientras tanto producción es beta cerrada con pagos simulados e interruptor de servidor `aportaya.dinero-real.habilitado=false` (`despliegue/PRODUCCION-BETA.md`) |
| H15.S1.M2 | Seleccionar y contratar proveedores | Dadas ofertas documentadas, cuando se selecciona, entonces cubre custodia, liquidación, soporte, continuidad y salida | E-H15-02: comparación y contratos sin API supuesta | BLOQUEADO · DECISION_REQUIRED: ¿Qué proveedores se contratan (custodia, liquidación, QR interoperable)? Ofertas y contratos son decisión comercial, no de código · Registrado 2026-12-09 (D30): sigue BLOQUEADO fuera del código; depende de Pablo (proveedores). Mientras tanto producción es beta cerrada con pagos simulados e interruptor de servidor `aportaya.dinero-real.habilitado=false` (`despliegue/PRODUCCION-BETA.md`) |
| H15.S1.M3 | Financiar y aprobar la cobertura | Dadas obligaciones proyectadas y estrés, cuando se autoriza volumen, entonces existe capital y caja comprobable | E-H15-03: acta y evidencia de fondos, límites y fuentes de contingencia | BLOQUEADO · DECISION_REQUIRED: ¿Cuánto capital y caja compromete la empresa y con qué límite de volumen? (ADR-056 cambió quién cubre el faltante: confirmar vigencia) · Registrado 2026-12-09 (D30): sigue BLOQUEADO fuera del código; depende de Pablo / Dirección (capital). Mientras tanto producción es beta cerrada con pagos simulados e interruptor de servidor `aportaya.dinero-real.habilitado=false` (`despliegue/PRODUCCION-BETA.md`) |
| H15.S1.M4 | Validar impuestos y remuneración | Dados cargos e inversiones, cuando se revisan, entonces quedan definidos sujeto, base, retención y documento | E-H15-04: matriz fiscal aprobada por responsable competente | BLOQUEADO · DECISION_REQUIRED: ¿Quién es el responsable fiscal que aprueba sujeto, base, retención y documento de cada cargo? · Registrado 2026-12-09 (D30): sigue BLOQUEADO fuera del código; depende de responsable fiscal a designar por Pablo. Mientras tanto producción es beta cerrada con pagos simulados e interruptor de servidor `aportaya.dinero-real.habilitado=false` (`despliegue/PRODUCCION-BETA.md`) |
| H15.S1.M5 | Certificar cada adaptador real | Dada documentación del proveedor, cuando se integra, entonces pasa sandbox oficial, conciliación y controles aplicables | E-H15-05: pruebas oficiales y diferencias respecto del simulador | BLOQUEADO · DECISION_REQUIRED: Requiere credenciales y sandbox oficial del proveedor aún no contratado (depende de H15.S1.M2); el doble ya existe en `herramientas/proveedor_simulado` · Registrado 2026-12-09 (D30): sigue BLOQUEADO fuera del código; depende de proveedor contratado + equipo; no existe adaptador real. Mientras tanto producción es beta cerrada con pagos simulados e interruptor de servidor `aportaya.dinero-real.habilitado=false` (`despliegue/PRODUCCION-BETA.md`) |
Este hito puede avanzar en investigación y contratación mientras se construye la demo. Solo bloquea operaciones reales afectadas, no los hitos de desarrollo simulado. No reducirlo a marcar una casilla ni declarar una alianza como sustituto automático de autorización propia.

#### H16. Piloto, entrega operativa y cierre

##### H16.S1. Lanzar con límites y evidencia

| ID | Microtarea | CA | DoD / evidencia | Estado |
| --- | --- | --- | --- | --- |
| H16.S1.M1 | Definir lote y límites de piloto | Dada capacidad financiada y autorizada, cuando se configura piloto, entonces limita exposición y volumen con controles del servidor | E-H16-01: configuración aprobada y prueba de rechazo al excederla | HECHO · 2026-12-09 (D31, Pablo): 10 grupos vivos y 100 personas con plaza, rechazados en el servidor con códigos estables `AP-CU20-09` (`grupos.yaml`) y `AP-CU01-14` (`identidad.yaml`); parámetros `aportaya.piloto.max-grupos-vivos` / `max-personas` con procedencia (Pablo, D31, 2026-12-09). Evidencia contra Postgres real: `docs/trabajo/2026-12-09-dec2-produccion-beta/evidencia/H2.S1.M1-grupos.txt` (el 10.º entra y el 11.º no; con mutación el test falla) y `docs/trabajo/2026-12-09-dec2-produccion-beta/evidencia/H2.S1.M2-identidad.txt` (la 100.ª entra, la 101.ª no). Límite de exposición en dinero: D31 no lo define (solo volumen); no se inventó. Interpretación A1/A2 (grupo «vivo», persona «con plaza») pendiente de confirmar con Pablo |
| H16.S1.M2 | Ensayar detener nuevas obligaciones | Dado incidente, cuando se pausa admisión/activación, entonces siguen identificados pagos y compromisos existentes | E-H16-02: simulacro de parada y continuidad sin borrar obligaciones | HECHO — dec11 lote12: simulacro con el stack completo y pagos y cuotas en marcha (`docs/trabajo/2026-12-10-dec11-lote12/evidencia/H16.S1.M2-simulacro_pausa.salida.txt`): con PILOTO_MAX_GRUPOS=0 y PILOTO_MAX_PERSONAS=0 el grupo nuevo responde 422 AP-CU20-09, la cuenta nueva se rechaza, el saldo existente responde 200 y una cuota abierta se paga en pausa (201); grupos 4→4, usuarios 43→43, pagos 17→18, 0 asientos descuadrados; luego se restauran los valores. La pausa de ACTIVACIÓN (CU-69) está probada con CU69PausaDelPilotoTest 3/3 (`docs/trabajo/2026-12-10-dec6-endurecimiento/evidencia/H4.S1.M1-pausa-activacion.txt`; supuesto A3 a confirmar con Pablo). |
| H16.S1.M3 | Revisar resultados antes de ampliar | Dado período de piloto acordado, cuando se evalúa, entonces ampliación depende de conciliación, caja, fallos y reclamos | E-H16-03: acta con métricas observadas y decisión | BLOQUEADO · DECISION_REQUIRED: ¿Qué período y qué métricas fija Dirección para ampliar? Decisión de negocio · Registrado 2026-12-09: sigue BLOQUEADO; el período y las métricas de ampliación son decisión de Pablo/Dirección (D31 fija solo el tamaño del piloto) y requiere un piloto real en marcha |
| H16.S1.M4 | Cerrar reporte y transferencia | Dado alcance terminado, cuando se entrega, entonces separa implementado, probado, habilitado, pendiente y riesgos | E-H16-04: reporte con evidencia, responsables y procedimientos | BLOQUEADO · DECISION_REQUIRED: Cierra sobre un piloto realizado; depende de H16.S1.M1-M3 · Registrado 2026-12-09: sigue BLOQUEADO; cierra sobre un piloto realizado (H16.S1.M3). Lo que sí existe: `despliegue/PRODUCCION-BETA.md` con la lista de verificación y lo que falta para encender dinero real |
### 10.2 Dependencias internas y orden recomendado

`H1 → H2 → H3 → H4`; `H1/H2/H3 → H5 → H6`; `H5/H6/H2 → H7 → H8`; `H4/H7/H8 → H9`; `H2/H3/H4 → H10 → H11`; H11 también completa cargos de H4/H8/H9. H12 acompaña cada corte vertical; H13 se implementa desde los cimientos y se cierra antes de H14. `H4…H13 → H14`. `H14 + capacidades pertinentes de H15 → H16`.

No esperar al final para integrar interfaces, conciliar o registrar auditoría. El orden marca aceptación de hitos; los controles transversales se construyen con cada operación. No fijar fechas calendario hasta terminar H1 y estimar las brechas con el equipo. Las autorizaciones y contratos externos tienen incertidumbre propia y no admiten una fecha técnica inventada.

## 11. Pruebas, comandos y evidencia exigida

### 11.1 Comandos existentes observados

Desde el backend, en el entorno soportado por su README:

```powershell
.\gradlew.bat verificar
.\gradlew.bat e2eTest
```

Desde el frontend, después de instalar según su lockfile y preparar servicios:

```powershell
yarn lint
yarn typecheck
yarn test:front
yarn test:a11y
yarn build
yarn humo:recorrido
```

Son referencias de tareas existentes, no ejecuciones realizadas al escribir este plan. Las pruebas de integración necesitan la infraestructura y migraciones correspondientes; jOOQ requiere la base preparada según el repositorio. Primero ejecutar los gates dirigidos al cambio, después los gates de cierre requeridos. Una tarea agregada que no descubre pruebas o un `echo` en a11y no acredita cobertura de una pantalla. Añadir los casos faltantes en el runner real de cada módulo.

### 11.2 Matriz mínima de escenarios adversos

| Escenario | Resultado necesario |
| --- | --- |
| Doble clic en recarga/compra/retiro | Un efecto; respuesta recuperable |
| Misma clave con monto diferente | Rechazo explícito |
| Webhook falsificado o repetido | Cero abonos indebidos |
| Pago exitoso y timeout local | Consulta y conciliación; no pago duplicado |
| Mensaje fuera de orden | No retrocede un estado confirmado sin transición válida |
| Caída entre resolución y efecto | Resolución conservada y efecto reanudable |
| Token consumido concurrentemente | Una solicitud vinculada al canje válido |
| Usuario ajeno a grupo | Sin lectura o mutación no autorizada |
| Admin propone aceptar y BO rechaza | No se activa membresía |
| Algoritmo rechaza y BO acepta | Decisión humana trazable, con restricciones aplicables respetadas |
| BO tarda o motor no tiene datos | Pendiente/revisión; nunca autoaceptación |
| Dos activaciones consumen la misma reserva | Una reserva válida por capacidad disponible |
| Faltante al corte | Cobertura empresarial y entrega completa |
| Aporte entra tras cubrir | Recuperación sin duplicar el pozo |
| Compra compite con cancelación o pago del turno | Un propietario y una liquidación coherentes |
| Inversión pendiente | Ni efectivo libre ni posición ficticia |
| Rescate demorado o suspendido según contrato | Estado y plazo informados; no saldo inventado |
| Caída de valor de cuota | Pérdida visible y comisión de éxito no indebida |
| Nueva inversión después de pérdida | Aporte no clasificado como rendimiento |
| Reinicio y restauración | Obligaciones y asientos conciliados antes de reapertura |

### 11.3 Paquete de evidencia por flujo

Incluir commit, ambiente, hora, actor sintético, entrada, resultado esperado, resultado observado, IDs de operación/decisión, salida del runner, comprobación persistente, correlación de eventos, asientos pertinentes y capturas cuando haya UI. Evitar exponer datos reales. Registrar también pruebas fallidas y correcciones relevantes.

Niveles de evidencia: WRITTEN, RUNS, TESTED, VERIFIED y REGRESSION_VERIFIED. El nivel de un área cambia cuando cambia su implementación. Una demo contra un mock de contrato no prueba liquidación ni conciliación real. Una prueba en sandbox tampoco autoriza producción.

## 12. Decisiones pendientes y condiciones de habilitación

| Decisión | Responsable propuesto | Valor para simulación | Bloquea dinero real en |
| --- | --- | --- | --- |
| Alcance de autorización propia y aliados | Dirección + asesoría boliviana | Proveedores ficticios identificados | Todas las operaciones afectadas |
| Naturaleza y exigibilidad del respaldo | Dirección + legal + finanzas | Empresa cubre todo faltante del escenario | Activación de grupos garantizados |
| Capital, caja y límites agregados | Finanzas + órgano de gobierno | Reserva sintética declarada | Nuevos compromisos de cobertura |
| Comisión de servicio, impuestos y facturación | Producto + finanzas + fiscal | Tabla sintética versionada | Cobros reales |
| Cesión, aportes pendientes y comprador permitido | Producto + legal | Solo derecho; vendedor conserva aportes | Mercado real de turnos |
| Titularidad y custodia | Legal + proveedor | Cuentas ficticias separadas | Recibir, mantener o invertir fondos |
| Plazos, tasas, cuotas y rescates | Banco/SAFI + producto | Supuestos con fecha y etiqueta demo | Productos reales de inversión |
| Comisión sobre ganancias | Legal + fiscal + aliado | Fórmula ilustrativa desactivada en real | Ese cargo |
| Inversión del dinero de grupos | Dirección + legal + riesgo + participantes según estructura | Desactivada | Uso de esos fondos |
| Retención de evidencia y derechos de datos | Legal + seguridad | Política de pruebas sin PII real | Conservación productiva |
| SLA, RPO/RTO y guardias | Operaciones + proveedor | Objetivos de ensayo, no promesas | Lanzamiento con compromiso contractual |

Las recomendaciones pueden avanzar en código con configuración sintética. Una decisión pendiente no se resuelve poniendo un número comercial supuesto en producción. No solicitar nuevas aprobaciones para tareas reversibles de implementación ya autorizadas; pedir las decisiones reales que falten cuando exista un resultado concreto que evaluar.

## 13. Criterios de cierre

### Entrega A — Producto integrado en entorno simulado

- F01–F21 cubiertos por servicios persistentes y clientes conectados.
- Mock externo con estados y fallos; contratos de clientes compatibles.
- Ledger, auditoría humana, sorteo, garantía y conciliación demostrados.
- Pruebas de concurrencia, reintentos, permisos, recuperación y recorrido aprobadas.
- Accesibilidad y evidencia visual de las interfaces modificadas.
- Documentación corregida, instalación reproducible y pendientes legales explícitos.
- No existe dependencia de los otros dos carriles.

### Entrega B — Capacidades habilitadas para dinero real

- Cada capacidad tiene autorización, contrato, financiación, proveedor y evidencia aplicables.
- Adaptadores reales certificados y reconciliados.
- Personal, soporte, alarmas, reclamos y contingencia preparados dentro de este carril.
- Piloto acotado y decisión de ampliación basada en resultados.
- Lo no habilitado aparece claramente como no disponible; no se anuncia como lanzado.

La entrega A puede finalizar mientras la B tiene requisitos externos pendientes. El objetivo de operar de verdad no se declara completo con una demo. Reportar por capacidad: implementada, verificada con simulador, verificada con proveedor y habilitada.

## 14. Fuentes y trazabilidad de recomendaciones

Base de investigación: `C:/Users/Usuario/Downloads/Entrypoint-GitHUb/Pasanaku/investigacion/2026-10-07-modelo-financiero/INFORME.md`, con cálculos reproducibles y documentos conservados. Este plan incorpora sus conclusiones esenciales y no exige abrir ese archivo para ejecutarse.

Las fuentes siguientes sustentan la necesidad de definir autorización, pagos e inversión; no certifican por sí mismas la situación jurídica particular de Pasanaku. La base documental detallada fue consultada el 7 de octubre de 2026. Al preparar este plan se reabrió el índice del BCB; los intentos de reabrir dos PDF de ASFI no completaron la descarga, por lo que se conserva expresamente el corte documental anterior. Revalidar versiones antes de una decisión regulatoria o lanzamiento.

- [ASFI: restricciones sobre actividad financiera no autorizada](https://www.asfi.gob.bo/sites/default/files/2025-07/Normativa%20vigente%20sobre%20actividad%20financiera%20ilegal.pdf): analizar las operaciones efectivas y permisos correspondientes.
- [ASFI: RNSF, Libro 1, Título II](https://servdmzw.asfi.gob.bo/circular/Textos/L01T02.pdf) y [Circular 945/2026](https://servdmzw.asfi.gob.bo/circular/Circulares/ASFI_945.pdf): revisar régimen de ETF y servicios; una prueba controlada no equivale a licencia definitiva.
- [ASFI: RNMV, Libro 5, Título I](https://servdmzw.asfi.gob.bo/CircularValores/Textos/L05T01.pdf): revisar administración, distribución, publicidad y comisiones de fondos.
- [BCB: reglamentos de pagos](https://www.bcb.gob.bo/?q=reglamentos) y [RD 140/2025](https://www.bcb.gob.bo/webdocs/sistema_pagos/RD140%202025%20MOD%20RSPIEPCL.pdf): clasificar el instrumento, autorizaciones y límites; no fijar un límite monetario histórico en código.
- [UIF: normativa externa](https://www.uif.gob.bo/index.php/normativa-externa/): identificar obligaciones por sujeto y servicio.
- [SIN: compendio tributario](https://www.impuestos.gob.bo/index.php/compendio-tributario-actualizado/): cerrar tratamiento por titular, producto y hecho imponible.
- [Investigación sobre círculos de ahorro](https://arxiv.org/abs/2203.12486): contexto económico de asignación y negociación; no autoriza una oferta ni prueba rentabilidad.

## 15. Instrucción de arranque para quien ejecute este carril

> Ejecuta exclusivamente el carril principal. Empieza por H1 y registra el plan en la ubicación de trabajo exigida por el repositorio elegido. Preserva cambios locales. Reutiliza componentes y contratos existentes después de inspeccionarlos. Implementa cortes verticales con ledger, auditoría y pruebas desde el inicio. Usa proveedores simulados para cerrar todos los flujos mientras se resuelven los requisitos de operación real. Mantén al backoffice como autoridad humana final de admisión. No dependas del laboratorio ni del kit de evidencias accesorios. Cada cierre debe mostrar lo ejecutado, lo observado, los límites y lo pendiente; no declarar completa una capacidad apoyándose únicamente en un mock estático.

## Registro de ejecucion autorizada

Solicitud: implementar los tres planes completos. Inicio: 2026-10-08. Se preservan cambios locales existentes. Backoffice final humano, pozo completo y proveedores simulados son invariantes. Las autorizaciones y financiacion reales se documentaran con evidencia externa y no se fabricaran.

Kill-test inicial: administrador sin habilitacion no crea grupo; propuesta del administrador no activa membresia; webhook duplicado no duplica saldo.

Frontera: cada servicio solo escribe su esquema, efectos locales y outbox en transaccion; consultas remotas fuera de transaccion; compensaciones y reintentos idempotentes. La autorizacion del usuario incluye implementar estos cambios reversibles sin una nueva confirmacion.

## H17 — Retomada 2026-10-12: verificar y cerrar los carriles P, Q, R y T (escritos sin compilar)

Registro: sesión Claude (rama `claude-marcelo/affectionate-heisenberg-nzjzml`, Backend y Frontend). Parte del relevo `RELEVO-CODEX.md` §6 pasos 1–3 y 6. El contenedor tiene 16 GB, Docker y Postgres 16, así que lo que Windows no pudo correr por RAM se corre aquí.
Alcance IN: compilar, formatear, probar y corregir lo escrito por P/Q/R/T; regenerar clientes; gates `verificar_*.py`; actualizar PLAN/REPORTE.
Alcance OUT: servidor TEST (Contabo; la clave SSH está solo en el equipo del dueño), APK/TestFlight, decisiones de §8 del relevo.
**CA:** Dado el código WIP de P/Q/R/T, cuando se compila y se prueba por servicio, entonces cada carril queda con compilación RC 0 y pruebas en verde medidas desde `build/test-results/*.xml`, o con la falla clasificada (regla 80.4) y registrada.
**DoD:** salidas literales en `evidencia/carril-H17/`; peldaño declarado por área; `REPORTE.md` actualizado.
**Estado:** A MEDIAS (S7.M3 depende de la clave SSH del dueño; simulado en 3 niveles, ver su fila)

### H17.S1 — Entorno de verificación
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H17.S1.M1 | Integrar las ramas del relevo (cierre) en la rama de trabajo | La rama contiene los commits WIP de P/Q/R/T y no tiene marcas de conflicto | `git log --oneline origin/justin/feature/cierre-endurecimiento-2026-10-08..HEAD` incluye el merge; `git grep -n '^<<<<<<<'` vacío | HECHO |
| H17.S1.M2 | Postgres 16 desechable con `sql/aplicar.sql` aplicado | `aplicar.sql` termina con RC 0 | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` → RC 0 | HECHO · `evidencia/carril-H17/aplicar.log`: RC 0, 436 tablas |
| H17.S1.M3 | `generarClientes compileJava compileTestJava` de todos los servicios | RC 0 | `./gradlew generarClientes compileJava compileTestJava` → BUILD SUCCESSFUL | HECHO · `evidencia/carril-H17/compilar-6.log` RC 0; `generar-clientes.log` RC 0 sin diff |

### H17.S2 — Carril P (grupos, tarifas, identidad)
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H17.S2.M1 | `spotlessApply` y `spotlessCheck` de grupos, tarifas e identidad | check en verde | `./gradlew :servicios:{grupos,tarifas,identidad}:spotlessCheck` → RC 0 | HECHO · `evidencia/carril-H17/spotless-apply.log`; `spotlessCheck` en `regresion-completa.log` |
| H17.S2.M2 | Pruebas de grupos, tarifas e identidad (test, webTest, integrationTest, testBarrido) | 0 fallas, conteo desde XML | `python .../xml_conteo.py` por servicio | HECHO · grupos 385, tarifas 140, identidad 274 (XML); fallos hallados y corregidos: ver REPORTE |
| H17.S2.M3 | Ensayo de `politica_invitacion_test.sh` contra Postgres desechable, dos corridas | segunda corrida «cambios: 0» | salida de las dos corridas | HECHO · `evidencia/carril-H17/politica-invitacion-ensayo.log`: antes ENLACE=false, despues true, 2.a corrida «cambios: 0» (sobre un DOBLE declarado del estado de TEST) |

### H17.S3 — Carril Q (nucleo-financiero, aportes, entregas)
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H17.S3.M1 | `spotlessCheck` de nucleo-financiero, aportes y entregas | RC 0 | `./gradlew :servicios:{nucleo-financiero,aportes,entregas}:spotlessCheck` | HECHO · spotlessCheck verde en la regresion completa |
| H17.S3.M2 | Pruebas de nucleo-financiero, aportes y entregas | 0 fallas, conteo desde XML | `xml_conteo.py` por servicio | HECHO · `evidencia/carril-H17/pruebas-Q2.log` BUILD SUCCESSFUL; nucleo 581, aportes 187, entregas 212 (XML) |

### H17.S4 — Carril R (erp, publicidad)
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H17.S4.M1 | Compilación, formato y pruebas de erp y publicidad con el esquema aditivo (`clave_idempotencia` en `pago_a_proveedor`) | 0 fallas; `r_upgrade.sh` aplica sobre base poblada y es idempotente | `./gradlew :servicios:{erp,publicidad}:test integrationTest` + dos corridas de `r_upgrade.sh` | HECHO · `evidencia/carril-H17/pruebas-R.log` BUILD SUCCESSFUL; erp 135, publicidad 75; `evidencia/carril-H17/r-upgrade.log`: columna + UNIQUE aditivos, 2.a corrida 0 cambios |

### H17.S5 — Clientes, web, backoffice y gates
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H17.S5.M1 | Clientes regenerados y `packages/simulado` en verde | `generarClientes` sin diff pendiente tras commitear; vitest verde | `yarn` en `packages/simulado` | HECHO · `evidencia/carril-H17/js-test-front.log`: simulado 261, tokens 15, dominio-cliente 44, tutoriales 9 |
| H17.S5.M2 | Web y backoffice compilan y sus pruebas pasan | tsc/lint/vitest RC 0 | comandos de `package.json` | HECHO · `evidencia/carril-H17/js-test-front.log` web 74, ui 125, backoffice 479; `js-build.log` RC 0 |
| H17.S5.M3 | Gates `verificar_*.py` | RC 0 en criterios, seguridad, pruebas_web, bóveda, maqueta, contratos_limites, rutas_frontend | cada script → RC 0 | HECHO · 7 gates en RC 0 (`evidencia/carril-H17/gate-*.txt`); `verificar_carriles` sigue rojo por «inversiones sin carril dueno» (anterior a H17) |

### H17.S6 — Carril T (app móvil)
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H17.S6.M1 | `dart format`, `flutter analyze`, `flutter test` y `verificar_frontend.py movil` con Flutter 3.44.8 | RC 0 | comandos listados; si no hay Flutter instalable en el contenedor: BLOQUEADO con evidencia | HECHO · `evidencia/carril-H17/flutter-*.log`: movil 407 + a11y 4, diseno 47 + a11y 14, analyze --fatal-infos RC 0, gate movil/diseno OK. Goldens: ENVIRONMENT, ver REPORTE |
| H17.S6.M2 | Formato Dart de lo tocado por T y de la deriva heredada de `dev` (no previsto: aparecio al correr `dart format`) | `dart format --set-exit-if-changed lib test` en apps/movil y packages/diseno_flutter termina con RC 0, sin cambio de comportamiento | `dart format --output=none --set-exit-if-changed lib test` → RC 0 en ambos | HECHO · `dart format --set-exit-if-changed` RC 0 en movil y diseno |

### H17.S7 — Cierre documental y subida
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H17.S7.M1 | `PLAN.md`, `REPORTE.md` y los `ESTADO.md` reflejan lo verificado | `plan_status.py` coincide con las tablas; avance en la primera línea del reporte | `python .claude/hooks/plan_status.py` | HECHO · `REPORTE.md` (sección «Retomada 2026-10-12 (H17)», avance en la primera línea), `RELEVO-CODEX.md` §12 y los `ESTADO.md` de P/Q/R/T; `plan_status.py` da 91/114 al cerrar |
| H17.S7.M2 | Push a la rama de trabajo (Backend) | `git push` RC 0 | `git push -u origin claude-marcelo/affectionate-heisenberg-nzjzml` | HECHO · `git push -u origin claude-marcelo/affectionate-heisenberg-nzjzml` → rama creada en el remoto, RC 0 |
| H17.S7.M3 | Redespliegue a TEST y recorrido A/B (relevo §6.4–6.5) | — | Requiere la clave SSH del dueño y acceso a Contabo: BLOQUEADO; lo destraba el dueño o quien tenga la clave | BLOQUEADO · SIMULACION-65: aceptado|limite|invalido. Contrato = los scripts de despliegue y de siembra del repo contra el host de TEST. Doble = Postgres/Kafka desechables con el estado de TEST. **Aceptado**: `politica-invitacion-ensayo.log` (ENLACE false→true), `r-upgrade.log` (columna + UNIQUE), `e2e-sembrar.log`, `e2e-sandbox-licencia.log`, 248 tópicos creados. **Límite**: segunda corrida «cambios: 0» en cada uno; pagos legados intactos. **Inválido**: `despliegue-invalido.log` (sin contenedor → RC 3; argumento desconocido → RC 2; nada escrito). Falta contra TEST real: la clave SSH `id_ed25519_contabo` del dueño; hasta que exista, esto NO equivale a TEST verificado |

### H17.S8 — Integración local con Kafka y servicios reales (relevo §6.5, sustituto verificable de TEST)
Los servicios corren como procesos del host contra PostgreSQL 16 y Kafka (cp-kafka 7.7.1) reales en Docker; las cuentas son las sintéticas de `seeders/dev/17`. Dobles declarados: el segundo factor de desarrollo (`000000`, perfil `local`), el alta real de usuario (el OTP de correo no se registra en el log, así que `usuario_registrado` se publica por el outbox real con el contrato de CU-01) y el estado de TEST (base desechable).
**CA:** Dado el stack local, cuando A crea un grupo e invita a B por ENLACE y B acepta, entonces el grupo se abre solo, nucleo abre su billetera, B queda como participante en la base y las caídas de tarifas, grupos y garantia degradan como declara el diseño.
**DoD:** `python3 evidencia/carril-H17/recorrido_ab.py`, `e2e_caidas.py` y `e2e-usuario-registrado.sh` con su salida en `evidencia/carril-H17/e2e-*.log`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H17.S8.M1 | Levantar 9 servicios + Kafka (248 tópicos) + Postgres y sembrar cuentas y licencia sandbox con los scripts del repo | 9 `/actuator/health` en 200; ambos scripts de siembra idempotentes («cambios: 0») | `levantar_local.sh up`; `e2e-sembrar.log`, `e2e-sandbox-licencia.log` | HECHO |
| H17.S8.M2 | P·H1/H2: grupo creado → tarifa congelada → grupo abierto; invitar por ENLACE; B consulta y acepta | `ABIERTO_A_INSCRIPCION` en segundos, 1 tarifa con hash, 1 historial, 201 al invitar, 200 al consultar, 201 al aceptar con participante en la base | `recorrido_ab.py` (`e2e-recorrido-ab.log`) | HECHO |
| H17.S8.M3 | P·H3: un canje que no puede completarse no quema el enlace | 422 `AP-CU68-06`, token `EMITIDO`, invitación `ENVIADA`, revocación 204 | `recorrido_ab.py` | HECHO |
| H17.S8.M4 | Q·DD-8: billetera del grupo y de la persona al evento, con entrega duplicada | 1 billetera por grupo y por persona; la 2.ª entrega queda `DUPLICADO` | `recorrido_ab.py`, `e2e-usuario-registrado.sh` | HECHO |
| H17.S8.M5 | Romper a propósito: tarifas apagado, grupos con `kill -9` tras confirmar el alta, garantia apagado | alta rechazada `AP-CU20-01` sin escribir; el outbox no pierde el evento y el grupo abre al volver; postulación falla cerrada `AP-CU68-01` y entra al volver | `e2e_caidas.py` (`e2e-caidas.log`) | HECHO |
| H17.S8.M6 | Traza | `grupo_creado` y `tarifa_congelada` comparten `correlationId` | `e2e-traza.log` | HECHO |

### H17.S9 — Hallazgos de H17 (registrados, no corregidos dentro de este trabajo)
| ID | Hallazgo | Por qué no se corrigió aquí | Dueño | Estado |
|---|---|---|---|---|
| H17.S9.M1 | `aceptarInvitacionPorEnlace` ignora `Idempotency-Key`: reintentar con la misma clave da 422 `AP-CU69-05` aunque la participación se creó (regla 96.3.3); anterior a P (`d8e103ec`) | fuera del alcance de P/Q/R/T; requiere decidir cómo se guarda la clave | Backend grupos | HECHO · arreglado en `26635b84e`; 2026-12-08 `:servicios:grupos:integrationTest` rc=0, 377 tests 0 fallos, incluye `CU69AceptacionIdempotenteTest` (`../2026-10-03-campania-cu-principales/evidencia/impl-20261208/H5.S8.M1-integration.log`) |
| H17.S9.M2 | 3 pruebas rojas de `plataforma/comun-pruebas` (`MatrizDeAutorizacionContratoTest`): `renovarSesion` y `consultarEstadoDeVerificacion` fuera de `PoliticaDeAcceso`, `historialAdmision` sin controlador. Rojas también en `origin/dev` (08042090) | son decisiones de seguridad y de contrato ajenas | Seguridad / grupos | HECHO · 2026-12-08 `./gradlew :plataforma:comun-pruebas:contractTest --tests *MatrizDeAutorizacionContratoTest` → 8 tests, 0 fallos (`evidencia/cierre-20261208/H17.S9.M2-matriz-autorizacion.log`); arreglado en `26635b84e` |
| H17.S9.M3 | `verificar_carriles.py`: «sin carril dueño: inversiones» | declarar el dueño es decisión de equipo | Coordinación | HECHO · 2026-12-08 `python3 scripts/verificar_carriles.py` → salida «OK con avisos», código de salida 0; inversiones figura ahora con dueño del código @PabloArauzCaballero como AVISO (`evidencia/cierre-20261208/H17.S9.M3-verificar-carriles.log`) |
| H17.S9.M4 | `packages/diseno_flutter/pubspec.lock` resuelto con otro Flutter (matcher 0.12.20 / meta 1.19.0 contra 0.12.19 / 1.18.0 de Flutter 3.44.8) y `.flutter-plugins-dependencies` versionado con rutas de otra máquina | no se pidió tocar locks | Quien mantiene el paquete | HECHO · 2026-12-09: Flutter 3.44.8 en Linux, `flutter pub get` en packages/diseno_flutter no cambia `pubspec.lock` (`docs/trabajo/2026-12-09-dec3-endurecimiento-2/evidencia/H1.S1.M1-lock.txt`) · (antes: A MEDIAS · `.flutter-plugins-dependencies` ya no está versionado (ignorado en `.gitignore` y `packages/diseno_flutter/.gitignore`); `packages/diseno_flutter/pubspec.lock` sigue versionado y no se pudo contrastar contra Flutter 3.44.8 (sin Flutter en la sesión). Falta: `flutter pub get` con la versión fijada y comprobar que el lock no cambia) |
| H17.S9.M5 | Goldens de Flutter (movil 9, diseno 15) fallan por píxeles en Linux; se generan en macOS | el CI de macOS es la autoridad; no se regeneran en otra plataforma | CI macOS | HECHO · 2026-12-09: goldens en Linux con Flutter 3.44.8: diseno_flutter 56/56 y movil 364/364, all passed (`docs/trabajo/2026-12-09-dec3-endurecimiento-2/evidencia/H1.S1.M2-goldens-*.txt`). El job de CI salió skipped por filtro de rutas; la corrida local en Linux es la evidencia · (antes: A MEDIAS · `a6c629006` regeneró los goldens en Linux y movió el job a ubuntu. Falta: una corrida verde de «App — goldens (Linux)» en CI; en los últimos runs de `dev` (de1d5e42f, 4671a5b96) ese job salió `skipped` por filtro de rutas, así que no hay confirmación) |
### H17.S10 — Prueba visual del frontend (regla 95.7, relevo §5 T y R)
Capturas por viewport (360×740, 768×1024, 1280×900) y tema (claro y oscuro), texto al 130 % en la app, y **miradas una por una**. Contra dobles declarados: el backoffice corre con Chromium contra `ng serve` y los listados de facturas y órdenes (que no existen en el contrato) van simulados con `page.route`; la app corre como pruebas de widget con las fuentes reales cargadas, no en emulador ni contra TEST.
**CA:** Dadas las pantallas que tocaron R y T, cuando se capturan en 3 tamaños × 2 temas, entonces el contenido se lee, no hay desborde horizontal ni error de consola y lo observado queda registrado.
**DoD:** `yarn playwright test e2e/h17-pago-a-proveedor.e2e.ts` y `flutter test test/capturas --update-goldens`; PNG en `evidencia/carril-H17/capturas-backoffice/` y `capturas-app/`.
**Estado:** HECHO (con los dos hallazgos de S9.M6 y S9.M7)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H17.S10.M1 | Backoffice: formulario de pago a proveedor sin «QR» (R) | 3 radios (Transferencia, Cheque, Efectivo), ninguno «QR», 0 errores de consola, 0 desborde, contraste axe sin violaciones, 6 capturas | `yarn playwright test e2e/h17-pago-a-proveedor.e2e.ts` → 1 passed; `capturas-backoffice/` | HECHO |
| H17.S10.M2 | App: billetera con saldo y «todavía no activa» (T·D4), segundo factor inicial y rechazo (T), selector de fecha en español (T) | 30 capturas legibles, 24 pruebas sin excepción de desborde, textos de T visibles | `flutter test test/capturas --update-goldens` → 24 passed; `capturas-app/` | HECHO |

Hallazgos nuevos de la prueba visual (no corregidos):
| ID | Hallazgo | Dueño | Estado |
|---|---|---|---|
| H17.S9.M6 | `ap-dialogo` a 360 px: el botón de confirmar largo («Registrar el pago de F-2026-001») se sale del relleno del diálogo, en claro y oscuro (`bo-pago-a-proveedor-movil-*.png`). Componente compartido de `@aportaya/ui`; anterior a R | Frontend ui | HECHO — 2026-12-09 (regla 95.7, ambos temas). Corregido en `1fb7e7c80`; ahora corrido `h17-pago-a-proveedor.e2e.ts` en Chromium con 1 worker: 1 passed, consola y desborde sin errores (`evidencia/dec3-20261209/H17.S9.M6-e2e.txt`) y capturas a 360 px claro y oscuro inspeccionadas: el botón largo parte en dos líneas y queda dentro del relleno (`bo-pago-a-proveedor-movil-light.png`, `-dark.png` en la misma carpeta). No cubierto: tablet y escritorio de esta pantalla no se re-inspeccionaron |
| H17.S9.M7 | App, billetera con saldo a 360 px y texto al 130 %: los tres botones de acción se cortan («Apor…», «Reca…», «Retir…»); desde 768 px se ven completos (`billetera-con-saldo-movil-*.png`) | Frontend app | HECHO · 2026-12-09: `h17_billetera_acciones_test` 6/6 y captura a 360 px con texto 1.3x revisada: Aportar/Recargar/Retirar completos (`docs/trabajo/2026-12-09-dec3-endurecimiento-2/evidencia/H1.S1.M3-billetera.txt`, `m7-despues-movil-texto1.3x-claro.png`) · (antes: A MEDIAS · corregido en `1fb7e7c80` (`acciones_de_saldo.dart`, prueba `h17_billetera_acciones_test` 6/6 según el commit). Falta: ejecutar esa prueba de Flutter (sin Flutter en esta sesión) y ver la captura a 360 px con texto al 130 %) |