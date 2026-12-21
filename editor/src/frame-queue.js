export function frameQueue(apply) {
  let frame = null, latest;
  function cancel() {
    if (frame !== null) cancelAnimationFrame(frame);
    frame = null;
    latest = undefined;
  }
  function flush() {
    if (frame === null) return;
    const value = latest;
    cancel();
    apply(value);
  }
  return {
    push(value) {
      latest = value;
      if (frame === null) frame = requestAnimationFrame(flush);
    },
    cancel, flush
  };
}
