// Time zones for the Intégration import, without a library: a local date-time of a sheet is read in the
// spreadsheet's zone as java.time does it (LocalDateTime.atZone): in a gap the time moves forward by the gap, in an
// overlap the earlier offset wins. Offsets come from Intl, which carries the same tz database as the JVM.

/** A resolved zone: a fixed offset in milliseconds, or a tz region. */
type Zone = { offset: number } | { region: string };

const UTC: Zone = { offset: 0 };
const MAX_OFFSET_S = 18 * 3600;
/** ZoneOffset.of: `+h`, `+hh`, `+hh:mm`, `+hhmm`, `+hh:mm:ss`, `+hhmmss` (the same separator twice). */
const OFFSET = /^([+-])(?:(\d)|(\d{2})(?:(:?)(\d{2})(?:\4(\d{2}))?)?)$/;
/** ZoneRegion's id grammar. */
const REGION = /^[A-Za-z][A-Za-z0-9~/._+-]+$/;

function fixedOffset(text: string): Zone | null {
  const m = OFFSET.exec(text);
  if (m === null) return null;
  const hours = Number(m[2] ?? m[3]);
  const minutes = Number(m[5] ?? "0");
  const seconds = Number(m[6] ?? "0");
  if (hours > 18 || minutes > 59 || seconds > 59) return null;
  const total = hours * 3600 + minutes * 60 + seconds;
  if (total > MAX_OFFSET_S) return null;
  return { offset: (m[1] === "-" ? -total : total) * 1000 };
}

const formatters = new Map<string, Intl.DateTimeFormat>();

function formatter(region: string): Intl.DateTimeFormat | null {
  const hit = formatters.get(region);
  if (hit !== undefined) return hit;
  let f: Intl.DateTimeFormat;
  try {
    f = new Intl.DateTimeFormat("en-US", {
      timeZone: region, hourCycle: "h23", era: "short", year: "numeric", month: "numeric", day: "numeric",
      hour: "numeric", minute: "numeric", second: "numeric",
    });
  } catch {
    return null;
  }
  // Java's ids are case-sensitive where Intl's are not: "europe/paris" is not a zone for the app.
  const resolved = f.resolvedOptions().timeZone;
  if (resolved !== region && resolved.toLowerCase() === region.toLowerCase()) return null;
  formatters.set(region, f);
  return f;
}

/**
 * ZoneId.of, as far as the app can meet it: `Z`, an offset, `UTC`/`GMT`/`UT` alone or followed by an offset, or a
 * tz region. Null for anything else.
 */
export function zoneOf(id: string): Zone | null {
  if (id === "Z") return UTC;
  if (id.startsWith("+") || id.startsWith("-")) return fixedOffset(id);
  for (const prefix of ["UTC", "GMT", "UT"]) {
    if (id === prefix) return UTC;
    if (id.startsWith(prefix) && (id[prefix.length] === "+" || id[prefix.length] === "-")) return fixedOffset(id.slice(prefix.length));
  }
  if (!REGION.test(id)) return null;
  return formatter(id) === null ? null : { region: id };
}

/**
 * The zone a sheet's times written without one are read in (sheetZone, Kotlin): [timeZone], the spreadsheet's
 * `properties.timeZone`, when it is a zone, else "UTC" (the server's fallback; the device's is its own zone).
 */
export function sheetZone(timeZone: string | null | undefined): string {
  if (typeof timeZone !== "string" || timeZone === "") return "UTC";
  return zoneOf(timeZone) === null ? "UTC" : timeZone;
}

/** Offset in milliseconds of [region] at the instant [ms]. */
function offsetAt(f: Intl.DateTimeFormat, ms: number): number {
  const second = Math.floor(ms / 1000) * 1000;
  const parts: Record<string, string> = {};
  for (const p of f.formatToParts(new Date(second))) parts[p.type] = p.value;
  let year = Number(parts.year);
  if (parts.era === "BC" || parts.era === "B") year = 1 - year;
  const local = new Date(0);
  local.setUTCFullYear(year, Number(parts.month) - 1, Number(parts.day));
  local.setUTCHours(Number(parts.hour) % 24, Number(parts.minute), Number(parts.second), 0);
  return local.getTime() - second;
}

const DAY = 86_400_000;

/**
 * The instant of a local date-time [local] (its fields read as UTC milliseconds) in [zone], as
 * `LocalDateTime.atZone(zone).toInstant()`: the one valid offset; in an overlap the earlier (larger) one; in a gap
 * the offset before it, which is the time moved forward by the gap. An unknown zone is UTC.
 */
export function localToEpoch(local: number, zone: string): number {
  const z = zoneOf(zone) ?? UTC;
  if ("offset" in z) return local - z.offset;
  const f = formatter(z.region)!;
  const before = offsetAt(f, local - DAY);
  const after = offsetAt(f, local + DAY);
  const candidates = new Set([before, after, offsetAt(f, local - before), offsetAt(f, local - after)]);
  const valid = [...candidates].filter((o) => offsetAt(f, local - o) === o);
  if (valid.length > 0) return local - Math.max(...valid);
  return local - before;
}
