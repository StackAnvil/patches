/** The Emscripten module that opusscript 0.1.1 builds from libopus 1.4 and its C++ handler. */
declare module "opusscript/build/opusscript_native_wasm.js" {
  export interface OpusScriptHandler {
    readonly _encode: (
      this: OpusScriptHandler,
      input: number,
      samples: number,
      output: number,
      frameSize: number,
    ) => number;
    readonly _decode: (
      this: OpusScriptHandler,
      input: number,
      bytes: number,
      output: number,
    ) => number;
    readonly _encoder_ctl: (this: OpusScriptHandler, request: number, argument: number) => number;
  }

  export interface OpusScriptModule {
    readonly HEAP16: Int16Array;
    readonly HEAP32: Int32Array;
    readonly HEAPU8: Uint8Array;
    readonly _malloc: (bytes: number) => number;
    readonly _free: (pointer: number) => void;
    readonly OpusScriptHandler: {
      new (rate: number, channels: number, application: number): OpusScriptHandler;
      readonly destroy_handler: (handler: OpusScriptHandler) => void;
    };
  }

  const createOpusScript: () => OpusScriptModule;
  export default createOpusScript;
}
