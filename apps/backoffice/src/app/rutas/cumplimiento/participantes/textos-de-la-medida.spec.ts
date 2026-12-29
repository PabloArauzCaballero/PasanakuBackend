import type { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { axe } from 'vitest-axe';
import { Sesion } from '../../../nucleo/sesion';
import { estabilizar, pulsar, texto } from '../../sistemas/compartido/pruebas.apoyo';
import { configurarPruebas, GW, EXP, dialogo, escribir, medida } from './acciones.pruebas';
import { TextosDeLaMedida } from './textos-de-la-medida';

const URL = `${GW}/identidad/medidas-cuenta/${EXP}`;
const HECHOS = 'El 3 de noviembre hubo ingresos desde un equipo que no habías usado antes.';
const hechos = (revision?: string) => ({
  tipo: 'HECHOS',
  texto: HECHOS,
  revision,
  escritoEn: '2026-11-02T10:00:00Z',
});

describe('CU-134 · textos para la persona y aviso de la medida', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    http = configurarPruebas();
  });
  afterEach(() => http.verify());

  async function abrir(permisos: string[], textos: unknown[]) {
    TestBed.inject(Sesion).abrir('t', permisos, 'r');
    const f = TestBed.createComponent(TextosDeLaMedida);
    f.componentRef.setInput('medida', medida('NOTIFICACION_PENDIENTE'));
    const el = await estabilizar(f);
    pulsar(el, 'Textos y aviso');
    TestBed.tick();
    http.expectOne(URL).flush({ ...medida('NOTIFICACION_PENDIENTE'), textosParaLaPersona: textos });
    await estabilizar(f);
    return { f, el };
  }
  const botones = (el: HTMLElement) => Array.from(el.querySelectorAll('ap-boton')).map(texto);

  it('sin texto: quien propone escribe los hechos; el estado vacío lo dice', async () => {
    const { f, el } = await abrir(['PARTICIPANTES_MEDIDA_PROPONER'], []);
    expect(texto(el)).toContain('sin texto revisado no se le puede avisar');
    expect(botones(el)).toEqual(['Escribir hechos']);
    expect(await axe(el)).toHaveNoViolations();
    pulsar(el, 'Escribir hechos');
    await estabilizar(f);
    const d = dialogo(el);
    d.querySelector<HTMLInputElement>('input[type="radio"][value="NINGUNA"]')!.click();
    await estabilizar(f);
    escribir(d, 'Hechos para la persona', HECHOS);
    await estabilizar(f);
    pulsar(d, 'Escribir hechos');
    const req = http.expectOne(`${URL}/hechos`);
    expect(req.request.body).toEqual({ relacionConCumplimiento: 'NINGUNA', texto: HECHOS });
    req.flush(medida('NOTIFICACION_PENDIENTE'));
    TestBed.tick();
    http.expectOne(URL).flush(medida('NOTIFICACION_PENDIENTE'));
  });

  it('pendiente: quien decide lo devuelve, y para devolverlo dice qué corregir', async () => {
    const { f, el } = await abrir(['PARTICIPANTES_MEDIDA_DECIDIR'], [hechos()]);
    expect(botones(el)).toEqual(['Aprobar texto', 'Devolver texto']);
    pulsar(el, 'Devolver texto');
    await estabilizar(f);
    const d = dialogo(el);
    pulsar(d, 'Devolver texto');
    await estabilizar(f);
    expect(texto(d)).toContain('Escribí qué hay que corregir');
    escribir(d, 'Qué hay que corregir', 'Falta la fecha.');
    await estabilizar(f);
    pulsar(d, 'Devolver texto');
    const req = http.expectOne(`${URL}/hechos/revision`);
    expect(req.request.body).toEqual({ aprobado: false, observacion: 'Falta la fecha.' });
    req.flush(medida('NOTIFICACION_PENDIENTE'));
    TestBed.tick();
    http.expectOne(URL).flush(medida('NOTIFICACION_PENDIENTE'));
  });

  it('aprobado: registra el aviso entregado; un rechazo del servidor queda en el diálogo', async () => {
    const { f, el } = await abrir(['PARTICIPANTES_MEDIDA_PROPONER'], [hechos('APROBADO')]);
    expect(botones(el)).toEqual(['Escribir hechos', 'Registrar aviso entregado']);
    pulsar(el, 'Registrar aviso entregado');
    await estabilizar(f);
    const d = dialogo(el);
    pulsar(d, 'Registrar aviso entregado');
    const req = http.expectOne(`${URL}/notificacion`);
    expect(req.request.body).toEqual({ entregadaEn: expect.any(String) });
    expect(req.request.headers.has('Idempotency-Key')).toBe(true);
    req.flush(
      { codigo: 'AP-CU134-13', mensaje: 'x' },
      { status: 422, statusText: 'Unprocessable' },
    );
    await estabilizar(f);
    expect(texto(dialogo(el))).toContain('Un aviso anterior al último texto no cuenta');
  });

  it('sin permisos no ofrece ningún paso', async () => {
    const { el } = await abrir(['PARTICIPANTES_LEER'], [hechos()]);
    expect(botones(el)).toEqual([]);
  });
});
