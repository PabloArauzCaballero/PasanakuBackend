# Resto del anexo L4 (F1.L4.M04, M08–M11, M13–M17, M19–M24) — triage dec6 (2026-12-10)

Método: lectura del anexo (`docs/trabajo/2026-11-21-plan-correcciones/anexos/ANEXO-L4-identidad-cumplimiento.md`) + búsqueda en el código de la rama. «Localizado» = ruta real confirmada. Nada de esto se marca HECHO sin prueba; las que se cierran en esta sesión llevan su evidencia en `evidencia/H3-L4-<ficha>.txt`.

| Ficha | Hallazgo en el código (rama) | Estado | Qué falta exactamente |
|---|---|---|---|
| M04 alta de operador por invitación | `generarContrasenaProvisional` sigue en `identidad/infraestructura/UsuariosInternosRepositorio.java` | A MEDIAS (no abordada) | endpoint + pantalla `BO/ingreso` de primer ingreso con TOTP; token de propósito único; borrar la contraseña provisional. Exige UI + captura en 3 anchos |
| M08 políticas de fila por operación | `lectura_por_titular` ya existe en `sql/40_reglas/restricciones.sql:1986` (parcial) | A MEDIAS | separar FOR SELECT / escritura en las siete tablas y `GRANT UPDATE (col)` en `usuario`; prueba `SET ROLE` por tabla |
| M09 rol de sesión por ámbito real | no abordada | A MEDIAS | `app.rol` derivado, vigencia en `UsuarioRepositorio.perfilDe`; matriz RLS real |
| M10 personal interno acotado | `RotacionDeRolesInternos.java` sigue (identidad) | ver estado final abajo | |
| M11 pares incompatibles como catálogo | no existe `par_incompatible` | A MEDIAS | tabla + FK a `permiso` + semilla + `SegregacionDeFunciones` leyendo el catálogo |
| M13 sin enumeración | no hay hash señuelo en `CU04Autenticar` | A MEDIAS | respuesta uniforme en alta y verificación de correo + medición de tiempo |
| M14 sin carreras | `AccesoRepositorio` sin `FOR UPDATE` | A MEDIAS | bloqueo por usuario, último administrador atómico, prueba con hilos reales |
| M15 iss/aud | emisores en `EmisorDeAcceso`/`EvidenciaDeStepUpJwt`; sin validación `aud` por servicio | A MEDIAS | decodificador + `sesion_id` en operaciones de dinero (cruza servicios, pacto F0.L4.M05) |
| M16 estado de seguridad persistido | `ConcurrentHashMap` en `CU04StepUp` y `DesafioLocal` | A MEDIAS | desafíos en `token_verificacion`, prueba con dos instancias |
| M17 step-up ligado al retiro | sin claim con hash de (cuenta, destino, monto, moneda, clave) | A MEDIAS | emisión en identidad + verificación en nucleo-financiero (cruza servicios) |
| M19 invitar/buscar por teléfono | `ContextoSesion.deSistema(ctx.usuarioId())` en `BuscarPorTelefono` y `ContactoEnGrupoRepositorio` | A MEDIAS | membresía vigente vía grupos con token de servicio (cruza servicios) |
| M20 evidencia KYC inmutable | no abordada | A MEDIAS | precondición de estado en el INSERT de fotos |
| M21 retención del retiro | no abordada | A MEDIAS | trigger en `retencion_saldo` + API que no cierra retenciones con `referencia_tipo` |
| M22 encaje | regla R-BIL-11b en `restricciones.sql:668` | A MEDIAS | restringir a INSERT/AUTORIZADA y por moneda |
| M23 asiento de costo del retiro | `costo_retiro` en `OrdenRetiroRepositorio` | A MEDIAS | asiento de tres patas con moneda e idempotencia (regla 91.6: asientos, cuadre, reversa pegados) |
| M24 append-only | `consentimiento` (`revocado_en`) y `envio_regulatorio` (`estado`, `reintentos`) SE ACTUALIZAN por diseño: no pueden ser append-only sin rediseño | ver estado final abajo | |


## Re-triage dec9-lote6 (2026-12-10) — la tabla de arriba estaba desactualizada

Se buscó cada ficha en el código de `origin/pablo/tren4-20261210` y se **corrieron** las pruebas que ya existían (salida literal: `../../2026-12-10-dec9-lote6/evidencia/H3-L4-verificacion.txt`, contra PostgreSQL real por Testcontainers).

| Ficha | Estado dec9 | Evidencia | Qué queda |
|---|---|---|---|
| M13 sin enumeración | A MEDIAS (login HECHO) | `CU04SinEnumeracionTest` 3/3: misma respuesta AP-CU04-01 para teléfono registrado y libre, se paga Argon2 en ambos casos y el tiempo existente/inexistente difiere menos que el margen declarado (`CU04Autenticar.hashSenuelo`) | Alta (`CU01RegistrarUsuario`, AP-CU01-03 con el `campo` que ya existe) y verificación de correo siguen diciendo qué existe: respuesta uniforme + aviso al dueño cambia el contrato público y la experiencia de registro → decisión de producto; supuesto a confirmar con Pablo: se mantiene el mensaje actual en el alta |
| M14 sin carreras | HECHO (tope y último administrador) | `CU04ConcurrenciaTest` 1/1 (N+1 ingresos paralelos con clave mala → bloqueo tras EXACTAMENTE el tope; `AccesoRepositorio.serializarPorUsuario`, advisory lock) y `CU08ContinuidadConcurrenteTest` 1/1 (`ReglasDeGobierno.noDejaSinAdministrador`, la segunda comprobación espera); índice `uq_usuario_codigo_publico` UNIQUE | No cubierto: reintento acotado y largo del código público (la unicidad la garantiza el índice) |
| M20 evidencia KYC inmutable | HECHO | `CUEvidenciaInmutableTest` 6/6 (`ExpedienteRepositorio.sinDecisionTomada`: la precondición va en el UPDATE; AP-CU01-08 «la evidencia no se reemplaza» en APROBADA/RECHAZADA/VENCIDA) | No cubierto: trigger append-only sobre fotos probado con UPDATE directo (las fotos son columnas de la verificación, no filas propias) |
| M22 encaje por moneda y transición | HECHO | `CU11EncajePorMonedaYTransicionTest` 3/3 | — |
| M04, M08, M09, M10, M11, M15, M16, M17, M19, M21, M23, M24 | A MEDIAS (sin cambio) | sin prueba existente que las cubra | cada una cruza RLS, tokens o contratos entre servicios con dinero (regla 91/98): requieren contrato versionado + pacto + prueba de caída (98.8) y no se improvisan; las cuatro respuestas de cada una siguen en la tabla de arriba |
