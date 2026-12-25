# Las 75 rutas que piden un rol, clasificadas

Fuente: `rutas-por-rol.txt`, que sale del código. Clasificación propuesta por E13; el avance está al final.

**Antes de producción** van las que mueven o condicionan dinero, cambian accesos o tarifas, o muestran datos de personas. **39 antes, 36 después.**

Corrección: la primera versión decía 50 y 25. Contaba como urgentes 11 rutas de `organizador` que están retiradas: responden 410 y no
hacen nada. Se revisaron las 75 y no hay otras así.

| Servicio | Antes de producción | Después |
|---|---|---|
| `nucleo-financiero` | 3: `acreditarRecarga`, `conciliarCustodia`, `ejecutarCierreDiario` | — |
| `tarifas` | 2: `emitirFactura`, `cerrarLiquidacion` | — |
| `aportes` | 4: `generarObligacionesDelPeriodo`, `darDeAltaProveedor`, `registrarDisputa`, `consultarRecaudoDiario` | 3, solo existen fuera de producción: `emitirAvisoDePagoSimulado`, `emitirAvisosSimuladosDelGrupo`, `listarPagosSimuladosDelGrupo` |
| `inversiones` | 4: `correrDevengoDeDpf`, `reintentarInstruccionesAlLibro`, `sincronizarCatalogoDeInversion`, `sincronizarValoresDeCuota` | 1: `listarCorridasDeInversiones` |
| `grupos` | 6: `resolverAdmision`, `decidirSolicitudDeIngreso`, `sustituirAdministrador`, `consultarCalendarioDeAportes`, `consultarGrupoDeBackoffice`, `listarGruposDeBackoffice` | — |
| `organizador` | 4: `sancionarOrganizador`, `resolverApelacion`, `definirRegla`, `activarRegla` | 11 retiradas, sin efecto: se borran cuando el contrato deje de declararlas |
| `transparencia` | 6: `registrarEventoReputacion`, `compensarEventoReputacion`, `recalcularPuntaje`, `tomarSnapshotReputacion`, `evaluarRiesgo`, `cerrarAlertaRiesgo`. La calificación decide el orden de cobro (ADR-059) | 4: `evaluarInsignias`, `revocarInsignia`, `moderarResena`, `listarEtapas` |
| `cumplimiento` | 8: `consultarCribado`, `resolverCribado`, `elevarDiligencia`, `confirmarSegundaRevisionDiligencia`, `listarRequerimientosDeAutoridad`, `registrarRequerimientoDeAutoridad`, `responderRequerimientoDeAutoridad`, `notificarTitulares` | 8: actas de comité, riesgo operativo (2), continuidad (2) e incidentes (3) |
| `notificaciones` | 2: `emitirNotificacion`, `darDeAltaProveedorDeMensajeria`, que recibe datos de contacto | 9: avisos internos (4) y plantillas (5) |

## Cómo se convierte cada una

1. Se siembra el permiso y se le da **exactamente** a los roles que hoy pasan. En las que piden `ADMIN_PLATAFORMA` es solo ese rol:
   `SUPER_ADMIN` hoy no pasa y seguiría sin pasar.
2. Se cambia la anotación y se borra la línea de `rutas-por-rol.txt`.
3. Una prueba compara la matriz de quién entra, antes y después: tiene que dar igual.

Excepción acordada: `conciliarCustodia` pasa de Tesorería a Contabilidad. Es el objetivo del cambio, no una conversión neutra.

Orden: `nucleo-financiero`, `tarifas`, `aportes`, `inversiones`, `grupos`, `transparencia`, `organizador`, `cumplimiento`, `notificaciones`.
Cada servicio espera a no tener otro PR en la fila.

## Avance

El 2026-12-25 los únicos sin PR abierto que toque su código eran `organizador` y `cumplimiento`. Se empezó por esos dos.

Ya había permisos sembrados y sin uso que parecían servir (`ORGANIZADORES_SANCIONAR`, `AUTOMATIZACION_ADMINISTRAR`), pero los tienen otros
roles: usarlos habría dado acceso a gente que hoy no entra. Por eso cada ruta convertida lleva un permiso nuevo.

`RutasConvertidasContratoTest` compara, para cada una, los roles que entraban con los que la siembra habilita.


| Servicio | Rama | Convertidas |
|---|---|---|
| `organizador` | `-h7` | 4 de 4 |
| `cumplimiento` | `-h8` | 8 de 8 |

Faltan 27 antes de producción.
