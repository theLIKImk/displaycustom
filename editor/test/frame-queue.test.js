import test from 'node:test';
import assert from 'node:assert/strict';
import {frameQueue} from '../src/frame-queue.js';

test('drag batches moves, commits the final position and discards cancelled input',()=>{
  const frames=new Map(), applied=[];
  globalThis.requestAnimationFrame=cb=>{frames.set(0,cb);return 0;};
  globalThis.cancelAnimationFrame=id=>frames.delete(id);
  try{
    const queue=frameQueue(value=>applied.push(value));
    queue.push(1);queue.push(2);
    frames.get(0)();
    queue.push(3);queue.flush();
    queue.push(4);queue.cancel();queue.flush();
    assert.equal(frames.size,0);
    assert.deepEqual(applied,[2,3]);
  }finally{
    delete globalThis.requestAnimationFrame;
    delete globalThis.cancelAnimationFrame;
  }
});
