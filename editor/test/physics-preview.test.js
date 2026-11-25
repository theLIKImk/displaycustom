import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {nodeMatrix} from '../src/groups.js';
import {validateModel} from '../src/model.js';
import {PhysicsPreview,stepJoint,testBody,PHYSICS_TEST_DURATION} from '../src/physics-preview.js';

const data = readFileSync(new URL('../../src/main/resources/models/whale_girl.json', import.meta.url), 'utf8');
const whale = validateModel(JSON.parse(data));
const hair = whale.parts.find(part => part.id === 'left_side_hair_2');
const eye = whale.parts.find(part => part.id === 'left_eye_white');
const equalMatrix = (a, b) => a.elements.every((value, index) => Math.abs(value - b.elements[index]) < 1e-9);

test('preview applies the test movement only to marked joint branches and settles after stopping', () => {
  const preview = new PhysicsPreview();
  const clips = [whale.animations.stand];
  const time = .15;
  const rest = nodeMatrix(whale, hair, clips, time);
  let moved = false;
  let matrixFor;
  for (let tick = 0; tick <= PHYSICS_TEST_DURATION * 20; tick++) {
    matrixFor = preview.frame(whale, clips, time, true, tick / 20, 0, testBody);
    moved ||= !equalMatrix(matrixFor(hair), rest);
    assert.ok(equalMatrix(matrixFor(eye), nodeMatrix(whale, eye, clips, time)));
  }
  assert.ok(moved);
  assert.ok(equalMatrix(matrixFor(hair), rest));
});

test('animated pivots drive the effect and resetting the preview keeps scrubbing deterministic', () => {
  const preview = new PhysicsPreview();
  const clips = [whale.animations.run];
  let moved = false;
  for (let tick = 0; tick <= 20; tick++) {
    const time = tick / 20;
    const matrixFor = preview.frame(whale, clips, time, true, time);
    moved ||= !equalMatrix(matrixFor(hair), nodeMatrix(whale, hair, clips, time));
  }
  assert.ok(moved);
  preview.reset();
  const afterSeek = preview.frame(whale, clips, .1, true, .1);
  assert.ok(equalMatrix(afterSeek(hair), nodeMatrix(whale, hair, clips, .1)));
});

test('spring bounds and resets angles when the anchor teleports', () => {
  const settings = {frequency: 6, damping: .2, response: 45, maxAngle: 10};
  let joint = stepJoint(settings, undefined, .05, 0, 0, 1, 0);
  joint = stepJoint(settings, joint, .05, .35, .35, 1, 0);
  assert.ok(Math.abs(joint.x) <= 10 && Math.abs(joint.z) <= 10);
  assert.ok(joint.x > 0 && joint.z < 0);
  joint = stepJoint(settings, joint, .05, 50, 50, 1, 0);
  assert.deepEqual(joint, {anchorX: 50, anchorZ: 50, x: 0, z: 0, vx: 0, vz: 0});
});
