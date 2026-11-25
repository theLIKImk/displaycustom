import {nodeMatrices} from './groups.js';

const TICK = .05;
const NEUTRAL = {x: 0, z: 0, yaw: 0};
const clamp = (value, max) => Math.max(-max, Math.min(max, value));
const moving = ({x, z, vx, vz}) => x !== 0 || z !== 0 || vx !== 0 || vz !== 0;

// Matches the angular spring in SecondaryMotion.java.
export function stepJoint(settings, previous, seconds, anchorX, anchorZ, cos, sin) {
  const idle = {anchorX, anchorZ, x: 0, z: 0, vx: 0, vz: 0};
  if (!previous || seconds <= 0) return idle;
  const dx = anchorX - previous.anchorX, dz = anchorZ - previous.anchorZ;
  if (dx ** 2 + dz ** 2 > 16) return idle;
  const {frequency, damping, response, maxAngle} = settings;
  let targetX = clamp((cos * dz - sin * dx) / seconds * response, maxAngle);
  let targetZ = clamp(-(cos * dx + sin * dz) / seconds * response, maxAngle);
  if (Math.abs(targetX) < .025) targetX = 0;
  if (Math.abs(targetZ) < .025) targetZ = 0;
  if (!moving(previous) && targetX === 0 && targetZ === 0) return idle;

  let {x, z, vx, vz} = previous;
  const omega = 2 * Math.PI * frequency, stiffness = omega ** 2, drag = 2 * damping * omega;
  const steps = Math.ceil(seconds * 120), dt = seconds / steps;
  for (let step = 0; step < steps; step++) {
    vx += (stiffness * (targetX - x) - drag * vx) * dt;
    vz += (stiffness * (targetZ - z) - drag * vz) * dt;
    x += vx * dt;
    z += vz * dt;
    if (Math.abs(x) >= maxAngle) { x = clamp(x, maxAngle); vx = 0; }
    if (Math.abs(z) >= maxAngle) { z = clamp(z, maxAngle); vz = 0; }
  }
  if (targetX === 0 && Math.abs(x) < .025 && Math.abs(vx) < .1) { x = 0; vx = 0; }
  if (targetZ === 0 && Math.abs(z) < .025 && Math.abs(vz) < .1) { z = 0; vz = 0; }
  return {anchorX, anchorZ, x, z, vx, vz};
}

export const PHYSICS_TEST_DURATION = 3;

export function testBody(seconds) {
  const step = Math.min(1, Math.max(0, (seconds - .2) / .48));
  const turn = Math.min(1, Math.max(0, (seconds - .65) / .42));
  return {x: step * .95, z: step * .4, yaw: turn * Math.PI / 2};
}

export class PhysicsPreview {
  #model;
  #joints = new Map();
  #frame;

  get moving() {
    for (const joint of this.#joints.values()) if (moving(joint)) return true;
    return false;
  }

  reset() {
    this.#model = undefined;
    this.#joints.clear();
    this.#frame = undefined;
  }

  frame(model, clips, time, wrap, clock, speed = 1, bodyAt = () => NEUTRAL) {
    if (this.#model !== model || (clock != null && (clock < this.#frame || clock - this.#frame > .25))) this.reset();
    this.#model = model;
    if (clock != null) {
      if (this.#frame == null) {
        this.#frame = clock;
        this.#sample(model, clips, time, wrap, bodyAt(clock), 0);
      }
      while (clock - this.#frame >= TICK - 1e-7) {
        this.#frame += TICK;
        const sampleTime = Math.max(0, time - (clock - this.#frame) * speed);
        this.#sample(model, clips, sampleTime, wrap, bodyAt(this.#frame), TICK);
      }
    }
    const joints = this.#joints;
    return nodeMatrices(model, clips, time, wrap, node => joints.get(node.id));
  }

  #sample(model, clips, time, wrap, body, seconds) {
    const sin = Math.sin(body.yaw), cos = Math.cos(body.yaw);
    const joints = new Map();
    const matrixFor = nodeMatrices(model, clips, time, wrap, (node, anchor) => {
      const x = body.x + cos * anchor.x - sin * anchor.z;
      const z = body.z + sin * anchor.x + cos * anchor.z;
      const joint = stepJoint(node.physics, this.#joints.get(node.id), seconds, x, z, cos, sin);
      joints.set(node.id, joint);
      return joint;
    });
    for (const group of model.groups ?? []) if (group.physics) matrixFor(group);
    this.#joints = joints;
  }
}
