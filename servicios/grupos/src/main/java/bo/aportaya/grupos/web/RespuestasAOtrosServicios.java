package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.web.generado.modelo.ActividadEnGrupos;
import bo.aportaya.grupos.web.generado.modelo.AliasResuelto;
import bo.aportaya.grupos.web.generado.modelo.CompaneroIdentificado;
import bo.aportaya.grupos.web.generado.modelo.PaqueteDelSorteo;
import bo.aportaya.grupos.web.generado.modelo.TitularDelParticipante;
import bo.aportaya.grupos.web.generado.modelo.TitularDelTurno;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * Las tres respuestas que este servicio le debe a los demas.
 *
 * <p>No son casos de uso: son lo que permite que {@code nucleo-financiero} transfiera a
 * un alias, sepa si puede cerrar una billetera, y que {@code transparencia} verifique un
 * sorteo — **sin leer este esquema** (invariante 11).
 *
 * <p>Vive aparte del controlador porque el generador agrupa las trece operaciones de
 * {@code /grupos} en una sola interfaz: dos {@code @RestController} registrarian dos
 * veces cada mapeo. Lo que si se puede separar es a donde delega.
 */
@Component
class RespuestasAOtrosServicios {

    private final Consultas consultas;

    RespuestasAOtrosServicios(Consultas consultas) {
        this.consultas = consultas;
    }

    /**
     * La persona detras de un alias, y nada mas: esto no es un directorio.
     *
     * <p>Devuelve el usuario, no la cuenta. La cuenta vive en
     * {@code nucleo_financiero} y este servicio no lee ese esquema (invariante 11):
     * quien pregunta ya sabe traducir un usuario a su billetera, porque es suya.
     */
    ResponseEntity<AliasResuelto> resolverAlias(String alias, ContextoSesion ctx) {
        var usuario = consultas.usuarioDelAlias(alias, ctx);

        var respuesta = new AliasResuelto();
        respuesta.setExiste(usuario.isPresent());
        usuario.ifPresent(respuesta::setUsuarioId);
        return ResponseEntity.ok(respuesta);
    }

    /** v2 (H1.S1.M5): el alias llega en el cuerpo; mas de una persona con ese alias es 422 AP-CU12-20. */
    ResponseEntity<AliasResuelto> resolverAliasPorCuerpo(String alias, ContextoSesion ctx) {
        var usuario = consultas.usuarioDelAliasOError(alias, ctx);

        var respuesta = new AliasResuelto();
        respuesta.setExiste(usuario.isPresent());
        usuario.ifPresent(respuesta::setUsuarioId);
        return ResponseEntity.ok(respuesta);
    }

    /** CU-12 (condicion 159): el companero a quien se le quiere transferir. El contrato exige uno solo de los dos datos. */
    ResponseEntity<CompaneroIdentificado> identificarCompanero(String alias, UUID participanteId, ContextoSesion ctx) {
        if ((alias == null) == (participanteId == null)) {
            throw new jakarta.validation.ConstraintViolationException(
                    "alias o participanteId: exactamente uno", java.util.Set.of());
        }
        var companeros = consultas.companeros(
                java.util.Optional.ofNullable(alias), java.util.Optional.ofNullable(participanteId), ctx);
        var respuesta = new CompaneroIdentificado();
        respuesta.setResultado(
                switch (companeros.size()) {
                    case 0 -> CompaneroIdentificado.ResultadoEnum.NINGUNA;
                    case 1 -> CompaneroIdentificado.ResultadoEnum.UNA;
                    default -> CompaneroIdentificado.ResultadoEnum.VARIAS;
                });
        if (companeros.size() == 1) {
            var uno = companeros.getFirst();
            respuesta.setUsuarioId(uno.usuarioId());
            respuesta.setNombreEnElGrupo(uno.nombreEnElGrupo());
            respuesta.setGrupoNombre(uno.grupo());
        }
        return ResponseEntity.ok(respuesta);
    }

    /** De que usuario es un participante, y nada mas (EJEC-19d). Inexistente: 404 sin cuerpo. */
    ResponseEntity<TitularDelParticipante> consultarTitularDelParticipante(UUID participanteId, ContextoSesion ctx) {
        return consultas
                .usuarioDelParticipante(participanteId, ctx)
                .map(usuario -> new TitularDelParticipante()
                        .participanteId(participanteId)
                        .usuarioId(usuario))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** De quien es hoy y si se le puede cobrar esa cuota. Quien ya no participa, o un periodo de otro grupo: 404 sin cuerpo. */
    ResponseEntity<bo.aportaya.grupos.web.generado.modelo.TitularParaCobro> consultarTitularParaCobro(
            UUID participanteId, UUID periodoId, ContextoSesion ctx) {
        return consultas
                .titularParaCobro(participanteId, periodoId, ctx)
                .map(t -> new bo.aportaya.grupos.web.generado.modelo.TitularParaCobro()
                        .participanteId(participanteId)
                        .periodoId(periodoId)
                        .usuarioId(t.usuarioId())
                        .periodoAbierto(t.periodoAbierto())
                        .grupoNombre(t.grupoNombre())
                        .periodoNumero(t.periodoNumero()))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Si la persona es o fue del grupo. Grupo inexistente: 404 sin cuerpo. */
    ResponseEntity<bo.aportaya.grupos.web.generado.modelo.PertenenciaAlGrupo> consultarPertenencia(
            UUID grupoId, UUID usuarioId, ContextoSesion ctx) {
        return consultas
                .pertenece(grupoId, usuarioId, ctx)
                .map(pertenece -> new bo.aportaya.grupos.web.generado.modelo.PertenenciaAlGrupo()
                        .grupoId(grupoId)
                        .usuarioId(usuarioId)
                        .pertenece(pertenece))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Quien es hoy el dueño de un turno, y si lo tiene. Turno inexistente: 404 sin cuerpo. */
    ResponseEntity<TitularDelTurno> consultarTitularDelTurno(UUID turnoId, ContextoSesion ctx) {
        return consultas
                .titularDelTurno(turnoId, ctx)
                .map(titular -> new TitularDelTurno()
                        .turnoId(turnoId)
                        .tieneTitular(titular.isPresent())
                        .participanteId(titular.orElse(null)))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** En cuantos grupos vivos participa. Cero significa que puede cerrar su billetera. */
    ResponseEntity<ActividadEnGrupos> consultarActividad(UUID usuarioId, ContextoSesion ctx) {
        var respuesta = new ActividadEnGrupos();
        respuesta.setGruposActivos(consultas.gruposActivosDe(usuarioId, ctx));
        return ResponseEntity.ok(respuesta);
    }

    /** Si la persona creo algun grupo, y nada mas (S2). */
    ResponseEntity<bo.aportaya.grupos.web.generado.modelo.CreadorDeGrupo> consultarSiCreoUnGrupo(
            UUID usuarioId, ContextoSesion ctx) {
        var respuesta = new bo.aportaya.grupos.web.generado.modelo.CreadorDeGrupo();
        respuesta.setUsuarioId(usuarioId);
        respuesta.setCreoUnGrupo(consultas.creoUnGrupo(usuarioId, ctx));
        return ResponseEntity.ok(respuesta);
    }

    /** Si quien llama administra ese grupo, y nada mas (dec9 lote5). */
    ResponseEntity<bo.aportaya.grupos.web.generado.modelo.AdministradorDelGrupo> consultarSiAdministroElGrupo(
            UUID grupoId, ContextoSesion ctx) {
        var respuesta = new bo.aportaya.grupos.web.generado.modelo.AdministradorDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setAdministra(consultas.administraElGrupo(grupoId, ctx));
        return ResponseEntity.ok(respuesta);
    }

    /** El paquete del sorteo, para que se pueda rehacer desde afuera. */
    ResponseEntity<PaqueteDelSorteo> consultarPaqueteDelSorteo(UUID sorteoId, ContextoSesion ctx) {
        var paquete = consultas
                .paqueteDelSorteo(sorteoId, ctx)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(60, 1), "Ese sorteo no existe."));

        var respuesta = new PaqueteDelSorteo();
        respuesta.setSorteoId(sorteoId);
        respuesta.setHashComprometido(paquete.hashComprometido());
        respuesta.setSemillaRevelada(paquete.semillaRevelada());
        respuesta.setEntropias(paquete.entropias());
        respuesta.setMetodo(paquete.metodo());
        respuesta.setCuposEnOrdenOriginal(MapeoDeGrupos.comoEnteros(paquete.cuposEnOrdenOriginal()));
        respuesta.setOrdenPublicado(MapeoDeGrupos.comoEnteros(paquete.ordenPublicado()));
        return ResponseEntity.ok(respuesta);
    }
}
