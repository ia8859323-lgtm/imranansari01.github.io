/**
 * AudioWorkletProcessor that downsamples browser microphone audio to 16 kHz Int16 LE mono PCM
 * for `gemini-live-1` (`BidiGenerateContent`).
 */
class Pcm16kCaptureProcessor extends AudioWorkletProcessor {
  constructor() {
    super();
    this.ratio = sampleRate / 16000;
    this.remainder = 0;
    this.outBuffer = [];
  }

  process(inputs) {
    const channel = inputs[0]?.[0];
    if (!channel || channel.length === 0) return true;

    let pos = this.remainder;
    while (pos < channel.length) {
      const idx = Math.floor(pos);
      const s = Math.max(-1, Math.min(1, channel[idx]));
      this.outBuffer.push(s < 0 ? s * 0x8000 : s * 0x7fff);
      pos += this.ratio;
    }
    this.remainder = pos - channel.length;

    // Emit ~64ms chunks (1024 samples @ 16 kHz)
    while (this.outBuffer.length >= 1024) {
      const slice = this.outBuffer.splice(0, 1024);
      const int16 = new Int16Array(slice);
      this.port.postMessage(int16.buffer, [int16.buffer]);
    }
    return true;
  }
}

registerProcessor("pcm-16k-capture", Pcm16kCaptureProcessor);
