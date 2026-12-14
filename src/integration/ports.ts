import { createSocket } from "node:dgram";
import { createServer } from "node:net";
import { Effect } from "effect";
import { labError } from "../lab/effect-runtime.ts";
import { tryClaimLease, type Lease } from "../lab/lease.ts";

// Ask the kernel for a free loopback port, then close it before launching the service.
const ephemeralTcpPort = Effect.scoped(
  Effect.gen(function* () {
    const server = yield* Effect.acquireRelease(
      Effect.sync(() => createServer()),
      (opened) =>
        Effect.callback<undefined>((resume) => {
          opened.close(() => {
            resume(Effect.undefined);
          });
        }),
    );
    yield* Effect.callback<undefined, ReturnType<typeof labError>>((resume) => {
      const error = (cause: Error) => {
        resume(Effect.fail(labError("reserve TCP port", cause)));
      };
      server.once("error", error);
      server.listen(0, "127.0.0.1", () => {
        resume(Effect.undefined);
      });
      return Effect.sync(() => {
        server.off("error", error);
      });
    });
    const address = server.address();
    if (!address || typeof address === "string")
      return yield* labError("reserve TCP port", new Error("Could not reserve a TCP port."));
    return address.port;
  }),
);

const ephemeralUdpPort = Effect.scoped(
  Effect.gen(function* () {
    const socket = yield* Effect.acquireRelease(
      Effect.sync(() => createSocket("udp4")),
      (opened) =>
        Effect.callback<undefined>((resume) => {
          try {
            opened.close(() => {
              resume(Effect.undefined);
            });
          } catch {
            resume(Effect.undefined);
          }
        }),
    );
    yield* Effect.callback<undefined, ReturnType<typeof labError>>((resume) => {
      const error = (cause: Error) => {
        resume(Effect.fail(labError("reserve UDP port", cause)));
      };
      socket.once("error", error);
      socket.bind(0, "127.0.0.1", () => {
        resume(Effect.undefined);
      });
      return Effect.sync(() => {
        socket.off("error", error);
      });
    });
    return socket.address().port;
  }),
);

export type PortProtocol = "tcp" | "udp";

/** Reports whether nothing on this host has bound `port`. */
const bindable = (protocol: PortProtocol, port: number) =>
  Effect.callback<boolean>((resume) => {
    const done = (free: boolean) => {
      resume(Effect.succeed(free));
    };
    if (protocol === "tcp") {
      const server = createServer();
      server.once("error", () => {
        done(false);
      });
      server.listen(port, "127.0.0.1", () => {
        server.close(() => {
          done(true);
        });
      });
      return;
    }
    const socket = createSocket("udp4");
    socket.once("error", () => {
      socket.close();
      done(false);
    });
    socket.bind(port, "127.0.0.1", () => {
      socket.close(() => {
        done(true);
      });
    });
  });

/**
 * Leases `count` consecutive free ports, which this process holds until it exits.
 *
 * The kernel can hand a port that one session picked and closed to another session before the
 * first one's service binds it. Each StackAnvil port pick takes a lease first, so a parallel session
 * skips a port that is picked but not yet bound. A Bedrock server needs a second port for IPv6.
 */
export async function leasePorts(
  protocol: PortProtocol,
  purpose: string,
  count = 1,
  pick: () => Promise<number> = () =>
    Effect.runPromise(protocol === "tcp" ? ephemeralTcpPort : ephemeralUdpPort),
  directory?: string,
): Promise<number> {
  for (let attempt = 0; attempt < 32; attempt++) {
    const first = await pick();
    if (first + count - 1 > 65_535) continue;
    const leases: Lease[] = [];
    let free = true;
    for (let port = first; port < first + count && free; port++) {
      const lease = await tryClaimLease(`port:${protocol}:${port}`, purpose, directory);
      if ("transfer" in lease) leases.push(lease);
      free = "transfer" in lease && (await Effect.runPromise(bindable(protocol, port)));
    }
    if (free) return first;
    for (const lease of leases) await lease.release();
  }
  throw new Error(`Could not lease ${count} free ${protocol.toUpperCase()} port(s).`);
}

export const tcpPortEffect = (purpose: string) =>
  Effect.tryPromise({
    try: () => leasePorts("tcp", purpose),
    catch: (cause) => labError("reserve TCP port", cause),
  });

export const udpPortEffect = (purpose: string, count = 1) =>
  Effect.tryPromise({
    try: () => leasePorts("udp", purpose, count),
    catch: (cause) => labError("reserve UDP port", cause),
  });
