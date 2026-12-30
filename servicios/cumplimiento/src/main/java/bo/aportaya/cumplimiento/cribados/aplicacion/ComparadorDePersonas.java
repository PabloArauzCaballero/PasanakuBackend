package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDeCotejo;
import bo.aportaya.cumplimiento.cribados.dominio.HuellaDeCoincidencias;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad.Persona;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Las listas vigentes y lo que kyc contesto sobre ellas, una vez por corrida. */
final class ComparadorDePersonas {

    private final Cotejo.Instantanea vigentes;
    private final Map<UUID, Map<Integer, Comparacion>> porPersona;
    private final CriteriosDeCotejo criterios;
    private final HuellaDeCoincidencias huellas;
    private final Reloj reloj;

    ComparadorDePersonas(
            Cotejo.Instantanea vigentes,
            Map<UUID, Map<Integer, Comparacion>> porPersona,
            CriteriosDeCotejo criterios,
            HuellaDeCoincidencias huellas,
            Reloj reloj) {
        this.vigentes = vigentes;
        this.porPersona = porPersona;
        this.criterios = criterios;
        this.huellas = huellas;
        this.reloj = reloj;
    }

    String versiones() {
        return vigentes.versiones();
    }

    CribadosRepositorio.Nuevo cribado(Persona p, String motivo, Set<UUID> sinComparar) {
        Map<Integer, Comparacion> documentos = porPersona.getOrDefault(p.usuarioId(), Map.of());
        var nombre = NombreNormalizado.de(p.nombreCompleto());
        var nacimiento = p.nacimiento().orElse(null);
        var coincidentes = Cotejo.coincidentes(
                nombre, i -> documentos.getOrDefault(i, Comparacion.DISTINTO), nacimiento, vigentes, criterios);
        var veredicto = Cotejo.Veredicto.de(coincidentes);
        String clave = p.usuarioId() + ":" + motivo + ":" + vigentes.versiones();
        return new CribadosRepositorio.Nuevo(
                "PERSONA_NATURAL",
                p.usuarioId(),
                p.usuarioId(),
                veredicto.resultado().name(),
                veredicto.coincidencias(),
                veredicto.fuerzaGuardada(),
                !sinComparar.contains(p.usuarioId()),
                vigentes.versiones(),
                vigentes.simuladas(),
                CribarPendientes.SOLICITANTE,
                "PERSONA:" + UUID.nameUUIDFromBytes(clave.getBytes(StandardCharsets.UTF_8)),
                reloj.ahora().atOffset(ZoneOffset.UTC),
                huellas.de(nombre, nacimiento, coincidentes),
                Optional.empty());
    }
}
