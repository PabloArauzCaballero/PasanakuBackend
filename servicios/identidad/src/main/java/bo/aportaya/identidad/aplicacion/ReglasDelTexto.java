package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.LoQueLeeLaPersona;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Relacion;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Texto;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-134 · cuando se puede avisar y confirmar una medida: solo si la persona recibe algo de lo que defenderse. El largo minimo
 * lo exigen el contrato y la base (R-SEG-32); aca se exige que haya texto.
 */
final class ReglasDelTexto {

    static final OffsetDateTime NUNCA = OffsetDateTime.of(1970, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);

    private ReglasDelTexto() {}

    /** Repetir el mismo pedido no crea otro texto. */
    static void escribir(
            EfectosDeMedida efectos,
            DSLContext dsl,
            UUID expedienteId,
            LoQueLeeLaPersona.Hechos h,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        String texto = Optional.ofNullable(h.texto())
                .map(String::strip)
                .filter(t -> !t.isEmpty())
                .orElse(null);
        if (h.relacion() == Relacion.NINGUNA && (texto == null || texto.length() < LoQueLeeLaPersona.LARGO_MINIMO)) {
            throw falta("Escribi los hechos para la persona: que paso y cuando, sin nombres de otros.");
        }
        if (h.relacion() != Relacion.NINGUNA && texto != null) {
            throw noCorresponde(
                    "Si el caso tiene relacion con Cumplimiento o no se sabe, no se le escribe un texto propio.");
        }
        Optional<Texto> pendiente = efectos.textos.de(dsl, expedienteId).stream()
                .filter(Texto::porRevisar)
                .findFirst();
        if (pendiente.isEmpty()) {
            efectos.textos.escribirHechos(dsl, expedienteId, h.relacion(), texto, ctx.usuarioId(), ahora);
        } else if (pendiente
                .filter(p -> p.escritoPor().equals(ctx.usuarioId())
                        && p.relacion() == h.relacion()
                        && Objects.equals(p.texto(), texto))
                .isEmpty()) {
            throw noCorresponde("Ya hay un texto esperando revision en este expediente.");
        }
    }

    /** Un acuse anterior al ultimo texto aprobado es de otro aviso: no hace correr el plazo. */
    static void exigirAvisable(List<Texto> textos, OffsetDateTime entregadaEn) {
        if (!LoQueLeeLaPersona.sePuedeAvisar(textos)) {
            throw falta("Todavia no hay un texto revisado para la persona: no se le puede avisar.");
        }
        if (entregadaEn.isBefore(ultimoAprobado(textos))) {
            throw falta("Ese acuse es de un aviso anterior al ultimo texto revisado.");
        }
    }

    static void exigirDefensaPosible(List<Texto> textos, Optional<String> razones) {
        if (!LoQueLeeLaPersona.sePuedeAvisar(textos)) {
            throw falta("Antes de confirmar, la persona tiene que recibir los hechos y tener su plazo.");
        }
        boolean seExplica = LoQueLeeLaPersona.seExplica(textos);
        if (seExplica
                && razones.map(String::strip)
                        .filter(r -> r.length() >= LoQueLeeLaPersona.LARGO_MINIMO)
                        .isEmpty()) {
            throw falta("Escribi las razones para la persona: las necesita para apelar.");
        }
        if (!seExplica && razones.isPresent()) {
            throw noCorresponde("En este caso la persona recibe el texto general: no se le escriben razones propias.");
        }
    }

    static OffsetDateTime ultimoAprobado(List<Texto> textos) {
        return textos.stream()
                .filter(t -> t.tipo() == LoQueLeeLaPersona.Tipo.HECHOS && t.aprobado())
                .map(Texto::revisadoEn)
                .max(OffsetDateTime::compareTo)
                .orElse(NUNCA);
    }

    static ErrorDeNegocio falta(String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(134, 13), mensaje);
    }

    static ErrorDeNegocio noCorresponde(String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(134, 14), mensaje);
    }
}
