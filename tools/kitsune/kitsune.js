import * as THREE from "./vendor/three.module.js";

const TAU = Math.PI * 2;
const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
const easeInOut = (v) => (v < 0.5 ? 2 * v * v : 1 - Math.pow(-2 * v + 2, 2) / 2);
const easeOut = (v) => 1 - Math.pow(1 - v, 3);

function leafShape() {
  const s = new THREE.Shape();
  const pts = [
    [0, -1.05], [-0.14, -0.36], [-0.64, -0.5], [-0.44, -0.1], [-0.96, 0],
    [-0.56, 0.28], [-0.76, 0.72], [-0.27, 0.55], [-0.14, 1.0], [0, 0.72],
    [0.14, 1.0], [0.27, 0.55], [0.76, 0.72], [0.56, 0.28], [0.96, 0],
    [0.44, -0.1], [0.64, -0.5], [0.14, -0.36],
  ];
  s.moveTo(pts[0][0], pts[0][1]);
  for (let i = 1; i < pts.length; i += 1) s.lineTo(pts[i][0], pts[i][1]);
  s.closePath();
  return s;
}

function shadowTexture() {
  const c = document.createElement("canvas");
  c.width = c.height = 128;
  const g = c.getContext("2d");
  const grad = g.createRadialGradient(64, 64, 2, 64, 64, 62);
  grad.addColorStop(0, "rgba(69,33,24,0.62)");
  grad.addColorStop(0.5, "rgba(69,33,24,0.26)");
  grad.addColorStop(1, "rgba(69,33,24,0)");
  g.fillStyle = grad;
  g.fillRect(0, 0, 128, 128);
  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

export function mountKitsune() {
  const stage = document.getElementById("mascotB");
  const canvas = document.getElementById("kitsuneCanvas");
  if (!stage || !canvas) return;

  let renderer;
  try {
    renderer = new THREE.WebGLRenderer({
      canvas,
      alpha: true,
      antialias: true,
      powerPreference: "high-performance",
    });
  } catch (error) {
    console.error("WebGL unavailable:", error);
    stage.classList.add("is-fallback");
    return;
  }

  renderer.setClearColor(0x000000, 0);
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.08;

  const scene = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(27, 1, 0.1, 30);
  // Frame the character so the soles sit on the bottom edge of the canvas
  // (the composer's top line), with only a small margin for the jump and ears.
  camera.position.set(0, 0.43, 8.3);
  camera.lookAt(0.05, 0.43, 0);

  // ---------- lights ----------
  scene.add(new THREE.HemisphereLight(0xfff3df, 0x7b3d2e, 1.15));

  const key = new THREE.DirectionalLight(0xfff0dc, 2.6);
  key.position.set(-2.8, 4.2, 5.6);
  scene.add(key);

  const rim = new THREE.DirectionalLight(0x62c9e6, 2.3);
  rim.position.set(3.8, 2.0, -3.6);
  scene.add(rim);

  const fill = new THREE.PointLight(0xffae64, 7, 12, 2);
  fill.position.set(2.4, -1.2, 3.2);
  scene.add(fill);

  // ---------- materials ----------
  const mat = (color, roughness = 0.62, metalness = 0, emissive = 0x000000, emissiveIntensity = 0) =>
    new THREE.MeshStandardMaterial({ color, roughness, metalness, emissive, emissiveIntensity });

  const M = {
    fur: mat(0xe9633a, 0.58),
    furDark: mat(0xb73e2a, 0.62),
    cream: mat(0xffefd0, 0.72),
    innerEar: mat(0xf5a58e, 0.62),
    teal: mat(0x2f829b, 0.5),
    tealDark: mat(0x1b566b, 0.55),
    coral: mat(0xd84736, 0.5),
    boot: mat(0xa4372c, 0.55),
    gold: mat(0xf4b54f, 0.28, 0.25, 0x7a4300, 0.45),
    eye: mat(0x241511, 0.15),
    white: mat(0xffffff, 0.22, 0, 0xffffff, 0.35),
    nose: mat(0x3a241e, 0.35),
    pink: new THREE.MeshStandardMaterial({
      color: 0xff8d7c, roughness: 0.8, transparent: true, opacity: 0.55, depthWrite: false,
    }),
  };

  function orb(radius, material, pos = [0, 0, 0], scale = [1, 1, 1]) {
    const mesh = new THREE.Mesh(new THREE.SphereGeometry(radius, 28, 20), material);
    mesh.position.set(...pos);
    mesh.scale.set(...scale);
    return mesh;
  }

  // ---------- soft shadow on the "floor" ----------
  const shadowMat = new THREE.SpriteMaterial({
    map: shadowTexture(), transparent: true, depthWrite: false, opacity: 0.5,
  });
  const shadow = new THREE.Sprite(shadowMat);
  shadow.scale.set(2.3, 0.52, 1);
  shadow.position.set(-0.28, -1.5, -0.3);
  scene.add(shadow);

  // ---------- aura ring ----------
  const aura = new THREE.Group();
  aura.position.set(-0.28, -1.49, 0);
  aura.rotation.x = 1.45;
  scene.add(aura);

  const ringMat = new THREE.MeshBasicMaterial({ color: 0xffb25e, transparent: true, opacity: 0.72, depthWrite: false });
  const ring = new THREE.Mesh(new THREE.TorusGeometry(0.86, 0.022, 8, 72), ringMat);
  aura.add(ring);

  const ringInnerMat = new THREE.MeshBasicMaterial({ color: 0x63c6df, transparent: true, opacity: 0.38, depthWrite: false });
  const ringInner = new THREE.Mesh(new THREE.TorusGeometry(0.7, 0.016, 8, 64), ringInnerMat);
  aura.add(ringInner);

  const auraSpin = new THREE.Group();
  aura.add(auraSpin);
  const beadGoldMat = new THREE.MeshBasicMaterial({ color: 0xffcf8f, depthWrite: false });
  const beadCoralMat = new THREE.MeshBasicMaterial({ color: 0xff7e6b, depthWrite: false });
  for (let i = 0; i < 2; i += 1) {
    const bead = new THREE.Mesh(new THREE.SphereGeometry(0.055, 12, 10), i === 0 ? beadGoldMat : beadCoralMat);
    bead.position.set(i === 0 ? 0.86 : -0.86, 0, 0.02);
    auraSpin.add(bead);
  }

  const shockMat = new THREE.MeshBasicMaterial({
    color: 0xffc46f, transparent: true, opacity: 0, depthWrite: false, blending: THREE.AdditiveBlending,
  });
  const shock = new THREE.Mesh(new THREE.TorusGeometry(0.82, 0.026, 8, 72), shockMat);
  shock.position.copy(aura.position);
  shock.rotation.x = 1.45;
  scene.add(shock);

  // ---------- character ----------
  const root = new THREE.Group();
  root.position.set(-0.32, -0.06, 0);
  scene.add(root);

  // Body (floating, teal little robe).
  const body = new THREE.Group();
  body.position.set(0, -0.82, 0);
  root.add(body);

  body.add(orb(0.55, M.teal, [0, 0, 0], [0.92, 0.9, 0.78]));
  body.add(orb(0.3, M.cream, [0, -0.04, 0.34], [0.95, 1.0, 0.42]));

  const collar = new THREE.Mesh(new THREE.TorusGeometry(0.34, 0.07, 12, 40), M.coral);
  collar.position.set(0, 0.35, 0);
  collar.rotation.x = Math.PI / 2;
  collar.scale.set(1, 1, 0.82);
  body.add(collar);

  const sash = new THREE.Mesh(new THREE.TorusGeometry(0.5, 0.055, 12, 44), M.coral);
  sash.position.set(0, -0.13, 0);
  sash.rotation.x = Math.PI / 2;
  sash.scale.set(1, 1, 0.82);
  body.add(sash);

  const bell = orb(0.08, M.gold, [0, -0.13, 0.46], [1, 1, 0.85]);
  body.add(bell);
  const tassel = new THREE.Mesh(new THREE.CylinderGeometry(0.025, 0.04, 0.2, 10), M.gold);
  tassel.position.set(0, -0.3, 0.45);
  body.add(tassel);

  function makeArm(sign) {
    const arm = new THREE.Group();
    arm.position.set(sign * 0.44, 0.1, 0.1);
    const limb = new THREE.Mesh(new THREE.CapsuleGeometry(0.11, 0.26, 6, 14), M.fur);
    limb.position.y = -0.18;
    arm.add(limb);
    arm.add(orb(0.125, M.cream, [0, -0.4, 0]));
    body.add(arm);
    return arm;
  }
  const armL = makeArm(-1);
  const armR = makeArm(1);

  const footL = orb(0.21, M.boot, [-0.23, -0.49, 0.14], [1, 0.62, 1.3]);
  const footR = orb(0.21, M.boot, [0.23, -0.49, 0.14], [1, 0.62, 1.3]);
  body.add(footL, footR);

  // Fluffy tail curling up on the right. Many overlapping spheres along a
  // curve keep the silhouette smooth, with a cream tip.
  const tail = new THREE.Group();
  tail.position.set(0.25, -0.92, -0.2);
  root.add(tail);
  const tailCurve = new THREE.CatmullRomCurve3([
    new THREE.Vector3(0.1, 0.0, -0.12),
    new THREE.Vector3(0.55, 0.02, -0.14),
    new THREE.Vector3(0.96, 0.32, -0.1),
    new THREE.Vector3(1.2, 0.72, -0.05),
    new THREE.Vector3(1.16, 1.08, 0.0),
    new THREE.Vector3(1.0, 1.24, 0.02),
  ]);
  const TAIL_STEPS = 20;
  for (let i = 0; i < TAIL_STEPS; i += 1) {
    const k = i / (TAIL_STEPS - 1);
    const p = tailCurve.getPoint(k);
    const r = 0.16 + 0.29 * Math.pow(Math.sin(Math.PI * k), 0.68);
    tail.add(orb(r, k > 0.72 ? M.cream : M.fur, [p.x, p.y, p.z]));
  }

  // Head.
  const head = new THREE.Group();
  head.position.set(0, 0.38, 0.05);
  root.add(head);

  head.add(orb(0.8, M.fur, [0, 0, 0], [1.12, 0.97, 0.97]));
  head.add(orb(0.3, M.cream, [-0.27, -0.16, 0.64], [1, 0.88, 0.4]));
  head.add(orb(0.3, M.cream, [0.27, -0.16, 0.64], [1, 0.88, 0.4]));
  head.add(orb(0.22, M.cream, [0, -0.27, 0.78], [1.2, 0.8, 0.55]));

  // Eyes with catchlights.
  function makeEye(sign) {
    const eye = new THREE.Group();
    eye.position.set(sign * 0.31, -0.01, 0.755);
    eye.add(orb(0.13, M.eye, [0, 0, 0], [0.9, 1.15, 0.55]));
    eye.add(orb(0.04, M.white, [-0.035, 0.045, 0.065]));
    eye.add(orb(0.018, M.white, [0.045, 0.075, 0.06]));
    head.add(eye);
    return eye;
  }
  const eyeL = makeEye(-1);
  const eyeR = makeEye(1);

  // Blush and nose.
  for (const sign of [-1, 1]) {
    const blush = new THREE.Mesh(new THREE.CircleGeometry(0.085, 24), M.pink);
    blush.position.set(sign * 0.5, -0.19, 0.655);
    blush.rotation.y = sign * 0.45;
    head.add(blush);
  }
  head.add(orb(0.055, M.nose, [0, -0.18, 0.915], [1.25, 0.8, 0.8]));

  // Little "w" mouth from two rounded arcs.
  for (const sign of [-1, 1]) {
    const mouth = new THREE.Mesh(new THREE.TorusGeometry(0.048, 0.011, 6, 12, Math.PI), M.nose);
    mouth.position.set(sign * 0.048, -0.265, 0.9);
    mouth.rotation.z = Math.PI;
    head.add(mouth);
  }

  // Gold forehead mark.
  const mark = new THREE.Mesh(new THREE.OctahedronGeometry(0.075, 0), M.gold);
  mark.position.set(0, 0.34, 0.72);
  mark.scale.set(0.72, 1.25, 0.35);
  mark.rotation.z = Math.PI / 4;
  head.add(mark);

  // Ears (with inner ear, dark tip and one gold earring).
  const ears = [];
  for (const sign of [-1, 1]) {
    const ear = new THREE.Group();
    const baseZ = -sign * 0.22;
    ear.position.set(sign * 0.52, 0.56, -0.02);
    ear.rotation.z = baseZ;

    const outer = new THREE.Mesh(new THREE.ConeGeometry(0.33, 0.92, 28), M.fur);
    outer.position.y = 0.38;
    outer.scale.z = 0.55;
    ear.add(outer);

    const inner = new THREE.Mesh(new THREE.ConeGeometry(0.17, 0.56, 24), M.innerEar);
    inner.position.set(0, 0.35, 0.075);
    inner.scale.z = 0.4;
    ear.add(inner);

    const tip = new THREE.Mesh(new THREE.ConeGeometry(0.115, 0.3, 24), M.furDark);
    tip.position.set(0, 0.7, 0);
    tip.scale.z = 0.55;
    ear.add(tip);

    if (sign === 1) {
      const hoop = new THREE.Mesh(new THREE.TorusGeometry(0.07, 0.02, 8, 22), M.gold);
      hoop.position.set(0.25, 0.0, 0.09);
      hoop.rotation.y = 0.25;
      ear.add(hoop);
    }

    head.add(ear);
    ears.push({ ear, baseZ, sign });
  }

  // ---------- orbiting maple leaves ----------
  const leafGeo = new THREE.ExtrudeGeometry(leafShape(), {
    depth: 0.07, bevelEnabled: true, bevelThickness: 0.015, bevelSize: 0.015, bevelSegments: 2, steps: 1,
  });
  leafGeo.center();

  const leafRedMat = new THREE.MeshStandardMaterial({
    color: 0xd83a2e, emissive: 0x8a170f, emissiveIntensity: 0.55, roughness: 0.45, side: THREE.DoubleSide,
  });
  const leafGoldMat = new THREE.MeshStandardMaterial({
    color: 0xf2b24c, emissive: 0x8e4a04, emissiveIntensity: 0.6, roughness: 0.4, side: THREE.DoubleSide,
  });

  const leafOrbit = new THREE.Group();
  leafOrbit.position.set(-0.32, 0.0, 0.05);
  scene.add(leafOrbit);

  const leafA = new THREE.Mesh(leafGeo, leafRedMat);
  const leafB = new THREE.Mesh(leafGeo, leafGoldMat);
  const leafC = new THREE.Mesh(leafGeo, leafGoldMat);
  leafOrbit.add(leafA, leafB, leafC);

  // ---------- animation ----------
  const LOOP = 5.2;
  const started = performance.now();
  let vw = 1;
  let vh = 1;

  function resize() {
    const w = Math.max(1, canvas.clientWidth);
    const h = Math.max(1, canvas.clientHeight);
    if (w === vw && h === vh) return;
    vw = w;
    vh = h;
    renderer.setPixelRatio(Math.min(3, Math.max(window.devicePixelRatio || 1, 2.5)));
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
  }

  function frame(now) {
    resize();
    const t = ((now - started) / 1000) % LOOP;

    // One clear skill move per loop: crouch, spin-jump, land.
    const castStart = 1.15;
    const castEnd = 1.98;
    const cp = (t - castStart) / (castEnd - castStart);
    const inCast = cp >= 0 && cp <= 1;
    let crouch = 0;
    let jump = 0;
    let spin = 0;
    let castPower = 0;
    let squashY = 1;
    let squashX = 1;

    if (inCast) {
      if (cp < 0.28) {
        const k = easeOut(cp / 0.28);
        crouch = 0.11 * k;
        squashY = 1 - 0.075 * k;
        squashX = 1 + 0.04 * k;
        castPower = 0.35 * k;
      } else if (cp < 0.8) {
        const k = (cp - 0.28) / 0.52;
        jump = Math.sin(Math.PI * k);
        spin = easeInOut(k) * TAU;
        squashY = 1 + 0.08 * jump;
        squashX = 1 - 0.035 * jump;
        castPower = 0.35 + 0.65 * Math.sin(Math.PI * k);
      } else {
        const k = (cp - 0.8) / 0.2;
        const land = Math.sin(Math.PI * k);
        crouch = 0.07 * land;
        squashY = 1 - 0.055 * land;
        squashX = 1 + 0.035 * land;
        castPower = 0.45 * (1 - k);
      }
    }

    const float = 0.065 * Math.sin(t * 2.5);
    root.position.y = -0.06 + float - crouch + jump * 0.32;
    root.position.x = -0.32 + 0.025 * Math.sin(t * 0.8);
    root.rotation.y = spin + 0.1 * Math.sin(t * 0.9);
    root.rotation.z = 0.026 * Math.sin(t * 1.7);
    root.scale.set(squashX, squashY, squashX);

    // Head follows the body with a small delay, like a real rig.
    head.rotation.z = 0.06 * Math.sin(t * 1.5 + 0.4) + 0.028 * Math.sin(t * 3.1);
    head.rotation.x = 0.025 * Math.sin(t * 1.1) - 0.035 * jump;
    head.position.y = 0.38 + 0.012 * Math.sin(t * 2.5 + 0.7);
    body.rotation.z = -0.022 * Math.sin(t * 1.5);
    body.position.y = -0.82 - 0.015 * Math.sin(t * 2.5);

    // Tail wag, stronger during the cast.
    tail.rotation.z = 0.17 * Math.sin(t * 2.3) + 0.06 * Math.sin(t * 5.1) * castPower;
    tail.rotation.y = 0.24 * Math.sin(t * 1.8 + 0.4);
    tail.rotation.x = 0.05 * Math.sin(t * 2.0);

    // Ear twitches at two offset moments.
    for (const { ear, baseZ, sign } of ears) {
      const phase = sign === -1 ? 0.7 : 1.55;
      const twitch = Math.pow(Math.max(0, Math.sin(t * 2.15 + phase)), 10);
      ear.rotation.z = baseZ + 0.045 * Math.sin(t * 1.6 + phase) + sign * 0.11 * twitch;
      ear.rotation.x = -0.05 * twitch + 0.02 * Math.sin(t * 1.3 + phase);
    }

    // Slow blink every 3.4 s, plus a happy squint around the jump.
    const blinkPhase = (t + 0.25) % 3.4;
    const blink = blinkPhase < 0.16 ? Math.sin((blinkPhase / 0.16) * Math.PI) : 0;
    const eyeScaleY = 1 - 0.9 * blink;
    eyeL.scale.y = eyeScaleY;
    eyeR.scale.y = eyeScaleY;

    // Right paw waves hello; both paws lift for the cast.
    armR.rotation.z = 2.0 + 0.3 * Math.sin(t * 5.2) + 0.6 * castPower;
    armR.rotation.x = 0.12 * Math.sin(t * 5.2 + 0.5);
    armL.rotation.z = -0.55 - 0.16 * Math.sin(t * 4.7 + 1.0) - 1.35 * castPower;
    armL.rotation.x = -0.08 * Math.sin(t * 4.7);

    footL.rotation.x = 0.08 * Math.sin(t * 2.5);
    footR.rotation.x = -0.08 * Math.sin(t * 2.5 + 0.4);

    // Shadow and aura react to the jump and the skill.
    shadow.scale.set(2.3 - jump * 0.32, 0.52 - jump * 0.07, 1);
    shadowMat.opacity = 0.48 - jump * 0.18;

    aura.position.y = -1.49 + 0.02 * Math.sin(t * 2.5);
    auraSpin.rotation.z = -t * 1.2;
    ring.scale.setScalar(1 + 0.035 * Math.sin(t * 3.1) + 0.14 * castPower);
    ringMat.opacity = 0.5 + 0.27 * castPower;
    ringInner.scale.setScalar(1 + 0.05 * Math.sin(t * 2.6 + 1.2) + 0.08 * castPower);
    ringInnerMat.opacity = 0.26 + 0.2 * castPower;

    if (inCast) {
      shockMat.opacity = (1 - easeInOut(cp)) * 0.55;
      shock.scale.setScalar(0.9 + easeOut(cp) * 0.85);
      shock.position.y = -1.49 - 0.02 * cp;
    } else {
      shockMat.opacity = 0;
    }

    // Leaves orbit, grow and spin faster as the skill fires.
    const orbitSpeed = t * 1.15 + castPower * 0.9;
    const orbitRadius = 1.42 + 0.34 * castPower + 0.08 * Math.sin(t * 1.4);
    const leafScale = 0.36 + 0.07 * castPower;

    const placeLeaf = (mesh, angle, yPhase, depthPhase, scaleMul) => {
      mesh.position.set(
        Math.cos(angle) * orbitRadius,
        0.22 + Math.sin(angle * 2 + yPhase) * 0.55,
        0.25 + Math.sin(angle + depthPhase) * 0.5,
      );
      mesh.rotation.set(
        0.22 * Math.sin(t * 1.6 + angle),
        t * 1.7 + angle,
        0.42 * Math.sin(t * 1.3 + angle * 2),
      );
      mesh.scale.setScalar(leafScale * scaleMul);
    };

    placeLeaf(leafA, orbitSpeed, 0, 0, 1);
    placeLeaf(leafB, orbitSpeed + Math.PI, 1.1, 0.8, 0.86);
    placeLeaf(leafC, orbitSpeed + 2.1, 2.2, 1.9, 0.46);

    renderer.render(scene, camera);
    requestAnimationFrame(frame);
  }

  requestAnimationFrame(frame);
}
