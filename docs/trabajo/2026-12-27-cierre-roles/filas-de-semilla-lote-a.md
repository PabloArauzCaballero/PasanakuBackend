# Filas de siembra que pide el lote de rutas fuera de identidad (e13 H1.S3.M3)

La siembra la escribe un solo lote. Hasta que estas filas estén, las rutas de abajo siguen pidiendo el cargo.
Cada permiso va **solo** al cargo que hoy pasa: nadie gana ni pierde acceso. Sin pares incompatibles nuevos: proponer y decidir
ya exigen dos personas en cada acto.

## `permiso` (en `infra/seeders/minimos/10-roles-y-permisos.json`)

```json
{"codigo": "INCIDENTE_SEGURIDAD_GESTIONAR", "descripcion": "Registrar un incidente de seguridad y reportarlo al organismo", "recurso": "incidente_seguridad", "accion": "GESTIONAR_SEGURIDAD", "requiere_mfa": false, "nivel_riesgo": "ALTO", "exige_motivo": true},
{"codigo": "AVISO_INTERNO_EMITIR", "descripcion": "Emitir un aviso interno a una persona o un cargo", "recurso": "aviso_interno", "accion": "EMITIR", "requiere_mfa": false, "nivel_riesgo": "MEDIO", "exige_motivo": false},
{"codigo": "PLANTILLA_MENSAJE_PROPONER", "descripcion": "Proponer una plantilla de mensaje o una version", "recurso": "plantilla_mensaje", "accion": "PROPONER", "requiere_mfa": false, "nivel_riesgo": "MEDIO", "exige_motivo": false},
{"codigo": "PLANTILLA_MENSAJE_DECIDIR", "descripcion": "Aprobar o rechazar la version de plantilla que propuso otra persona", "recurso": "plantilla_mensaje", "accion": "DECIDIR", "requiere_mfa": false, "nivel_riesgo": "MEDIO", "exige_motivo": false},
{"codigo": "PROVEEDOR_MENSAJERIA_PROPONER", "descripcion": "Dar de alta un proveedor de mensajeria y proponer su cambio", "recurso": "proveedor_mensajeria", "accion": "PROPONER", "requiere_mfa": false, "nivel_riesgo": "MEDIO", "exige_motivo": false},
{"codigo": "PROVEEDOR_MENSAJERIA_DECIDIR", "descripcion": "Aprobar o rechazar el cambio de proveedor que propuso otra persona", "recurso": "proveedor_mensajeria", "accion": "DECIDIR", "requiere_mfa": false, "nivel_riesgo": "MEDIO", "exige_motivo": false},
{"codigo": "REPUTACION_CALCULAR", "descripcion": "Registrar eventos de reputacion, recalcular puntajes, tomar instantaneas y evaluar insignias", "recurso": "reputacion", "accion": "CALCULAR", "requiere_mfa": false, "nivel_riesgo": "MEDIO", "exige_motivo": true},
{"codigo": "RESENA_MODERAR", "descripcion": "Moderar una resena", "recurso": "resena", "accion": "MODERAR", "requiere_mfa": false, "nivel_riesgo": "MEDIO", "exige_motivo": false},
```

## `rol_permiso`

```json
{"rol_id": {"$ref": "rol", "codigo": "RESPONSABLE_SEGURIDAD"}, "permiso_id": {"$ref": "permiso", "codigo": "INCIDENTE_SEGURIDAD_GESTIONAR"}},
{"rol_id": {"$ref": "rol", "codigo": "ADMIN_PLATAFORMA"}, "permiso_id": {"$ref": "permiso", "codigo": "AVISO_INTERNO_EMITIR"}},
{"rol_id": {"$ref": "rol", "codigo": "ADMIN_PLATAFORMA"}, "permiso_id": {"$ref": "permiso", "codigo": "PLANTILLA_MENSAJE_PROPONER"}},
{"rol_id": {"$ref": "rol", "codigo": "ADMIN_PLATAFORMA"}, "permiso_id": {"$ref": "permiso", "codigo": "PLANTILLA_MENSAJE_DECIDIR"}},
{"rol_id": {"$ref": "rol", "codigo": "ADMIN_PLATAFORMA"}, "permiso_id": {"$ref": "permiso", "codigo": "PROVEEDOR_MENSAJERIA_PROPONER"}},
{"rol_id": {"$ref": "rol", "codigo": "ADMIN_PLATAFORMA"}, "permiso_id": {"$ref": "permiso", "codigo": "PROVEEDOR_MENSAJERIA_DECIDIR"}},
{"rol_id": {"$ref": "rol", "codigo": "SOPORTE"}, "permiso_id": {"$ref": "permiso", "codigo": "REPUTACION_CALCULAR"}},
{"rol_id": {"$ref": "rol", "codigo": "MODERADOR_CONTENIDO"}, "permiso_id": {"$ref": "permiso", "codigo": "RESENA_MODERAR"}},
```

Después: regenerar `sql/60_semillas/10-roles-y-permisos.sql` con su generador.

## Qué ruta pide cuál

| Permiso | Rutas |
|---|---|
| `INCIDENTE_SEGURIDAD_GESTIONAR` | `CumplimientoController.registrarIncidente`, `reportarIncidente` |
| `AVISO_INTERNO_EMITIR` | `AvisosInternosController.emitirAvisoInterno` (queda `ALARMA_EMITIR` de alternativa) y `AlertasDelEvaluador` |
| `PLANTILLA_MENSAJE_PROPONER` | `proponerPlantilla`, `proponerVersionDePlantilla` |
| `PLANTILLA_MENSAJE_DECIDIR` | `aprobarVersionDePlantilla`, `rechazarVersionDePlantilla` |
| `PROVEEDOR_MENSAJERIA_PROPONER` | `darDeAltaProveedorDeMensajeria`, `proponerCambioDeProveedor` |
| `PROVEEDOR_MENSAJERIA_DECIDIR` | `aprobarCambioDeProveedor`, `rechazarCambioDeProveedor` |
| `REPUTACION_CALCULAR` | `registrarEventoReputacion`, `recalcularPuntaje`, `tomarSnapshotReputacion`, `evaluarInsignias` |
| `RESENA_MODERAR` | `moderarResena` |

## Lo que se cambia junto con esas rutas

- Backoffice: las pantallas de mensajería y proveedores preguntan por `ADMIN_PLATAFORMA`; pasan a preguntar por el permiso nuevo.
- `rutas-convertidas.txt` suma una línea por ruta y `rutas-por-rol.txt` pierde las suyas.
