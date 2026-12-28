---
tags:
  - moc
  - caso-uso
titulo: "Casos de uso — AportaYa"
total_casos: 171
fecha: 2026-08-14
---

# Casos de uso

> [!abstract] Para qué sirve esta carpeta
> Es **la especificación ejecutable del sistema**: cada caso de uso dice qué pasa,
> en qué orden, contra qué tablas, con qué validaciones y qué evidencia deja. Está
> escrito para que un programador pueda implementarlo sin volver a preguntar, y
> para que un auditor pueda verificar que el flujo cumple la norma que lo obliga.

Los casos de uso enlazan tres cosas que hasta ahora vivían separadas:

```
Norma (docs/Cumplimiento.md)  →  Caso de uso (esta carpeta)  →  Restricción (docs/Restricciones.md)
        qué obliga                    cómo se ejecuta               qué impide violarlo
                                            ↓
                                  Entidades (docs/Modelos/)
```

## Cómo leer un caso de uso

| Sección | Qué contiene |
| --- | --- |
| **Objetivo** | Una línea: qué logra el actor |
| **Actores y disparador** | Quién lo inicia y por qué evento |
| **Precondiciones** | Qué tiene que ser verdad antes de empezar |
| **Flujo principal** | Pasos numerados, con tabla y columna concretas |
| **Flujos alternativos** | Qué pasa cuando algo falla o el caso se bifurca |
| **Postcondiciones** | Estado final garantizado |
| **Restricciones aplicables** | Códigos `R-XXX-nn` de [[Restricciones]] que el motor de base de datos hace cumplir |
| **Evidencia que deja** | Qué filas quedan escritas para poder demostrarlo después |
| **Contrato** | El esquema de entrada, salida y códigos de error, como operación del OpenAPI de su servicio: `openapi/<servicio>.yaml` ([[ADR-020 Contratos OpenAPI primero]]) |
| **Descomposición atómica** | Qué es átomo, molécula, organismo y página ([[ADR-023 Composición atómica en Java]]) |
| **Eventos, trabajos y permisos** | Qué evento emite, qué trabajo dispara y qué permiso exige |
| **Interfaz** | Qué pantalla de la app o del backoffice lo consume |
| **Criterios de aceptación** | Pruebas verificables, en formato dado/cuando/entonces |

## Convenciones

- **Códigos**: `CU-nn`. Nunca se reutilizan ni se renumeran; un caso retirado queda
  marcado como obsoleto pero conserva su código.
- **Transaccionalidad**: cuando un paso dice *"en la misma transacción"*, es
  obligatorio; partirlo introduce estados intermedios inconsistentes con dinero.
- **Idempotencia**: todo caso que mueve dinero recibe `clave_idempotencia` del
  cliente y la valida antes de cualquier escritura.
- **Evento de dominio**: todo caso relevante escribe en `evento_dominio` dentro de
  la misma transacción (patrón *outbox*), nunca por fuera.
- **Reloj**: los plazos legales se **calculan al inicio y se guardan**; jamás se
  recalculan al consultar.

## Índice

### Identidad, debida diligencia y contratos

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-01 Registro y apertura de billetera]] | Alta de usuario con debida diligencia simplificada | Usuario | ASFI ETF · UIF DDD |
| [[CU-02 Elevar nivel de debida diligencia]] | Subir de nivel para operar más | Usuario · Analista | UIF EBR · límites BCB |
| [[CU-03 Declaración PEP y beneficiario final]] | Declarar y verificar condición PEP | Usuario · Oficial de cumplimiento | UIF |
| [[CU-04 Autenticar con MFA y registrar dispositivo]] | Acceso seguro y trazable; **segundo factor obligatorio para el operador** | Usuario · Operador | ASFI Seguridad · ISO 27001 A.8.2, A.8.5 |
| [[CU-05 Aceptar contrato de adhesión y tarifario]] | Consentimiento con evidencia oponible | Usuario | ASFI Consumidor Financiero |
| [[CU-06 Revisión periódica de conocimiento del cliente]] | Actualizar KYC según riesgo | Sistema · Analista | UIF |
| [[CU-07 Ejercer derechos sobre datos personales]] | Acceso, rectificación y supresión | Titular | Protección de datos |
| [[CU-08 Asignar y revocar roles de operador]] | Permiso mínimo, temporal y auditable; el alta cierra con el enrolamiento del TOTP | Administrador | ASFI Seguridad · segregación |
| [[CU-09 Cambiar credenciales y solicitar la baja]] | Clave, recuperación y baja sin dejar deudas; la del operador la aprueba otra identidad | Usuario · Soporte · Seguridad | ASFI Seguridad · Consumidor Financiero |
| [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]] | **Aprobado por Pablo el 2026-11-24 (P-11).** Ver solo lo necesario con rastro de lectura; suspender o bloquear con causal cerrada, descargo y apelación por otra persona | Soporte · Seguridad · Participante | Debido proceso · protección de datos · ASFI Seguridad |
| [[CU-135 Crear, editar y retirar roles personalizados con step-up y cuatro ojos]] | **GU-16 (P-9).** Crear, editar y retirar roles personalizados desde el backoffice: step-up y motivo, sin pares incompatibles, cuatro ojos para permisos de riesgo alto | Administrador de identidades · Segunda persona aprobadora | Segregación de funciones · ASFI control interno |
| [[CU-136 Gobernar las cuentas de servicio con credencial de un solo uso]] | **GU-18 (P-10).** Registrar, rotar y revocar cuentas de servicio con step-up; la credencial nueva se entrega una sola vez y solo se guarda su hash | Administrador de identidades · Responsable de seguridad | Control interno · gestión de credenciales |
| [[CU-137 Asignar el orden de cobro por calificación]] | **ADR-059.** Al iniciar el grupo, el orden de cobro sale de la calificación interna congelada (mejor primero, sin historial al final, empate por ingreso); cada uno ve solo su calificación | Organizador · Sistema | Transparencia · RF-19 · protección de datos |

### Billetera, custodia y saldo

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-10 Recargar saldo]] | Cash-in y acreditación | Usuario | BCB RD 079/2022 · encaje |
| [[CU-11 Retirar saldo]] | Cash-out con MFA y enfriamiento | Usuario | BCB · antifraude |
| [[CU-12 Transferir saldo entre billeteras]] | P2P y aporte al grupo | Usuario | UIF (umbral billetera) |
| [[CU-13 Retener y liberar saldo]] | Reserva de fondos | Sistema | Integridad de saldo |
| [[CU-14 Reversar una transacción]] | Corrección sin edición | Operador · Supervisor | Auditoría · Ley 393 |
| [[CU-15 Emitir extracto y certificado de saldo]] | Entregar información al titular | Usuario | ASFI Consumidor Financiero |
| [[CU-16 Cerrar billetera y devolver saldo]] | Baja con devolución | Usuario | ASFI Consumidor Financiero |
| [[CU-17 Bloquear saldo por orden de autoridad]] | Cumplir un oficio | Autoridad · Legal | UIF · judicial |
| [[CU-18 Registrar y verificar una cuenta bancaria de destino]] | Titularidad probada y número cifrado | Usuario | ASFI Seguridad · UIF |
| [[CU-19 Reembolsar un pago y atender una disputa]] | Devolver con asiento y responder contracargos | Soporte · Supervisor | ASFI · reglas de marca |
| [[CU-173 Resolver un pago por QR sin aplicar]] | Que ningún pago confirmado quede sin registro | Tesorería | Ley 393 · Ley 453 |
| [[CU-174 Resolver una recarga sin acreditar]] | Que ninguna recarga cobrada quede sin registro | Tesorería | Ley 393 · Ley 453 |

### Circuito de dinero del pasanaku

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-20 Crear grupo y congelar tarifario]] | Constituir grupo con precio pactado | Organizador | ASFI transparencia |
| [[CU-21 Cobrar el aporte del período]] | Obligación → pago → conciliación | Participante | ASFI · contabilidad |
| [[CU-22 Liquidar y entregar el fondo]] | Bolsa bruta → deducciones → neto | Sistema · Organizador | ASFI · tributario |
| [[CU-23 Cubrir un incumplimiento con el fondo]] | Cobertura y deuda exigible | Sistema | Contabilidad · debido proceso |
| [[CU-24 Registrar el asiento contable de una operación]] | Doble partida y cierre | Sistema | Ley 393 · plan de cuentas |
| [[CU-25 Declarar el incumplimiento con descargo y evidencia]] | Debido proceso antes de la sanción | Sistema · Grupo | Debido proceso · ASFI |
| [[CU-26 Ejecutar el aval y subrogar la deuda]] | **RETIRADO** (F2.L2.M04): el aval se eliminó y el fondo del grupo cubre esos casos | Sistema · Avalista | Debido proceso · contabilidad |
| [[CU-27 Restringir al deudor e incluirlo en la lista interna]] | Restricción proporcional y reversible | Cobranza | Consumidor financiero · datos |
| [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] | La plata sale una vez y con acuse | Sistema · Tesorería | BCB pagos · conciliación |
| [[CU-29 Devolver los aportes del fondo de garantía]] | Cada uno recupera lo que puso menos lo que consumió | Sistema · Contabilidad | Contabilidad · transparencia |

### Comisiones, impuestos y facturación

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-30 Cotizar la comisión antes de operar]] | Mostrar el costo final | Usuario | ASFI transparencia |
| [[CU-31 Devengar y cobrar la comisión]] | Ingreso trazable | Sistema | Contabilidad · tributario |
| [[CU-32 Emitir factura electrónica]] | Documento fiscal con CUF | Sistema | SIN facturación en línea |
| [[CU-33 Devolver comisión y emitir nota de crédito]] | Reparar un cobro indebido | Soporte · Supervisor | SIN · ASFI reclamos |
| [[CU-34 Publicar un tarifario nuevo con preaviso]] | Cambio de precios conforme | Producto · Directorio | ASFI Consumidor Financiero |
| [[CU-35 Cerrar la liquidación mensual de ingresos]] | Resultado y conciliación | Contabilidad | Contabilidad · tributario |
| [[CU-36 Segmentar comercialmente y aplicar precio diferenciado]] | Cobrar distinto con criterio explicable | Producto | ASFI transparencia · no discriminación |
| [[CU-132 Registrar, aprobar y congelar parámetros financieros]] | Parámetros versionados, con cuatro ojos y congelados por grupo | Riesgos · Cumplimiento · Sistema | Regla 91 · ADR-056 §6 |

### Cumplimiento UIF y ASFI

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-40 Evaluar límites antes de una operación]] | Techo por nivel de diligencia | Sistema | BCB · UIF EBR |
| [[CU-41 Detectar umbral y registrar formulario PCC-01]] | Declaración de origen y destino | Sistema · Usuario | UIF art. 52 |
| [[CU-42 Detectar umbral y registrar ROG]] | Reporte de operaciones generales | Sistema | UIF art. 53 |
| [[CU-43 Remitir los reportes mensuales a la UIF]] | Envío hasta el día 15, incluso en cero | Oficial de cumplimiento | UIF |
| [[CU-44 De alerta de monitoreo a reporte de operación sospechosa]] | Investigar y decidir | Analista · Oficial | UIF |
| [[CU-45 Atender un requerimiento de autoridad]] | Responder oficio en plazo | Legal | UIF · judicial |
| [[CU-46 Verificar el alcance de la licencia]] | No operar fuera de lo autorizado | Sistema | ASFI Res. 540/2025 |
| [[CU-47 Evaluar el riesgo del producto antes de lanzarlo]] | Riesgo, control y no objeción antes del lanzamiento | Producto · Oficial | UIF EBR · ASFI 540/2025 |
| [[CU-48 Calibrar reglas de cumplimiento y triar sus alertas]] | Reglas simuladas y alertas con conclusión | Oficial · Analista | UIF monitoreo · antifraude |
| [[CU-49 Designar al oficial de cumplimiento y capacitar]] | Titular, suplente y capacitación con evidencia | Directorio · Oficial | UIF designación · capacitación |

### Operación, control y consumidor financiero

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-50 Conciliar la custodia y verificar el encaje]] | Prueba diaria de respaldo | Sistema · Tesorería | ASFI · BCB |
| [[CU-51 Ejecutar el cierre diario]] | Cuadre de la operación del día | Contabilidad | Contabilidad |
| [[CU-230 Controlar el libro contable todos los días]] | Que un asiento que falta se vea esa misma noche | Sistema · Contabilidad | NIIF · control interno |
| [[CU-52 Atender un reclamo en plazo]] | 5 días hábiles, prórroga a 10 | Punto de Reclamo | ASFI Libro 4 Título I |
| [[CU-53 Elevar un reclamo a segunda instancia]] | Central de reclamos del supervisor | Cliente · Legal | ASFI |
| [[CU-54 Registrar un evento de riesgo operativo]] | Base de pérdidas y plan de acción | Riesgos | ASFI Libro 3 Título V |
| [[CU-55 Gestionar un incidente de seguridad]] | Contener, reportar y notificar | Seguridad | ASFI Seguridad de la Información |
| [[CU-56 Ejecutar una prueba de continuidad]] | RTO/RPO probados y documentados | TI · Riesgos | ASFI · ISO 22301 |
| [[CU-57 Operar un punto de atención y arquear el efectivo]] | El efectivo cuadra todos los días | Responsable del punto | ASFI puntos de atención · BCB |
| [[CU-58 Definir, programar y exportar un reporte]] | Sacar datos con permiso, huella y vencimiento | Analista · Auditoría | Protección de datos · ASFI |
| [[CU-59 Mantener el calendario de días no hábiles]] | Que 'cinco días hábiles' signifique lo mismo para todos | Operaciones | ASFI plazos · Ley 393 |

### Gobernanza, turnos y ciclo de vida del grupo

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-60 Sortear los turnos]] | **Retirado (ADR-059, 410).** Orden de cobro verificable con commit-reveal | Sistema · Participantes | Transparencia · RF-19 |
| [[CU-61 Verificar públicamente el sorteo]] | **Deprecado (ADR-059):** solo sorteos históricos. Que cualquiera recompute el orden | Cualquier tercero | Transparencia |
| [[CU-62 Permutar turnos entre participantes]] | **Retirado (ADR-059, 410):** el orden es inamovible. Intercambio con acuerdo de ambas partes | Participantes | Gobernanza del grupo |
| [[CU-63 Proponer y votar un acuerdo]] | Decisiones colectivas con quórum | Participantes | Gobernanza · debido proceso |
| [[CU-64 Traspasar un cupo]] | Entra otra persona conservando la posición | Saliente · Entrante | UIF (alta) · gobernanza |
| [[CU-65 Retirarse de un grupo]] | Salida ordenada con liquidación | Participante | Consumidor financiero |
| [[CU-66 Reemplazar a un participante moroso]] | El grupo sigue; la deuda no se perdona | Sistema · Grupo | Debido proceso |
| [[CU-67 Disolver el grupo anticipadamente]] | Cierre con prelación y cuadre al centavo | Grupo · Contabilidad | Consumidor financiero · contabilidad |
| [[CU-68 Postular a un grupo y ser emparejado]] | Entrar a un grupo con gente de riesgo comparable | Usuario · Organizador | UIF KYC · no discriminación |
| [[CU-69 Invitar a un contacto y registrar sus referencias]] | Crecer entre conocidos, sin filtrar datos | Participante | Protección de datos · antifraude |

### Reputación y transparencia

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-70 Registrar un evento de reputación]] | Cada punto tiene un hecho detrás | Sistema | Transparencia · trazabilidad |
| [[CU-71 Recalcular el puntaje de reputación]] | Un número explicable, no una opinión | Sistema | No discriminación arbitraria |
| [[CU-72 Sellar el bloque de transparencia]] | La historia del grupo, encadenada por hash | Sistema | Integridad de la evidencia |
| [[CU-73 Verificar la cadena de transparencia]] | Auditar sin depender de nosotros | Auditor · tercero | Evidencia auditable |
| [[CU-74 Otorgar y revocar una insignia]] | Reconocer conducta con criterio publicado | Sistema | Transparencia |
| [[CU-75 Emitir un certificado de reputación verificable]] | Que el historial sirva afuera, por decisión del titular | Usuario · tercero | Protección de datos · transparencia |
| [[CU-76 Reseñar a un participante y moderar la reseña]] | La experiencia real, moderada y acotada | Participante · Moderador | Datos personales · no discriminación |

### Notificaciones y comunicaciones

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-80 Despachar una notificación]] | Un hecho, un mensaje, con acuse | Sistema | Consumidor financiero · datos |
| [[CU-81 Programar recordatorios de aporte]] | Cobrar avisando bien, no persiguiendo | Sistema | Buenas prácticas de cobranza |
| [[CU-82 Procesar una respuesta entrante]] | Que contestar sirva de algo | Participante · Soporte | Consumidor financiero |
| [[CU-83 Enrutar el envío por proveedor de mensajería]] | Que el aviso obligatorio llegue igual | Sistema | Consumidor financiero · continuidad |

### Organizador, automatización y plataforma

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-93 Sancionar al organizador y resolver su apelación]] | Causal, descargo, decisión y apelación | Operaciones · Comité | Debido proceso |
| [[CU-94 Elevar una decisión al comité de gobierno]] | Quórum, acta y voto registrado | Comité · Directorio | ASFI gobierno corporativo |
| [[CU-95 Definir una regla de automatización]] | Delegar lo repetitivo, nunca lo sensible | Organizador · Operaciones | Control interno |
| [[CU-96 Programar y ejecutar una tarea automatizada]] | Exactamente una vez, aunque todo se caiga | Sistema | Control interno · continuidad |
| [[CU-97 Anticipar el riesgo con alertas tempranas]] | Ver el problema antes, para ayudar y no castigar | Sistema · Riesgos | ASFI gestión de riesgo |
| [[CU-98 Publicar el tablero de indicadores]] | Los mismos números para todos, con su meta | Operaciones · Directorio | ASFI gobierno corporativo |
| [[CU-99 Dar de alta un proveedor de pago y enrutar el cobro]] | No depender de una sola pasarela | Operaciones · Tesorería | ASFI tercerización · BCB |
| [[CU-130 Gobernar la ficha de cada tabla del catálogo de datos]] | Saber qué tabla está activa, quién la cuida y si alguien la revisó | Sistemas · Auditoría | ISO 27001 inventario · control interno |
| [[CU-131 Revisar cada columna del catálogo de datos]] | Que lo que el catálogo dice de cada columna lleve el veredicto de una persona | Sistemas · Auditoría | ISO 27001 inventario · control interno |

### Contabilidad financiera y ERP

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-100 Abrir y cerrar el período contable]] | Un mes que se cierra de verdad | Sistema · Contabilidad | Ley 393 · Código de Comercio |
| [[CU-101 Presupuestar por centro de costo]] | Lo autorizado contra lo ejecutado | Contabilidad · Directorio | Control interno |
| [[CU-102 Dar de alta un tercero comercial y su orden de compra]] | Comprar con autorización previa | Operaciones · Contabilidad | Código de Comercio |
| [[CU-103 Registrar y pagar una factura de proveedor]] | Cuentas por pagar con cuatro ojos | Contabilidad · Tesorería | Ley 393 · SIN |
| [[CU-104 Cobrar una cuenta por cobrar]] | Todo lo que nos deben, por un solo camino | Sistema · Tesorería | Ley 393 · NIIF |
| [[CU-105 Depreciar un activo fijo]] | El gasto se reconoce a lo largo de la vida útil | Sistema · Contabilidad | NIIF |
| [[CU-106 Generar el estado financiero del período]] | Un balance reproducible, no recalculado cada vez | Sistema · Contabilidad | NIIF · Ley 393 |
| [[CU-192 Controlar que toda operación con plata tenga su asiento]] | De la operación a su asiento y vuelta; lo que falta y lo que no cuadra | Contabilidad · Auditoría · Tesorería | Ley 393 · Regla 91.1.5 |
| [[CU-193 Exportar el libro de asientos]] | Lo filtrado, con tope, totales y rastro | Contabilidad · Auditoría | Ley 393 · Regla 90.2.7 |
| [[CU-210 Anular un documento de compra o de cobro]] | Corregir sin borrar: motivo, dos personas y contra-asiento | Contabilidad · Tesorería | Código de Comercio · NIIF |
| [[CU-211 Fijar el tope de la segunda aprobación]] | Desde qué importe una compra lleva otra firma, cambiado entre dos personas | Dirección | Código de Comercio |
| [[CU-212 Guardar el archivo de una factura]] | El papel que respalda una compra, junto a su factura y sin poder cambiarse | Contabilidad, Tesorería, Auditoría | Código de Comercio |

### Publicidad y campañas

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-110 Dar de alta un anunciante y su cuenta publicitaria]] | Anunciar sin que el organizador cobre por ello | Organizador · Socio comercial · Operaciones | Política comercial |
| [[CU-111 Crear y aprobar una campaña publicitaria]] | Nada sale al aire sin aprobación | Anunciante · Operaciones | Política comercial |
| [[CU-112 Moderar una pieza creativa]] | Moderación previa, no posterior | Anunciante · Moderador | Política comercial |
| [[CU-113 Entregar un anuncio y medir su desempeño]] | Solo mientras hay presupuesto y cupo | Sistema · Usuario | Política comercial |
| [[CU-114 Liquidar y facturar el gasto publicitario]] | Se cobra por el mismo camino de siempre | Sistema · Contabilidad | SIN · Ley 393 |
| [[CU-138 Consultar el catálogo de aliados]] | Ver qué ofrecen los aliados y a cuánto, sin mover saldo | Participante | Política comercial |
| [[CU-139 Comprar a un aliado con saldo retenido]] | Comprar con saldo que solo sale cuando el aliado entrega | Participante · Socio comercial · Sistema | Política comercial · Regla 91 |
| [[CU-140 Explorar la tienda por categorías, búsqueda y filtros]] | Recorrer la tienda por categorías, buscar, filtrar y ver la página del socio | Participante | Política comercial · Regla 96.6 |
| [[CU-141 Calificar y reseñar una compra]] | Estrellas y reseñas solo de quien recibió la compra, una por compra | Participante · Socio comercial · Moderador | Política comercial · Regla 90 |
| [[CU-142 Sugerir al socio]] | El cliente le sugiere al socio con estrellas, en privado | Participante · Socio comercial | Política comercial |
| [[CU-143 Dar de alta un socio comercial con su expediente KYB]] | El socio queda activo solo con expediente KYB aprobado por otra persona | Operaciones · Oficial de cumplimiento | UIF debida diligencia · D11 |
| [[CU-144 Cargar el catálogo de un socio]] | Planilla con vista previa por celda; nada se crea sin confirmar | Operaciones · Socio comercial | Política comercial · D12 |
| [[CU-145 Invitar y administrar a los usuarios del socio]] | Credenciales por correo de un uso y permisos por acción y sucursal | Operaciones · Socio comercial | Regla 90.1.11 · D14 |
| [[CU-146 Editar el perfil del socio]] | Edita lo público; lo del expediente no | Socio comercial | Regla 90.1.5 |
| [[CU-147 Gestionar los productos del socio]] | Alta, precio, pausa y baja con moderación previa | Socio comercial · Operaciones | Política comercial |
| [[CU-148 Consultar las ventas y la billetera del socio]] | Saldo por socio desde el mayor | Socio comercial | Regla 91.1.5 · ADR-065 |
| [[CU-149 Retirar el saldo del socio]] | Retiro a cuenta verificada con enfriamiento y segundo factor, solo en TEST | Socio comercial · Operaciones | Regla 91.3.3 · D4 · D15 |
| [[CU-150 Ver la analítica y el sentimiento del socio]] | Calificaciones y sentimiento por reglas, sin IA | Socio comercial | D3 |
| [[CU-175 Definir paquetes y habilitárselos a un socio]] | Qué puede vender y usar cada negocio, exigido en el servidor | Operaciones · Socio comercial | Regla 96.3 |
| [[CU-176 Reclamar una compra entregada sin confirmar]] | El negocio que entregó y no recibió el código reclama antes de que vuelva el saldo (diseño, sin implementar) | Socio comercial · Participante · Operaciones | Regla 91.4 |
| [[CU-167 Entregar una compra con un código de un solo uso]] | Quien compró muestra un código y el negocio cobra | Participante · Socio comercial · Sistema | Regla 91.3 · NIST SP 800-63B-4 |
| [[CU-168 Administrar las sucursales del socio]] | Dónde atiende el negocio y dónde se retira | Socio comercial · Participante | RFC 7946 · Regla 90.1.3 |
| [[CU-169 Guardar publicaciones de la tienda]] | Lo que la persona guardó, solo para ella | Participante | Regla 90.2 |
| [[CU-185 Crear y administrar un enlace corto con su QR]] | Enlace corto con QR, destino editable, pausa y vencimiento; lo de afuera de la lista lo aprueba otra persona | Operador de publicidad · Aprobador · Público | OWASP redirecciones · RFC 9110 |
| [[CU-186 Armar y publicar una pagina de enlaces]] | Página de bloques con borrador, versiones inmutables y aprobación por otra persona | Operador de publicidad · Aprobador · Público | OWASP redirecciones y XSS |
| [[CU-187 Ver las aperturas de enlaces y paginas]] | Vistas, clics y escaneos por día, sin guardar quién abrió | Operador de publicidad · Aprobador | Minimización de datos |
| [[CU-188 Abrir un enlace en la app, en la web o en la tienda]] | El enlace abre la app; sin ella, web o tienda | Público | App Links · Universal Links |

### Conversaciones del marketplace

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-151 Iniciar una conversación con un socio]] | Escribirle al socio desde su tienda o un producto, siempre al mismo hilo | Participante · Socio comercial | D2 · Regla 98.2 |
| [[CU-152 Enviar un mensaje al socio o al cliente]] | Texto, fotos, instantáneas, audios y ubicación, en orden y sin duplicar | Participante · Socio comercial | ADR-034 · Regla 90.1.6 |
| [[CU-153 Recibir mensajes en tiempo real y reanudar tras un corte]] | En vivo y sin perder ni duplicar tras un corte; visto selectivo | Participante · Socio comercial · Sistema | ADR-071 · A3 |
| [[CU-154 Reaccionar a un mensaje]] | Una reacción de una lista cerrada por persona y mensaje | Participante · Socio comercial | Regla 97.4.7 |
| [[CU-155 Organizar la bandeja del socio en carpetas]] | Carpetas compartidas del equipo del socio, invisibles para el cliente | Socio comercial | D14 |
| [[CU-156 Bloquear, silenciar y apagar el visto]] | Cada lado controla su privacidad en la conversación | Participante · Socio comercial | A3 |
| [[CU-157 Borrar un mensaje]] | Para mí siempre; para todos hasta 1 h; retención 2 años | Participante · Socio comercial · Sistema | D16 |
| [[CU-158 Denunciar un mensaje y moderarlo]] | Denuncia con decisión de una persona y rastro de lectura | Participante · Moderador | D16 · Regla 90.2.7 |
| [[CU-160 Pedir ayuda y conversar con soporte]] | Abrir un ticket desde Ayuda o desde un movimiento y seguirlo en vivo | Participante | ADR-075 · Regla 90.1.3 |
| [[CU-161 Atender los tickets de soporte]] | Bandeja con vencimientos, tomar, reasignar, notas internas e historial | Soporte | ADR-075 · Regla 90.2.7 |
| [[CU-162 Resolver el reclamo de entrega de un negocio]] | Escuchar al cliente y decidir a quién le corresponde el dinero retenido de una compra | Soporte | ADR-075 · Regla 91.4 |
| [[CU-159 Declarar un incidente operativo y llevarlo hasta resuelto]] | Incidente con etapa vigente y bitácora de cada paso | Sistemas | Regla 96.3 |
| [[CU-180 Armar y aprobar un aviso comercial al teléfono]] | Escribir, probar y aprobar entre dos personas | Operador · Aprobador de publicidad | Regla 90.2.8 |
| [[CU-181 Enviar un aviso comercial a quienes lo aceptaron]] | Una vez por persona, con permiso, descanso y tope | Sistema | Regla 90.2.8 |
| [[CU-182 Medir un aviso comercial sin inventar]] | Cada número con su definición; lo que no se mide lo dice | Operador de publicidad · Participante | Regla 91.3 |
| [[CU-183 Armar un anuncio y ver su desempeño]] | Imagen, lugar, público, fechas y tope en palabras, con sus resultados | Operador de publicidad · Anunciante | Regla 91 |
| [[CU-184 Leer mis avisos]] | La bandeja propia: lo que se avisó, aunque el teléfono no haya sonado | Participante | Regla 90.1 |
| [[CU-189 Registrar un error de la app o de las webs]] | Error agrupado, sin datos de la persona | Sistema | Regla 90.2 |
| [[CU-190 Atender los errores de la app y de las webs]] | Error con estado vigente y bitácora de cada cambio | Sistemas | Regla 96.3 |
| [[CU-191 Atender los mensajes que nadie pudo procesar]] | Lo pendiente entregado una vez, con rastro | Sistemas | Regla 98.3 |
| [[CU-194 Activar el primer autenticador desde el ingreso]] | Permiso corto y de un uso que solo enrola | Operador | NIST SP 800-63B-4 |
| [[CU-195 Usar y regenerar códigos de respaldo]] | Entrar sin el teléfono, una vez por código | Operador | NIST SP 800-63B-4 |
| [[CU-196 Recuperar el autenticador sin abrir un atajo]] | Otra persona aprueba; el dueño puede frenarlo | Operador · Seguridad | OWASP MFA |
| [[CU-197 Invitar operadores por correo y sembrar uno por rol]] | Invitación con estado, reenvío y siembra | Sistemas | ISO/IEC 27001 A.5.16 |
| [[CU-215 Repartir lo que queda al terminar el grupo]] | Cada uno recibe lo que le falta, desde el libro | Sistema, Tesorería | ASFI Consumidor Financiero |
| [[CU-240 Armar un tablero propio]] | Juntar en una pantalla los indicadores que cada persona ya puede ver | Backoffice | ADR-098 |
| [[CU-241 Compartir un tablero con un área]] | Compartir el armado, nunca el permiso | Backoffice | ADR-098 |
| [[CU-245 Cerrar una restitución pendiente]] | Recuperada, acordada en pagos o asumida: dos personas, constancia y asiento | Tesorería · Contabilidad | ASFI riesgo operativo |

### Inversiones voluntarias

> [!warning] Función acotada
> Inversión **voluntaria del titular** con un aliado (DPF o cuotas de un fondo abierto).
> **La inversión de dinero de grupos está desactivada** y todo parámetro comercial o
> fiscal es **sintético** hasta que exista una decisión de negocio con fuente. Las
> decisiones abiertas están en el `README` del servicio `inversiones`.

| Código | Caso de uso | Actor | Normativa que lo obliga |
| --- | --- | --- | --- |
| [[CU-120 Consultar productos de inversión y sus condiciones]] | Ver qué se ofrece, de quién y de cuándo es el dato, sin promesa | Usuario · Operaciones | Sin norma externa confirmada · consentimiento versionado |
| [[CU-121 Aceptar las condiciones y ordenar una inversión]] | Aceptar la versión exacta y reservar el saldo antes de enviar | Usuario | Consentimiento versionado · idempotencia de dinero |
| [[CU-122 Confirmar la posición sin duplicar el saldo]] | Que la posición aparezca una vez y nunca haya posición sin débito | Sistema · Aliado | Trazabilidad del dinero |
| [[CU-123 Devengar y valorar una posición de inversión]] | Devengado distinto de pagado; cuotas valuadas sin promesa | Usuario · Operaciones | Prohibido inferir parámetros financieros |
| [[CU-124 Solicitar el rescate de una inversión]] | Informar el corte y no ofrecer dos veces lo mismo | Usuario | Rechazo de doble disponibilidad |
| [[CU-125 Liquidar el rescate y acreditar al titular]] | Recalcular, conciliar, descomponer sin residuo y acreditar una vez | Sistema · Aliado | Conciliación · protección del inversor |
| [[CU-126 Distribuir los intereses al titular y conciliarlos]] | Repartir el interés del emisor al titular, por período y con su retención, conciliado contra el devengo | Sistema · Aliado | Conciliación · trazabilidad del dinero |
| [[CU-127 Estimar y cobrar la comisión por resultado]] | Cobrar solo el beneficio sobre la marca máxima previa, por lote, y estimarlo antes de rescatar | Usuario · Sistema | Protección del inversor |
| [[CU-128 Informar comprobantes y reporte fiscal separables]] | Principal, interés, impuesto y comisión separados y reconciliados con el libro | Usuario · Sistema | Trazabilidad del dinero · conciliación |
| [[CU-129 Simular la caja de una inversión sin tocar saldos]] | Comparar billetera, DPF y fondo con un importe hipotético, sin leer ni mover saldos | Usuario | Protección del inversor · separación de patrimonios |

## Casos de uso todavía no escritos

Ninguno. **Las 306 entidades del modelo tienen al menos un caso de uso que las
especifica**, y esa es la verificación que se corre: si aparece una entidad sin caso,
falta escribirlo o sobra la tabla.

Los rangos CU-90..99 se abrieron para el organizador, la automatización y los
proveedores de plataforma, que hasta entonces existían en el modelo (módulo 07) sin
especificación de flujo. CU-100..109 (contabilidad financiera y ERP, módulo 13) y
CU-110..119 (publicidad y campañas, módulo 14) se abrieron por la misma razón: dos
módulos nuevos del modelo sin especificación de flujo todavía. CU-120..129 es el rango
del módulo 15 (inversiones voluntarias): CU-120 a CU-129 están escritos. CU-126 reparte y concilia
el interés, CU-127 estima y cobra la comisión por resultado, CU-128 informa comprobantes y el reporte
fiscal separables, y CU-129 simula la caja sin tocar saldos. CU-130 y CU-131 abren el rango siguiente: la ficha de gobierno de cada tabla y la revisión de cada columna del catálogo de datos (módulo 09). CU-134 (directorio, ficha y suspensión de la cuenta del participante con debido proceso) fue aprobado por Pablo el 2026-11-24 (quedan abiertos los números de plazo y la entrega durante la medida); se lista con la identidad porque el rango CU-01..09 está lleno, y salta CU-133, que ya se usa como prefijo de pruebas en `servicios/entregas`. Los códigos de tres
dígitos rompían un supuesto de ancho fijo en `scripts/verificar_boveda.py`
(`stem[3:5]`); se corrigió para extraer el número con una expresión regular en vez
de asumir dos dígitos.

## Ver también

- [[Cumplimiento]] — qué norma obliga cada cosa
- [[Restricciones]] — qué impide, a nivel de base de datos, que se viole
- [[_Entidades]] · [[_Relaciones]] · [[Index]]
