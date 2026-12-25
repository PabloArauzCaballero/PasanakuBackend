package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.chat.AccesoPorBase;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153ListarEventos;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153MarcarLectura;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.ConversacionNoVisible;
import bo.aportaya.conversaciones.infraestructura.chat.ConversacionRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.MiembrosDelSocioPorReplica;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.BoletoRepositorio;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.FeedRepositorio;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.LecturaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * CU-153 con {@code svc_conversaciones} y el acceso DE VERDAD (sin dobles): quien es parte de la conversacion pasa y nadie
 * mas. La escritura va como sistema, asi que la politica de fila ya no frena a un ajeno: lo frena esta comprobacion previa.
 */
class CU153AccesoRealRepositorioTest extends BaseDeTiempoReal {

    /** Quienes NO son parte de la conversacion, aunque alguno este cerca. */
    enum Ajeno {
        SIN_RELACION,
        OPERADOR_DEL_BACKOFFICE,
        VENTAS_DEL_MISMO_SOCIO,
        ATENCION_DADO_DE_BAJA,
        ATENCION_DE_OTRO_SOCIO,
        CLIENTE_DE_OTRA_CONVERSACION
    }

    private CU153MarcarLectura lectura;
    private CU153ListarEventos feed;
    private CU153EmitirBoleto emision;
    private UUID cliente;
    private UUID miembro;
    private UUID socio;
    private UUID conversacion;

    @BeforeEach
    void preparar() {
        var transacciones = transaccion.getTransactionManager();
        var miembros = new MiembrosDelSocioPorReplica(dsl, transacciones);
        var autorizacion = CU153ReanudacionTest.autorizacion(
                new AccesoPorBase(dsl, new ConversacionRepositorio(), miembros, transacciones), miembros);
        lectura = new CU153MarcarLectura(datos, new LecturaRepositorio(), autorizacion);
        feed = new CU153ListarEventos(datos, new FeedRepositorio(), autorizacion, Reloj.delSistema(), 500, 30);
        emision = new CU153EmitirBoleto(datos, new BoletoRepositorio(), Reloj.delSistema(), Duration.ofSeconds(60), 3);
        cliente = fixtura.usuario();
        miembro = fixtura.usuario();
        socio = UUID.randomUUID();
        fixtura.miembro(socio, miembro, "ATENCION", true);
        conversacion = fixtura.conversacion(cliente, socio, miembro);
        dslFixtura.execute("UPDATE conversaciones.conversacion SET ultima_secuencia = 3 WHERE id = ?", conversacion);
        fixtura.eventoViejo(conversacion, "ENTREGADO", "{\"lado\":\"SOCIO\",\"hastaSecuencia\":0}", 0);
    }

    private ContextoSesion sesionDe(Ajeno quien) {
        UUID id = fixtura.usuario();
        switch (quien) {
            case VENTAS_DEL_MISMO_SOCIO -> fixtura.miembro(socio, id, "VENTAS", true);
            case ATENCION_DADO_DE_BAJA -> fixtura.miembro(socio, id, "ATENCION", false);
            case ATENCION_DE_OTRO_SOCIO -> fixtura.miembro(UUID.randomUUID(), id, "ATENCION", true);
            case CLIENTE_DE_OTRA_CONVERSACION -> fixtura.conversacion(id, socio, miembro);
            case SIN_RELACION, OPERADOR_DEL_BACKOFFICE -> {}
        }
        ContextoSesion ctx = contextoDe(id);
        return quien == Ajeno.OPERADOR_DEL_BACKOFFICE ? ComoElServicio.operador(ctx) : ctx;
    }

    private String estadoDeLaConversacion() {
        return dslFixtura
                .fetch(
                        """
                        SELECT c.ultima_version, p.usuario_id, p.ultima_secuencia_entregada, p.ultima_secuencia_leida
                        FROM conversaciones.conversacion c
                        JOIN conversaciones.participante_conversacion p ON p.conversacion_id = c.id
                        WHERE c.id = ? ORDER BY p.usuario_id
                        """,
                        conversacion)
                .formatCSV();
    }

    @Test
    @DisplayName("Cuadre: el cliente y quien atiende marcan leido y leen el feed; cada uno mueve solo su posicion")
    void losDosLados() {
        var posicion = enTransaccion(() -> lectura.marcar(contextoDe(miembro), conversacion, 3));
        assertThat(posicion.ultimaSecuenciaLeida()).isEqualTo(3);
        assertThat(contar(
                        """
                        SELECT ultima_secuencia_leida FROM conversaciones.participante_conversacion
                        WHERE conversacion_id = ? AND usuario_id = ?
                        """,
                        conversacion,
                        cliente))
                .isZero();

        enTransaccion(() -> lectura.marcar(contextoDe(cliente), conversacion, 2));
        assertThat(enTransaccion(() -> feed.listar(contextoDe(cliente), conversacion, 0, 10))
                        .eventos())
                .hasSize(5);
        assertThat(enTransaccion(() -> feed.listar(contextoDe(miembro), conversacion, 0, 10))
                        .eventos())
                .hasSize(5);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(Ajeno.class)
    @DisplayName("Rechaza: marcar leido en una conversacion ajena — 404 y no cambia ninguna fila")
    void ajenoNoMarca(Ajeno quien) {
        ContextoSesion ctx = sesionDe(quien);
        String antes = estadoDeLaConversacion();

        assertThatThrownBy(() -> enTransaccion(() -> lectura.marcar(ctx, conversacion, 1)))
                .isInstanceOf(ConversacionNoVisible.class);

        assertThat(estadoDeLaConversacion()).isEqualTo(antes);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(Ajeno.class)
    @DisplayName("Rechaza: leer los eventos de una conversacion ajena — 404")
    void ajenoNoLee(Ajeno quien) {
        ContextoSesion ctx = sesionDe(quien);
        assertThatThrownBy(() -> enTransaccion(() -> feed.listar(ctx, conversacion, 0, 10)))
                .isInstanceOf(ConversacionNoVisible.class);
    }

    @Test
    @DisplayName("Rechaza: un boleto a nombre de otro — sale siempre para quien lo pide, y su tope no gasta el ajeno")
    void elBoletoEsDeQuienLoPide() {
        UUID otro = fixtura.usuario();
        for (int i = 0; i < 3; i++) {
            enTransaccion(() -> emision.emitir(contextoDe(cliente), UUID.randomUUID()));
        }
        enTransaccion(() -> emision.emitir(contextoDe(otro), UUID.randomUUID()));

        String deQuien = "SELECT count(*) FROM conversaciones.boleto_tiempo_real WHERE usuario_id = ?";
        assertThat(contar(deQuien, cliente)).isEqualTo(3);
        assertThat(contar(deQuien, otro)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Rechaza: la base sigue cerrada para la sesion de una persona — sin pasar por el caso de uso no escribe")
    void laPoliticaSigueRigiendo() {
        assertThatThrownBy(() -> enTransaccion(() -> datos.conContexto(
                        contextoDe(cliente),
                        d -> d.execute(
                                """
                                INSERT INTO conversaciones.preferencia_chat
                                    (id, usuario_id, visto_desactivado_global, actualizado_en)
                                VALUES (gen_random_uuid(), ?, true, now())
                                """,
                                cliente))))
                .hasStackTraceContaining("row-level security");
    }
}
