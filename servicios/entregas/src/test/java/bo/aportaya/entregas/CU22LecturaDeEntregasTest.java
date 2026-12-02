package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.infraestructura.LecturaDeEntregasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC10 · {@code GET /entregas/{id}} y {@code GET /entregas} contra la base real con el rol {@code svc_entregas}: lo
 * que el operador necesita para decidir (bolsa, deducciones, neto, quien fondeo y autorizo, orden viva) y la bandeja
 * paginada por cursor sin solapes. Doble declarado: solo {@code aportes}.
 */
class CU22LecturaDeEntregasTest extends BaseDeEntregas {

    private static ConsultarEntregas consultas;

    @BeforeAll
    static void armarLecturas() {
        consultas = new ConsultarEntregas(new Datos(dsl), new LecturaDeEntregasRepositorio());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private static ContextoSesion operador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private record Armada(UUID entregaId, UUID cuentaId, UUID proveedorId, ContextoSesion fondeador) {}

    private Armada fondeada(LocalDate programada) {
        UUID beneficiario = fixtura.usuario();
        var e = fixtura.escenario(beneficiario);
        ContextoSesion delBeneficiario = ContextoSesion.de(
                beneficiario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        var cuenta = comoServicio(() -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO", "Banco", "4077788899", "Luis Choque", "5123456", "Luis Choque", "5123456", "BOB"),
                delBeneficiario));
        comoServicio(() -> cuentaCU.verificar(cuenta.cuentaId(), "MICRODEPOSITO", delBeneficiario));
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour' WHERE id = ?",
                cuenta.cuentaId());
        aportesDoble.responde(new RecaudoDelPozo.Recaudo(
                e.periodoId(),
                e.grupoId(),
                OffsetDateTime.now(),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de("5500.00", Moneda.BOB),
                Dinero.de("500.00", Moneda.BOB)));
        ContextoSesion fondeador = operador();
        UUID entregaId = comoServicio(() -> pozoCU.fondear(
                        new CU22EntregarPozoCompleto.Entrada(
                                e.grupoId(),
                                e.periodoId(),
                                e.turnoId(),
                                e.cupoId(),
                                e.participanteId(),
                                "TRANSFERENCIA_BANCARIA",
                                programada,
                                "fondeo-" + e.turnoId()),
                        fondeador))
                .entregaId();
        return new Armada(entregaId, cuenta.cuentaId(), fixtura.proveedor(), fondeador);
    }

    @Test
    @DisplayName(
            "rls · CORRECTO · la entrega por id trae bolsa, neto, moneda, fondeo con quien fondeo, autorizacion y orden viva")
    void detalleCompleto() {
        Armada a = fondeada(LocalDate.now());
        ContextoSesion riesgos = operador();
        comoServicio(() -> entregaCU.autorizar(a.entregaId(), null, riesgos));
        ContextoSesion tesoreria = operador();

        var antes = comoServicio(() -> consultas.ver(a.entregaId(), true, true, tesoreria));
        assertThat(antes.puedoEmitir()).isTrue();
        assertThat(antes.puedoAutorizar()).isFalse(); // ya esta AUTORIZADA
        var mismoQueAutorizo = comoServicio(() -> consultas.ver(a.entregaId(), true, true, riesgos));
        assertThat(mismoQueAutorizo.puedoEmitir())
                .as("quien autorizo no emite (R1)")
                .isFalse();

        comoServicio(() -> desembolsoCU.emitir(
                new EntradaOrden(a.entregaId(), a.proveedorId(), a.cuentaId(), "Turno 1", "lectura-1", false, null),
                tesoreria));
        var v = comoServicio(() -> consultas.ver(a.entregaId(), false, true, tesoreria));
        var d = v.detalle();

        assertThat(d.estado()).isEqualTo("AUTORIZADA");
        assertThat(d.bruto()).isEqualByComparingTo("6000.00");
        assertThat(d.neto()).isEqualByComparingTo("6000.00");
        assertThat(d.totalDeducciones()).isEqualByComparingTo("0.00");
        assertThat(d.moneda()).isEqualTo("BOB");
        assertThat(v.deducciones()).isEmpty();
        assertThat(d.fondeoEstado()).isEqualTo("FONDEADO");
        assertThat(d.confirmado()).isEqualByComparingTo("5500.00");
        assertThat(d.cubiertoMutual()).isEqualByComparingTo("500.00");
        assertThat(d.fondeadaPor()).isEqualTo(a.fondeador().usuarioId());
        assertThat(d.autorizadaPor()).isEqualTo(riesgos.usuarioId());
        assertThat(d.ejecutadaPor()).isEqualTo(tesoreria.usuarioId());
        assertThat(d.ordenId()).isNotNull();
        assertThat(d.ordenMonto()).isEqualByComparingTo("6000.00");
        assertThat(v.puedoEmitir()).as("ya tiene orden viva").isFalse();
    }

    @Test
    @DisplayName("rls · INVALIDO · una entrega que no existe: AP-CU22-16")
    void noExiste() {
        assertThatThrownBy(() -> comoServicio(() -> consultas.ver(UUID.randomUUID(), true, true, operador())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU22-16"));
    }

    @Test
    @DisplayName("rls · LIMITE · bandejas POR_AUTORIZAR y POR_EMITIR, cursor de a 2 sin solapes y orden determinista")
    void bandejasYCursor() {
        LocalDate hoy = LocalDate.now();
        List<UUID> porAutorizar = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            // Dos con la MISMA fecha: el desempate por id es el que mantiene el cursor estable.
            porAutorizar.add(fondeada(hoy.plusDays(i < 2 ? 0 : i)).entregaId());
        }
        Armada autorizadaSinOrden = fondeada(hoy.plusDays(10));
        comoServicio(() -> entregaCU.autorizar(autorizadaSinOrden.entregaId(), null, operador()));

        List<UUID> vistas = new ArrayList<>();
        Optional<LocalDate> fecha = Optional.empty();
        Optional<UUID> id = Optional.empty();
        int paginas = 0;
        do {
            Optional<LocalDate> f = fecha;
            Optional<UUID> i = id;
            var pagina =
                    comoServicio(() -> consultas.listar(Optional.of("POR_AUTORIZAR"), List.of(), f, i, 2, operador()));
            pagina.items().forEach(x -> vistas.add(x.id()));
            fecha = pagina.proximoFecha();
            id = pagina.proximoId();
            paginas++;
        } while (fecha.isPresent() && paginas < 10);

        assertThat(vistas).containsExactlyInAnyOrderElementsOf(porAutorizar).doesNotHaveDuplicates();
        var porEmitir = comoServicio(() -> consultas.listar(
                Optional.of("POR_EMITIR"), List.of(), Optional.empty(), Optional.empty(), 25, operador()));
        assertThat(porEmitir.items())
                .extracting(bo.aportaya.entregas.dominio.LecturaDeEntrega.Fila::id)
                .containsExactly(autorizadaSinOrden.entregaId());
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · bandeja y estados juntos, estado desconocido, bandeja desconocida o cursor a medias: AP-CU22-15")
    void filtrosInvalidos() {
        ContextoSesion o = operador();
        for (Supplier<Object> pedido : List.<Supplier<Object>>of(
                () -> consultas.listar(
                        Optional.of("POR_EMITIR"), List.of("AUTORIZADA"), Optional.empty(), Optional.empty(), 25, o),
                () -> consultas.listar(
                        Optional.empty(), List.of("PAGADA'; --"), Optional.empty(), Optional.empty(), 25, o),
                () -> consultas.listar(Optional.of("TODAS"), List.of(), Optional.empty(), Optional.empty(), 25, o),
                () -> consultas.listar(
                        Optional.empty(), List.of(), Optional.of(LocalDate.now()), Optional.empty(), 25, o))) {
            assertThatThrownBy(() -> comoServicio(pedido)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                            e.codigo().valor())
                    .isEqualTo("AP-CU22-15"));
        }
    }
}
