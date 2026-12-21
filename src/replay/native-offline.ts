import { readFile, readlink } from "node:fs/promises";

import { isRecord } from "../guards.ts";
import { execFileAsync as execute } from "../process.ts";

// A dummy link gives native WebRTC a host candidate without a physical peer.
const iceDevice = "stackice0";
const iceAddress = "10.77.0.1";

export interface NativeOfflineState {
  devices: string;
  iceLink?: unknown;
  ipv4Routes: string;
  ipv6Routes: string;
  status: string;
  namespace: string;
}

export interface NativeOfflineProof {
  iceAddress?: string;
  namespace: string;
}

function refuse(reason: string): never {
  throw new Error(
    `Native replay requires an isolated network namespace with all capabilities cleared: ${reason}`,
  );
}

export function verifyNativeOfflineState(state: NativeOfflineState): NativeOfflineProof {
  const devices = state.devices.trim().split(/\r?\n/u);
  if (devices.length < 3 || !devices[0]?.includes("|") || !devices[1]?.includes("|"))
    refuse("network interface metadata is incomplete");
  const interfaces = devices.slice(2).map((row) => {
    const [, name, counters] = /^\s*([^:]+):\s*(.*)$/u.exec(row) ?? [];
    if (name === undefined || counters === undefined || !/^\d+(?:\s+\d+){15}$/u.test(counters))
      refuse("network interface metadata is malformed");
    return name.trim();
  });
  const hasIce = interfaces.includes(iceDevice);
  if (!interfaces.includes("lo") || interfaces.length !== (hasIce ? 2 : 1))
    refuse("an external network interface is present");

  if (hasIce) {
    const link = state.iceLink;
    if (
      !isRecord(link) ||
      link["ifname"] !== iceDevice ||
      !isRecord(link["linkinfo"]) ||
      link["linkinfo"]["info_kind"] !== "dummy"
    )
      refuse("the ICE interface must be a dummy link");
    const addresses = link["addr_info"];
    if (
      !Array.isArray(addresses) ||
      addresses.length !== 1 ||
      !isRecord(addresses[0]) ||
      addresses[0]["family"] !== "inet" ||
      addresses[0]["local"] !== iceAddress ||
      addresses[0]["prefixlen"] !== 32
    )
      refuse("the ICE interface must have only its private IPv4 host address");
  }

  const ipv4 = state.ipv4Routes.trim().split(/\r?\n/u);
  if (!/^Iface\s+Destination\s+Gateway\s+Flags\s+/u.test(ipv4[0] ?? ""))
    refuse("IPv4 route metadata is incomplete");
  for (const row of ipv4.slice(1)) {
    const fields = row.trim().split(/\s+/u);
    const field = (index: number) => fields[index] ?? "";
    if (
      fields.length !== 11 ||
      ![field(1), field(2), field(7)].every((value) => /^[\da-f]{8}$/iu.test(value))
    )
      refuse("IPv4 route metadata is malformed");
    const destination = Number.parseInt(field(1), 16);
    const mask = Number.parseInt(field(7), 16);
    if (
      fields[0] !== "lo" ||
      fields[2] !== "00000000" ||
      (destination & 255) !== 127 ||
      (mask & 255) !== 255
    )
      refuse("an external IPv4 route is present");
  }
  for (const row of state.ipv6Routes.trim().split(/\r?\n/u).filter(Boolean)) {
    const fields = row.trim().split(/\s+/u);
    const field = (index: number) => fields[index] ?? "";
    if (
      fields.length !== 10 ||
      ![0, 2, 4].every((index) => /^[\da-f]{32}$/iu.test(field(index))) ||
      ![1, 3].every((index) => /^[\da-f]{2}$/iu.test(field(index))) ||
      ![5, 6, 7, 8].every((index) => /^[\da-f]{8}$/iu.test(field(index)))
    )
      refuse("IPv6 route metadata is malformed");
    const destination = BigInt(`0x${field(0)}`);
    const prefix = Number.parseInt(field(1), 16);
    const loopback = destination === 1n && prefix === 128;
    // Linux includes an unreachable default-route sentinel even in a fresh namespace.
    const unreachable =
      destination === 0n && prefix === 0 && (Number.parseInt(field(8), 16) & 0x2_00) !== 0;
    if (fields[9] !== "lo" || BigInt(`0x${field(4)}`) !== 0n || (!loopback && !unreachable))
      refuse("an external IPv6 route is present");
  }
  for (const name of ["CapEff", "CapAmb", "CapBnd", "CapPrm", "CapInh"]) {
    const values = state.status.split(/\r?\n/u).filter((line) => line.startsWith(`${name}:`));
    const [value] = values;
    if (
      value === undefined ||
      values.length !== 1 ||
      !new RegExp(`^${name}:\\s+[\\da-f]+$`, "iu").test(value)
    )
      refuse(`${name} metadata is incomplete`);
    const [, capabilities = ""] = value.split(/\s+/u);
    if (BigInt(`0x${capabilities}`) !== 0n) refuse(`${name} is not cleared`);
  }
  if (!/^net:\[\d+\]$/u.test(state.namespace))
    refuse("the process network namespace cannot be identified");
  return { namespace: state.namespace, ...(hasIce ? { iceAddress } : {}) };
}

export async function requireNativeOfflineReplay(): Promise<NativeOfflineProof> {
  if (process.platform !== "linux") refuse("Linux network namespace inspection is unavailable");
  const [devices, ipv4Routes, ipv6Routes, status, namespace] = await Promise.all([
    readFile("/proc/net/dev", "utf8"),
    readFile("/proc/net/route", "utf8"),
    readFile("/proc/net/ipv6_route", "utf8"),
    readFile("/proc/self/status", "utf8"),
    readlink("/proc/self/ns/net"),
  ]);
  let iceLink: unknown;
  if (devices.includes(`${iceDevice}:`)) {
    const { stdout } = await execute("ip", ["-j", "-d", "addr", "show", "dev", iceDevice]);
    const links: unknown = JSON.parse(stdout);
    if (Array.isArray(links) && links.length === 1) iceLink = links[0] as unknown;
  }
  return verifyNativeOfflineState({ iceLink, devices, ipv4Routes, ipv6Routes, status, namespace });
}

/** Check explicitly owned backend and Wine processes before permitting Join. */
export async function requireNativeReplayProcessNamespaces(
  proof: NativeOfflineProof,
  pids: readonly number[],
): Promise<void> {
  if (pids.length === 0 || pids.some((pid) => !Number.isSafeInteger(pid) || pid <= 0))
    refuse("owned process IDs are missing or invalid");
  for (const pid of pids) {
    const namespace = await readlink(`/proc/${pid}/ns/net`);
    if (namespace !== proof.namespace)
      refuse(`owned process ${pid} escaped the replay network namespace`);
  }
}
