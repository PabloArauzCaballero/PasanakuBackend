# Las 75 rutas que piden un rol, clasificadas

Fuente: `rutas-por-rol.txt`, que sale del código. Clasificación propuesta por E13; no se convirtió ninguna todavía.

**Antes de producción** van las que mueven o condicionan dinero, cambian accesos o tarifas, o muestran datos de personas. **50 antes, 25 después.**

| Servicio | Antes de producción | Después |
|---|---|---|
| `nucleo-financiero` | 3: `acreditarRecarga`, `conciliarCustodia`, `ejecutarCierreDiario` | — |
| `tarifas` | 2: `emitirFactura`, `cerrarLiquidacion` | — |
| `aportes` | 4: `generarObligacionesDelPeriodo`, `darDeAltaProveedor`, `registrarDisputa`, `consultarRecaudoDiario` | 3, solo existen fuera de producción: `emitirAvisoDePagoSimulado`, `emitirAvisosSimuladosDelGrupo`, `listarPagosSimuladosDelGrupo` |
| `inversiones` | 4: `correrDevengoDeDpf`, `reintentarInstruccionesAlLibro`, `sincronizarCatalogoDeInversion`, `sincronizarValoresDeCuota` | 1: `listarCorridasDeInversiones` |
| `grupos` | 6: `resolverAdmision`, `decidirSolicitudDeIngreso`, `sustituirAdministrador`, `consultarCalendarioDeAportes`, `consultarGrupoDeBackoffice`, `listarGruposDeBackoffice` | — |
| `organizador` | 15: todas. Habilitan, sancionan o contratan a una persona, o muestran su expediente; las dos de reglas disparan acciones automáticas | — |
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
