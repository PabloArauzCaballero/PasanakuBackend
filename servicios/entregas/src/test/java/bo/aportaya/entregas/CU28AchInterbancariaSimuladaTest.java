package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor;
import bo.aportaya.entregas.dominio.puertos.MetodoDeDesembolso;
import bo.aportaya.entregas.infraestructura.AchInterbancariaSimulada;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.ProveedorDeDesembolsoSimulado;
import bo.aportaya.plataforma.datos.Datos;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D35 · el ACH interbancario SIMULADO, en los tres niveles del contrato (regla 65). Base real, orden real, aviso FIRMADO
 * real por el canal de CU-28; el banco es un DOBLE declarado y todo lo que se demuestra aca vale contra ese doble, no
 * contra el banco que se contrate (Ley 393, arts. 371 y 373).
 *
 * <ul>
 *   <li>Correcto: un importe comun se acredita por el aviso firmado, una sola vez.
 *   <li>Limite: 111.11 espera cuatro veces la demora (la orden sigue viva, no hay segunda orden); 222.22 llega duplicado
 *       y el efecto ocurre una sola vez.
 *   <li>Invalido: 666.66 lo rechaza el banco con un codigo definitivo (la orden queda RECHAZADA y no se acredita); una
 *       orden de OTRO proveedor no la toca el simulador.
 * </ul>
 */
class CU28AchInterbancariaSimuladaTest extends EscenarioDeDesembolso {

    private static final String SECRETO = "secreto-ach-simulado-sintetico";
    private static final Duration DEMORA = Duration.ofSeconds(30);

    private final AtomicReference<Instant> reloj = new AtomicReference<>(Instant.now());
    private AchInterbancariaSimulada banco;
    private CU28RecibirAvisoDelProveedor receptor;
    private ProveedorDeDesembolsoSimulado proveedor;
    private UUID proveedorDelBanco;

    @BeforeEach
    void armarElBanco() {
        reloj.set(Instant.now());
        proveedor = new ProveedorDeDesembolsoSimulado(SECRETO);
        // Cada llamada del receptor corre en su transaccion (en produccion la abre el proxy de Spring).
        receptor = new CU28RecibirAvisoDelProveedor(proveedor, desembolsoCU, devolucionCU, reloj::get) {
            @Override
            public Salida recibir(Entrada entrada) {
                return transaccion.execute(t -> super.recibir(entrada));
            }
        };
    }

    /** El banco de ESE proveedor (el de la orden): en produccion es el id configurado, aca el de la fixtura. */
    private void armarElBancoDe(UUID proveedorId) {
        proveedorDelBanco = proveedorId;
        banco = new AchInterbancariaSimulada(
                new Datos(dsl),
                transaccion,
                new DesembolsoRepositorio(),
                receptor,
                proveedor,
                reloj::get,
                proveedorId,
                DEMORA,
                new java.math.BigDecimal("666.66"),
                new java.math.BigDecimal("111.11"),
                new java.math.BigDecimal("222.22"));
    }

    private UUID ordenPorImporte(String importe) {
        Caso c = caso(true, true);
        armarElBancoDe(c.proveedorId());
        UUID orden = transaccion
                .execute(t -> desembolsoCU.emitir(orden(c, "ach-" + UUID.randomUUID()), tesoreria))
                .ordenId();
        if (!"6000.00".equals(importe)) {
            dslFixtura.execute("UPDATE entregas.orden_desembolso SET monto = ?::numeric WHERE id = ?", importe, orden);
        }
        // La orden nace «hace un rato»: la demora normal del banco ya paso.
        dslFixtura.execute(
                "UPDATE entregas.orden_desembolso SET creada_en = now() - interval '1 minute' WHERE id = ?", orden);
        return orden;
    }

    private String estado(UUID orden) {
        return dslFixtura
                .fetchValue("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", orden)
                .toString();
    }

    private int acreditados(UUID orden) {
        return contar(
                "SELECT count(*)::int FROM entregas.evento_dominio WHERE tipo = 'entregas.desembolso_acreditado' AND agregado_id = ?",
                orden);
    }

    @Test
    @DisplayName("cuadre: D35 · ACH_INTERBANCARIA es un metodo de desembolso valido y la base lo admite")
    void elMetodoExiste() {
        assertThat(MetodoDeDesembolso.METODOS).contains("ACH_INTERBANCARIA");
        Caso c = caso(true, true);
        assertThat(
                        contar(
                                """
                        SELECT count(*)::int FROM pg_constraint WHERE conname = 'ck_entrega_fondo_metodo_desembolso'
                           AND pg_get_constraintdef(oid) LIKE '%ACH_INTERBANCARIA%'
                        """))
                .isEqualTo(1);
        assertThat(c.entregaId()).isNotNull();
    }

    @Test
    @DisplayName(
            "cuadre: D35 correcto · un importe comun lo acredita el banco simulado por el aviso firmado, y una segunda corrida no repite")
    void acreditado() {
        UUID orden = ordenPorImporte("6000.00");

        assertThat(banco.contestar()).isGreaterThanOrEqualTo(1);
        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(acreditados(orden)).isEqualTo(1);

        banco.contestar();
        assertThat(acreditados(orden)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "cuadre: D35 limite · 111.11: el banco demora cuatro veces lo normal; antes sigue viva y sin efecto, despues se acredita")
    void demora() {
        UUID orden = ordenPorImporte("111.11");

        banco.contestar();
        assertThat(estado(orden)).isEqualTo("ENVIADA_A_PROVEEDOR");
        assertThat(acreditados(orden)).isZero();

        reloj.set(Instant.now().plus(DEMORA.multipliedBy(5)));
        dslFixtura.execute(
                "UPDATE entregas.orden_desembolso SET creada_en = now() - interval '3 minutes' WHERE id = ?", orden);
        banco.contestar();
        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(acreditados(orden)).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: D35 limite · 222.22: el banco manda el MISMO aviso dos veces y el efecto ocurre una sola vez")
    void duplicado() {
        UUID orden = ordenPorImporte("222.22");

        banco.contestar();

        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(acreditados(orden)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza: D35 invalido · 666.66: el banco rechaza con un codigo definitivo; la orden queda RECHAZADA y no se acredita")
    void rechazado() {
        UUID orden = ordenPorImporte("666.66");

        banco.contestar();

        assertThat(estado(orden)).isEqualTo("RECHAZADA");
        assertThat(acreditados(orden)).isZero();
    }

    @Test
    @DisplayName("rechaza: D35 invalido · una orden de otro proveedor no la toca el simulador")
    void otroProveedor() {
        UUID orden = ordenPorImporte("6000.00");
        armarElBancoDe(UUID.randomUUID());

        assertThat(banco.contestar()).isZero();
        assertThat(estado(orden)).isEqualTo("ENVIADA_A_PROVEEDOR");
    }
}
