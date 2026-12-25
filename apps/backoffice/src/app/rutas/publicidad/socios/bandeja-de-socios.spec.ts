import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { describe, expect, it, vi } from 'vitest'
import { configurar, elegir, esperar, GW, montar, boton, texto } from '../publicidad.apoyo'
import { BandejaDeSocios } from './bandeja-de-socios'
import { SOCIO } from './socios.apoyo'

const URL = `${GW}/socios/expedientes?limite=50`
const fila = (p: Record<string, unknown> = {}) => ({ socioId: SOCIO, razonSocial: 'Panadería Sintética SRL', estado: 'EN_REVISION', faltantes: 2, creadoEn: '2026-12-01T12:00:00Z', ...p })

/** CU-143 · La bandeja de expedientes contra el doble del gateway (regla 65): datos, vacío, error, filtro y cursor opaco. */
describe('BandejaDeSocios · CU-143', () => {
  it('aceptado · pide de a 50, muestra estado con texto y lo que falta', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montar(BandejaDeSocios)
    http.expectOne(URL).flush({ items: [fila(), fila({ socioId: 's-2', razonSocial: 'Ferretería Ficticia SA', estado: 'APROBADO', faltantes: 0 })], proximoCursor: null })
    await esperar(f)
    expect(texto(f)).toContain('Panadería Sintética SRL')
    expect(texto(f)).toContain('En revisión')
    expect(texto(f)).toContain('Faltan 2 requisitos')
    expect(texto(f)).toContain('Completo')
  })

  it('aceptado · el estado viaja al servidor y reinicia el cursor', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montar(BandejaDeSocios)
    http.expectOne(URL).flush({ items: [fila()], proximoCursor: 'c-1' })
    await esperar(f)
    await elegir(f, 'Estado', 'OBSERVADO')
    http.expectOne(`${URL}&estado=OBSERVADO`).flush({ items: [fila({ estado: 'OBSERVADO', razonSocial: 'Observada SRL' })], proximoCursor: null })
    await esperar(f)
    expect(texto(f)).toContain('Observada SRL')
  })

  it('límite · «Cargar más» manda el cursor opaco tal cual y suma las filas', async () => {
    const http = configurar([])
    const f = await montar(BandejaDeSocios)
    http.expectOne(URL).flush({ items: [fila()], proximoCursor: 'opaco==' })
    await esperar(f)
    boton(f.nativeElement, 'Cargar 50 más')!.click()
    await esperar(f)
    http.expectOne(`${URL}&cursor=opaco==`).flush({ items: [fila({ socioId: 's-2', razonSocial: 'Segunda SRL' })], proximoCursor: null })
    await esperar(f)
    expect(texto(f)).toContain('Segunda SRL')
  })

  it('límite · vacío orienta (dice por qué y qué hacer)', async () => {
    const http = configurar([])
    const f = await montar(BandejaDeSocios)
    http.expectOne(URL).flush({ items: [], proximoCursor: null })
    await esperar(f)
    expect(texto(f)).toContain('Todavía no hay expedientes de socios.')
  })

  it('inválido · un 500 muestra un error accionable con reintento, sin el cuerpo crudo', async () => {
    const http = configurar([])
    const f = await montar(BandejaDeSocios)
    http.expectOne(URL).flush({ codigo: 'X', mensaje: 'NullPointerException en el servidor', trazaId: 't-9' }, { status: 500, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).not.toContain('NullPointerException')
    expect(boton(f.nativeElement, /intentar/i)).toBeDefined()
  })

  it('aceptado · la fila abre la ficha del expediente', async () => {
    const http = configurar([])
    const f = await montar(BandejaDeSocios)
    http.expectOne(URL).flush({ items: [fila()], proximoCursor: null })
    await esperar(f)
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    boton(f.nativeElement, 'Abrir expediente de Panadería Sintética SRL')!.click()
    expect(navegar).toHaveBeenCalledWith(['/publicidad', 'socios', SOCIO])
  })
})
