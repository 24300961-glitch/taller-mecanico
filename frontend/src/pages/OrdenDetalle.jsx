import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api, fechaCorta, texto } from '../api.js';
import { useAuth } from '../auth.jsx';
import Layout from '../components/Layout.jsx';
import { Alerta, BotonCargando, Campo, Modal, useAlerta, useToasts } from '../components/ui.jsx';
import { EstadoOrdenBadge, FirmaCanvas, aIso, moneda } from '../components/ordenes.jsx';

const TASA_IVA = 0.16;

function refaccionVacia() {
  return { cantidad: '1', descripcion: '', precioUnitario: '' };
}

export default function OrdenDetalle() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { tienePermiso } = useAuth();
  const P = {
    editar: tienePermiso('ORDENES_EDITAR'),
    evidencia: tienePermiso('ORDENES_EVIDENCIA'),
    asignar: tienePermiso('ORDENES_ASIGNAR'),
    enviar: tienePermiso('ORDENES_ENVIAR_DIAGNOSTICO'),
    dictaminar: tienePermiso('ORDENES_DIAGNOSTICAR'),
    cerrar: tienePermiso('ORDENES_CERRAR'),
    cancelar: tienePermiso('ORDENES_CANCELAR'),
  };
  const general = useAlerta();
  const { push, zona } = useToasts();

  const [orden, setOrden] = useState(null);
  const [cargando, setCargando] = useState(true);

  const [modalOp, setModalOp] = useState(false);
  const [op, setOp] = useState({});
  const [opBusy, setOpBusy] = useState(false);
  const opM = useAlerta();

  const [evTipo, setEvTipo] = useState('INGRESO');
  const [evArchivo, setEvArchivo] = useState(null);
  const [evBusy, setEvBusy] = useState(false);
  const [evError, setEvError] = useState('');

  const [tecnicos, setTecnicos] = useState([]);
  const [asig, setAsig] = useState({ tecnicoId: '', motivo: '' });
  const [asigErrores, setAsigErrores] = useState({});
  const [asigBusy, setAsigBusy] = useState(false);
  const asigM = useAlerta();

  const [dict, setDict] = useState({ dictamen: '', manoObra: '', refacciones: [refaccionVacia()] });
  const [dictErrores, setDictErrores] = useState({});
  const [dictBusy, setDictBusy] = useState(false);
  const dictM = useAlerta();

  const [firmas, setFirmas] = useState({ firmaCliente: '', firmaClienteImagen: '', firmaTaller: '', firmaTallerImagen: '', nombreAdministrador: '' });
  const [firmasErrores, setFirmasErrores] = useState({});
  const [cierreBusy, setCierreBusy] = useState(false);
  const cierreM = useAlerta();

  const [modalCancelar, setModalCancelar] = useState(false);
  const [motivo, setMotivo] = useState('');
  const [errorMotivo, setErrorMotivo] = useState('');
  const [cancelBusy, setCancelBusy] = useState(false);
  const cancelM = useAlerta();

  const cargar = async () => {
    setCargando(true);
    try {
      const data = await api(`/api/ordenes/${id}`);
      setOrden(data);
      setDict({
        dictamen: data.dictamen || '',
        manoObra: data.manoObra == null ? '' : String(data.manoObra),
        refacciones: (data.refacciones && data.refacciones.length > 0)
          ? data.refacciones.map((r) => ({ cantidad: String(r.cantidad), descripcion: r.descripcion, precioUnitario: String(r.precioUnitario) }))
          : [refaccionVacia()],
      });
      setFirmas((f) => ({
        firmaCliente: data.firmaCliente || '',
        firmaClienteImagen: f.firmaClienteImagen,
        firmaTaller: data.firmaTaller || '',
        firmaTallerImagen: f.firmaTallerImagen,
        nombreAdministrador: data.nombreAdministrador || '',
      }));
      setEvTipo(data.estado === 'RECIBIDA' ? 'INGRESO' : 'DIAGNOSTICO');
    } catch (e) {
      general.mostrarError(e);
      setOrden(null);
    } finally {
      setCargando(false);
    }
  };

  useEffect(() => {
    cargar();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  useEffect(() => {
    if (P.asignar) {
      api('/api/ordenes/tecnicos').then(setTecnicos).catch(() => setTecnicos([]));
    }
  }, [P.asignar]);

  const correr = async (accion, exito) => {
    try {
      await accion();
      push(exito, true);
      general.mostrar('success', exito);
      await cargar();
      return true;
    } catch (e) {
      return e;
    }
  };

  const abrirOperativos = () => {
    opM.limpiar();
    setOp({
      kilometraje: orden.kilometraje == null ? '' : String(orden.kilometraje),
      nivelCombustible: orden.nivelCombustible || '',
      sintomas: orden.sintomas || '',
      fechaSalidaEstimada: orden.fechaSalidaEstimada ? orden.fechaSalidaEstimada.slice(0, 16) : '',
      fechaSalidaReal: orden.fechaSalidaReal ? orden.fechaSalidaReal.slice(0, 16) : '',
    });
    setModalOp(true);
  };

  const guardarOperativos = async () => {
    opM.limpiar();
    setOpBusy(true);
    try {
      await api(`/api/ordenes/${id}/operativos`, {
        method: 'PUT',
        body: {
          kilometraje: op.kilometraje === '' ? null : Number(op.kilometraje),
          nivelCombustible: op.nivelCombustible || null,
          sintomas: op.sintomas.trim() || null,
          fechaSalidaEstimada: aIso(op.fechaSalidaEstimada),
          fechaSalidaReal: aIso(op.fechaSalidaReal),
        },
      });
      setModalOp(false);
      push('Datos operativos actualizados.', true);
      await cargar();
    } catch (e) {
      opM.mostrarError(e);
    } finally {
      setOpBusy(false);
    }
  };

  const subirEvidencia = async () => {
    setEvError('');
    if (!evArchivo) { setEvError('Selecciona una imagen JPG, PNG o WebP.'); return; }
    setEvBusy(true);
    try {
      const datos = new FormData();
      datos.append('tipo', evTipo);
      datos.append('archivo', evArchivo);
      await api(`/api/ordenes/${id}/evidencias`, { method: 'POST', body: datos });
      setEvArchivo(null);
      const input = document.getElementById('ordenEvidenciaArchivo');
      if (input) input.value = '';
      push('Evidencia adjuntada correctamente.', true);
      await cargar();
    } catch (e) {
      setEvError(e.message || 'No se pudo subir la evidencia.');
    } finally {
      setEvBusy(false);
    }
  };

  const guardarAsignacion = async () => {
    asigM.limpiar();
    const e = {};
    if (!asig.tecnicoId) e.tecnicoId = 'Selecciona un técnico habilitado.';
    const reasignacion = !!orden.tecnicoId;
    if (reasignacion && asig.motivo.trim().length < 5) e.motivo = 'Indica el motivo de la reasignación (mínimo 5 caracteres).';
    setAsigErrores(e);
    if (Object.keys(e).length > 0) return;
    setAsigBusy(true);
    try {
      await api(`/api/ordenes/${id}/asignaciones`, {
        method: 'POST',
        body: { tecnicoId: Number(asig.tecnicoId), motivo: asig.motivo.trim() || null },
      });
      setAsig({ tecnicoId: '', motivo: '' });
      push(reasignacion ? 'Responsable reasignado.' : 'Responsable asignado.', true);
      await cargar();
    } catch (err) {
      asigM.mostrarError(err);
      if (err.data && err.data.errores) setAsigErrores(err.data.errores);
    } finally {
      setAsigBusy(false);
    }
  };

  const enviarDiagnostico = async () => {
    const r = await correr(() => api(`/api/ordenes/${id}/enviar-diagnostico`, { method: 'POST' }), 'Orden enviada a diagnóstico.');
    if (r && r.message) general.mostrarError(r);
  };

  const guardarDictamen = async () => {
    dictM.limpiar();
    const e = {};
    if (!dict.dictamen.trim()) e.dictamen = 'El dictamen técnico es obligatorio.';
    dict.refacciones.forEach((r, i) => {
      if (r.descripcion.trim() && (!r.cantidad || Number(r.cantidad) < 1)) e[`ref_${i}`] = 'Cantidad mínima 1.';
      if (r.descripcion.trim() && (r.precioUnitario === '' || Number(r.precioUnitario) < 0)) e[`ref_${i}`] = 'Precio unitario inválido.';
      if (!r.descripcion.trim() && (r.cantidad !== '1' || r.precioUnitario !== '')) e[`ref_${i}`] = 'Describe la refacción.';
    });
    setDictErrores(e);
    if (Object.keys(e).length > 0) {
      dictM.mostrar('danger', 'Revisa los renglones de refacciones.');
      return;
    }
    setDictBusy(true);
    try {
      const body = {
        dictamen: dict.dictamen.trim(),
        manoObra: dict.manoObra === '' ? 0 : Number(dict.manoObra),
        refacciones: dict.refacciones
          .filter((r) => r.descripcion.trim())
          .map((r) => ({ cantidad: Number(r.cantidad), descripcion: r.descripcion.trim(), precioUnitario: Number(r.precioUnitario || 0) })),
      };
      await api(`/api/ordenes/${id}/dictamen`, { method: 'POST', body });
      push('Dictamen registrado correctamente.', true);
      await cargar();
    } catch (err) {
      dictM.mostrarError(err);
      if (err.data && err.data.errores) setDictErrores(err.data.errores);
    } finally {
      setDictBusy(false);
    }
  };

  const guardarCierre = async () => {
    cierreM.limpiar();
    const e = {};
    if (!firmas.firmaClienteImagen) e.firmaClienteImagen = 'Captura o carga la firma del cliente.';
    if (!firmas.firmaTallerImagen) e.firmaTallerImagen = 'Captura o carga la firma del taller.';
    setFirmasErrores(e);
    if (Object.keys(e).length > 0) return;
    setCierreBusy(true);
    try {
      await api(`/api/ordenes/${id}/cierre`, {
        method: 'POST',
        body: {
          firmaCliente: firmas.firmaCliente.trim() || null,
          firmaClienteImagen: firmas.firmaClienteImagen,
          firmaTaller: firmas.firmaTaller.trim() || null,
          firmaTallerImagen: firmas.firmaTallerImagen,
          nombreAdministrador: firmas.nombreAdministrador.trim() || null,
        },
      });
      push('Orden cerrada. El PDF quedó en el historial del vehículo.', true);
      await cargar();
    } catch (err) {
      cierreM.mostrarError(err);
      if (err.data && err.data.errores) setFirmasErrores(err.data.errores);
    } finally {
      setCierreBusy(false);
    }
  };

  const confirmarCancelar = async () => {
    cancelM.limpiar();
    if (motivo.trim().length < 5) { setErrorMotivo('El motivo es obligatorio (mínimo 5 caracteres).'); return; }
    setCancelBusy(true);
    try {
      await api(`/api/ordenes/${id}/cancelar`, { method: 'POST', body: { motivo: motivo.trim() } });
      setModalCancelar(false);
      push('Orden cancelada. El folio y su historial se conservan.', true);
      await cargar();
    } catch (err) {
      cancelM.mostrarError(err);
      if (err.data && err.data.errores && err.data.errores.motivo) setErrorMotivo(err.data.errores.motivo);
    } finally {
      setCancelBusy(false);
    }
  };

  if (cargando) {
    return (
      <Layout titulo="Orden de reparación" subtitulo="Cargando…">
        <div className="d-flex justify-content-center py-5"><div className="spinner-border text-primary" role="status" /></div>
      </Layout>
    );
  }

  if (!orden) {
    return (
      <Layout titulo="Orden de reparación" subtitulo="No disponible">
        {general.alerta && <Alerta tipo={general.alerta.tipo} mensaje={general.alerta.mensaje} onCerrar={general.limpiar} />}
        <Link className="btn btn-outline-secondary" to="/ordenes">Volver al listado</Link>
      </Layout>
    );
  }

  const activa = !orden.estadoFinal;
  const v = orden.vehiculoDetalle || {};
  const c = orden.clienteDetalle || {};

  const subtotalVista = dict.refacciones.reduce((s, r) => s + (Number(r.cantidad || 0) * Number(r.precioUnitario || 0)), 0) + Number(dict.manoObra || 0);
  const ivaVista = subtotalVista * TASA_IVA;

  return (
    <Layout titulo={`Orden ${orden.folio}`} subtitulo="Detalle, diagnóstico, cierre y trazabilidad">
      {general.alerta && (
        <Alerta tipo={general.alerta.tipo} mensaje={general.alerta.mensaje} detalles={general.alerta.detalles} onCerrar={general.limpiar} />
      )}

      <div className="d-flex flex-wrap gap-2 mb-3">
        <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => navigate('/ordenes')}>← Listado</button>
        {orden.pdfPath && (
          <a className="btn btn-outline-primary btn-sm" href={`/api/ordenes/${orden.id}/pdf`} target="_blank" rel="noreferrer">
            Ver PDF de cierre
          </a>
        )}
        {P.editar && activa && <button type="button" className="btn btn-outline-primary btn-sm" onClick={abrirOperativos}>Corregir datos operativos</button>}
        {P.enviar && orden.estado === 'RECIBIDA' && (
          <div className="col-auto">
            <button type="button" className="btn btn-accent btn-sm" onClick={enviarDiagnostico}>Enviar a diagnóstico</button>
            {(orden.evidencias || []).filter((ev) => ev.tipo === 'INGRESO').length === 0 && (
              <div className="form-text text-warning mb-0">Requiere al menos una fotografía de ingreso.</div>
            )}
          </div>
        )}
        {P.cancelar && orden.estado === 'RECIBIDA' && (
          <button type="button" className="btn btn-outline-danger btn-sm" onClick={() => { setMotivo(''); setErrorMotivo(''); cancelM.limpiar(); setModalCancelar(true); }}>
            Cancelar orden
          </button>
        )}
      </div>

      <div className="data-card shadow-sm mb-4">
        <div className="card-header d-flex justify-content-between align-items-center">
          <span className="fw-semibold">Resumen de la orden</span>
          <EstadoOrdenBadge estado={orden.estado} />
        </div>
        <div className="p-3 row g-3">
          <div className="col-md-4">
            <div className="small text-muted">Cliente</div>
            <div className="fw-semibold">{texto(c.nombre || orden.cliente)}</div>
            <div className="small text-muted">{texto(c.telefono)} · {texto(c.email)}</div>
          </div>
          <div className="col-md-4">
            <div className="small text-muted">Vehículo</div>
            <div className="fw-semibold">{v.marca} {v.modelo} {v.anio}</div>
            <div className="small text-muted">VIN {texto(v.vin)} · Placas {texto(v.placa)} · {texto(v.color)}</div>
          </div>
          <div className="col-md-4">
            <div className="small text-muted">Taller</div>
            <div className="fw-semibold">{texto(orden.taller)}</div>
            <div className="small text-muted">Asesor: {texto(orden.asesor)}</div>
          </div>
          <div className="col-md-3">
            <div className="small text-muted">Responsable técnico</div>
            <div className="fw-semibold">{texto(orden.tecnico, 'Sin asignar')}</div>
          </div>
          <div className="col-md-3">
            <div className="small text-muted">Entrada</div>
            <div>{fechaCorta(orden.fechaEntrada)}</div>
          </div>
          <div className="col-md-3">
            <div className="small text-muted">Salida estimada / real</div>
            <div>{fechaCorta(orden.fechaSalidaEstimada)} / {fechaCorta(orden.fechaSalidaReal)}</div>
          </div>
          <div className="col-md-3">
            <div className="small text-muted">Kilometraje / Combustible</div>
            <div>{texto(orden.kilometraje)} · {texto(orden.nivelCombustibleEtiqueta)}</div>
          </div>
          <div className="col-12">
            <div className="small text-muted">Síntomas reportados</div>
            <div>{texto(orden.sintomas)}</div>
          </div>
          <div className="col-12">
            <span className={`badge ${orden.recepcionCompleta ? 'text-bg-success' : 'text-bg-warning'}`}>
              {orden.recepcionCompleta ? 'Recepción completa' : 'Recepción incompleta'}
            </span>
          </div>
        </div>
      </div>

      {orden.estado === 'CANCELADA' && (
        <div className="alert alert-danger">
          <div className="fw-semibold">Orden cancelada</div>
          <div>Motivo: {texto(orden.motivoCancelacion)}</div>
          <div className="small">Cancelada por {texto(orden.canceladaPor)} · {fechaCorta(orden.canceladaEn)}</div>
        </div>
      )}

      {P.evidencia && activa && (
        <div className="data-card shadow-sm mb-4">
          <div className="card-header fw-semibold">Adjuntar evidencia</div>
          <div className="p-3">
            <div className="row g-2 align-items-end">
              <div className="col-md-3">
                <label className="form-label" htmlFor="ordenEvidenciaTipo">Tipo de evidencia</label>
                <select id="ordenEvidenciaTipo" className="form-select" value={evTipo} onChange={(e) => setEvTipo(e.target.value)}>
                  <option value="INGRESO" disabled={orden.estado !== 'RECIBIDA'}>Ingreso</option>
                  <option value="DIAGNOSTICO" disabled={orden.estado === 'RECIBIDA'}>Diagnóstico</option>
                </select>
              </div>
              <div className="col-md-6">
                <label className="form-label" htmlFor="ordenEvidenciaArchivo">Imagen (JPG, PNG o WebP, máx. 15 MB)</label>
                <input id="ordenEvidenciaArchivo" type="file" accept="image/*" className="form-control" onChange={(e) => setEvArchivo(e.target.files[0] || null)} />
                {evError && <div className="invalid-feedback d-block">{evError}</div>}
              </div>
              <div className="col-md-3">
                <BotonCargando type="button" className="btn btn-outline-primary w-100" cargando={evBusy} textoCargando="Subiendo..." onClick={subirEvidencia}>
                  Subir evidencia
                </BotonCargando>
              </div>
            </div>
          </div>
        </div>
      )}

      <div className="data-card shadow-sm mb-4">
        <div className="card-header fw-semibold">Evidencia fotográfica</div>
        <div className="p-3 d-flex flex-wrap gap-3">
          {orden.evidencias.length === 0 && <span className="text-muted small">Sin evidencia registrada.</span>}
          {orden.evidencias.map((ev) => (
            <a key={ev.id} href={ev.ruta} target="_blank" rel="noreferrer" className="text-decoration-none" title={ev.nombreOriginal || 'Ver evidencia'}>
              <img src={ev.ruta} alt={ev.nombreOriginal || 'Evidencia'} style={{ width: 120, height: 90, objectFit: 'cover', borderRadius: 6, border: '1px solid #dee2e6' }} />
              <div className="small text-muted text-center">{ev.tipo === 'INGRESO' ? 'Ingreso' : 'Diagnóstico'}</div>
            </a>
          ))}
        </div>
      </div>

      {P.asignar && activa && (
        <div className="data-card shadow-sm mb-4">
          <div className="card-header fw-semibold">{orden.tecnicoId ? 'Reasignar responsable' : 'Asignar responsable'}</div>
          <div className="p-3">
            {asigM.alerta && <Alerta tipo={asigM.alerta.tipo} mensaje={asigM.alerta.mensaje} detalles={asigM.alerta.detalles} onCerrar={asigM.limpiar} />}
            <div className="row g-2">
              <div className="col-md-4">
                <Campo label="Técnico habilitado" required htmlFor="ordenTecnico" error={asigErrores.tecnicoId} className="mb-2" >
                  <select id="ordenTecnico" className={`form-select${asigErrores.tecnicoId ? ' is-invalid' : ''}`} value={asig.tecnicoId} onChange={(e) => setAsig((a) => ({ ...a, tecnicoId: e.target.value }))}>
                    <option value="">Selecciona un técnico</option>
                    {tecnicos.map((t) => <option key={t.id} value={t.id}>{t.nombre}{t.rol ? ` · ${t.rol}` : ''}</option>)}
                  </select>
                </Campo>
              </div>
              <div className="col-md-5">
                <Campo label={orden.tecnicoId ? 'Motivo de la reasignación' : 'Motivo (opcional)'} htmlFor="ordenMotivo" error={asigErrores.motivo} className="mb-2">
                  <input id="ordenMotivo" className={`form-control${asigErrores.motivo ? ' is-invalid' : ''}`} maxLength="500" value={asig.motivo} onChange={(e) => setAsig((a) => ({ ...a, motivo: e.target.value }))} />
                </Campo>
              </div>
              <div className="col-md-3 d-flex align-items-end">
                <BotonCargando type="button" className="btn btn-outline-primary w-100 mb-2" cargando={asigBusy} textoCargando="Guardando..." onClick={guardarAsignacion}>
                  {orden.tecnicoId ? 'Reasignar' : 'Asignar'}
                </BotonCargando>
              </div>
            </div>
          </div>
        </div>
      )}

      <div className="data-card shadow-sm mb-4">
        <div className="card-header fw-semibold">Bitácora de asignaciones</div>
        <div className="table-responsive">
          <table className="table table-sm align-middle mb-0">
            <thead>
              <tr><th>Tipo</th><th>Técnico</th><th>Anterior</th><th>Motivo</th><th>Fecha</th><th>Por</th></tr>
            </thead>
            <tbody>
              {orden.asignaciones.length === 0 && <tr><td colSpan="6" className="empty-state">Sin asignaciones registradas.</td></tr>}
              {orden.asignaciones.map((a) => (
                <tr key={a.id}>
                  <td className="small">{a.tipo === 'REASIGNACION' ? 'Reasignación' : 'Asignación'}</td>
                  <td className="small">{a.tecnico}</td>
                  <td className="small">{texto(a.tecnicoAnterior, '—')}</td>
                  <td className="small">{texto(a.motivo, '—')}</td>
                  <td className="small">{fechaCorta(a.fecha)}</td>
                  <td className="small">{texto(a.por, '—')}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {orden.estado !== 'RECIBIDA' && (
        <div className="data-card shadow-sm mb-4">
          <div className="card-header fw-semibold">Dictamen técnico, refacciones y costos</div>
          <div className="p-3">
            {dictM.alerta && <Alerta tipo={dictM.alerta.tipo} mensaje={dictM.alerta.mensaje} detalles={dictM.alerta.detalles} onCerrar={dictM.limpiar} />}
            {P.dictaminar && activa ? (
              <>
                <Campo label="Dictamen" required htmlFor="ordenDictamen" error={dictErrores.dictamen}>
                  <textarea id="ordenDictamen" rows="4" maxLength="2000" className={`form-control${dictErrores.dictamen ? ' is-invalid' : ''}`} value={dict.dictamen} onChange={(e) => setDict((d) => ({ ...d, dictamen: e.target.value }))} />
                </Campo>
                <label className="form-label">Refacciones</label>
                <div className="table-responsive mb-2">
                  <table className="table table-sm align-middle">
                    <thead>
                      <tr><th style={{ width: '6rem' }}>Cantidad</th><th>Descripción</th><th style={{ width: '9rem' }}>P. unitario</th><th style={{ width: '9rem' }} className="text-end">Importe</th><th /></tr>
                    </thead>
                    <tbody>
                      {dict.refacciones.map((r, i) => (
                        <tr key={i}>
                          <td>
                            <input type="number" min="1" step="1" className="form-control form-control-sm" value={r.cantidad}
                              onChange={(e) => setDict((d) => { const rs = [...d.refacciones]; rs[i] = { ...rs[i], cantidad: e.target.value }; return { ...d, refacciones: rs }; })} />
                          </td>
                          <td>
                            <input className={`form-control form-control-sm${dictErrores[`ref_${i}`] ? ' is-invalid' : ''}`} maxLength="250" value={r.descripcion}
                              onChange={(e) => setDict((d) => { const rs = [...d.refacciones]; rs[i] = { ...rs[i], descripcion: e.target.value }; return { ...d, refacciones: rs }; })} />
                            {dictErrores[`ref_${i}`] && <div className="invalid-feedback d-block">{dictErrores[`ref_${i}`]}</div>}
                          </td>
                          <td>
                            <input type="number" min="0" step="0.01" className="form-control form-control-sm" value={r.precioUnitario}
                              onChange={(e) => setDict((d) => { const rs = [...d.refacciones]; rs[i] = { ...rs[i], precioUnitario: e.target.value }; return { ...d, refacciones: rs }; })} />
                          </td>
                          <td className="text-end small">{moneda(Number(r.cantidad || 0) * Number(r.precioUnitario || 0))}</td>
                          <td>
                            <button type="button" className="btn btn-sm btn-outline-danger" onClick={() => setDict((d) => ({ ...d, refacciones: d.refacciones.length > 1 ? d.refacciones.filter((_, j) => j !== i) : d.refacciones }))}>×</button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <button type="button" className="btn btn-sm btn-outline-secondary mb-3" onClick={() => setDict((d) => ({ ...d, refacciones: [...d.refacciones, refaccionVacia()] }))}>+ Agregar refacción</button>
                <div className="row g-3 align-items-end">
                  <div className="col-md-3">
                    <Campo label="Mano de obra" htmlFor="ordenManoObra" error={dictErrores.manoObra} className="mb-0">
                      <input id="ordenManoObra" type="number" min="0" step="0.01" className="form-control" value={dict.manoObra} onChange={(e) => setDict((d) => ({ ...d, manoObra: e.target.value }))} />
                    </Campo>
                  </div>
                  <div className="col-md-5">
                    <div className="small text-muted">Subtotal {moneda(subtotalVista)} · IVA (16%) {moneda(ivaVista)}</div>
                    <div className="fw-semibold">Total {moneda(subtotalVista + ivaVista)}</div>
                  </div>
                  <div className="col-md-4 text-end">
                    <BotonCargando type="button" className="btn btn-accent" cargando={dictBusy} textoCargando="Guardando..." onClick={guardarDictamen}>
                      {orden.estado === 'DIAGNOSTICADA' ? 'Actualizar dictamen' : 'Registrar dictamen'}
                    </BotonCargando>
                  </div>
                </div>
              </>
            ) : (
              <>
                <div className="small text-muted">Dictamen</div>
                <p>{texto(orden.dictamen)}</p>
                <div className="table-responsive">
                  <table className="table table-sm">
                    <thead><tr><th>Cant.</th><th>Descripción</th><th className="text-end">P. unitario</th><th className="text-end">Importe</th></tr></thead>
                    <tbody>
                      {orden.refacciones.length === 0 && <tr><td colSpan="4" className="empty-state">Sin refacciones registradas.</td></tr>}
                      {orden.refacciones.map((r) => (
                        <tr key={r.id}>
                          <td>{r.cantidad}</td>
                          <td>{r.descripcion}</td>
                          <td className="text-end">{moneda(r.precioUnitario)}</td>
                          <td className="text-end">{moneda(r.importe)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <div className="text-end small">
                  <div>Mano de obra {moneda(orden.manoObra)}</div>
                  <div>Subtotal {moneda(orden.subtotal)}</div>
                  <div>IVA (16%) {moneda(orden.iva)}</div>
                  <div className="fw-semibold fs-6">Total {moneda(orden.total)}</div>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {(orden.estado === 'DIAGNOSTICADA' || orden.estado === 'FINALIZADA') && (
        <div className="data-card shadow-sm mb-4">
          <div className="card-header fw-semibold">Confirmación y firmas</div>
          <div className="p-3">
            {cierreM.alerta && <Alerta tipo={cierreM.alerta.tipo} mensaje={cierreM.alerta.mensaje} detalles={cierreM.alerta.detalles} onCerrar={cierreM.limpiar} />}
            {P.cerrar && orden.estado === 'DIAGNOSTICADA' ? (
              <>
                <p className="small text-muted">
                  Registra la firma del cliente y la del representante del taller (dibújala o carga un escaneo).
                  Al cerrar se sellará la fecha y hora de cada firma y se generará el PDF oficial.
                </p>
                <div className="row g-3">
                  <div className="col-md-6">
                    <Campo label="Nombre del cliente" htmlFor="ordenFirmaCliente" error={firmasErrores.firmaCliente}>
                      <input id="ordenFirmaCliente" className={`form-control${firmasErrores.firmaCliente ? ' is-invalid' : ''}`} maxLength="500" value={firmas.firmaCliente} onChange={(e) => setFirmas((f) => ({ ...f, firmaCliente: e.target.value }))} />
                    </Campo>
                    <label className="form-label">Firma del cliente *</label>
                    <FirmaCanvas valor={firmas.firmaClienteImagen} onChange={(dataUrl) => setFirmas((f) => ({ ...f, firmaClienteImagen: dataUrl }))} />
                    {firmasErrores.firmaClienteImagen && <div className="invalid-feedback d-block">{firmasErrores.firmaClienteImagen}</div>}
                  </div>
                  <div className="col-md-6">
                    <Campo label="Representante del taller" htmlFor="ordenFirmaTaller" error={firmasErrores.firmaTaller}>
                      <input id="ordenFirmaTaller" className={`form-control${firmasErrores.firmaTaller ? ' is-invalid' : ''}`} maxLength="500" value={firmas.firmaTaller} onChange={(e) => setFirmas((f) => ({ ...f, firmaTaller: e.target.value }))} />
                    </Campo>
                    <label className="form-label">Firma del taller *</label>
                    <FirmaCanvas valor={firmas.firmaTallerImagen} onChange={(dataUrl) => setFirmas((f) => ({ ...f, firmaTallerImagen: dataUrl }))} />
                    {firmasErrores.firmaTallerImagen && <div className="invalid-feedback d-block">{firmasErrores.firmaTallerImagen}</div>}
                  </div>
                  <div className="col-md-6">
                    <Campo label="Nombre del administrador del sistema" htmlFor="ordenNombreAdministrador" error={firmasErrores.nombreAdministrador}>
                      <input id="ordenNombreAdministrador" className={`form-control${firmasErrores.nombreAdministrador ? ' is-invalid' : ''}`} maxLength="500" value={firmas.nombreAdministrador} onChange={(e) => setFirmas((f) => ({ ...f, nombreAdministrador: e.target.value }))} />
                    </Campo>
                    <div className="form-text small text-muted">
                      Se imprimirá en el PDF con espacio en blanco para su firma física.
                    </div>
                  </div>
                </div>
                <div className="text-end">
                  <BotonCargando type="button" className="btn btn-accent" cargando={cierreBusy} textoCargando="Cerrando..." onClick={guardarCierre}>
                    Cerrar orden y generar PDF
                  </BotonCargando>
                </div>
              </>
            ) : (
              <div className="row g-3">
                <div className="col-md-6"><div className="small text-muted">Firma del cliente</div><div className="fw-semibold">{texto(orden.firmaCliente)}</div></div>
                <div className="col-md-6"><div className="small text-muted">Firma del taller</div><div className="fw-semibold">{texto(orden.firmaTaller)}</div></div>
                <div className="col-12">
                  <div className="small text-muted">Cierre</div>
                  <div>{fechaCorta(orden.finalizadaEn)}</div>
                  {orden.pdfPath && <a className="btn btn-sm btn-outline-primary mt-2" href={`/api/ordenes/${orden.id}/pdf`} target="_blank" rel="noreferrer">Ver PDF de cierre</a>}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      <div className="data-card shadow-sm mb-4">
        <div className="card-header fw-semibold">Trazabilidad de la orden</div>
        <div className="p-3">
          <ol className="list-group list-group-numbered">
            {orden.bitacora.length === 0 && <li className="list-group-item text-muted small">Sin eventos registrados.</li>}
            {orden.bitacora.map((b) => (
              <li key={b.id} className="list-group-item d-flex justify-content-between align-items-start">
                <div>
                  <div className="fw-semibold small">{b.tipo}</div>
                  <div className="small">{texto(b.detalle)}</div>
                  {(b.estadoAnterior || b.estadoNuevo) && (
                    <div className="small text-muted">{texto(b.estadoAnterior, '—')} → {texto(b.estadoNuevo, '—')}</div>
                  )}
                </div>
                <div className="text-end small text-muted">
                  <div>{fechaCorta(b.fecha)}</div>
                  <div>{texto(b.por, '—')}</div>
                </div>
              </li>
            ))}
          </ol>
        </div>
      </div>

      <Modal
        abierto={modalOp}
        titulo="Corregir datos operativos"
        onCerrar={() => setModalOp(false)}
        onSubmit={guardarOperativos}
        pie={<BotonCargando type="submit" className="btn btn-accent" cargando={opBusy} textoCargando="Guardando...">Guardar</BotonCargando>}
      >
        {opM.alerta && <Alerta tipo={opM.alerta.tipo} mensaje={opM.alerta.mensaje} detalles={opM.alerta.detalles} onCerrar={opM.limpiar} />}
        <div className="row g-3">
          <div className="col-md-6">
            <Campo label="Kilometraje" htmlFor="opKm">
              <input id="opKm" type="number" min="0" step="1" className="form-control" value={op.kilometraje} onChange={(e) => setOp((o) => ({ ...o, kilometraje: e.target.value }))} />
            </Campo>
          </div>
          <div className="col-md-6">
            <Campo label="Nivel de combustible" htmlFor="opNivel">
              <select id="opNivel" className="form-select" value={op.nivelCombustible} onChange={(e) => setOp((o) => ({ ...o, nivelCombustible: e.target.value }))}>
                <option value="">Sin registrar</option>
                <option value="VACIO">Vacío</option>
                <option value="CUARTO">1/4</option>
                <option value="MEDIO">1/2</option>
                <option value="TRES_CUARTOS">3/4</option>
                <option value="LLENO">Lleno</option>
              </select>
            </Campo>
          </div>
          <div className="col-md-6">
            <Campo label="Salida estimada" htmlFor="opSalidaEst">
              <input id="opSalidaEst" type="datetime-local" className="form-control" value={op.fechaSalidaEstimada} onChange={(e) => setOp((o) => ({ ...o, fechaSalidaEstimada: e.target.value }))} />
            </Campo>
          </div>
          <div className="col-md-6">
            <Campo label="Salida real" htmlFor="opSalidaReal">
              <input id="opSalidaReal" type="datetime-local" className="form-control" value={op.fechaSalidaReal} onChange={(e) => setOp((o) => ({ ...o, fechaSalidaReal: e.target.value }))} />
            </Campo>
          </div>
          <div className="col-12">
            <Campo label="Síntomas reportados" htmlFor="opSintomas">
              <textarea id="opSintomas" rows="3" maxLength="1000" className="form-control" value={op.sintomas} onChange={(e) => setOp((o) => ({ ...o, sintomas: e.target.value }))} />
            </Campo>
          </div>
        </div>
      </Modal>

      <Modal
        abierto={modalCancelar}
        titulo="Cancelar orden"
        onCerrar={() => setModalCancelar(false)}
        onSubmit={confirmarCancelar}
        pie={<BotonCargando type="submit" className="btn btn-danger" cargando={cancelBusy} textoCargando="Cancelando...">Cancelar orden</BotonCargando>}
      >
        {cancelM.alerta && <Alerta tipo={cancelM.alerta.tipo} mensaje={cancelM.alerta.mensaje} detalles={cancelM.alerta.detalles} onCerrar={cancelM.limpiar} />}
        <p className="small">
          Se cancelará la orden {orden.folio}. No se elimina ningún registro: se conservan folio, evidencia e historial,
          y el bloqueo diario queda liberado para que el mismo cliente y vehículo puedan reingresar hoy.
        </p>
        <Campo label="Motivo de la cancelación" required htmlFor="ordenMotivoCancelar" error={errorMotivo}>
          <textarea id="ordenMotivoCancelar" rows="3" maxLength="500" className={`form-control${errorMotivo ? ' is-invalid' : ''}`} value={motivo} onChange={(e) => setMotivo(e.target.value)} />
        </Campo>
      </Modal>

      {zona}
    </Layout>
  );
}
