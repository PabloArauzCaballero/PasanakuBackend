package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/**
 * B-33 (EJEC10, regla 90.2.1) · Lo que {@code entregas} escribe en su bitacora al registrar una cuenta, fondear,
 * autorizar y emitir: solo identificadores. Ni importes atribuibles a una persona, ni la entidad, ni el numero, ni el
 * titular. Un appender de logback real escucha a todo {@code bo.aportaya.entregas}; corre con el rol real.
 */
class CU28BitacoraSinDatosTest extends BaseDeEntregas {

    private static final String NUMERO = "4011199988";
    private static final String ENTIDAD = "Banco Sintetico Del Sur";
    private static final String TITULAR = "Ines Quisbert";
    private static final String DOCUMENTO = "9123456";

    private final ListAppender<ILoggingEvent> escucha = new ListAppender<>();
    private Logger raiz;

    @BeforeEach
    void escuchar() {
        raiz = (Logger) LoggerFactory.getLogger("bo.aportaya.entregas");
        escucha.start();
        raiz.addAppender(escucha);
    }

    @AfterEach
    void soltar() {
        raiz.detachAppender(escucha);
        fixtura.limpiar();
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private static ContextoSesion de(UUID usuario) {
        return ContextoSesion.de(
                usuario, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "Dado un beneficiario que registra su cuenta y cobra su entrega · Cuando se fondea, se autoriza y se emite la orden · Entonces la bitácora del sistema no guarda importes ni datos de la persona")
    void bitacoraSoloConIdentificadores() {
        UUID beneficiario = fixtura.usuario();
        var e = fixtura.escenario(beneficiario);
        var cuenta = comoServicio(() -> cuentaCU.registrar(
                new EntradaRegistro("AHORRO", ENTIDAD, NUMERO, TITULAR, DOCUMENTO, TITULAR, DOCUMENTO, "BOB"),
                de(beneficiario)));
        comoServicio(() -> cuentaCU.verificar(cuenta.cuentaId(), "MICRODEPOSITO", de(beneficiario)));
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour' WHERE id = ?",
                cuenta.cuentaId());
        aportesDoble.responde(new RecaudoDelPozo.Recaudo(
                e.periodoId(),
                e.grupoId(),
                OffsetDateTime.now(),
                Dinero.de("7345.67", Moneda.BOB),
                Dinero.de("7345.67", Moneda.BOB),
                Dinero.de("0.00", Moneda.BOB)));
        UUID entregaId = comoServicio(() -> pozoCU.fondear(
                        new CU22EntregarPozoCompleto.Entrada(
                                e.grupoId(),
                                e.periodoId(),
                                e.turnoId(),
                                e.cupoId(),
                                e.participanteId(),
                                "TRANSFERENCIA_BANCARIA",
                                LocalDate.now(),
                                "fondeo-" + e.turnoId()),
                        de(fixtura.usuario())))
                .entregaId();
        comoServicio(() -> entregaCU.autorizar(entregaId, null, de(fixtura.usuario())));
        comoServicio(() -> desembolsoCU.emitir(
                new EntradaOrden(entregaId, fixtura.proveedor(), cuenta.cuentaId(), "Turno 1", "b33", false, null),
                de(fixtura.usuario())));

        assertThat(escucha.list)
                .as("el flujo tiene que haber escrito algo en la bitacora")
                .isNotEmpty();
        for (ILoggingEvent evento : escucha.list) {
            String linea = evento.getFormattedMessage() + " " + evento.getMDCPropertyMap();
            assertThat(linea)
                    .as("linea de bitacora: %s", evento.getLoggerName())
                    .doesNotContain("7345.67")
                    .doesNotContain("7345,67")
                    .doesNotContain(NUMERO)
                    .doesNotContain(ENTIDAD)
                    .doesNotContain(TITULAR)
                    .doesNotContain(DOCUMENTO);
        }
    }
}
