package bo.aportaya.notificaciones.campanas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.CU184LeerMisAvisos;
import bo.aportaya.notificaciones.aplicacion.CU184LeerMisAvisos.AvisoNoEncontrado;
import bo.aportaya.notificaciones.dominio.AvisoRecibido;
import bo.aportaya.notificaciones.dominio.AvisosSinLeer;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.infraestructura.BandejaRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-184 · la bandeja propia, con el rol {@code svc_notificaciones} y PostgreSQL real. Datos sinteticos. */
class CU184LeerMisAvisosTest extends BaseDeCampanas {

    private static final OffsetDateTime HOY = MEDIODIA.atOffset(ZoneOffset.UTC);

    private CU184LeerMisAvisos bandeja;

    @BeforeEach
    void armarBandeja() {
        bandeja = new CU184LeerMisAvisos(datos, new BandejaRepositorio(), reloj);
    }

    private <T> T enTransaccion(Supplier<T> paso) {
        return new TransactionTemplate(transacciones).execute(t -> paso.get());
    }

    private CU184LeerMisAvisos.Pagina leer(ContextoSesion ctx, Boolean comercial) {
        return enTransaccion(() -> bandeja.listar(comercial, 50, null, null, ctx));
    }

    private UUID llega(UUID persona, String tipo, String categoria, String titulo, OffsetDateTime cuando) {
        UUID evento = catalogo(tipo, categoria);
        return en(dsl -> {
            var repo = new NotificacionRepositorio();
            var n = repo.registrar(
                    dsl,
                    persona,
                    evento,
                    "NORMAL",
                    "{}",
                    "cu184:" + UUID.randomUUID(),
                    "ENTREGADA",
                    cuando,
                    UUID.randomUUID(),
                    cuando);
            return repo.guardarEnBandeja(dsl, persona, n.id(), titulo, "Detalle sintetico.", "/billetera/extracto");
        });
    }

    private UUID recarga(UUID persona, String titulo, OffsetDateTime cuando) {
        return llega(persona, "RECARGA_ACREDITADA", "TRANSACCIONAL", titulo, cuando);
    }

    @Test
    @DisplayName(
            "Dado una persona con avisos · Cuando abre su bandeja · Entonces ve los suyos, del más nuevo al más viejo, y cuántos le faltan leer")
    void losPropios() {
        UUID ana = persona();
        recarga(ana, "Ayer", HOY.minusDays(1));
        recarga(ana, "Hoy", HOY);
        recarga(persona(), "De otra persona", HOY);

        var pagina = leer(sesionDe(ana), null);

        assertThat(pagina.avisos()).extracting(AvisoRecibido::titulo).containsExactly("Hoy", "Ayer");
        assertThat(pagina.avisos().getFirst().recibidoEn()).isEqualTo(HOY);
        assertThat(pagina.sinLeer()).isEqualTo(new AvisosSinLeer(2, 0));
        assertThat(pagina.hayMas()).isFalse();
    }

    @Test
    @DisplayName(
            "rls · Dado un operador con rol privilegiado · Cuando abre su bandeja · Entonces ve solo la suya, aunque la base le deje ver todas")
    void elRolPrivilegiadoNoVeLasAjenas() {
        UUID ana = persona();
        UUID ajeno = recarga(ana, "De Ana", HOY);
        for (String rol : List.of("ADMIN_PLATAFORMA", "SOPORTE", "OFICIAL_CUMPLIMIENTO")) {
            var ctx = ContextoSesion.de(
                    persona(), rol, new Traza(UUID.randomUUID().toString()));
            var pagina = leer(ctx, null);
            assertThat(pagina.avisos()).as(rol).isEmpty();
            assertThat(pagina.sinLeer()).as(rol).isEqualTo(new AvisosSinLeer(0, 0));
            assertThatThrownBy(() -> enTransaccion(() -> {
                        bandeja.marcarLeido(ajeno, ctx);
                        return null;
                    }))
                    .as(rol)
                    .isInstanceOf(AvisoNoEncontrado.class);
            enTransaccion(() -> {
                bandeja.marcarLeidos(null, HOY.plusDays(1), ctx);
                return null;
            });
        }
        assertThat(leer(sesionDe(ana), null).sinLeer()).isEqualTo(new AvisosSinLeer(1, 0));
    }

    @Test
    @DisplayName(
            "Dado un aviso de otra persona · Cuando se intenta marcar como leído · Entonces responde 404 AVISO_INEXISTENTE y sigue sin leer")
    void marcarAjeno() {
        UUID ana = persona();
        UUID suyo = recarga(ana, "De Ana", HOY);
        assertThatThrownBy(() -> marcar(suyo, persona())).isInstanceOf(AvisoNoEncontrado.class);
        assertThatThrownBy(() -> marcar(UUID.randomUUID(), ana)).isInstanceOf(AvisoNoEncontrado.class);
        assertThat(leer(sesionDe(ana), null).sinLeer().deCuenta()).isEqualTo(1);

        marcar(suyo, ana);
        Object primera = leidoEn(suyo);
        reloj.adelantar(java.time.Duration.ofHours(1));
        marcar(suyo, ana);
        assertThat(leidoEn(suyo)).isEqualTo(primera);
        assertThat(leer(sesionDe(ana), null).sinLeer().deCuenta()).isZero();
    }

    private void marcar(UUID aviso, UUID persona) {
        enTransaccion(() -> {
            bandeja.marcarLeido(aviso, sesionDe(persona));
            return null;
        });
    }

    private Object leidoEn(UUID aviso) {
        return fixtura.fetchValue("SELECT leida_en FROM notificaciones.bandeja_entrada WHERE id = ?", aviso);
    }

    @Test
    @DisplayName(
            "Dado un aviso que llega mientras la persona mira su bandeja · Cuando marca todos como leídos · Entonces el nuevo sigue sin leer")
    void marcarTodosNoTapaElNuevo() {
        UUID ana = persona();
        recarga(ana, "Viejo", HOY.minusHours(2));
        recarga(ana, "Visto", HOY);
        recarga(ana, "Recien llegado", HOY.plusSeconds(1));
        enTransaccion(() -> {
            bandeja.marcarLeidos(null, HOY, sesionDe(ana));
            return null;
        });
        assertThat(leer(sesionDe(ana), null).avisos().stream()
                        .filter(a -> !a.leido())
                        .map(AvisoRecibido::titulo))
                .containsExactly("Recien llegado");
    }

    @Test
    @DisplayName(
            "Dado un aviso comercial y uno del sorteo de un grupo · Cuando filtra la publicidad · Entonces sale solo el comercial, y el sorteo queda entre los de su cuenta")
    void laPublicidadAparte() {
        UUID ana = alcanzable();
        llega(ana, "SORTEO_REALIZADO", "COMERCIAL", "Ya hay turnos", HOY);
        aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        envio.enviarLote(10);

        var publicidad = leer(sesionDe(ana), true);
        assertThat(publicidad.avisos()).extracting(AvisoRecibido::titulo).containsExactly("Hay ofertas nuevas");
        assertThat(publicidad.avisos().getFirst().ruta()).contains("/pasanaku");
        assertThat(publicidad.sinLeer()).isEqualTo(new AvisosSinLeer(1, 1));
        assertThat(leer(sesionDe(ana), false).avisos())
                .extracting(AvisoRecibido::titulo)
                .containsExactly("Ya hay turnos");

        enTransaccion(() -> {
            bandeja.marcarLeidos(true, HOY.plusDays(1), sesionDe(ana));
            return null;
        });
        assertThat(leer(sesionDe(ana), null).sinLeer()).isEqualTo(new AvisosSinLeer(1, 0));
    }

    @Test
    @DisplayName(
            "reintento · un aviso comercial que el proveedor no pudo entregar queda una vez en la bandeja; sin permiso, ninguna")
    void unaVezPorEnvio() {
        UUID ana = alcanzable();
        UUID retiro = alcanzable();
        dueno.retiraron.add(retiro);
        proveedor.responder = t -> ProveedorDePush.Entrega.noDisponible();
        aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        for (int i = 0; i < 3; i++) {
            envio.enviarLote(10);
            reloj.adelantar(java.time.Duration.ofMinutes(20));
        }
        assertThat(proveedor.telefonos).hasSizeGreaterThan(1);
        assertThat(leer(sesionDe(ana), true).avisos()).hasSize(1);
        assertThat(leer(sesionDe(retiro), true).avisos()).isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza · R-NOT-03 · quien pidió no recibir lo comercial no lo tiene en la bandeja, y el envío de los demás sigue")
    void suprimidoPorOtroCanal() {
        UUID ana = alcanzable();
        String correo = "sintetico-" + ana + "@ejemplo.invalid";
        fixtura.execute(
                """
                INSERT INTO notificaciones.canal_vinculado
                    (id, usuario_id, tipo, identificador, verificado, verificado_en, rebotes_consecutivos, estado)
                VALUES (gen_random_uuid(), ?, 'CORREO', ?, true, now(), 0, 'ACTIVO')
                """,
                ana,
                correo);
        en(dsl -> new bo.aportaya.notificaciones.infraestructura.SupresionRepositorio()
                .suprimir(
                        dsl,
                        correo,
                        bo.aportaya.notificaciones.dominio.Canal.CORREO,
                        "SOLICITUD_LEGAL",
                        "COMERCIAL",
                        false,
                        HOY));
        UUID otra = alcanzable();
        aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        envio.enviarLote(10);
        assertThat(leer(sesionDe(ana), true).avisos()).isEmpty();
        assertThat(leer(sesionDe(otra), true).avisos()).hasSize(1);
    }

    @Test
    @DisplayName("Dado un código de un solo uso · Cuando la persona abre su bandeja · Entonces el código no aparece")
    void sinCodigos() {
        UUID ana = persona();
        llega(ana, "SEGUNDO_FACTOR_SOLICITADO", "SEGURIDAD", "Tu codigo", HOY);
        var pagina = leer(sesionDe(ana), null);
        assertThat(pagina.avisos()).isEmpty();
        assertThat(pagina.sinLeer()).isEqualTo(new AvisosSinLeer(0, 0));
    }

    @Test
    @DisplayName(
            "Dado varios avisos del mismo instante · Cuando se recorren las páginas · Entonces cada uno sale una vez")
    void paginas() {
        UUID ana = persona();
        for (int i = 0; i < 7; i++) {
            recarga(ana, "Aviso " + i, HOY);
        }
        List<UUID> vistos = new ArrayList<>();
        OffsetDateTime antesDe = null;
        UUID antesDeId = null;
        boolean hayMas = true;
        while (hayMas) {
            var desde = antesDe;
            var desdeId = antesDeId;
            var pagina = enTransaccion(() -> bandeja.listar(null, 3, desde, desdeId, sesionDe(ana)));
            pagina.avisos().forEach(a -> vistos.add(a.id()));
            hayMas = pagina.hayMas();
            antesDe = pagina.avisos().getLast().recibidoEn();
            antesDeId = pagina.avisos().getLast().id();
        }
        assertThat(vistos).hasSize(7).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("rechaza · CURSOR_A_MEDIAS: la fecha sin el aviso no devuelve otra página cualquiera")
    void cursorAMedias() {
        assertThatThrownBy(() -> enTransaccion(() -> bandeja.listar(null, 3, HOY, null, sesionDe(persona()))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).contains("CU184-02"));
    }
}
