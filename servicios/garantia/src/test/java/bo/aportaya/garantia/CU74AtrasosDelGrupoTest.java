package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.ConsultarAtrasosDelGrupo;
import bo.aportaya.garantia.aplicacion.ConsultarAtrasosDelGrupo.Atraso;
import bo.aportaya.garantia.aplicacion.FirmezaDelExpediente;
import bo.aportaya.garantia.dominio.ResolucionDelAtraso;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesDeAtrasoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M3 · en que quedo cada atraso de un grupo, contra PostgreSQL real y con la identidad
 * {@code SERVICIO_TRANSPARENCIA}, incluida la lectura con el ROL REAL {@code svc_garantia} (RLS: el servicio no es el
 * titular del expediente y lee como sistema). Datos sinteticos. Correcto (firme y en proceso segun el reloj); limite (grupo
 * sin expedientes es lista vacia; el expediente de otro grupo no se mezcla); invalido (otra identidad se rechaza sin leer).
 */
class CU74AtrasosDelGrupoTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ConsultarAtrasosDelGrupo consulta(Reloj reloj) {
        var firmeza =
                new FirmezaDelExpediente(new ExpedienteRepositorio(), new ApelacionRepositorio(), PLAZO_DE_APELACION);
        return new ConsultarAtrasosDelGrupo(
                new Datos(dsl), new ExpedientesDeAtrasoRepositorio(new ExpedienteRepositorio()), firmeza, reloj);
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private record Caso(UUID grupoId, UUID obligacionId) {}

    private Caso atraso() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        return new Caso(e.grupoId(), e.obligacionId());
    }

    private List<Atraso> de(Caso c, Reloj reloj, String rol) {
        return transaccion.execute(t -> consulta(reloj).de(c.grupoId(), como(rol)));
    }

    private static Reloj en(Duration desplazamiento) {
        return new Reloj() {
            @Override
            public java.time.Instant ahora() {
                return Reloj.delSistema().ahora().plus(desplazamiento);
            }
        };
    }

    @Test
    @DisplayName(
            "correcto: un atraso recien declarado esta EN_PROCESO (plazo de descargo); vencido el plazo queda FIRME")
    void enProcesoYFirme() {
        Caso c = atraso();

        assertThat(de(c, Reloj.delSistema(), "SERVICIO_TRANSPARENCIA"))
                .containsExactly(new Atraso(c.obligacionId(), ResolucionDelAtraso.EN_PROCESO));
        assertThat(de(c, en(PLAZO_DE_DESCARGO.plusDays(1)), "SERVICIO_TRANSPARENCIA"))
                .containsExactly(new Atraso(c.obligacionId(), ResolucionDelAtraso.FIRME));
    }

    @Test
    @DisplayName("rol real: con SET LOCAL ROLE svc_garantia (RLS) el servicio igual lee los expedientes del grupo")
    void conElRolReal() {
        Caso c = atraso();

        var atrasos = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return consulta(en(PLAZO_DE_DESCARGO.plusDays(1))).de(c.grupoId(), como("SERVICIO_TRANSPARENCIA"));
        });

        assertThat(atrasos).containsExactly(new Atraso(c.obligacionId(), ResolucionDelAtraso.FIRME));
    }

    @Test
    @DisplayName(
            "limite: un grupo sin expedientes (o inexistente) es lista vacia; el expediente de otro grupo no se mezcla")
    void vacioYOtroGrupo() {
        Caso propio = atraso();
        Caso ajeno = atraso();

        assertThat(de(propio, Reloj.delSistema(), "SERVICIO_TRANSPARENCIA"))
                .extracting(Atraso::obligacionId)
                .containsExactly(propio.obligacionId())
                .doesNotContain(ajeno.obligacionId());
        List<Atraso> deOtroGrupo = transaccion.execute(
                t -> consulta(Reloj.delSistema()).de(UUID.randomUUID(), como("SERVICIO_TRANSPARENCIA")));
        assertThat(deOtroGrupo).isEmpty();
    }

    @Test
    @DisplayName("invalido: cualquier identidad que no sea SERVICIO_TRANSPARENCIA se rechaza sin leer")
    void otraIdentidad() {
        Caso c = atraso();
        for (String rol : new String[] {"SERVICIO_GARANTIA", "SERVICIO_ENTREGAS", "PARTICIPANTE", "CONTABILIDAD"}) {
            assertThatThrownBy(() -> de(c, Reloj.delSistema(), rol))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("SERVICIO_TRANSPARENCIA");
        }
    }
}
