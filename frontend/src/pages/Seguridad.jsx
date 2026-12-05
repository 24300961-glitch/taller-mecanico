import { useState } from 'react';
import Layout from '../components/Layout.jsx';
import { registrarPasskey } from '../webauthn.js';
import { useAuth } from '../auth.jsx';

export default function Seguridad() {
  const [nombre, setNombre] = useState('Windows Hello');
  const [cargando, setCargando] = useState(false);
  const [mensaje, setMensaje] = useState(null);
  const [codigos, setCodigos] = useState([]);
  const { generarCodigosRespaldo } = useAuth();

  const registrar = async (ev) => {
    ev.preventDefault();
    setCargando(true);
    setMensaje(null);
    try {
      await registrarPasskey(nombre);
      setMensaje({ tipo: 'success', texto: 'Windows Hello quedó registrado. Ya puedes usar el PIN de esta laptop para iniciar sesión.' });
    } catch (error) {
      setMensaje({ tipo: 'danger', texto: error.message || 'No se pudo registrar Windows Hello.' });
    } finally {
      setCargando(false);
    }
  };

  const generarRespaldo = async () => {
    setCargando(true); setMensaje(null);
    try { setCodigos(await generarCodigosRespaldo()); setMensaje({ tipo: 'success', texto: 'Guarda los códigos ahora; solo se muestran una vez.' }); }
    catch (error) { setMensaje({ tipo: 'danger', texto: error.message }); }
    finally { setCargando(false); }
  };

  return (
    <Layout titulo="Seguridad" subtitulo="Métodos de inicio de sesión">
      <div className="data-card shadow-sm">
        <div className="p-3 p-md-4 border-bottom">
          <h2 className="h6 fw-bold">Códigos de respaldo</h2>
          <p>Usa estos códigos de un solo uso solo si no puedes verificarte con Windows Hello. Cada código se consume al usarlo.</p>
          <button type="button" className="btn btn-outline-primary" disabled={cargando} onClick={generarRespaldo}>Generar 8 códigos</button>
          {codigos.length > 0 && <pre className="mt-3 p-3 bg-light border rounded user-select-all">{codigos.join('\n')}</pre>}
        </div>
        <div className="card-header">
          <h2 className="h6 fw-bold mb-0">Configurar Windows Hello</h2>
        </div>
        <div className="p-3 p-md-4">
          <p>
            Registra esta laptop para confirmar tu identidad después de ingresar tu contraseña o código de acceso.
            Windows te pedirá el PIN o la biometría; el dato se verifica en tu dispositivo y no se envía al taller.
          </p>
          <p className="small text-muted">Después de registrar Windows Hello, será obligatorio confirmarlo antes de entrar al sistema.</p>
          {mensaje && <div className={`alert alert-${mensaje.tipo}`} role="status">{mensaje.texto}</div>}
          <form onSubmit={registrar} className="row g-3 align-items-end">
            <div className="col-md-7">
              <label htmlFor="nombrePasskey" className="form-label">Nombre para reconocer este dispositivo</label>
              <input id="nombrePasskey" className="form-control" maxLength="100" value={nombre}
                onChange={(ev) => setNombre(ev.target.value)} required />
            </div>
            <div className="col-md-auto">
              <button className="btn btn-accent" type="submit" disabled={cargando}>
                {cargando ? 'Esperando a Windows...' : 'Registrar Windows Hello'}
              </button>
            </div>
          </form>
        </div>
      </div>
    </Layout>
  );
}
