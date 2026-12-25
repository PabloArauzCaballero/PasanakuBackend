package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.ConsultarGruposTrabados;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdo;
import bo.aportaya.garantia.aplicacion.InterruptorDeReemplazoYDisolucion;
import bo.aportaya.garantia.dominio.CuadreDeDisolucion.Posicion;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.dominio.puertos.CifrasDeLosDuenos;
import bo.aportaya.garantia.infraestructura.DisolucionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.GruposTrabadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * CU-67 · apagada mientras no le pague a nadie, y lo que si se puede: ver que grupos estan trabados y cuanto recibiria cada
 * uno, sin guardar nada. Las cifras de los duenos son un DOBLE (regla 65). Datos sinteticos.
 */
class CU67ApagadaYVistaPreviaTest extends BaseDeGarantia {

    private static final String IP = "10.0.0.8";
    private final AtomicInteger preguntas = new AtomicInteger();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
        titulares.restablecer();
    }

    @Test
    @DisplayName(
            "rechaza iniciar, cerrar y atender un acuerdo de disolución con el interruptor apagado (AP-CU67-07): no se preguntan cifras ni se guarda nada")
    void apagada() {
        var escenario = fixtura.escenario(fixtura.usuario());
        var duenos = cifras(Map.of(escenario.participanteId(), new String[] {"100.00", "0.00"}), "100.00");
        var cu = conCifras(duenos, false);
        ContextoSesion quien = operador();
        CU66DebidoProcesoTest.rechaza(
                "AP-CU67-07", () -> cu.iniciar(escenario.grupoId(), "MORA_GENERALIZADA", "Motivo de prueba", quien));
        CU66DebidoProcesoTest.rechaza("AP-CU67-07", () -> new DisolucionPorAcuerdo(cu)
                .ejecutar(new DisolucionPorAcuerdo.AcuerdoResuelto(
                        UUID.randomUUID(), UUID.randomUUID(), escenario.grupoId(), "DISOLUCION", "APROBADO")));
        CU66DebidoProcesoTest.rechaza("AP-CU67-07", () -> disolver(false).cerrar(UUID.randomUUID(), quien));
        assertThat(preguntas).hasValue(0);
        assertThat(disoluciones(escenario.grupoId())).isZero();
    }

    @Test
    @DisplayName(
            "cuadre: la vista previa suma al centavo lo que hay, lo que se devuelve y lo que se debe; no guarda la disolución y deja rastro por persona")
    void vistaPrevia() {
        var escenario = fixtura.escenario(fixtura.usuario());
        UUID cobro = escenario.participanteId();
        UUID a = fixtura.otroParticipante(escenario.grupoId());
        UUID b = fixtura.otroParticipante(escenario.grupoId());
        var consulta = consulta(cifras(
                Map.of(
                        cobro, new String[] {"100.00", "300.00"},
                        a, new String[] {"200.01", "0.00"},
                        b, new String[] {"199.99", "0.00"}),
                "200.00"));
        for (UUID p : List.of(cobro, a, b)) {
            registrarUsuario(TitularesDeEnsayo.usuarioEsperadoDe(p));
        }
        ContextoSesion quien = operador();

        var r = consulta.vistaPrevia(escenario.grupoId(), quien, IP);

        assertThat(r.totalADevolver()).isEqualTo(bob("400.00"));
        assertThat(r.totalACobrar()).isEqualTo(bob("200.00"));
        assertThat(r.masaARepartir().mas(r.totalACobrar())).isEqualTo(r.totalADevolver());
        assertThat(r.diferencia()).isEqualTo(bob("0.00"));
        assertThat(r.alcanza()).isTrue();
        assertThat(r.alcanzaConLoQueHay()).as("hoy solo hay la mitad").isFalse();
        assertThat(r.liquidaciones()).hasSize(3);
        assertThat(disoluciones(escenario.grupoId())).isZero();
        assertThat(rastros(quien)).isEqualTo(3);
    }

    @Test
    @DisplayName("cuadre: si el libro no coincide con los aportes, la vista previa dice cuánto sobra o cuánto falta")
    void noCuadraConElLibro() {
        var escenario = fixtura.escenario(fixtura.usuario());
        UUID p = escenario.participanteId();
        registrarUsuario(TitularesDeEnsayo.usuarioEsperadoDe(p));
        var sobra = consulta(cifras(Map.of(p, new String[] {"100.00", "0.00"}), "130.00"))
                .vistaPrevia(escenario.grupoId(), operador(), IP);
        assertThat(sobra.diferencia()).isEqualTo(bob("30.00"));
        var falta = consulta(cifras(Map.of(p, new String[] {"100.00", "0.00"}), "99.99"))
                .vistaPrevia(escenario.grupoId(), operador(), IP);
        assertThat(falta.diferencia()).isEqualTo(bob("-0.01"));
        assertThat(falta.alcanza()).isFalse();
    }

    @Test
    @DisplayName("cuadre: la vista previa de un grupo donde nadie aportó sale vacía y en cero, no es un error")
    void nadieAporto() {
        var escenario = fixtura.escenario(fixtura.usuario());
        var r = consulta(cifras(Map.of(), "0.00")).vistaPrevia(escenario.grupoId(), operador(), IP);
        assertThat(r.liquidaciones()).isEmpty();
        assertThat(r.totalADevolver()).isEqualTo(bob("0.00"));
    }

    @Test
    @DisplayName("rechaza mostrar la vista previa si no se sabe de quién es una cifra o un dueño no responde: 503")
    void vistaPreviaSinDuenos() {
        var escenario = fixtura.escenario(fixtura.usuario());
        titulares.sinTitular(escenario.participanteId());
        var consulta = consulta(cifras(Map.of(escenario.participanteId(), new String[] {"10.00", "0.00"}), "10.00"));
        ContextoSesion quien = operador();
        assertThatThrownBy(() -> consulta.vistaPrevia(escenario.grupoId(), quien, IP))
                .isInstanceOfSatisfying(
                        ServicioNoDisponible.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU67-08"));
        assertThatThrownBy(() -> consulta(g -> Optional.empty()).vistaPrevia(escenario.grupoId(), quien, IP))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(rastros(quien)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza contar como trabado a un grupo cuyo expediente ya se cerró; el abierto dice sus días y si está firme")
    void trabados() {
        RELOJ.desplazar(Duration.ZERO);
        var abierto = fixtura.escenario(fixtura.usuario());
        UUID expediente = declarar(abierto, 31);
        var cerrado = fixtura.escenario(fixtura.usuario());
        UUID saldado = declarar(cerrado, 5);
        dslFixtura.execute(
                """
                INSERT INTO garantia.historial_estado_incumplimiento
                    (id, registro_id, estado_anterior, estado_nuevo, motivo, es_automatico, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'NOTIFICADO', 'SUBSANADO', 'Pago de prueba', TRUE, now() + interval '1 second')
                """,
                saldado);
        ContextoSesion quien = operador();
        var consulta = consulta(g -> Optional.empty());

        var suGrupo = buscar(consulta, quien, abierto.grupoId()).orElseThrow();
        assertThat(suGrupo.atrasos()).singleElement().satisfies(x -> {
            assertThat(x.expedienteId()).isEqualTo(expediente);
            assertThat(x.diasDeAtraso()).isEqualTo(31);
            assertThat(x.situacion()).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
            assertThat(x.frenaLaEntrega()).isTrue();
        });
        assertThat(buscar(consulta, quien, cerrado.grupoId())).isEmpty();
        assertThat(rastros(quien)).isPositive();

        RELOJ.desplazar(PLAZO_DE_DESCARGO.plusDays(1));
        assertThat(buscar(consulta, quien, abierto.grupoId()).orElseThrow().atrasos())
                .singleElement()
                .satisfies(x -> {
                    assertThat(x.situacion()).isEqualTo(Situacion.FIRME);
                    assertThat(x.diasDeAtraso()).isEqualTo(31 + (int) PLAZO_DE_DESCARGO.toDays() + 1);
                });
    }

    private Optional<ConsultarGruposTrabados.Grupo> buscar(
            ConsultarGruposTrabados consulta, ContextoSesion quien, UUID grupo) {
        for (int p = 1; ; p++) {
            var pagina = consulta.listar(p, 50, quien, IP);
            assertThat(pagina.accionesHabilitadas()).isFalse();
            var hallado = pagina.items().stream()
                    .filter(g -> g.grupoId().equals(grupo))
                    .findFirst();
            if (hallado.isPresent() || pagina.items().isEmpty()) {
                return hallado;
            }
        }
    }

    private UUID declarar(FixturaDeGarantia.Escenario e, int dias) {
        return transaccion
                .execute(t -> expedienteCU.declarar(
                        new EntradaDeclaracion(
                                "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                                usuarioDe(e.participanteId()),
                                e.participanteId(),
                                e.grupoId(),
                                e.periodoId(),
                                e.cupoId(),
                                e.obligacionId(),
                                "APORTE_IMPAGO",
                                "GRAVE",
                                "AUTOMATICO_VENCIMIENTO",
                                bob("300.00"),
                                dias,
                                true,
                                "ACTA_ACUERDO",
                                "Constancia sintetica",
                                null,
                                null),
                        operador()))
                .expedienteId();
    }

    private static UUID usuarioDe(UUID participante) {
        return dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id = ?", participante)
                .get(0, UUID.class);
    }

    private ConsultarGruposTrabados consulta(CifrasDeLosDuenos duenos) {
        return new ConsultarGruposTrabados(
                new Datos(dsl),
                transaccion,
                new GruposTrabadosRepositorio(),
                new ExpedienteRepositorio(),
                firmeza,
                conCifras(duenos, false),
                titulares,
                new InterruptorDeReemplazoYDisolucion(false),
                RELOJ);
    }

    private static CU67DisolverGrupo disolver(boolean prendido) {
        return new CU67DisolverGrupo(
                new Datos(dsl),
                new DisolucionRepositorio(),
                new Outbox("garantia"),
                RELOJ,
                new InterruptorDeReemplazoYDisolucion(prendido));
    }

    private static CU67DisolverConCifrasDeSusDuenos conCifras(CifrasDeLosDuenos duenos, boolean prendido) {
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("duenos", duenos);
        return new CU67DisolverConCifrasDeSusDuenos(
                disolver(prendido), fabrica.getBeanProvider(CifrasDeLosDuenos.class));
    }

    private CifrasDeLosDuenos cifras(Map<UUID, String[]> aportadoYRecibido, String masa) {
        List<Posicion> posiciones = aportadoYRecibido.entrySet().stream()
                .map(e -> new Posicion(e.getKey(), bob(e.getValue()[0]), bob(e.getValue()[1])))
                .toList();
        return g -> {
            preguntas.incrementAndGet();
            return Optional.of(
                    new CifrasDeLosDuenos.CifrasDelGrupo(bob("500.00"), bob("300.00"), bob(masa), posiciones));
        };
    }

    /** El titular que afirma el doble de `grupos`, con su fila: el rastro apunta a una persona que existe. */
    private static void registrarUsuario(UUID id) {
        dslFixtura.execute(
                """
                INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                                               estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Garantia', 'Prueba', ?, DATE '1990-01-01', 'ACTIVO', 'COMPLETO', 'es', 'America/La_Paz', now())
                """,
                id,
                "TIT-" + id.toString().substring(0, 8),
                "+5919" + String.format("%09d", Math.floorMod(id.getLeastSignificantBits(), 1_000_000_000L)));
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private ContextoSesion operador() {
        return ComoElServicio.operador(contextoDe(fixtura.usuario()));
    }

    private int disoluciones(UUID grupo) {
        return contar("SELECT count(*) FROM garantia.disolucion_anticipada WHERE grupo_id = ?", grupo);
    }

    private int rastros(ContextoSesion quien) {
        return contar(
                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", quien.usuarioId());
    }
}
