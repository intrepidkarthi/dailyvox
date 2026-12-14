/* The DailyVox mic, live: the app icon's capsule with four notches on the left and two
   on the right (the 42), hung in a cradle on a short stand, all in satin brass.
   window.DVMic = { setState({ lit, turn, day, dim }), anchor(), render() } once ready.
   Renders only when asked; the page's scroll loop decides when. */
import * as THREE from '/vendor/three-0.170.0/three.module.min.js';

const canvas = document.getElementById('jMic');
if (canvas && document.documentElement.classList.contains('mo') && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
  try { boot(); } catch (e) { console.error(e); }
}

function boot(){
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true, powerPreference: 'high-performance' });
  renderer.setClearColor(0x000000, 0);
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.shadowMap.enabled = true; renderer.shadowMap.type = THREE.VSMShadowMap;
  const scene = new THREE.Scene();

  /* a studio of tall strip lights, so the metal reads like a product photograph */
  const pmrem = new THREE.PMREMGenerator(renderer);
  function studio(day){
    const s = new THREE.Scene(); s.background = new THREE.Color(day ? 0x7d828c : 0x0b0b0d);
    const box = (w, h, x, y, z, k) => { const m = new THREE.Mesh(new THREE.PlaneGeometry(w, h), new THREE.MeshBasicMaterial({ color: new THREE.Color(1, 1, 1).multiplyScalar(k), side: THREE.DoubleSide })); m.position.set(x, y, z); m.lookAt(0, 0, 0); s.add(m); };
    box(1.6, 11, -6.5, 1.5, 5.5, 4.2); box(0.9, 11, 7.5, 0.5, -3.5, 5); box(7, 3, 0, 9.5, 1.5, 1.1);
    box(3, 8, 6.5, 0, 6, day ? 1.4 : 0.35); box(16, 16, 0, -9, 0, day ? 0.5 : 0.08);
    return pmrem.fromScene(s, 0.02).texture;
  }
  const envNight = studio(false), envDay = studio(true);
  scene.environment = envNight;

  const brass = new THREE.MeshPhysicalMaterial({ color: 0xD4A14E, metalness: 1, roughness: 0.46, clearcoat: 0.08, clearcoatRoughness: 0.2 });
  const groove = new THREE.MeshStandardMaterial({ color: 0x2A1C08, roughness: 0.7, metalness: 0.3 });
  const R = 32, LEN = 48, pivotY = -LEN * 0.12, TILT = 12;

  const mic = new THREE.Group(), tiltG = new THREE.Group(), head = new THREE.Group();
  tiltG.position.y = pivotY; head.position.y = -pivotY; tiltG.add(head); tiltG.rotation.x = -THREE.MathUtils.degToRad(TILT); mic.add(tiltG);
  const cap = new THREE.Mesh(new THREE.CapsuleGeometry(R, LEN, 24, 96), brass); cap.castShadow = true; head.add(cap);

  /* the notches: left four, right two, as on the icon */
  const KS = (R + LEN / 2) / 56, LEFT = [22, 12, 2, -11].map(v => v * KS), RIGHT = [8, -3].map(v => v * KS);
  const notchMats = [];
  function notch(y, a0, a1){
    const g = new THREE.TorusGeometry(R - 2.6, 2.7, 20, 96, a1 - a0); g.rotateX(Math.PI / 2); g.rotateY(-a0);
    const m = new THREE.MeshBasicMaterial({ color: 0x2A1C08, toneMapped: false }); notchMats.push(m);
    const mesh = new THREE.Mesh(g, m); mesh.position.y = y; head.add(mesh);
  }
  LEFT.forEach(y => notch(y, Math.PI * 0.58, Math.PI * 1.12));
  RIGHT.forEach(y => notch(y, -Math.PI * 0.12, Math.PI * 0.42));
  /* where the voice leaves: just outside the right notches, between the two */
  const out = new THREE.Object3D(); out.position.set(Math.cos(Math.PI * 0.08) * (R + 3), (RIGHT[0] + RIGHT[1]) / 2, Math.sin(Math.PI * 0.08) * (R + 3)); head.add(out);

  /* the cradle: a flat bar bent into a U, screw to screw */
  const FX = R + 4.6, bottomY = -(R + LEN / 2) - 8, rc = 12, P = (x, y) => new THREE.Vector3(x, y, 0);
  const cp = new THREE.CurvePath();
  cp.add(new THREE.LineCurve3(P(-FX, pivotY), P(-FX, bottomY + rc)));
  cp.add(new THREE.QuadraticBezierCurve3(P(-FX, bottomY + rc), P(-FX, bottomY), P(-FX + rc, bottomY)));
  cp.add(new THREE.LineCurve3(P(-FX + rc, bottomY), P(FX - rc, bottomY)));
  cp.add(new THREE.QuadraticBezierCurve3(P(FX - rc, bottomY), P(FX, bottomY), P(FX, bottomY + rc)));
  cp.add(new THREE.LineCurve3(P(FX, bottomY + rc), P(FX, pivotY)));
  const bt = 1.7, bd = 4.4, br = 1.3, bar = new THREE.Shape();
  bar.moveTo(-bt + br, -bd); bar.lineTo(bt - br, -bd); bar.absarc(bt - br, -bd + br, br, -Math.PI / 2, 0); bar.lineTo(bt, bd - br); bar.absarc(bt - br, bd - br, br, 0, Math.PI / 2);
  bar.lineTo(-bt + br, bd); bar.absarc(-bt + br, bd - br, br, Math.PI / 2, Math.PI); bar.lineTo(-bt, -bd + br); bar.absarc(-bt + br, -bd + br, br, Math.PI, Math.PI * 1.5);
  const frame = new THREE.Mesh(new THREE.ExtrudeGeometry(bar, { steps: 200, curveSegments: 10, bevelEnabled: false, extrudePath: cp }), brass); frame.castShadow = true; mic.add(frame);
  [-1, 1].forEach(sx => {
    const boss = new THREE.Mesh(new THREE.CylinderGeometry(5.6, 5.6, 5, 40), brass); boss.rotation.z = Math.PI / 2; boss.position.set(sx * (FX + 1.2), pivotY, 0); mic.add(boss);
    const sc = new THREE.Mesh(new THREE.CylinderGeometry(3.6, 4.2, 2.4, 32), brass); sc.rotation.z = Math.PI / 2; sc.position.set(sx * (FX + 4.6), pivotY, 0); mic.add(sc);
    const hub = new THREE.Mesh(new THREE.CylinderGeometry(4.2, 4.2, 4, 32), brass); hub.rotation.z = Math.PI / 2; hub.position.set(sx * (R - 0.5), 0, 0); tiltG.add(hub);
  });
  const knuckle = new THREE.Mesh(new THREE.SphereGeometry(5.2, 28, 20), brass); knuckle.position.y = bottomY - 5; mic.add(knuckle);
  const neck = new THREE.Mesh(new THREE.CylinderGeometry(3.2, 3.2, 5, 24), brass); neck.position.y = bottomY - 1.6; mic.add(neck);
  const stemTop = bottomY - 9, STEM = 30, by = stemTop - STEM;
  const stem = new THREE.Mesh(new THREE.CylinderGeometry(3.4, 3.6, STEM, 32), brass); stem.position.y = stemTop - STEM / 2; stem.castShadow = true; mic.add(stem);
  const collar = new THREE.Mesh(new THREE.CylinderGeometry(6.4, 6.8, 11, 40), brass); collar.position.y = by + 2; mic.add(collar);
  for (let i = 0; i < 4; i++){ const k = new THREE.Mesh(new THREE.TorusGeometry(6.7, 0.45, 8, 48), groove); k.rotation.x = Math.PI / 2; k.position.y = by - 2 + i * 2.6; mic.add(k); }
  const prof = [[0,0],[39,0],[40.5,1],[41,3],[40,5],[37,6.2],[24,5.2],[12,4.6],[9,6.5],[8,8]].map(p => new THREE.Vector2(p[0], p[1]));
  const base = new THREE.Mesh(new THREE.LatheGeometry(prof, 128), brass); base.position.y = by - 11.5; base.castShadow = base.receiveShadow = true; mic.add(base);
  const floorY = by - 11.5;
  scene.add(mic);

  const shadow = new THREE.Mesh(new THREE.PlaneGeometry(1200, 1200), new THREE.ShadowMaterial({ opacity: 0.55 }));
  shadow.rotation.x = -Math.PI / 2; shadow.position.y = floorY; shadow.receiveShadow = true; scene.add(shadow);
  const key = new THREE.DirectionalLight(0xfff6ea, 0.6); key.position.set(-120, 420, 140); key.castShadow = true;
  key.shadow.mapSize.set(1024, 1024); key.shadow.radius = 20; key.shadow.blurSamples = 16; key.shadow.bias = -0.0006;
  Object.assign(key.shadow.camera, { left: -140, right: 140, top: 140, bottom: -140, near: 10, far: 1000 }); scene.add(key);
  const rim = new THREE.DirectionalLight(0xdce6ff, 0.4); rim.position.set(280, 140, -220); scene.add(rim);

  const top = R + LEN / 2 + 4, objH = top - floorY, midY = (top + floorY) / 2;
  const cam = new THREE.PerspectiveCamera(13, 1, 10, 6000);
  const dist = (objH / 0.86) / 2 / Math.tan(THREE.MathUtils.degToRad(6.5)), el = THREE.MathUtils.degToRad(8);
  cam.position.set(0, midY + Math.sin(el) * dist, Math.cos(el) * dist); cam.lookAt(0, midY, 0);

  const gold = new THREE.Color(0xF2B550), dark = new THREE.Color(0x2A1C08), tmp = new THREE.Color(), v = new THREE.Vector3();
  let st = { lit: 0, turn: 28, day: 0, dim: 0 }, w = 0, h = 0, dirty = true;
  function size(){
    const r = canvas.getBoundingClientRect(); const pr = Math.min(window.devicePixelRatio || 1, 1.75);
    if (r.width !== w || r.height !== h){ w = r.width; h = r.height; renderer.setPixelRatio(pr); renderer.setSize(w, h, false); cam.aspect = w / Math.max(1, h); cam.updateProjectionMatrix(); dirty = true; }
  }
  window.DVMic = {
    setState(s){ for (const k in s){ if (Math.abs((st[k] ?? 0) - s[k]) > 1e-4){ st[k] = s[k]; dirty = true; } } },
    /* the voice's exit point, in CSS pixels relative to the canvas */
    anchor(){ size(); mic.updateMatrixWorld(true); out.getWorldPosition(v); v.project(cam); return { x: (v.x + 1) / 2 * w, y: (1 - v.y) / 2 * h }; },
    render(){
      size(); if (!dirty) return; dirty = false;
      mic.rotation.y = THREE.MathUtils.degToRad(-st.turn);
      notchMats.forEach((m, i) => { const k = Math.max(0, Math.min(1, st.lit - i)); tmp.copy(dark).lerp(gold, k).multiplyScalar(1 + k * (st.day > .5 ? 0.1 : 0.5)); m.color.copy(tmp); });
      scene.environment = st.day > .5 ? envDay : envNight;
      renderer.toneMappingExposure = 1 - st.dim * 0.55;
      shadow.material.opacity = st.day > .5 ? 0.18 : 0.55;
      renderer.render(scene, cam);
    }
  };
  window.DVMic.render();
  document.documentElement.classList.add('mic-on');
  window.dispatchEvent(new Event('dvmic'));
}
