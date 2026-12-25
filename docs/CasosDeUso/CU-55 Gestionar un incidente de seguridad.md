---
tags:
  - caso-uso
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
codigo: CU-55
criticidad: alta
actores: [Responsable de seguridad, Legal, Comunicación]
normas: [ASFI Gestión de Seguridad de la Información, ISO/IEC 27001 A.5.24-A.5.28]
---

# CU-55 — Gestionar un incidente de seguridad de la información

> **Objetivo.** Contener rápido, **reportar en plazo** y notificar a los titulares
> cuando hay datos personales afectados. Tres relojes distintos corriendo en
> paralelo, todos guardados.

## Actores y disparador

- **Actor principal:** responsable de seguridad de la información.
- **Actores secundarios:** legal, comunicación, proveedores involucrados.
- **Disparadores:** detección por monitoreo, reporte de un usuario, aviso de un
  tercero, hallazgo de auditoría.

## Precondiciones

1. Existe [[activo_informacion]] inventariado y clasificado.
2. Hay [[designacion_regulatoria]] activa con
   `cargo='RESPONSABLE_SEGURIDAD_INFORMACION'`.

## Flujo principal

1. Se crea [[incidente_seguridad]] con `codigo`, `tipo`, `severidad`,
   `activo_informacion_id`, `detectado_en` y **`plazo_reporte` calculado y
   guardado**.
2. Se determina `datos_personales_afectados` y `usuarios_afectados` consultando la
   clasificación del activo y los [[contrato_tercero]] involucrados.
3. **Contención**: se aplican medidas (revocar sesiones, rotar credenciales,
   bloquear cuentas) y se registra `contenido_en`. Las acciones quedan en
   [[bitacora_evento]].
4. **Reporte al organismo**: dentro del plazo se remite y se guarda
   `reportado_al_organismo_en`.
5. **Notificación a titulares**: si hay datos personales afectados, Seguridad carga
   en [[lista_afectados_incidente]] los identificadores de las personas, qué tipos de
   datos se alcanzaron y desde cuándo si se sabe, y **otra persona** la confirma. Cada [[titular_afectado]] recibe su aviso y su constancia
   vuelve a `avisado_en`. Con todos avisados por el sistema, sin listas por confirmar y si son tantos
   como los declarados, se guarda `notificado_a_titulares_en`. Si no, lo pide una
   persona con motivo escrito y lo confirma **otra**, con los dos números a la vista
   ([[cierre_aviso_incidente]]).
6. Se enlaza [[evento_riesgo_operativo]] con la pérdida asociada
   ([[CU-54 Registrar un evento de riesgo operativo]]).
7. Cierre con `leccion_aprendida` y, si corresponde, [[control_interno]] nuevo o
   [[plan_accion_riesgo]].

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El incidente ocurre en un tercero | Se registra igual: la responsabilidad frente al cliente no se terceriza. Se evalúa el contrato ([[evaluacion_tercero]]) |
| 4a | Vence el plazo de reporte | Queda visible como vencido; escala a hallazgo y potencial observación regulatoria |
| 5a | Se desconoce el alcance exacto | Se notifica igual con la información disponible y se actualiza; no se espera a tener el número final |
| 5c | Pasó el tiempo de espera y a alguien no se le pudo avisar por la app ni por correo | Se le avisa por otro medio y queda quién, cuándo y cómo, también en la bitácora; se cuenta aparte y el cierre lo confirma otra persona |
| 5b | La lista estaba mal | Se descarta sin avisar a nadie y se carga otra |
| 5d | Aparecen más afectados con el incidente ya notificado | Al confirmarse la lista nueva deja de estar notificado, y vuelve a estarlo cuando a ellos también les llegó |
| 5f | Cambia la cantidad de afectados mientras se investiga | Se agrega una [[estimacion_afectados_incidente]] con motivo, fecha y autor; vale la última. Subirla la hace una persona; bajarla la confirma otra. Si el incidente ya estaba notificado y los números dejan de cerrar, se reabre |
| 5e | Los números cambian entre el pedido de cierre y la confirmación | No se confirma: se descarta y se pide de nuevo |
| 3a | Compromiso de credenciales | Se fuerza rotación masiva y se revocan [[sesion]] activas |

## Postcondiciones

- Existe línea de tiempo completa: detección, contención, reporte y notificación,
  con los plazos que regían ese día.

## Contrato · `openapi/cumplimiento.yaml`

> **Vive en `cumplimiento`, no en `auditoria`.** Las tablas que este caso de uso
> escribe —[[incidente_seguridad]], [[activo_informacion]], [[designacion_regulatoria]],
> [[contrato_tercero]]— están en el esquema `cumplimiento`, y `svc_auditoria` no tiene
> `GRANT` sobre él. Implementarlo allá habría exigido leer el esquema de otro servicio,
> que es el invariante 11.
>
> Las rutas también cambiaron: van bajo `/cumplimiento/seguridad/…` en vez de
> `/seguridad/…`, porque `/seguridad` no es un prefijo reservado de este servicio.
>
> **El enlace con [[contrato_tercero]] se resuelve por el activo.**
> `incidente_seguridad` no tiene columna propia para el contrato, y agregársela
> duplicaría un dato que ya vive —y se mantiene— en el inventario de activos.

```ts
export const EntradaCU55 = z.object({
  tipo: z.enum(['ACCESO_NO_AUTORIZADO','FUGA_DE_DATOS','MALWARE','DENEGACION_SERVICIO','PHISHING','FRAUDE_TECNOLOGICO']),
  severidad: z.enum(['BAJA','MEDIA','ALTA','CRITICA']),
  activoInformacionId: z.string().uuid().optional(),
  datosPersonalesAfectados: z.boolean(),
  usuariosAfectados: z.number().int(),
  detectadoEn: z.string().datetime(),
}).strict()

export const SalidaCU55 = z.object({
  incidenteId: z.string().uuid(),
  codigo: z.string(),
  plazoReporte: z.string().datetime(),
  requiereNotificarTitulares: z.boolean(),
  eventoRiesgoId: z.string().uuid().nullable(),
}).strict()

export const ErroresCU55 = {
  SIN_RESPONSABLE_DESIGNADO: 'AP-CU55-01',
  PLAZO_REPORTE_VENCIDO: 'AP-CU55-02',
  CIERRE_SIN_NOTIFICAR: 'AP-CU55-03',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU55-04',
  LISTA_DE_AFECTADOS_INVALIDA: 'AP-CU55-05',
  LISTA_YA_RESUELTA: 'AP-CU55-06',
  MISMA_PERSONA: 'AP-CU55-07',
  SIN_ENTREGAS: 'AP-CU55-08',
  AVISO_A_MANO_INVALIDO: 'AP-CU55-09',
  CIERRE_INVALIDO: 'AP-CU55-10',
  ESTIMACION_INVALIDA: 'AP-CU55-11',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SIN_RESPONSABLE_DESIGNADO` | No hay responsable de seguridad activo |
| `PLAZO_REPORTE_VENCIDO` | Se reporta igual y se abre hallazgo |
| `CIERRE_SIN_NOTIFICAR` | Con datos personales afectados no se cierra sin notificar (R-SEG-05) |
| `FILTRO_DE_LISTADO_INVALIDO` | La cola recibió un estado desconocido, o `antesDe` sin `antesDeId` (o al revés) |
| `LISTA_DE_AFECTADOS_INVALIDA` | Está vacía, repite a alguien, nombra a quien no existe o a quien ya estaba, la fecha es posterior al incidente, o hay otra sin confirmar |
| `LISTA_YA_RESUELTA` | No hay una lista por confirmar con ese identificador |
| `MISMA_PERSONA` | Quien cargó la lista, pidió el cierre, pidió bajar la cantidad o registró un aviso por otro medio no lo puede confirmar (R-SEG-21) |
| `SIN_ENTREGAS` | Todavía no le llegó a nadie, hay avisos en camino o una lista sin confirmar, o los números no coinciden: no se marca notificado |
| `AVISO_A_MANO_INVALIDO` | La persona no figura «no le llegó» (todavía está en camino, ya consta avisada o no está en una lista confirmada), o la fecha es futura o anterior al incidente |
| `CIERRE_INVALIDO` | El motivo es muy corto, ya hay un pedido de cierre, ese ya se resolvió, o los números cambiaron desde que se pidió |
| `ESTIMACION_INVALIDA` | Es la misma cantidad, el motivo es muy corto, ya hay una por confirmar, esa ya se resolvió, o la cantidad cambió desde que se pidió |

**Cola del backoffice (carril A · H9).** `GET /cumplimiento/seguridad/incidentes` (`listarIncidentesDeSeguridad`, el rol RESPONSABLE_SEGURIDAD, con `AUDITORIA_LEER` como
alternativa) pagina por cursor de la más reciente a la más antigua y devuelve tipo, severidad, relojes de reporte y notificación y estado; sin vector ni lección aprendida.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `calcularPlazosDelIncidente` | Contención, reporte y notificación; se guardan, no se recalculan |
| Molécula | `IncidenteSeguridadRepositorio` | Expediente del incidente |
| Molécula | `ActivoInformacionRepositorio` | Activo afectado y su clasificación |
| Organismo | `CU55GestionarIncidente` | Transacción: alta, plazos y enlace con riesgo operativo |
| Página | `POST /cumplimiento/seguridad/incidentes` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `seguridad.incidente_detectado` | Contención y relojes de reporte | `RESPONSABLE_SEGURIDAD` |
| `seguridad.titular_afectado` | El aviso a esa persona; uno por afectado, al confirmar la lista | `RESPONSABLE_SEGURIDAD` o `OFICIAL_CUMPLIMIENTO` |
| `seguridad.titulares_notificados` | Constancia de la notificación, con los declarados, a cuántos les llegó y a cuántos no | — |

## Interfaz

- **App:** Si afecta al usuario, recibe un aviso claro de qué pasó y qué hacer.
- **Backoffice:** Panel de incidentes con los tres relojes y su vencimiento.

## Restricciones aplicables

`R-SEG-05` · `R-SEG-21` · `R-SEG-02` · `R-RIS-01` · `R-AUD-01`

## Evidencia que deja

[[incidente_seguridad]] · [[activo_informacion]] · [[evento_riesgo_operativo]] ·
[[bitacora_evento]] · [[plan_accion_riesgo]]

## Criterios de aceptación

```gherkin
Dado un incidente con datos personales afectados
Cuando se registra
Entonces plazo_reporte queda guardado
Y al reportar se completa reportado_al_organismo_en

Dado un incidente contenido pero no reportado dentro del plazo
Cuando corre el control diario
Entonces figura como vencido y genera hallazgo

Dado un incidente en un proveedor crítico
Cuando se registra
Entonces queda enlazado al contrato_tercero correspondiente

# Cola del backoffice (carril A)
Dados dos incidentes DETECTADO
Cuando Seguridad recorre la cola de a uno
Entonces ve cada uno una sola vez, del más reciente al más antiguo, con su plazo de reporte

# Aviso a los afectados (condición 137)
Dada una lista de afectados que cargó Seguridad
Cuando la misma persona la quiere confirmar
Entonces se rechaza y nadie recibe un aviso

Dada una lista confirmada por otra persona
Cuando a cada afectado le queda guardado su aviso
Entonces el incidente queda notificado con ese conteo

Dado un incidente sin avisos entregados
Cuando alguien lo quiere marcar como notificado
Entonces se rechaza

Dado un afectado sin constancia de aviso
Cuando una persona registra que le avisó por otro medio
Entonces queda quién, cuándo y cómo, y se cuenta aparte

Dado un incidente cuyos declarados no son los de las listas
Cuando una persona pide el cierre con motivo y otra lo confirma
Entonces queda notificado con los dos números y el motivo en la bitácora

Dado un incidente cuya cantidad de afectados cambia
Cuando una persona la quiere bajar
Entonces vale recién cuando otra lo confirma, y la anterior queda registrada
```

## Ver también

[[CU-04 Autenticar con MFA y registrar dispositivo]] · [[CU-07 Ejercer derechos sobre datos personales]] · [[CU-08 Asignar y revocar roles de operador]] · [[CU-09 Cambiar credenciales y solicitar la baja]] · [[CU-54 Registrar un evento de riesgo operativo]] · [[CU-134 Directorio y ficha del participante, y suspensión o bloqueo de su cuenta por seguridad con debido proceso]]
