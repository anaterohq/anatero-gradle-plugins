// Publishes to Maven Central the exact files a release has on https://maven.anatero.com, building nothing. Started by
// a person only (`workflow_dispatch` on the release's tag): Sonatype counts each release, file and megabyte a month.
// Usage: CENTRAL_USERNAME=... CENTRAL_PASSWORD=... node central.mjs <repo> <version>
import { execFileSync } from "node:child_process";
import { createHash } from "node:crypto";
import { mkdirSync, mkdtempSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";

const MAVEN = "https://maven.anatero.com";
const PORTAL = "https://central.sonatype.com/api/v1/publisher";
const [repo, version] = process.argv.slice(2);

async function get(path) {
  const r = await fetch(`${MAVEN}/${path}`);
  if (!r.ok) throw new Error(`${MAVEN}/${path}: ${r.status}`);
  return Buffer.from(await r.arrayBuffer());
}

const files = (await get(`releases/${repo}/${version}.txt`)).toString().trim().split("\n").map((line) => line.split("  "));
const dir = mkdtempSync(join(tmpdir(), "central-"));
let size = 0;
const queue = [...files];
await Promise.all(Array.from({ length: 12 }, async () => {
  while (queue.length) {
    const [sha256, path] = queue.shift();
    const data = await get(path);
    if (createHash("sha256").update(data).digest("hex") !== sha256) throw new Error(`${path} is not the file that was released`);
    size += data.length;
    mkdirSync(dirname(join(dir, "files", path)), { recursive: true });
    writeFileSync(join(dir, "files", path), data);
  }
}));
console.log(`${files.length} files, ${(size / 1e6).toFixed(1)} MB: this is what counts against Sonatype's month.`);
execFileSync("zip", ["-qr", join(dir, "bundle.zip"), "com"], { cwd: join(dir, "files") });

const { CENTRAL_USERNAME: user, CENTRAL_PASSWORD: password } = process.env;
const headers = { Authorization: `Bearer ${Buffer.from(`${user}:${password}`).toString("base64")}` };
const form = new FormData();
form.append("bundle", new Blob([readFileSync(join(dir, "bundle.zip"))]), `${repo}-${version}.zip`);
const sent = await fetch(`${PORTAL}/upload?publishingType=AUTOMATIC&name=${encodeURIComponent(`${repo} ${version}`)}`, { method: "POST", headers, body: form });
if (!sent.ok) throw new Error(`Maven Central refused the upload: ${sent.status} ${await sent.text()}`);
const id = (await sent.text()).trim();

for (const until = Date.now() + 25 * 60_000; Date.now() < until; await new Promise((done) => setTimeout(done, 15_000))) {
  const r = await fetch(`${PORTAL}/status?id=${id}`, { method: "POST", headers });
  if (!r.ok) continue;
  const { deploymentState: state, errors } = await r.json();
  console.log(state);
  if (state === "PUBLISHED") process.exit(0);
  if (state === "FAILED") throw new Error(`Maven Central: ${JSON.stringify(errors)}`);
}
throw new Error(`Maven Central is still publishing ${id}: see https://central.sonatype.com/publishing/deployments`);
