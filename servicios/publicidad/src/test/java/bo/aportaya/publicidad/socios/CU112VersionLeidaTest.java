package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza.EntradaRevision;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.infraestructura.CreativaRepositorio;
import bo.aportaya.publicidad.infraestructura.ListadosDePublicidadRepositorio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio.Datos;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-112 · quien modera decide sobre lo que leyo: si el negocio lo cambio mientras tanto, no se aprueba ni se rechaza nada. */
class CU112VersionLeidaTest extends BaseDeSocios {

    private static final byte[] FOTO = FotoConMetadatos.jpeg(true);

    private CU112ModerarPieza cu112;
    private UUID socio;
    private UUID admin;
    private UUID producto;
    private UUID pieza;

    @BeforeEach
    void sinRevisar() {
        cu112 = new CU112ModerarPieza(
                datos, new CreativaRepositorio(), new Outbox("publicidad"), Reloj.delSistema(), transacciones);
        socio = socioActivoConProducto();
        admin = vinculado(socio, "ADMIN");
        producto = productoSintetico(socio, "PAUSADA", "PENDIENTE");
        pieza = UUID.fromString(
                uno("SELECT pieza_creativa_id::text FROM publicidad.publicacion_comercial WHERE id = ?", producto));
    }

    private void titulo(String nuevo) {
        cu147.editar(socio, producto, new Datos(nuevo, null, null, null, null, null, null), portal(admin), false);
    }

    private String decidir(String version, String decision) {
        try {
            return cu112.moderar(new EntradaRevision(pieza, version, decision, "Motivo"), sesionDe(usuario()))
                    .estadoModeracion();
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }

    private int revisiones() {
        return contar("SELECT count(*) FROM publicidad.revision_creativa WHERE pieza_creativa_id = ?", pieza);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"APROBADA", "RECHAZADA"})
    @DisplayName("rechaza con 409 decidir sobre un titulo que cambio despues de leerlo, y no escribe nada")
    void cambioElTitulo(String decision) {
        String leida = CU147ProductoCorregidoTest.huella(pieza);
        titulo("Otra cosa");

        assertThatThrownBy(
                        () -> cu112.moderar(new EntradaRevision(pieza, leida, decision, "Motivo"), sesionDe(usuario())))
                .isInstanceOfSatisfying(ConflictoDeEstado.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU112-06");
                    assertThat(e.estadoHttp()).isEqualTo(409);
                });
        assertThat(revisiones()).isZero();
        assertThat(uno("SELECT estado_moderacion FROM publicidad.pieza_creativa WHERE id = ?", pieza))
                .isEqualTo("PENDIENTE");
        assertThat(contar("SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id = ?", pieza))
                .isZero();

        assertThat(decidir(CU147ProductoCorregidoTest.huella(pieza), decision))
                .as("leida de nuevo, se decide")
                .isEqualTo(decision);
    }

    @Test
    @DisplayName("rechaza tambien si lo que cambio es la imagen, o si no dice que version leyo")
    void cambioLaImagen() {
        String leida = CU147ProductoCorregidoTest.huella(pieza);
        cu147.imagen(socio, producto, ArchivoPorLeer.de(FOTO), portal(admin), false);
        String conLaPrimera = CU147ProductoCorregidoTest.huella(pieza);
        cu147.imagen(socio, producto, ArchivoPorLeer.de(FOTO), portal(admin), false);

        assertThat(decidir(leida, "APROBADA")).isEqualTo("AP-CU112-06");
        assertThat(decidir(conLaPrimera, "APROBADA")).isEqualTo("AP-CU112-06");
        assertThat(decidir(null, "APROBADA")).isEqualTo("AP-CU112-06");
        assertThat(revisiones()).isZero();
    }

    @Test
    @DisplayName("compensa: la version que da la cola es la que acepta la decision, y el precio no la cambia")
    void laDeLaCola() {
        cu147.editar(
                socio,
                producto,
                new Datos(null, null, new java.math.BigDecimal("77.00"), null, null, null, null),
                portal(admin),
                false);
        var cola = new ConsultarListadosDePublicidad(datos, new ListadosDePublicidadRepositorio());
        String version = new TransactionTemplate(transacciones)
                .execute(t -> todas(cola)).stream()
                        .filter(p -> p.piezaCreativaId().equals(pieza))
                        .findFirst()
                        .orElseThrow()
                        .version();

        assertThat(decidir(version, "APROBADA")).isEqualTo("APROBADA");
    }

    @Test
    @DisplayName("rechaza mostrar en la cola una pieza pendiente que ya tiene revision: nadie la puede decidir")
    void yaRevisadaNoVaEnLaCola() {
        decidir(CU147ProductoCorregidoTest.huella(pieza), "APROBADA");
        fixtura.execute("UPDATE publicidad.pieza_creativa SET estado_moderacion = 'PENDIENTE' WHERE id = ?", pieza);
        var cola = new ConsultarListadosDePublicidad(datos, new ListadosDePublicidadRepositorio());

        List<ConsultarListadosDePublicidad.FilaPieza> enLaCola =
                new TransactionTemplate(transacciones).execute(t -> todas(cola));
        assertThat(enLaCola).noneMatch(p -> p.piezaCreativaId().equals(pieza));
    }

    @RepeatedTest(20)
    @DisplayName(
            "concurrencia: titulo e imagen de un producto aprobado a la vez, los dos cambios quedan en una sola pieza")
    void tituloEImagenALaVez() throws Exception {
        decidir(CU147ProductoCorregidoTest.huella(pieza), "APROBADA");
        var largada = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var turno : hilos.invokeAll(List.<Callable<String>>of(
                    () -> {
                        largada.await();
                        titulo("Corregido");
                        return "titulo";
                    },
                    () -> {
                        largada.await();
                        cu147.imagen(socio, producto, ArchivoPorLeer.de(FOTO), portal(admin), false);
                        return "imagen";
                    }))) {
                turno.get();
            }
        }

        assertThat(contar(
                        """
                                SELECT count(*) FROM publicidad.publicacion_comercial p
                                  JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id
                                 WHERE p.id = ? AND c.titulo = 'Corregido' AND c.url_recurso <> 'socios/prueba/productos/x'
                                   AND c.estado_moderacion = 'PENDIENTE' AND c.id <> ?
                                """,
                        producto,
                        pieza))
                .isEqualTo(1);
    }

    private List<ConsultarListadosDePublicidad.FilaPieza> todas(ConsultarListadosDePublicidad cola) {
        var filas = new java.util.ArrayList<ConsultarListadosDePublicidad.FilaPieza>();
        var pagina = cola.piezas("PENDIENTE", Optional.empty(), Optional.empty(), 100, sesionDe(usuario()));
        filas.addAll(pagina.items());
        while (pagina.proximoId().isPresent()) {
            pagina = cola.piezas("PENDIENTE", pagina.proximoFecha(), pagina.proximoId(), 100, sesionDe(usuario()));
            filas.addAll(pagina.items());
        }
        return filas;
    }

    @RepeatedTest(20)
    @DisplayName("concurrencia: se edita y se aprueba a la vez, y nunca queda aprobado algo que no se leyo")
    void editarYAprobarALaVez(RepetitionInfo vuelta) throws Exception {
        String leido = uno("SELECT titulo FROM publicidad.pieza_creativa WHERE id = ?", pieza);
        String version = CU147ProductoCorregidoTest.huella(pieza);
        var largada = new CyclicBarrier(2);
        String decision;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var turnos = hilos.invokeAll(List.<Callable<String>>of(
                    () -> {
                        largada.await();
                        return decidir(version, "APROBADA");
                    },
                    () -> {
                        largada.await();
                        // En la mitad de las vueltas la edicion sale un poco despues: asi se prueban los dos ordenes.
                        for (int i = 0; vuelta.getCurrentRepetition() % 2 == 0 && i < 15; i++) {
                            CU147ProductoCorregidoTest.huella(pieza);
                        }
                        titulo("Editado a la vez");
                        return "editado";
                    }));
            decision = turnos.get(0).get();
            assertThat(turnos.get(1).get()).isEqualTo("editado");
        }

        assertThat(decision).isIn("APROBADA", "AP-CU112-06");
        boolean aprobada = "APROBADA".equals(decision);
        assertThat(revisiones()).isEqualTo(aprobada ? 1 : 0);
        assertThat(uno("SELECT titulo FROM publicidad.pieza_creativa WHERE id = ?", pieza))
                .as("lo aprobado es lo leido; si gano la edicion, sigue sin aprobar")
                .isEqualTo(aprobada ? leido : "Editado a la vez");
        assertThat(contar(
                        """
                                SELECT count(*) FROM publicidad.publicacion_comercial p
                                  JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id
                                 WHERE p.id = ? AND c.titulo = 'Editado a la vez' AND c.estado_moderacion = 'PENDIENTE'
                                """,
                        producto))
                .as("lo editado espera su revision")
                .isEqualTo(1);
    }
}
