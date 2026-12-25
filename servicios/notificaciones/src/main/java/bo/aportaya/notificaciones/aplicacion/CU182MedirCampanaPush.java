package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio;
import bo.aportaya.notificaciones.infraestructura.DestinatarioDeCampanaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-182 · los numeros de una campana, cada uno con su definicion. Lo que no se puede medir va vacio, nunca en cero.
 *
 * <p>«Recibidos» y «vistos» van sin medicion: Firebase informa la recepcion solo en Android y por fuera del envio, y
 * Apple no la informa. Aceptado por el proveedor no es recibido (ADR-086).
 */
@Service
public class CU182MedirCampanaPush {

    /** Provisorio (ADR-086): cuanto despues del toque una accion se le atribuye a la campana. */
    static final Duration VENTANA_DE_CONVERSION = Duration.ofHours(72);

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a1d");

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CampanaPushRepositorio campanas;
    private final DestinatarioDeCampanaRepositorio destinatarios;
    private final Reloj reloj;

    public CU182MedirCampanaPush(
            Datos datos,
            PlatformTransactionManager transacciones,
            CampanaPushRepositorio campanas,
            DestinatarioDeCampanaRepositorio destinatarios,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.campanas = campanas;
        this.destinatarios = destinatarios;
        this.reloj = reloj;
    }

    /** {@code valor} vacio es «sin medicion». */
    public record Medida(String codigo, String nombre, Optional<Integer> valor, String definicion) {}

    public List<Medida> resultados(UUID campanaId, ContextoSesion ctx) {
        return transaccion.execute(t -> datos.conContexto(sistema(ctx), dsl -> {
            var c = campanas.porId(dsl, campanaId).orElseThrow(CampanaNoEncontrada::new);
            var n = destinatarios.contar(dsl, campanaId);
            boolean empezo = c.preparadaEn().isPresent();
            boolean mideConversion = !"INFORMAR".equals(c.objetivo());
            return List.of(
                    medida(
                            "ELEGIDOS",
                            "Personas elegidas",
                            empezo,
                            n.elegidos(),
                            "Personas del público que habían aceptado avisos comerciales al empezar el envio."),
                    medida(
                            "ENVIADOS",
                            "Enviados",
                            empezo,
                            n.intentados(),
                            "Avisos que le pasamos a Firebase o a Apple."),
                    medida(
                            "ACEPTADOS",
                            "Aceptados por el proveedor",
                            empezo,
                            n.aceptados(),
                            "Avisos que Firebase o Apple aceptaron para entregar. No quiere decir que llegaron."),
                    medida(
                            "RECIBIDOS",
                            "Recibidos y vistos",
                            false,
                            0,
                            "Ni Firebase ni Apple informan de forma completa si el aviso llegó o se vio."),
                    medida(
                            "TOCADOS",
                            "Tocados",
                            empezo,
                            n.tocados(),
                            "Personas que tocaron el aviso y entraron a la app. Cada una cuenta una vez."),
                    medida(
                            "CONVERSIONES",
                            "Conversiones",
                            empezo && mideConversion,
                            n.convertidos(),
                            mideConversion
                                    ? "Personas que pagaron un aporte dentro de las 72 horas de tocar el aviso."
                                    : "Este aviso solo informa: no busca una acción que podamos contar."),
                    medida(
                            "FALLIDOS",
                            "No salieron",
                            empezo,
                            n.fallidos(),
                            "Avisos que el proveedor no aceptó, o teléfonos que ya no existen."),
                    medida(
                            "SIN_CONFIRMAR",
                            "Sin confirmar",
                            empezo,
                            n.sinConfirmar(),
                            "Avisos que le pasamos a Firebase o a Apple y no contestaron: pudieron llegar o no. No se repiten."),
                    medida(
                            "OMITIDOS",
                            "No correspondía enviar",
                            empezo,
                            n.omitidos(),
                            "Personas que retiraron su permiso o ya recibieron el máximo de avisos del periodo."),
                    medida(
                            "EN_ESPERA",
                            "En espera",
                            empezo,
                            n.enEspera(),
                            "Personas a las que todavía no se les envió."));
        }));
    }

    /** El toque lo informa la app de la persona; solo cuenta si ese aviso era suyo. Repetirlo no suma. */
    public void tocar(UUID envioId, ContextoSesion ctx) {
        Boolean suyo = transaccion.execute(t -> datos.conContexto(
                sistema(ctx), dsl -> destinatarios.registrarToque(dsl, envioId, ctx.usuarioId(), ahora())));
        if (!Boolean.TRUE.equals(suyo)) {
            throw CampanaNoEncontrada.elAviso();
        }
    }

    /** La persona hizo lo que alguna campana buscaba. Lo llama {@link ContarConversiones}. */
    public int convertir(org.jooq.DSLContext dsl, UUID usuarioId, String objetivo, OffsetDateTime cuando) {
        return destinatarios.registrarConversion(dsl, usuarioId, objetivo, cuando.minus(VENTANA_DE_CONVERSION), cuando);
    }

    public int convertirAhora(org.jooq.DSLContext dsl, UUID usuarioId, String objetivo) {
        return convertir(dsl, usuarioId, objetivo, ahora());
    }

    private static Medida medida(String codigo, String nombre, boolean medible, int valor, String definicion) {
        return new Medida(codigo, nombre, medible ? Optional.of(valor) : Optional.empty(), definicion);
    }

    private static ContextoSesion sistema(ContextoSesion ctx) {
        return ContextoSesion.deSistema(PROCESO, ctx.traza());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }
}
