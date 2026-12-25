package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.CanalCorreoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CifradoDeContacto;
import bo.aportaya.plataforma.dominio.CifradoDeContacto.Cifrado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registra como canal el correo que identidad dio por confirmado ({@code identidad.correo_de_contacto_actualizado}). No
 * decide si un correo esta verificado: eso lo sabe identidad. Sin este registro CU-80 suprime todo aviso por correo.
 */
@Service
public class VincularCorreo {

    public static final String TIPO_DEL_EVENTO = "identidad.correo_de_contacto_actualizado";
    static final String CONSUMIDOR = "notificaciones.vincular_correo";
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000807");

    public enum Resultado {
        VINCULADO,
        DESVINCULADO,
        ATRASADO,
        DUPLICADO
    }

    /** La carga v1. {@code correo} vacio: la persona ya no tiene un correo confirmado. */
    public record Contacto(UUID usuarioId, Optional<Cifrado> correo, OffsetDateTime vigenteDesde, UUID correlacion) {
        public Contacto {
            Objects.requireNonNull(usuarioId, "usuarioId");
            Objects.requireNonNull(correo, "correo");
            Objects.requireNonNull(vigenteDesde, "vigenteDesde");
            Objects.requireNonNull(correlacion, "correlacion");
        }
    }

    private final Datos datos;
    private final CanalCorreoRepositorio canales;
    private final Consumidos consumidos = new Consumidos("notificaciones");
    private final CifradoDeContacto cifrado;

    public VincularCorreo(
            Datos datos,
            CanalCorreoRepositorio canales,
            @Value("${aportaya.contacto.llaves:}") String llaves,
            @Value("${aportaya.contacto.version-vigente:}") String vigente) {
        this.datos = datos;
        this.canales = canales;
        this.cifrado = new CifradoDeContacto(llaves, vigente);
    }

    @Transactional
    public Resultado registrar(UUID eventoId, Contacto contacto) {
        String correo = contacto.correo()
                .map(sobre -> cifrado.descifrar(contacto.usuarioId(), sobre))
                .orElse("");
        UUID usuario = contacto.usuarioId();
        OffsetDateTime desde = contacto.vigenteDesde();
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(contacto.correlacion().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            canales.bloquear(dsl, usuario, correo);
            if (canales.hayAlgoMasNuevo(dsl, usuario, desde)) {
                return Resultado.ATRASADO;
            }
            boolean bloqueado = canales.bloqueadoPorLaPersona(dsl, usuario);
            canales.retirar(dsl, usuario, correo, desde);
            if (correo.isEmpty()) {
                return Resultado.DESVINCULADO;
            }
            canales.vincular(dsl, usuario, correo, bloqueado, desde);
            return Resultado.VINCULADO;
        });
    }
}
