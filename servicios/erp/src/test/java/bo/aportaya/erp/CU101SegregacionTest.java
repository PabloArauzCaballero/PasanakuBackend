package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU101Presupuestar.EntradaPresupuesto;
import bo.aportaya.erp.aplicacion.CU101Presupuestar.Partida;
import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor.Tipo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-101 · R-CTB-50: quien crea un presupuesto o lo modifica no lo aprueba. Con el rol real del servicio. */
class CU101SegregacionTest extends BaseDeErp {

    private static final AtomicInteger ANIO = new AtomicInteger(2240);

    private final CU102ReconfirmarAutor autores = new CU102ReconfirmarAutor(new Datos(dsl), Reloj.delSistema());
    private int anio;
    private UUID ejercicioId;
    private UUID centro;
    private UUID cuenta;
    private ContextoSesion ana;
    private ContextoSesion beto;
    private ContextoSesion caro;

    @BeforeEach
    void escenario() {
        anio = ANIO.incrementAndGet();
        ana = contextoDe(fixtura.usuario());
        beto = contextoDe(fixtura.usuario());
        caro = contextoDe(fixtura.usuario());
        ejercicioId =
                transaccion.execute(t -> periodoCU.abrirEjercicio(anio, ana)).ejercicioId();
        centro = fixtura.centroDeCosto("CC-S" + anio, "AREA");
        cuenta = fixtura.cuenta("5101-S" + anio, "EGRESO", "DEUDORA");
    }

    private UUID periodo(int mes) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = ?",
                        ejercicioId,
                        mes)
                .get(0, UUID.class);
    }

    private Partida partida(int mes) {
        return new Partida(cuenta, periodo(mes), new BigDecimal("100.00"));
    }

    private UUID creado(ContextoSesion quien) {
        var entrada = new EntradaPresupuesto(centro, ejercicioId, "Presupuesto " + anio, "BOB", List.of(partida(1)));
        return transaccion.execute(t -> presupuestoCU.crear(entrada, quien)).presupuestoId();
    }

    private String aprobar(UUID id, ContextoSesion quien) {
        return transaccion.execute(t -> presupuestoCU.aprobar(id, quien)).estado();
    }

    private static void rechaza(String codigo, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(codigo));
    }

    private static final String APROBAR =
            "UPDATE erp.presupuesto SET estado = 'APROBADO', aprobado_por = ?, aprobado_en = now() WHERE id = ?";

    @Test
    @DisplayName("Dado un presupuesto que creó Ana y al que Beto le agregó una partida · Cuando lo aprueba Ana o Beto ·"
            + " Entonces el sistema devuelve MISMO_CREADOR_Y_APROBADOR, y lo aprueba una tercera persona")
    void ningunoDeLosAutores() {
        UUID id = creado(ana);
        transaccion.execute(t -> presupuestoCU.agregarPartida(id, partida(2), "BOB", beto));

        for (var autor : List.of(ana, beto)) {
            rechaza("AP-CU101-05", () -> aprobar(id, autor));
            assertThat(rechazaLaBase(APROBAR, autor.usuarioId(), id)).contains("R-CTB-50");
        }
        assertThat(aprobar(id, caro)).isEqualTo("APROBADO");
        rechaza(
                "AP-CU101-03",
                () -> transaccion.execute(t -> presupuestoCU.agregarPartida(id, partida(3), "BOB", beto)));
    }

    @Test
    @DisplayName(
            "Dado un presupuesto de antes que no dice quién lo creó · Cuando se lo quiere aprobar · Entonces primero"
                    + " lo reconfirma una persona y después lo aprueba otra")
    void deAntes() {
        UUID id = deAntesSinAutor();
        rechaza("AP-CU101-05", () -> aprobar(id, ana));
        assertThat(rechazaLaBase(APROBAR, ana.usuarioId(), id)).contains("R-CTB-50");
        assertThat(pendiente(id)).isTrue();

        transaccion.executeWithoutResult(t -> autores.reconfirmar(Tipo.PRESUPUESTO, id, "Revisado", ana));

        assertThat(pendiente(id)).isFalse();
        rechaza("AP-CU101-05", () -> aprobar(id, ana));
        assertThat(aprobar(id, beto)).isEqualTo("APROBADO");
    }

    private UUID deAntesSinAutor() {
        UUID id = UUID.randomUUID();
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("ALTER TABLE erp.presupuesto DISABLE TRIGGER tg_presupuesto_segregacion");
            dslFixtura.execute(
                    """
                    INSERT INTO erp.presupuesto (id, centro_costo_id, ejercicio_fiscal_id, nombre, estado)
                    VALUES (?, ?, ?, 'De antes', 'BORRADOR')
                    """,
                    id,
                    centro,
                    ejercicioId);
            dslFixtura.execute("ALTER TABLE erp.presupuesto ENABLE TRIGGER tg_presupuesto_segregacion");
        });
        return id;
    }

    private boolean pendiente(UUID id) {
        Optional<Tipo> tipo = Optional.of(Tipo.PRESUPUESTO);
        Optional<UUID> desde = Optional.of(new UUID(0, 0));
        while (true) {
            var t0 = tipo;
            var d0 = desde;
            var pagina = transaccion.execute(t -> autores.pendientes(t0, d0, 100, ana));
            if (pagina.items().stream().anyMatch(d -> d.id().equals(id))) {
                return true;
            }
            if (!pagina.hayMas()) {
                return false;
            }
            var ultimo = pagina.items().get(pagina.items().size() - 1);
            tipo = Optional.of(ultimo.tipo());
            desde = Optional.of(ultimo.id());
        }
    }

    @Test
    @DisplayName("rechaza por R-CTB-50 lo que lo esquivaria desde la base")
    void atajos() {
        UUID id = creado(ana);
        assertThat(rechazaLaBase("UPDATE erp.presupuesto SET creado_por = ? WHERE id = ?", beto.usuarioId(), id))
                .contains("R-CTB-50");
        assertThat(rechazaLaBase("UPDATE erp.presupuesto SET estado = 'CERRADO' WHERE id = ?", id))
                .contains("R-CTB-50");
        assertThat(rechazaLaBase(
                        "UPDATE erp.partida_presupuestaria SET monto_presupuestado = 9 WHERE presupuesto_id = ?", id))
                .contains("R-CTB-50");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.presupuesto (centro_costo_id, ejercicio_fiscal_id, nombre, estado)
                        VALUES (?, ?, 'Sin autor', 'BORRADOR')
                        """,
                        centro,
                        ejercicioId))
                .contains("R-CTB-50");
        aprobar(id, beto);
        assertThat(rechazaLaBase(APROBAR, caro.usuarioId(), id)).contains("R-CTB-50");
        assertThat(rechazaLaBase("UPDATE erp.presupuesto SET estado = 'BORRADOR' WHERE id = ?", id))
                .contains("R-CTB-50");
    }

    @Test
    @DisplayName("concurrencia: agregar una partida y aprobar a la vez nunca deja aprobado lo que agrego quien aprueba")
    void agregarYAprobarALaVez() {
        for (int i = 0; i < 10; i++) {
            centro = fixtura.centroDeCosto("CC-S" + anio + "-" + i, "AREA");
            UUID id = creado(ana);
            var agrega = CompletableFuture.runAsync(
                    () -> transaccion.execute(t -> presupuestoCU.agregarPartida(id, partida(2), "BOB", beto)));
            var aprueba = CompletableFuture.runAsync(() -> aprobar(id, beto));
            agrega.exceptionally(e -> null).join();
            aprueba.exceptionally(e -> null).join();

            assertThat(contar(
                            """
                            SELECT count(*)::int FROM erp.presupuesto p
                              JOIN erp.partida_presupuestaria a ON a.presupuesto_id = p.id
                             WHERE p.id = ? AND a.agregada_por = p.aprobado_por
                            """,
                            id))
                    .isZero();
        }
    }
}
