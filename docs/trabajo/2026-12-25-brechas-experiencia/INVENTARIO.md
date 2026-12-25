# Inventario de brechas — AportaYa

- Fecha: 2026-12-25 · Comparado: `dev` 383b5cdbb contra `test` 5b391ffd8 (lo desplegado)
- Cómo se hizo: lectura de código y contratos, más mediciones HTTP a TEST. **No se ejecutó la app ni el backoffice.**
- Estados: **ROTO** (existe y no se puede completar) · **OCULTO** (existe y no se llega) · **FALTA** (no existe) · **SIN DESPLEGAR** (está en `dev`, no en TEST)
- Prioridad: P0 impide usar · P1 pedido y ausente o incompleto · P2 mejora

## Lo que hay que saber primero

1. **TEST estaba bajado a propósito** durante el relevamiento (API en 503, fronts cargando). Lo confirmó el usuario: no es una brecha.
2. **Desplegar `dev` no alcanza.** Dinero, marketplace, publicidad, soporte y links son prácticamente iguales en `dev` y TEST. Desplegar mejora sobre todo el backoffice de sistemas, el acceso y las métricas.
3. **Desplegar sin preparar rompe el ingreso.** Sin la variable `URL_BACKOFFICE`, identidad no arranca. Un superadministrador sin autenticador ni correo verificado queda afuera.

## 0. Entorno TEST

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| E-1 | API en 503 | DESCARTADA: bajada intencional | — |
| E-2 | `dev` sin promover (#940 y #961 abiertos); #940 pide antes un respaldo restaurado | SIN DESPLEGAR | P0 |
| E-3 | Cargar `URL_BACKOFFICE`, Gmail, `IDENTIDAD_FACTOR_CORREO_OPERADOR` y `CONSUMO_DE_SOCIOS_HABILITADO` | FALTA verificar | P0 |

## 1. Cargar saldo

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| S-1 | La app web se compila sin `PAGOS_DE_PRUEBA`: no sale «Simular pago» (el APK sí lo trae) | OCULTO | P0 |
| S-2 | El botón de simular aparece recién después de generar el QR | OCULTO | P1 |
| S-3 | Recargar exige identidad verificada; una cuenta nueva no llega | OCULTO | P1 |
| S-4 | El backoffice simula cuotas, no recargas, y esa pantalla no está en el menú | FALTA | P1 |

## 2. Pagar a un negocio y retirar

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| P-1 | Nadie puede confirmar la entrega: el comercio nunca cobra y la retención vence a los 7 días | ROTO | P0 |
| P-2 | Pagar escaneando el QR del negocio: el servidor tiene QR interno, la app no tiene pantalla | FALTA | P0 |
| P-3 | Simular pago a comercio | FALTA | P1 |
| P-4 | Cancelar una compra | FALTA | P1 |
| R-1 | El retiro pide pegar un identificador técnico en vez de usar la cuenta guardada en Perfil | ROTO | P0 |
| R-2 | En TEST el segundo factor del retiro responde siempre «no» | ROTO | P0 |
| R-3 | Nada dispara el desembolso: el saldo quedaría retenido sin pagarse | ROTO | P0 |
| R-4 | Bandeja de retiros y simulación del desembolso en el backoffice | FALTA | P1 |

## 3. Contabilidad

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| C-1 | El retiro de una persona no genera asiento | FALTA | P0 |
| C-2 | La compra a un negocio solo genera asiento con una variable apagada por defecto | OCULTO | P0 |
| C-3 | Transferencias y QR entre personas, sin asiento (decisión abierta) | FALTA | P1 |
| C-4 | No hay libro de asientos en el backoffice ni enlace desde cada operación; solo lo muestra la recarga | FALTA | P0 |
| C-5 | Débito y rescate de inversiones: no se encontró asiento | A CONFIRMAR | P1 |

## 4. Google Authenticator y usuarios

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| A-1 | En TEST no existe la pantalla del QR al ingresar | SIN DESPLEGAR | P0 |
| A-2 | Ver el QR exige sesión y la sesión exige autenticador: hace falta una sesión que solo permita enrolar | ROTO | P0 |
| A-3 | En TEST la invitación enlaza por defecto a `localhost` | ROTO | P0 |
| A-4 | Seeder que invite por correo real a un usuario por rol, con la lista fuera del repositorio | FALTA | P0 |
| A-5 | Reenviar invitación y ver si el correo salió | FALTA | P1 |
| A-6 | Códigos de respaldo por pérdida del teléfono | FALTA | P1 |

## 5. Marketplace

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| M-1 | Chat con el proveedor programado, sin ningún botón ni bandeja que lleve a él | OCULTO | P0 |
| M-2 | Portal del proveedor sin despliegue y sin chat | FALTA | P0 |
| M-3 | Sucursales con dirección, horario y mapa | FALTA | P0 |
| M-4 | Rediseño: dos columnas, foto cuadrada, precio primero, cercanía | FALTA | P0 |
| M-5 | Galería (hoy una foto por producto; las de demo apuntan a un dominio inválido) | FALTA | P1 |
| M-6 | Filtro por ubicación y distancia | FALTA | P1 |
| M-7 | Retiro en sucursal con QR | FALTA | P1 |
| M-8 | Guardados | FALTA | P2 |

### Alta de proveedores (KYP), pedida después del inventario

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| K-1 | El usuario reporta que el alta no funciona bien; falta reproducir dónde se corta | A CONFIRMAR | P0 |
| K-2 | Paquetes de productos por proveedor: no se encontraron en los contratos | FALTA | P0 |
| K-3 | Subusuarios con permisos por acción y sucursal; hoy hay tres roles fijos | FALTA | P0 |

## 6. Push y publicidad

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| N-1 | Todo push sale con el mismo texto y abre la misma pantalla | ROTO | P0 |
| N-2 | Motor de campañas: segmentar, programar, previsualizar, enviar | FALTA | P1 |
| N-3 | Medición de apertura, clic y conversión | FALTA | P1 |
| N-4 | Consentimiento de marketing en la app | FALTA | P1 |
| N-5 | Credenciales de Firebase y Apple, y prueba en un teléfono | FALTA | P1 |
| D-1 | La app no pide ni muestra anuncios | FALTA | P0 |
| D-2 | El administrador no ve Publicidad; crear campaña pide un permiso en pantalla y otro en el servidor | ROTO | P0 |
| D-3 | Segmento y espacio se escriben como identificador técnico; no se puede subir la creatividad | ROTO | P1 |
| D-4 | Desempeño sin impresiones, clics ni CTR | FALTA | P1 |

## 7. Soporte

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| T-1 | Ticket desde la app y chat con un operador | FALTA | P0 |
| T-2 | Bandeja: asignación, prioridad, SLA, notas internas (la tabla `ticket_soporte` existe sin uso) | FALTA | P0 |
| T-3 | Formulario de reclamo: el servidor lo recibe, la pantalla es solo un aviso sin enlace | OCULTO | P0 |
| T-4 | «Mis reclamos» y avisos de respuesta | FALTA | P1 |
| T-5 | Los nginx de la app web y del backoffice no dejan pasar WebSocket | ROTO (por configuración) | P1 |
| T-6 | Respuestas guardadas y encuesta | FALTA | P2 |

## 8. Motor de links (referencia: el de otro producto de la casa)

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| L-1 | Enlace corto y QR con destino editable, con registro de eventos | FALTA | P1 |
| L-2 | Página de enlaces por bloques: borrador, publicación, historial y restauración | FALTA | P1 |
| L-3 | Estadísticas diarias de vistas, clics y escaneos, sin guardar la IP | FALTA | P1 |
| L-4 | Que los enlaces abran la app en iPhone | FALTA | P1 |

## 9. Proveedores externos

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| X-1 | Salud y prioridad llegan del servidor y la pantalla las descarta | OCULTO | P0 |
| X-2 | El panel no muestra el adaptador que realmente está corriendo | FALTA | P0 |
| X-3 | Encender, apagar o cambiar, con motivo y doble aprobación | FALTA | P1 |
| X-4 | Latencia, errores, consumo y costo (el costo sale siempre vacío) | FALTA | P1 |

## 10. Errores, pendientes y Grafana

| ID | Brecha | Estado | Prio |
|---|---|---|---|
| O-1 | Los errores de la app y de las webs no se envían a ningún lado | FALTA | P0 |
| O-2 | Prometheus está en `dev`, no en TEST | SIN DESPLEGAR | P0 |
| O-3 | Grafana solo local y sin tableros | FALTA | P0 |
| O-4 | Alertas que calculan y no avisan a nadie | FALTA | P1 |
| O-5 | Bandeja única de pendientes, con mensajes fallidos y reproceso | FALTA | P1 |

## 11. Latencia

Medido desde la nube, no desde Bolivia: primer byte de los fronts entre 0,7 y 1,0 s. App web: 1,8 MB de código y 3,0 MB de motor gráfico, ya comprimidos.

| ID | Brecha | Prio |
|---|---|---|
| V-1 | Inicio consulta las cuotas grupo por grupo, en fila | P0 |
| V-2 | Todos los archivos se revalidan en cada visita (`no-cache`), incluso los que nunca cambian | P0 |
| V-3 | Cada servicio con 0,5 CPU y sin conexiones calientes a la base | P1 |
| V-4 | No hay caché de aplicación | P1 |
| V-5 | 200 transferencias simultáneas tardan entre 3,7 y 20,6 s (p95, informe previo); la causa es un candado que se decidió mantener | P2 |

## Mejoras de experiencia de mayor impacto

1. Inicio con saldo y tres acciones claras (Cargar, Pagar, Retirar), en una sola consulta.
2. Comprobante compartible y línea de tiempo en cada operación: solicitado, en proceso, acreditado.
3. Retiro en dos toques con la cuenta ya guardada, y fecha estimada de llegada.
4. Verificación de identidad explicada desde el primer día, con lo que cada nivel habilita.
5. «Ayuda con esta operación» dentro de cada movimiento, que abra el ticket con los datos cargados.
6. Confirmación con monto y destinatario a la vista antes de autorizar (recomendación de OWASP para autorizar transacciones).

## Decisiones del usuario

- Venden solo negocios verificados.
- Pago por QR en el local: al instante. Compra en el marketplace: retenida hasta confirmar la entrega.
- Pago por QR: pide siempre una segunda confirmación, sin importar el monto, exigida en el servidor.
- Proveedores externos: se saca el selector dev/test/prod y se conservan los demás datos.
- Usuarios de prueba por correo: alias de una sola casilla, con la lista fuera del repositorio.

Supuesto sin confirmar: la cuenta de retiro es la misma que la de cobro.

Pendiente de decidir: segunda confirmación en transferencias sin QR y en compras del marketplace.

## No cubierto

Servidor y sus registros, variables reales de Coolify, datos y roles cargados en TEST, app en un teléfono, planes de consulta de la base, normativa boliviana vigente de billetera móvil (una búsqueda no dio el texto aplicable).
