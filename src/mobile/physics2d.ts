/**
 * Lightweight, zero-dependency 2D Rigid-Body Physics Engine for Jarvis Canvas 2D Games.
 * Bundled offline to `app/src/main/assets/canvas-physics.js` exposing `window.JarvisPhysics`.
 * Supports gravity, dynamic & static circles/boxes, bounce (restitution), friction,
 * impulses, collisions with callbacks, boundary walls, and smooth fixed-timestep updates.
 */
export interface Vec2 {
  x: number;
  y: number;
}

export interface BodyOptions {
  shape?: 'circle' | 'box';
  x?: number;
  y?: number;
  vx?: number;
  vy?: number;
  radius?: number;
  width?: number;
  height?: number;
  mass?: number;
  restitution?: number;
  friction?: number;
  airDrag?: number;
  isStatic?: boolean;
  label?: string;
  color?: string;
  userData?: Record<string, unknown>;
}

export interface CollisionEvent {
  a: PhysicsBody;
  b: PhysicsBody;
  nx: number;
  ny: number;
  depth: number;
}

export class PhysicsBody {
  readonly id: number;
  shape: 'circle' | 'box';
  x: number;
  y: number;
  vx: number;
  vy: number;
  fx = 0;
  fy = 0;
  radius: number;
  width: number;
  height: number;
  mass: number;
  invMass: number;
  restitution: number;
  friction: number;
  airDrag: number;
  isStatic: boolean;
  label: string;
  color: string;
  userData: Record<string, unknown>;

  constructor(id: number, opts: BodyOptions = {}) {
    this.id = id;
    this.shape = opts.shape ?? (opts.width !== undefined || opts.height !== undefined ? 'box' : 'circle');
    this.x = opts.x ?? 0;
    this.y = opts.y ?? 0;
    this.vx = opts.vx ?? 0;
    this.vy = opts.vy ?? 0;
    this.radius = Math.max(2, opts.radius ?? 18);
    this.width = Math.max(4, opts.width ?? this.radius * 2);
    this.height = Math.max(4, opts.height ?? this.radius * 2);
    this.isStatic = !!opts.isStatic;
    this.mass = this.isStatic ? 0 : Math.max(0.05, opts.mass ?? 1);
    this.invMass = this.isStatic ? 0 : 1 / this.mass;
    this.restitution = Math.max(0, Math.min(1, opts.restitution ?? 0.65));
    this.friction = Math.max(0, Math.min(1, opts.friction ?? 0.25));
    this.airDrag = Math.max(0, Math.min(0.2, opts.airDrag ?? 0.002));
    this.label = opts.label ?? '';
    this.color = opts.color ?? '#3b8bff';
    this.userData = opts.userData ?? {};
  }

  applyForce(fx: number, fy: number) {
    if (this.isStatic) return;
    this.fx += fx;
    this.fy += fy;
  }

  applyImpulse(ix: number, iy: number) {
    if (this.isStatic) return;
    this.vx += ix * this.invMass;
    this.vy += iy * this.invMass;
  }

  setVelocity(vx: number, vy: number) {
    if (this.isStatic) return;
    this.vx = vx;
    this.vy = vy;
  }
}

export class PhysicsWorld {
  gravityX: number;
  gravityY: number;
  bodies: PhysicsBody[] = [];
  private nextId = 1;
  private collisionListeners: Array<(ev: CollisionEvent) => void> = [];

  constructor(opts: { gx?: number; gy?: number; gravity?: number } = {}) {
    this.gravityX = opts.gx ?? 0;
    this.gravityY = opts.gy ?? opts.gravity ?? 980;
  }

  addCircle(x: number, y: number, radius: number, opts: BodyOptions = {}): PhysicsBody {
    const body = new PhysicsBody(this.nextId++, { ...opts, shape: 'circle', x, y, radius });
    this.bodies.push(body);
    return body;
  }

  addBox(x: number, y: number, width: number, height: number, opts: BodyOptions = {}): PhysicsBody {
    const body = new PhysicsBody(this.nextId++, { ...opts, shape: 'box', x, y, width, height });
    this.bodies.push(body);
    return body;
  }

  addWalls(width: number, height: number, thickness = 40, restitution = 0.7): PhysicsBody[] {
    const t = Math.max(10, thickness);
    return [
      this.addBox(width / 2, height + t / 2, width + t * 2, t, { isStatic: true, restitution, label: 'floor' }),
      this.addBox(width / 2, -t / 2, width + t * 2, t, { isStatic: true, restitution, label: 'ceiling' }),
      this.addBox(-t / 2, height / 2, t, height + t * 2, { isStatic: true, restitution, label: 'wall-left' }),
      this.addBox(width + t / 2, height / 2, t, height + t * 2, { isStatic: true, restitution, label: 'wall-right' }),
    ];
  }

  remove(body: PhysicsBody) {
    const idx = this.bodies.indexOf(body);
    if (idx >= 0) this.bodies.splice(idx, 1);
  }

  clear() {
    this.bodies.length = 0;
  }

  onCollision(cb: (ev: CollisionEvent) => void) {
    this.collisionListeners.push(cb);
  }

  queryPoint(px: number, py: number): PhysicsBody | null {
    for (let i = this.bodies.length - 1; i >= 0; i--) {
      const b = this.bodies[i];
      if (b.shape === 'circle') {
        const dx = px - b.x;
        const dy = py - b.y;
        if (dx * dx + dy * dy <= b.radius * b.radius) return b;
      } else {
        if (Math.abs(px - b.x) <= b.width / 2 && Math.abs(py - b.y) <= b.height / 2) return b;
      }
    }
    return null;
  }

  step(dtSeconds: number, subSteps = 3) {
    const clamped = Math.min(0.05, Math.max(0.001, dtSeconds));
    const steps = Math.max(1, Math.min(8, subSteps));
    const h = clamped / steps;

    for (let s = 0; s < steps; s++) {
      for (const b of this.bodies) {
        if (b.isStatic) continue;
        const ax = this.gravityX + b.fx * b.invMass;
        const ay = this.gravityY + b.fy * b.invMass;
        b.vx = (b.vx + ax * h) * (1 - b.airDrag);
        b.vy = (b.vy + ay * h) * (1 - b.airDrag);
        b.x += b.vx * h;
        b.y += b.vy * h;
        b.fx = 0;
        b.fy = 0;
      }

      const n = this.bodies.length;
      for (let i = 0; i < n; i++) {
        for (let j = i + 1; j < n; j++) {
          const a = this.bodies[i];
          const b = this.bodies[j];
          if (a.isStatic && b.isStatic) continue;
          const hit = detectCollision(a, b);
          if (hit) {
            resolveCollision(a, b, hit.nx, hit.ny, hit.depth);
            for (const cb of this.collisionListeners) {
              cb({ a, b, nx: hit.nx, ny: hit.ny, depth: hit.depth });
            }
          }
        }
      }
    }
  }

  renderDebug(ctx: CanvasRenderingContext2D) {
    for (const b of this.bodies) {
      ctx.save();
      ctx.fillStyle = b.color;
      if (b.shape === 'circle') {
        ctx.beginPath();
        ctx.arc(b.x, b.y, b.radius, 0, Math.PI * 2);
        ctx.fill();
      } else {
        ctx.fillRect(b.x - b.width / 2, b.y - b.height / 2, b.width, b.height);
      }
      ctx.restore();
    }
  }
}

function detectCollision(a: PhysicsBody, b: PhysicsBody): { nx: number; ny: number; depth: number } | null {
  if (a.shape === 'circle' && b.shape === 'circle') {
    const dx = b.x - a.x;
    const dy = b.y - a.y;
    const distSq = dx * dx + dy * dy;
    const rSum = a.radius + b.radius;
    if (distSq >= rSum * rSum) return null;
    const dist = Math.sqrt(distSq);
    if (dist < 1e-6) return { nx: 0, ny: -1, depth: rSum };
    return { nx: dx / dist, ny: dy / dist, depth: rSum - dist };
  }
  if (a.shape === 'box' && b.shape === 'box') {
    const dx = b.x - a.x;
    const dy = b.y - a.y;
    const ox = (a.width + b.width) / 2 - Math.abs(dx);
    if (ox <= 0) return null;
    const oy = (a.height + b.height) / 2 - Math.abs(dy);
    if (oy <= 0) return null;
    if (ox < oy) return { nx: dx < 0 ? -1 : 1, ny: 0, depth: ox };
    return { nx: 0, ny: dy < 0 ? -1 : 1, depth: oy };
  }
  const circle = a.shape === 'circle' ? a : b;
  const box = a.shape === 'box' ? a : b;
  const halfW = box.width / 2;
  const halfH = box.height / 2;
  const closestX = Math.max(box.x - halfW, Math.min(circle.x, box.x + halfW));
  const closestY = Math.max(box.y - halfH, Math.min(circle.y, box.y + halfH));
  const dx = circle.x - closestX;
  const dy = circle.y - closestY;
  const distSq = dx * dx + dy * dy;
  if (distSq >= circle.radius * circle.radius) return null;
  let nx: number;
  let ny: number;
  let depth: number;
  if (distSq > 1e-8) {
    const dist = Math.sqrt(distSq);
    nx = dx / dist;
    ny = dy / dist;
    depth = circle.radius - dist;
  } else {
    const ox = halfW - Math.abs(circle.x - box.x);
    const oy = halfH - Math.abs(circle.y - box.y);
    if (ox < oy) {
      nx = circle.x < box.x ? -1 : 1;
      ny = 0;
      depth = ox + circle.radius;
    } else {
      nx = 0;
      ny = circle.y < box.y ? -1 : 1;
      depth = oy + circle.radius;
    }
  }
  // Normal must point from a -> b
  if (a === circle) return { nx: -nx, ny: -ny, depth };
  return { nx, ny, depth };
}

function resolveCollision(a: PhysicsBody, b: PhysicsBody, nx: number, ny: number, depth: number) {
  const totalInv = a.invMass + b.invMass;
  if (totalInv <= 0) return;

  // Positional correction
  const percent = 0.85;
  const slop = 0.01;
  const corr = Math.max(depth - slop, 0) / totalInv * percent;
  a.x -= corr * a.invMass * nx;
  a.y -= corr * a.invMass * ny;
  b.x += corr * b.invMass * nx;
  b.y += corr * b.invMass * ny;

  // Relative velocity along normal
  const rvx = b.vx - a.vx;
  const rvy = b.vy - a.vy;
  const velAlongNormal = rvx * nx + rvy * ny;
  if (velAlongNormal > 0) return;

  const e = Math.min(a.restitution, b.restitution);
  const j = (-(1 + e) * velAlongNormal) / totalInv;
  const impX = j * nx;
  const impY = j * ny;
  a.vx -= impX * a.invMass;
  a.vy -= impY * a.invMass;
  b.vx += impX * b.invMass;
  b.vy += impY * b.invMass;

  // Coulomb friction impulse
  const tx = rvx - velAlongNormal * nx;
  const ty = rvy - velAlongNormal * ny;
  const tLen = Math.hypot(tx, ty);
  if (tLen > 1e-6) {
    const tnx = tx / tLen;
    const tny = ty / tLen;
    let jt = -(rvx * tnx + rvy * tny) / totalInv;
    const mu = Math.sqrt(a.friction * b.friction);
    jt = Math.max(-j * mu, Math.min(j * mu, jt));
    a.vx -= jt * tnx * a.invMass;
    a.vy -= jt * tny * a.invMass;
    b.vx += jt * tnx * b.invMass;
    b.vy += jt * tny * b.invMass;
  }
}

export const JarvisPhysics = {
  World: PhysicsWorld,
  Body: PhysicsBody,
  createWorld: (opts?: { gx?: number; gy?: number; gravity?: number }) => new PhysicsWorld(opts),
};
