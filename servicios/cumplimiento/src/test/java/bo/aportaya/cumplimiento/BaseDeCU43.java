package bo.aportaya.cumplimiento;

import bo.aportaya.cumplimiento.aplicacion.CU41RegistrarPcc01.EntradaUmbral;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/**
 * Escenario comun de las pruebas de CU-43 sobre un periodo con formularios PCC-01: usuario con cuenta en USD, umbral,
 * catalogo de reporte propio, un mes distinto por prueba y dos personas (genera y aprueba).
 */
abstract class BaseDeCU43 extends BaseDeCumplimiento {

    private static final DateTimeFormatter PERIODO = DateTimeFormatter.ofPattern("yyyy-MM");

    /** Un mes distinto por prueba: el reporte cubre el periodo entero, no un usuario. */
    private static final java.util.concurrent.atomic.AtomicInteger MES =
            new java.util.concurrent.atomic.AtomicInteger(1);

    protected LocalDate fechaDelPeriodo;

    protected UUID usuario;
    protected UUID cuenta;
    protected UUID umbralId;
    protected String codigo;
    protected String periodo;
    protected ContextoSesion generador;
    protected ContextoSesion aprobador;

    @BeforeEach
    void escenario() {
        usuario = fixtura.usuario();
        cuenta = uif.cuentaBilletera(usuario, "USD");
        umbralId = uif.umbral("PCC-01", "CARGA_BILLETERA", true, "1000.00", 3);
        codigo = "PCC01-" + UUID.randomUUID().toString().substring(0, 6);
        uif.catalogoDeReporte(codigo, "UIF", 15);
        fechaDelPeriodo =
                LocalDate.now(ZoneOffset.UTC).minusMonths(MES.getAndIncrement()).withDayOfMonth(10);
        periodo = fechaDelPeriodo.format(PERIODO);
        generador = ContextoSesion.de(
                fixtura.usuario(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        aprobador = ContextoSesion.de(
                fixtura.usuario(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /**
     * Un numero de constancia propio.
     *
     * <p>{@code uq_envio_regulatorio_numero_constancia} es unico en toda la tabla, no
     * por reporte: dos envios no pueden compartir constancia porque la constancia ES la
     * prueba de que el organismo recibio. Cada prueba trae la suya.
     */
    protected String constancia() {
        return "C-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /** Deja n formularios PCC-01 del periodo, ya con su declaracion tomada. */
    protected void formularios(int cuantos) {
        for (int i = 0; i < cuantos; i++) {
            OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
            UUID tx = uif.transaccionConUmbralApagado(umbralId, cuenta, "1500.00", "USD", "RECARGA", ahora);
            transaccion.execute(t -> pccCU.registrar(
                    new EntradaUmbral(
                            usuario,
                            tx,
                            "CARGA_BILLETERA",
                            new BigDecimal("1500.00"),
                            "USD",
                            BigDecimal.ONE,
                            BigDecimal.ZERO,
                            null,
                            fechaDelPeriodo.minusDays(2),
                            fechaDelPeriodo,
                            ahora,
                            false,
                            null,
                            "SALARIO",
                            "Compra de electrodomesticos"),
                    generador));
        }
    }
}
