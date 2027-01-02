package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CifradoDeContacto;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Le cuenta a {@code notificaciones} a que correo confirmado se le puede escribir a una persona. Sin esto todo aviso por
 * correo se suprime por «no verificado».
 *
 * <p>El correo viaja cifrado y atado a la persona ({@link CifradoDeContacto}): ni el outbox ni Kafka lo tienen en claro
 * (regla 90.2), y un mensaje no se puede reusar para otra cuenta.
 *
 * <p>{@code usuario.correo_verificado_en} marca a quien ya se publico. La marca y el evento se escriben juntos.
 */
@Service
public class CorreoDeContacto {

    public static final String EVENTO = "identidad.correo_de_contacto_actualizado";
    /** El aviso de que cambio: notificaciones lo deja en la app y, si habia correo confirmado, se lo manda a ese. */
    public static final String EVENTO_DE_CAMBIO = "identidad.aviso_de_correo_cambiado";

    private final Datos datos;
    private final CorreoDeAccesoRepositorio correos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final CifradoDeContacto cifrado;

    public CorreoDeContacto(
            Datos datos,
            CorreoDeAccesoRepositorio correos,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.contacto.llaves:}") String llaves,
            @Value("${aportaya.contacto.version-vigente:}") String vigente) {
        this.datos = datos;
        this.correos = correos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.cifrado = new CifradoDeContacto(llaves, vigente);
    }

    public boolean encendido() {
        return cifrado.encendido();
    }

    /**
     * Publica a quienes confirmaron su correo y todavia no se publicaron: los de recien y los de antes de que esto
     * existiera. Dos replicas se reparten las filas ({@code SKIP LOCKED}) y ninguna publica dos veces.
     *
     * @param desde el ultimo id revisado; quien tiene un token viejo de otro correo se salta y no traba la tanda
     * @return el ultimo id de esta tanda, o vacio si no queda nadie
     */
    @Transactional
    public Optional<UUID> publicarTanda(UUID desde, int tanda, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            List<UUID> candidatos = dsl.fetch(
                            """
                            SELECT u.id FROM identidad.usuario u
                            WHERE u.correo_verificado_en IS NULL AND u.correo IS NOT NULL AND u.id > ?
                              AND EXISTS (SELECT 1 FROM identidad.token_verificacion t
                                          WHERE t.usuario_id = u.id AND t.estado = 'CONSUMIDO')
                            ORDER BY u.id LIMIT ? FOR UPDATE OF u SKIP LOCKED
                            """,
                            desde,
                            tanda)
                    .getValues("id", UUID.class);
            for (UUID usuario : candidatos) {
                correos.correoVerificadoDe(dsl, usuario)
                        .ifPresent(correo -> publicar(dsl, usuario, correo, ctx.traza()));
            }
            return candidatos.isEmpty() ? Optional.empty() : Optional.of(candidatos.getLast());
        });
    }

    /**
     * Para quien cambie {@code usuario.correo}: en la misma transaccion, deja publicado el correo vigente si esta
     * confirmado o que ya no hay ninguno. Asi la casilla vieja deja de recibir avisos.
     */
    public void sincronizar(DSLContext dsl, UUID usuario, Traza traza) {
        String correo = correos.correoVerificadoDe(dsl, usuario).orElse("");
        if (!correo.isEmpty() && !encendido()) {
            // Sin llave no se publica; queda sin marca y el trabajo lo toma cuando la llave este cargada.
            dsl.execute("UPDATE identidad.usuario SET correo_verificado_en = NULL WHERE id = ?", usuario);
            return;
        }
        publicar(dsl, usuario, correo, traza);
    }

    /** En la transaccion del cambio. El correo de antes viaja cifrado, como el vigente. */
    void avisarCambio(DSLContext dsl, UUID usuario, Optional<String> anterior, Traza traza) {
        var sobre = anterior.filter(correo -> encendido()).map(correo -> cifrado.cifrar(usuario, correo));
        outbox.emitir(
                dsl,
                new EventoDominio(
                        EVENTO_DE_CAMBIO,
                        "usuario",
                        usuario,
                        Map.of(
                                "version",
                                "1",
                                "usuarioId",
                                usuario.toString(),
                                "correoAnteriorCifrado",
                                sobre.map(CifradoDeContacto.Cifrado::texto).orElse(""),
                                "versionLlave",
                                sobre.map(s -> String.valueOf(s.version())).orElse(""),
                                "ocurridoEn",
                                reloj.ahora().atOffset(ZoneOffset.UTC).toString()),
                        UUID.fromString(traza.id())));
    }

    private void publicar(DSLContext dsl, UUID usuario, String correo, Traza traza) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        dsl.execute(
                "UPDATE identidad.usuario SET correo_verificado_en = ?::timestamptz WHERE id = ?",
                correo.isEmpty() ? null : ahora,
                usuario);
        var sobre = correo.isEmpty() ? null : cifrado.cifrar(usuario, correo);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        EVENTO,
                        "usuario",
                        usuario,
                        Map.of(
                                "version",
                                "1",
                                "usuarioId",
                                usuario.toString(),
                                "correoCifrado",
                                sobre == null ? "" : sobre.texto(),
                                "versionLlave",
                                sobre == null ? "" : String.valueOf(sobre.version()),
                                "vigenteDesde",
                                ahora.toString()),
                        UUID.fromString(traza.id())));
    }
}
