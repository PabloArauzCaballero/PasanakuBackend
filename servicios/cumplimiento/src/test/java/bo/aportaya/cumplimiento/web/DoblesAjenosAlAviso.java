package bo.aportaya.cumplimiento.web;

import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Lo que {@link CumplimientoController} necesita para levantar y el aviso a los afectados no usa. */
abstract class DoblesAjenosAlAviso {

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia cu02;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU02ConfirmarSegundaRevision cu02Segunda;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep cu03;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato cu05;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU05ConsultarContratosVigentes contratosVigentes;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU54RegistrarRiesgoOperativo cu54;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU55GestionarIncidente cu55;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.ConsultarBandejasLft bandejasLft;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44InvestigarYReportar cu44;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44DecidirComoRevisor decisionLft;

    @MockitoBean
    private TableroDeCumplimientoWeb tableroDeCumplimiento;

    @MockitoBean
    private AccionesDeCumplimientoWeb accionesDeCumplimiento;
}
