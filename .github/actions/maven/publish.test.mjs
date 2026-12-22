// Run with `node --test .github/actions/maven/publish.test.mjs`.
import { test } from "node:test";
import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { compare, filesOf, metadata } from "./publish.mjs";

function folder(names) {
  const dir = mkdtempSync(join(tmpdir(), "release-"));
  for (const name of names) {
    mkdirSync(dirname(join(dir, name)), { recursive: true });
    writeFileSync(join(dir, name), name);
  }
  return dir;
}
const JAR = "com/anatero/kmp/logger/1.1.0/logger-1.1.0.jar";

test("each file goes with its signature and checksums, without Gradle's local metadata", () => {
  const { files, modules } = filesOf(folder([JAR, `${JAR}.asc`, "com/anatero/kmp/logger/maven-metadata-local.xml"]), "1.1.0");
  assert.deepEqual([...files.keys()].sort(), [JAR, `${JAR}.asc`, `${JAR}.md5`, `${JAR}.sha1`]);
  assert.deepEqual([...modules], ["com/anatero/kmp/logger"]);
});

test("an unsigned file, another version, another group or nothing stops the release", () => {
  assert.throws(() => filesOf(folder([JAR]), "1.1.0"), /not signed/);
  assert.throws(() => filesOf(folder([JAR, `${JAR}.asc`]), "1.2.0"), /not version 1.2.0/);
  assert.throws(() => filesOf(folder(["org/x/a/1.1.0/a-1.1.0.jar"]), "1.1.0"), /not under com.anatero/);
  assert.throws(() => filesOf(folder([]), "1.1.0"), /nothing to release/);
});

test("metadata keeps the versions there are, and names the newest", () => {
  const first = metadata("com/anatero/kmp/logger", "1.9.0", null, new Date("2026-12-22T01:02:03Z"));
  assert.match(first, /<groupId>com.anatero.kmp<\/groupId>\n  <artifactId>logger<\/artifactId>/);
  assert.match(first, /<lastUpdated>20261222010203<\/lastUpdated>/);
  const next = metadata("com/anatero/kmp/logger", "1.10.0", first);
  assert.match(next, /<release>1.10.0<\/release>/);
  const fix = metadata("com/anatero/kmp/logger", "1.9.1", next);
  assert.deepEqual([...fix.matchAll(/<version>([^<]+)/g)].map((m) => m[1]), ["1.9.0", "1.9.1", "1.10.0"]);
  assert.match(fix, /<latest>1.10.0<\/latest>/);
  assert.equal(["2.5.0-10", "2.5.0-2", "2.5.0"].sort(compare).join(" "), "2.5.0 2.5.0-2 2.5.0-10");
});
