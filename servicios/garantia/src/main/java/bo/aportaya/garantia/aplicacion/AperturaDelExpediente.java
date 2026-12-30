package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.SalidaDeclaracion;
import bo.aportaya.garantia.dominio.EstadoDelExpediente;
import bo.aportaya.garantia.dominio.PlazoDelExpediente;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ReemplazoDeExpedientes;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/** Las filas con las que nace un expediente de {@link CU25DeclararIncumplimiento}: el registro, su evidencia y su historial. */
final class AperturaDelExpediente {

    private final ExpedienteRepositorio expedientes;
    private final ReemplazoDeExpedientes reemplazos = new ReemplazoDeExpedientes();
    private final CalendarioHabil calendario;
    private final int diasDeDescargo;

    AperturaDelExpediente(ExpedienteRepositorio expedientes, CalendarioHabil calendario, int diasDeDescargo) {
        this.expedientes = expedientes;
        this.calendario = calendario;
        this.diasDeDescargo = diasDeDescargo;
    }

    SalidaDeclaracion abrir(DSLContext dsl, EntradaDeclaracion entrada, ContextoSesion ctx, OffsetDateTime ahora) {
        // Un expediente por obligacion: dos por el mismo impago le cobran dos veces
        // la misma falta a la misma persona. Salvo que el anterior se haya anulado por error nuestro (R-GAR-30).
        var previo = expedientes.porObligacion(dsl, entrada.obligacionId());
        boolean reemplaza = previo.isPresent()
                && reemplazos.sePuedeReemplazar(dsl, previo.get().id(), !ctx.esSistema());
        if (previo.isPresent() && !reemplaza) {
            var expediente = previo.get();
            return new SalidaDeclaracion(
                    expediente.id(),
                    expediente.codigoExpediente(),
                    expedientes.estadoCorriente(dsl, expediente.id()),
                    expediente.fechaLimiteSubsanacion(),
                    false);
        }

        // AP-CU25-01: sin evidencia no se declara. Declarar un incumplimiento sin
        // con que probarlo deja al participante sin nada contra que defenderse.
        if (entrada.descripcionDeLaEvidencia() == null
                || entrada.descripcionDeLaEvidencia().isBlank()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(25, 1), "No se declara un incumplimiento sin evidencia que lo respalde.");
        }

        int reincidencia = reemplazos.expedientesPreviosDe(dsl, entrada.usuarioId()) + 1;
        // R19-02: la deteccion automatica (P-16) la declara el sistema, que no es una fila de identidad.usuario: el
        // actor queda vacio (las tres columnas lo admiten) y el historial la marca es_automatico (CU-25, paso 6).
        UUID actor = ctx.esSistema() ? null : ctx.usuarioId();
        // Provisorio: el que vale se fija cuando consta el aviso a la persona (R-GAR-21).
        OffsetDateTime limiteProvisorio = PlazoDelExpediente.limite(ahora, diasDeDescargo, calendario);

        UUID expedienteId = expedientes.abrir(
                dsl,
                entrada.codigoExpediente(),
                entrada.usuarioId(),
                entrada.participanteId(),
                entrada.grupoId(),
                entrada.periodoId(),
                entrada.cupoId(),
                entrada.obligacionId(),
                previo.map(ExpedienteRepositorio.Expediente::id).orElse(null),
                entrada.tipo(),
                entrada.severidad(),
                entrada.origenDeteccion(),
                entrada.montoInvolucrado(),
                entrada.diasMora(),
                reincidencia,
                entrada.afectoALaEntrega(),
                actor,
                ahora,
                limiteProvisorio,
                ahora);

        // La evidencia queda inmutable desde el momento en que entra.
        expedientes.agregarEvidencia(
                dsl,
                expedienteId,
                entrada.tipoDeEvidencia(),
                entrada.descripcionDeLaEvidencia(),
                entrada.urlDeLaEvidencia(),
                entrada.hashDeLaEvidencia(),
                null,
                actor,
                ahora);

        expedientes.registrarTransicion(
                dsl,
                expedienteId,
                null,
                EstadoDelExpediente.NOTIFICADO,
                "Incumplimiento declarado y notificado al participante",
                entrada.montoInvolucrado(),
                actor,
                ctx.esSistema(),
                ahora);

        return new SalidaDeclaracion(
                expedienteId, entrada.codigoExpediente(), EstadoDelExpediente.NOTIFICADO, limiteProvisorio, true);
    }
}
